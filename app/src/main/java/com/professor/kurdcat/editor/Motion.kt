package com.professor.kurdcat.editor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Easing
import com.professor.kurdcat.data.Keyframe
import com.professor.kurdcat.data.Transform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object Ease {
    val presets = listOf(
        Easing(0f, 0f, 1f, 1f, "linear"),
        Easing(0.25f, 0.1f, 0.25f, 1f, "ease"),
        Easing(0.42f, 0f, 1f, 1f, "easeIn"),
        Easing(0f, 0f, 0.58f, 1f, "easeOut"),
        Easing(0.42f, 0f, 0.58f, 1f, "easeInOut"),
        Easing(0.7f, 0f, 0.3f, 1f, "smooth"),
        Easing(0.34f, 1.56f, 0.64f, 1f, "back"),
        Easing(0.68f, -0.6f, 0.32f, 1.6f, "anticipate"),
        Easing(0.9f, 0f, 0.1f, 1f, "cinematic"),
    )

    fun label(name: String) = when (name) {
        "linear" -> "ڕاستەهێڵ"
        "ease" -> "نەرم"
        "easeIn" -> "هێواش دەستپێک"
        "easeOut" -> "هێواش کۆتایی"
        "easeInOut" -> "هێواش هەردوو"
        "smooth" -> "زۆر نەرم"
        "back" -> "گەڕانەوە"
        "anticipate" -> "ئامادەباشی"
        "cinematic" -> "سینەمایی"
        else -> "دەستکرد"
    }

    /** Evaluates a cubic-bezier easing at x in 0..1. */
    fun eval(e: Easing, x: Float): Float {
        if (e.name == "linear") return x
        val xx = x.coerceIn(0f, 1f)
        var t = xx
        // Newton iterations to solve bx(t) = x
        repeat(8) {
            val bx = bez(t, e.x1, e.x2) - xx
            val d = bezD(t, e.x1, e.x2)
            if (abs(d) < 1e-5f) return@repeat
            t = (t - bx / d).coerceIn(0f, 1f)
        }
        return bez(t, e.y1, e.y2)
    }

    private fun bez(t: Float, p1: Float, p2: Float): Float {
        val u = 1 - t
        return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t
    }

    private fun bezD(t: Float, p1: Float, p2: Float): Float {
        val u = 1 - t
        return 3 * u * u * p1 + 6 * u * t * (p2 - p1) + 3 * t * t * (1 - p2)
    }
}

object Keyframes {
    fun eval(clip: Clip, localMs: Long): Transform {
        val kfs = clip.keyframes
        if (kfs.isEmpty()) return clip.base
        val sorted = kfs.sortedBy { it.tMs }
        if (localMs <= sorted.first().tMs) return sorted.first().toT()
        if (localMs >= sorted.last().tMs) return sorted.last().toT()
        val i = sorted.indexOfLast { it.tMs <= localMs }
        val a = sorted[i]
        val b = sorted[i + 1]
        val x = (localMs - a.tMs).toFloat() / (b.tMs - a.tMs).coerceAtLeast(1)
        val k = Ease.eval(a.ease, x)
        fun l(p: Float, q: Float) = p + (q - p) * k
        return Transform(l(a.scale, b.scale), l(a.x, b.x), l(a.y, b.y), l(a.rotation, b.rotation), l(a.opacity, b.opacity))
    }

    private fun Keyframe.toT() = Transform(scale, x, y, rotation, opacity)
}

data class TransitionDef(val id: String, val name: String)

/** Visual state of a clip during a transition. */
class TState {
    var scale = 1f
    var scaleX = 1f
    var x = 0f
    var y = 0f
    var rot = 0f
    var black = 0f
    var white = 0f
    var blur = 0f
    var glitch = 0f
    var pixel = 0f
    var iris = 0f
    var wipe = 0f
    fun reset() {
        scale = 1f; scaleX = 1f; x = 0f; y = 0f; rot = 0f
        black = 0f; white = 0f; blur = 0f; glitch = 0f; pixel = 0f; iris = 0f; wipe = 0f
    }
}

