package com.professor.kurdcat.editor

import android.content.Context
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.GlEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TimestampWrapper
import com.google.common.collect.ImmutableList
import com.professor.kurdcat.data.AdjustLayer
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.Grade
import com.professor.kurdcat.data.Project

/** Builds media3 effect chains for preview and export from a project. */
@UnstableApi
object Pipeline {

    data class Spatial(val vignette: Float, val grain: Float, val sharpen: Float) {
        val isNone get() = vignette <= 0f && grain <= 0f && sharpen <= 0f
    }

    fun look(ctx: Context, p: Project) = Look(
        filterId = p.filterId,
        filterIntensity = p.filterIntensity,
        lut = p.lut?.let { CubeLut.load(ctx, it) },
        lutIntensity = p.lutIntensity,
        grade = p.grade,
    )

    fun layerLook(l: AdjustLayer) = Look(filterId = l.filterId, filterIntensity = l.filterIntensity, grade = l.grade)

    fun spatial(filterId: String, intensity: Float, g: Grade): Spatial {
        val f = Filters.byId(filterId).grade
        return Spatial(
            (f.vignette * intensity + g.vignette).coerceIn(-1f, 1f),
            (f.grain * intensity + g.grain).coerceIn(0f, 1f),
            (f.sharpen * intensity + g.sharpen).coerceIn(0f, 1f),
        )
    }

    fun spatialEffects(s: Spatial, time: (Long) -> Float): List<GlEffect> {
        val out = ArrayList<GlEffect>()
        if (s.sharpen > 0f) out += ShaderFx(FxShaders.fragment("sharpen")) { _, f -> f.intensity = 1f; f.p[0] = s.sharpen }
        if (s.vignette > 0f) out += ShaderFx(FxShaders.fragment("vignette")) { _, f -> f.intensity = 1f; f.p[0] = s.vignette; f.p[1] = 0.6f }
        if (s.grain > 0f) out += ShaderFx(FxShaders.fragment("grain")) { pts, f -> f.time = time(pts); f.intensity = 1f; f.p[0] = s.grain * 0.25f }
        return out
    }

    fun size(p: Project, shortSide: Int) = AspectRatio.of(p.aspect).size(shortSide)

    /**
     * Effects for one clip.
     * @param localMs converts a frame timestamp to clip-local output milliseconds.
     */
    fun clipEffects(
        p: Project,
        index: Int,
        w: Int,
        h: Int,
        forExport: Boolean,
        localMs: (Long) -> Long,
    ): List<Effect> {
        val c = p.clips[index]
        val out = ArrayList<Effect>()
        if (!c.crop.isNone) {
            out += Crop(
                -1f + 2f * c.crop.left, 1f - 2f * c.crop.right,
                -1f + 2f * c.crop.bottom, 1f - 2f * c.crop.top,
            )
        }
        if (c.rotation != 0 || c.flipH || c.flipV) {
            out += ScaleAndRotateTransformation.Builder()
                .setScale(if (c.flipH) -1f else 1f, if (c.flipV) -1f else 1f)
                .setRotationDegrees(-c.rotation.toFloat())
                .build()
        }
        if (forExport && !c.isImage && c.speed != 1f) {
            // must come before time-dependent effects so they see output time
            out.add(0, androidx.media3.effect.SpeedChangeEffect(c.speed))
        }
        out += Presentation.createForWidthAndHeight(
            w, h, if (c.fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT,
        )
        val next = p.clips.getOrNull(index + 1)
        val animator = ClipAnimator(c, c.outDurationMs, next?.transitionIn ?: "none", next?.transitionMs ?: 0)
        if (animator.hasMotion) {
            out += ClipMotionEffect(animator, w.toFloat() / h, localMs)
            out += clipFxEffect(animator, localMs)
        }
        return out
    }

    /** Global effects for export (time-ranged with [TimestampWrapper]). */
    fun exportGlobal(ctx: Context, p: Project, w: Int): List<Effect> {
        val out = ArrayList<Effect>()
        val look = look(ctx, p)
        if (!look.isIdentity) out += look.toLutEffect()
        val sp = spatial(p.filterId, p.filterIntensity, p.grade)
        out += spatialEffects(sp) { it / 1_000_000f }
        val total = p.durationMs
        for (l in p.layers) {
            val s = l.startMs.coerceIn(0, total) * 1000
            val e = l.endMs.coerceIn(0, total) * 1000
            if (e <= s) continue
            val lk = layerLook(l)
            if (!lk.isIdentity) out += TimestampWrapper(lk.toLutEffect(), s, e)
            spatialEffects(spatial(l.filterId, l.filterIntensity, l.grade)) { it / 1_000_000f }.forEach {
                out += TimestampWrapper(it, s, e)
            }
        }
        for (fx in p.effects) {
            val def = FxLibrary.byId(fx.fxId) ?: continue
            val s = fx.startMs.coerceIn(0, total) * 1000
            val e = fx.endMs.coerceIn(0, total) * 1000
            if (e <= s) continue
            val eff = FxLibrary.effect(def, fx.intensity) { pts -> (pts - s) / 1_000_000f }
            out += TimestampWrapper(eff, s, e)
        }
        if (p.texts.isNotEmpty()) {
            val overlays: List<androidx.media3.effect.TextureOverlay> = p.texts.map { AnimatedTextOverlay(ctx, it, w) }
            out += OverlayEffect(ImmutableList.copyOf<androidx.media3.effect.TextureOverlay>(overlays))
        }
        return out
    }

    /**
     * The whole preview chain. It does not depend on the current clip, so it is only rebuilt when the
     * look, layers or effects change – playback itself never rebuilds it (no stutter at cuts).
     */
    fun preview(ctx: Context, p: Project, posMs: Long, clock: () -> Long): List<Effect> {
        val out = ArrayList<Effect>()
        val (w, h) = size(p, 540)
        out += Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)
        val starts = p.clipStarts()
        val timed = p.clips.mapIndexed { i, c ->
            val next = p.clips.getOrNull(i + 1)
            TimedAnimator(starts[i], c.outDurationMs, ClipAnimator(c, c.outDurationMs, next?.transitionIn ?: "none", next?.transitionMs ?: 0), c.rotation, c.flipH, c.flipV)
        }
        val anyMotion = timed.any { it.animator.hasMotion || it.rotation != 0 || it.flipH || it.flipV }
        if (anyMotion) {
            out += TimelineMotionEffect(timed, w.toFloat() / h, clock)
            out += timelineClipFx(timed, clock)
        }
        val look = look(ctx, p)
        if (!look.isIdentity) out += look.toLutEffect()
        out += spatialEffects(spatial(p.filterId, p.filterIntensity, p.grade)) { clock() / 1000f }
        for (l in p.layers) {
            if (posMs !in l.startMs until l.endMs) continue
            val lk = layerLook(l)
            if (!lk.isIdentity) out += lk.toLutEffect()
            out += spatialEffects(spatial(l.filterId, l.filterIntensity, l.grade)) { clock() / 1000f }
        }
        for (fx in p.effects) {
            val def = FxLibrary.byId(fx.fxId) ?: continue
            val frag = FxShaders.fragment(def.kind)
            out += ShaderFx(frag) { _, f ->
                val now = clock()
                f.time = (now - fx.startMs) / 1000f
                f.intensity = if (now >= fx.startMs && now < fx.endMs) fx.intensity else 0f
                def.p.copyInto(f.p)
            }
        }
        return out
    }

    /** Only adjustment layers need a rebuild when the playhead enters/leaves them. */
    fun activeKey(p: Project, posMs: Long): String =
        p.layers.filter { posMs in it.startMs until it.endMs }.joinToString(",") { it.id }

    @Suppress("unused")
    private fun activeKeyAll(p: Project, posMs: Long): String =
        p.layers.filter { posMs in it.startMs until it.endMs }.joinToString(",") { it.id } + "|" +
            p.effects.filter { posMs in it.startMs until it.endMs }.joinToString(",") { it.id }
}