object Transitions {
    val all = listOf(
        TransitionDef("none", "هیچ"),
        TransitionDef("fade_black", "ڕەشبوونەوە"),
        TransitionDef("fade_white", "سپیبوونەوە"),
        TransitionDef("flash", "فلاش"),
        TransitionDef("zoom_in", "زووم بۆ ژوورەوە"),
        TransitionDef("zoom_out", "زووم بۆ دەرەوە"),
        TransitionDef("slide_left", "خلیسکان بۆ چەپ"),
        TransitionDef("slide_right", "خلیسکان بۆ ڕاست"),
        TransitionDef("slide_up", "خلیسکان بۆ سەرەوە"),
        TransitionDef("slide_down", "خلیسکان بۆ خوارەوە"),
        TransitionDef("spin", "سووڕانەوە"),
        TransitionDef("spin_zoom", "گێژاو"),
        TransitionDef("blur", "تەمومژ"),
        TransitionDef("zoom_blur", "زووم و تەمومژ"),
        TransitionDef("glitch", "گلیچ"),
        TransitionDef("pixel", "پیکسەڵ"),
        TransitionDef("shake", "لەرزین"),
        TransitionDef("squeeze", "گوشین"),
        TransitionDef("flip", "وەرگەڕان"),
        TransitionDef("bounce", "بازدان"),
        TransitionDef("swing", "لەنجە"),
        TransitionDef("iris", "بازنە"),
        TransitionDef("wipe", "سڕینەوە"),
        TransitionDef("burn", "سووتان"),
    )

    fun name(id: String) = all.firstOrNull { it.id == id }?.name ?: "هیچ"

    /**
     * a: 0 = not affected, 1 = at the cut. isIn: true for the incoming clip.
     */
    fun apply(id: String, a0: Float, isIn: Boolean, timeSec: Float, s: TState) {
        if (id == "none" || a0 <= 0f) return
        val a = a0.coerceIn(0f, 1f)
        val e = a * a * (3 - 2 * a)
        val dir = if (isIn) -1f else 1f
        when (id) {
            "fade_black" -> s.black = e
            "fade_white" -> s.white = e
            "flash" -> s.white = (e * 1.3f).coerceAtMost(1f) * if (isIn) 1f else 0.6f
            "zoom_in" -> { s.scale *= if (isIn) 1f - 0.4f * e else 1f + 0.8f * e; s.blur = e * 0.6f; s.black = e * 0.25f }
            "zoom_out" -> { s.scale *= if (isIn) 1f + 0.8f * e else 1f - 0.4f * e; s.blur = e * 0.6f; s.black = e * 0.25f }
            "slide_left" -> s.x += -2f * e * dir
            "slide_right" -> s.x += 2f * e * dir
            "slide_up" -> s.y += 2f * e * dir
            "slide_down" -> s.y += -2f * e * dir
            "spin" -> { s.rot += 180f * e * dir; s.scale *= 1f - 0.5f * e; s.black = e * e }
            "spin_zoom" -> { s.rot += 90f * e * dir; s.scale *= 1f + 1.2f * e; s.blur = e }
            "blur" -> { s.blur = e * 1.2f; s.black = e * 0.15f }
            "zoom_blur" -> { s.blur = e * 1.6f; s.scale *= 1f + 0.25f * e }
            "glitch" -> { s.glitch = e; s.x += (sin(timeSec * 90f) * 0.05f * e) }
            "pixel" -> s.pixel = e
            "shake" -> { s.x += sin(timeSec * 70f) * 0.08f * e; s.y += cos(timeSec * 55f) * 0.08f * e; s.blur = e * 0.4f }
            "squeeze" -> { s.scaleX *= 1f - 0.95f * e; s.black = e * 0.3f }
            "flip" -> s.scaleX *= cos(e * PI.toFloat() / 2f)
            "bounce" -> { val b = abs(sin(e * PI.toFloat() * 1.5f)); s.scale *= 1f - 0.35f * b; s.y += 0.3f * e * dir }
            "swing" -> { s.rot += 15f * sin(e * PI.toFloat() * 2f) * dir; s.black = e * 0.5f }
            "iris" -> s.iris = e
            "wipe" -> s.wipe = if (isIn) -e else e
            "burn" -> { s.white = e * 0.8f; s.glitch = e * 0.2f; s.black = 0f }
        }
    }
}

/**
 * Computes the per-frame state of a clip: keyframe transform combined with transitions.
 * [outTransition] is the transition of the NEXT clip (played at our end).
 */
class ClipAnimator(
    private val clip: Clip,
    private val clipDurMs: Long,
    private val outTransition: String,
    private val outTransitionMs: Long,
) {
    val hasMotion = clip.keyframes.isNotEmpty() || clip.base != Transform() ||
        clip.transitionIn != "none" || outTransition != "none"

    fun state(localMs: Long, s: TState): Transform {
        s.reset()
        val t = Keyframes.eval(clip, localMs)
        val timeSec = localMs / 1000f
        if (clip.transitionIn != "none") {
            val half = (clip.transitionMs / 2).coerceAtLeast(50)
            if (localMs < half) Transitions.apply(clip.transitionIn, 1f - localMs.toFloat() / half, true, timeSec, s)
        }
        if (outTransition != "none") {
            val half = (outTransitionMs / 2).coerceAtLeast(50)
            val left = clipDurMs - localMs
            if (left < half) Transitions.apply(outTransition, 1f - left.toFloat() / half, false, timeSec, s)
        }
        return t
    }
}

/** Matrix effect that applies keyframes & transition motion. Time comes from [localMs]. */
@UnstableApi
class ClipMotionEffect(
    private val animator: ClipAnimator,
    private val aspect: Float,
    private val localMs: (Long) -> Long,
) : MatrixTransformation {
    private val s = TState()
    private val m = Matrix()

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val t = animator.state(localMs(presentationTimeUs), s)
        m.reset()
        val sc = (t.scale * s.scale).coerceAtLeast(0.01f)
        val sx = if (kotlin.math.abs(s.scaleX) < 0.02f) 0.02f else s.scaleX
        // work in an aspect-corrected space so rotation does not skew
        m.postScale(sc * sx * aspect, sc)
        m.postRotate(-(t.rotation + s.rot))
        m.postScale(1f / aspect, 1f)
        m.postTranslate(t.x + s.x, -(t.y + s.y))
        return m
    }
}

/** Shader effect handling opacity and the colour/blur parts of transitions. */
@UnstableApi
fun clipFxEffect(animator: ClipAnimator, localMs: (Long) -> Long): ShaderFx {
    val s = TState()
    return ShaderFx(FxShaders.CLIP_FRAG) { pts, f ->
        val lm = localMs(pts)
        val t = animator.state(lm, s)
        val black = 1f - (1f - s.black) * t.opacity.coerceIn(0f, 1f)
        f.p[0] = black.coerceIn(0f, 1f)
        f.p[1] = s.white.coerceIn(0f, 1f)
        f.p[2] = s.blur
        f.p[3] = s.glitch
        f.q[0] = s.pixel
        f.q[1] = s.iris
        f.q[2] = s.wipe
        f.q[3] = lm / 1000f
    }
}


/** One clip's timing for the clock-driven preview effects. */
class TimedAnimator(val startMs: Long, val durMs: Long, val animator: ClipAnimator, val rotation: Int, val flipH: Boolean, val flipV: Boolean)

private fun List<TimedAnimator>.at(ms: Long): TimedAnimator? {
    if (isEmpty()) return null
    var lo = 0
    var hi = size - 1
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (this[mid].startMs <= ms) lo = mid else hi = mid - 1
    }
    return this[lo]
}

/** Preview motion for the whole timeline, built once; the current clip is found from [clock]. */
@UnstableApi
class TimelineMotionEffect(
    private val clips: List<TimedAnimator>,
    private val aspect: Float,
    private val clock: () -> Long,
) : MatrixTransformation {
    private val s = TState()
    private val m = Matrix()

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        m.reset()
        val now = clock()
        val e = clips.at(now) ?: return m
        val t = e.animator.state((now - e.startMs).coerceIn(0, e.durMs), s)
        val sc = (t.scale * s.scale).coerceAtLeast(0.01f)
        val sx0 = if (kotlin.math.abs(s.scaleX) < 0.02f) 0.02f else s.scaleX
        val fx = if (e.flipH) -1f else 1f
        val fy = if (e.flipV) -1f else 1f
        m.postScale(sc * sx0 * fx * aspect, sc * fy)
        m.postRotate(-(t.rotation + s.rot + e.rotation))
        m.postScale(1f / aspect, 1f)
        m.postTranslate(t.x + s.x, -(t.y + s.y))
        return m
    }
}

@UnstableApi
fun timelineClipFx(clips: List<TimedAnimator>, clock: () -> Long): ShaderFx {
    val s = TState()
    return ShaderFx(FxShaders.CLIP_FRAG) { _, f ->
        val now = clock()
        val e = clips.at(now)
        if (e == null) {
            f.p.fill(0f); f.q.fill(0f)
        } else {
            val lm = (now - e.startMs).coerceIn(0, e.durMs)
            val t = e.animator.state(lm, s)
            f.p[0] = (1f - (1f - s.black) * t.opacity.coerceIn(0f, 1f)).coerceIn(0f, 1f)
            f.p[1] = s.white.coerceIn(0f, 1f)
            f.p[2] = s.blur
            f.p[3] = s.glitch
            f.q[0] = s.pixel
            f.q[1] = s.iris
            f.q[2] = s.wipe
            f.q[3] = lm / 1000f
        }
    }
}
