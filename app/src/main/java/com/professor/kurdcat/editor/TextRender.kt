package com.professor.kurdcat.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import com.professor.kurdcat.data.TextItem
import com.professor.kurdcat.data.Thumbs
import java.io.File
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class FontInfo(val id: String, val label: String)

object FontManager {
    val bundled = listOf(
        FontInfo("vazir_bold", "ڤەزیر"),
        FontInfo("vazir_black", "ڤەزیری ئەستوور"),
        FontInfo("vazir_light", "ڤەزیری تەنک"),
        FontInfo("noto_naskh", "نەسخ"),
        FontInfo("noto_kufi", "کووفی"),
        FontInfo("noto_sans", "نۆتۆ"),
        FontInfo("noto_sans_regular", "نۆتۆی ئاسایی"),
        FontInfo("amiri", "ئەمیری"),
        FontInfo("aref_ruqaa", "ڕوقعە"),
        FontInfo("harmattan", "هەرماتان"),
        FontInfo("ibm_plex", "پلێکس"),
        FontInfo("jomhuria", "جومهووری"),
        FontInfo("katibeh", "کاتیبە"),
        FontInfo("kufam", "کوفام"),
        FontInfo("lateef", "لەتیف"),
        FontInfo("mada", "مەدا"),
        FontInfo("marhey", "مەرحەبا"),
        FontInfo("mirza", "میرزا"),
        FontInfo("playpen", "یاری"),
        FontInfo("reem_kufi", "ڕیم کووفی"),
        FontInfo("zain", "زەین"),
    )

    private val cache = HashMap<String, Typeface>()

    fun dir(ctx: Context) = File(ctx.filesDir, "fonts").apply { mkdirs() }

    fun imported(ctx: Context): List<FontInfo> =
        dir(ctx).listFiles()?.filter { it.extension.lowercase() in listOf("ttf", "otf") }?.sortedBy { it.name }
            ?.map { FontInfo("file:" + it.name, it.nameWithoutExtension) }.orEmpty()

    fun all(ctx: Context) = bundled + imported(ctx)

    fun typeface(ctx: Context, id: String): Typeface = synchronized(cache) {
        cache.getOrPut(id) {
            runCatching {
                if (id.startsWith("file:")) Typeface.createFromFile(File(dir(ctx), id.removePrefix("file:")))
                else Typeface.createFromAsset(ctx.assets, "fonts/$id.ttf")
            }.getOrElse { Typeface.DEFAULT_BOLD }
        }
    }

    /** Imports several font files at once. Returns how many were added. */
    fun import(ctx: Context, uris: List<Uri>): Int {
        var n = 0
        for (u in uris) {
            val name = com.professor.kurdcat.data.MediaTools.displayName(ctx, u)
                .replace(Regex("[^A-Za-z0-9_.\\-\\u0600-\\u06FF ]"), "_")
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in listOf("ttf", "otf")) continue
            val dest = File(dir(ctx), name)
            runCatching {
                ctx.contentResolver.openInputStream(u)?.use { i -> dest.outputStream().use { i.copyTo(it) } }
                Typeface.createFromFile(dest) // validate
                n++
            }.onFailure { dest.delete() }
        }
        return n
    }
}

data class TextPreset(
    val name: String,
    val color: Long,
    val color2: Long = 0,
    val strokeColor: Long = 0,
    val strokeWidth: Float = 0f,
    val background: Boolean = false,
    val bgColor: Long = 0xAA000000,
    val shadow: Boolean = false,
    val font: String? = null,
)

object TextPresets {
    val all = listOf(
        TextPreset("سادە", 0xFFFFFFFF),
        TextPreset("سێبەر", 0xFFFFFFFF, shadow = true),
        TextPreset("هێڵکاری ڕەش", 0xFFFFFFFF, strokeColor = 0xFF000000, strokeWidth = 0.12f),
        TextPreset("زەرد و ڕەش", 0xFFFFD600, strokeColor = 0xFF000000, strokeWidth = 0.14f, font = "vazir_black"),
        TextPreset("یوتیوبەر", 0xFFFFFFFF, strokeColor = 0xFFE0475B, strokeWidth = 0.16f, font = "vazir_black"),
        TextPreset("ژێرنووس", 0xFFFFFFFF, background = true, bgColor = 0xB3000000),
        TextPreset("ژێرنووسی سپی", 0xFF111111, background = true, bgColor = 0xEEFFFFFF),
        TextPreset("سوور", 0xFFFFFFFF, background = true, bgColor = 0xFFE0475B, font = "vazir_black"),
        TextPreset("سەوز", 0xFFFFFFFF, background = true, bgColor = 0xFF2FB36B, font = "vazir_black"),
        TextPreset("مۆر", 0xFFFFFFFF, background = true, bgColor = 0xFF8E7BF0),
        TextPreset("زێڕین", 0xFFFFE082, 0xFFF6A400, shadow = true, font = "reem_kufi"),
        TextPreset("ئاگر", 0xFFFFEB3B, 0xFFFF3D00, strokeColor = 0xFF3E0000, strokeWidth = 0.08f, font = "vazir_black"),
        TextPreset("دەریا", 0xFF80D8FF, 0xFF2962FF, shadow = true, font = "kufam"),
        TextPreset("نیۆن پەمەیی", 0xFFFF80F4, strokeColor = 0xFFFF00C8, strokeWidth = 0.05f, shadow = true, font = "mada"),
        TextPreset("نیۆن شین", 0xFF9EF6FF, strokeColor = 0xFF00B8FF, strokeWidth = 0.05f, shadow = true, font = "mada"),
        TextPreset("ئاڵا", 0xFFE0475B, 0xFF2FB36B, strokeColor = 0xFFFFFFFF, strokeWidth = 0.1f, font = "vazir_black"),
        TextPreset("نەورۆز", 0xFFFFD54F, 0xFFE0475B, shadow = true, font = "jomhuria"),
        TextPreset("ڕوقعە", 0xFFFFFFFF, shadow = true, font = "aref_ruqaa"),
        TextPreset("کلاسیک", 0xFFF5E6C8, shadow = true, font = "amiri"),
        TextPreset("یاری", 0xFFFFFFFF, strokeColor = 0xFF5B6CF0, strokeWidth = 0.14f, font = "playpen"),
        TextPreset("مینیماڵ", 0xFF1B2232, font = "vazir_light"),
        TextPreset("پاستێل", 0xFFFFFFFF, background = true, bgColor = 0xFFF8A5C2, font = "marhey"),
        TextPreset("ڕۆژنامە", 0xFF111111, background = true, bgColor = 0xFFFFF59D, font = "noto_naskh"),
        TextPreset("سینەما", 0xFFFFFFFF, 0xFFB0BEC5, font = "noto_kufi"),
    )

    fun apply(t: TextItem, p: TextPreset) = t.copy(
        color = p.color, color2 = p.color2, strokeColor = p.strokeColor, strokeWidth = p.strokeWidth,
        background = p.background, bgColor = p.bgColor, shadow = p.shadow, font = p.font ?: t.font,
    )
}

data class TextAnimDef(val id: String, val name: String)

object TextAnims {
    val ins = listOf(
        TextAnimDef("none", "هیچ"), TextAnimDef("fade", "دەرکەوتن"), TextAnimDef("slide_up", "هاتن لە خوارەوە"),
        TextAnimDef("slide_down", "هاتن لە سەرەوە"), TextAnimDef("slide_left", "هاتن لە ڕاستەوە"), TextAnimDef("slide_right", "هاتن لە چەپەوە"),
        TextAnimDef("zoom_in", "گەورەبوون"), TextAnimDef("zoom_out", "بچووکبوونەوە"), TextAnimDef("pop", "پۆپ"),
        TextAnimDef("spin", "سووڕانەوە"), TextAnimDef("typewriter", "تایپکردن"), TextAnimDef("bounce", "بازدان"),
    )
    val outs = listOf(
        TextAnimDef("none", "هیچ"), TextAnimDef("fade", "ونبوون"), TextAnimDef("slide_up", "چوون بۆ سەرەوە"),
        TextAnimDef("slide_down", "چوون بۆ خوارەوە"), TextAnimDef("zoom_out", "بچووکبوونەوە"), TextAnimDef("zoom_in", "گەورەبوون"),
        TextAnimDef("spin", "سووڕانەوە"),
    )

    class State {
        var alpha = 1f
        var scale = 1f
        var dx = 0f   // fraction of frame width
        var dy = 0f   // fraction of frame height (down positive)
        var rot = 0f
        var chars = Int.MAX_VALUE
        var visible = true
    }

    fun eval(t: TextItem, nowMs: Long, s: State) {
        s.alpha = t.opacity; s.scale = 1f; s.dx = 0f; s.dy = 0f; s.rot = 0f; s.chars = Int.MAX_VALUE
        s.visible = nowMs >= t.startMs && nowMs < t.endMs
        if (!s.visible) return
        val dur = (t.endMs - t.startMs).coerceAtLeast(1)
        val am = min(t.animMs, dur / 2).coerceAtLeast(1)
        val local = nowMs - t.startMs
        if (t.animIn != "none" && local < am) {
            val p = local.toFloat() / am
            val e = 1f - (1f - p) * (1f - p)
            when (t.animIn) {
                "fade" -> s.alpha *= p
                "slide_up" -> { s.dy += 0.15f * (1 - e); s.alpha *= p }
                "slide_down" -> { s.dy -= 0.15f * (1 - e); s.alpha *= p }
                "slide_left" -> { s.dx += 0.3f * (1 - e); s.alpha *= p }
                "slide_right" -> { s.dx -= 0.3f * (1 - e); s.alpha *= p }
                "zoom_in" -> { s.scale *= 0.3f + 0.7f * e; s.alpha *= p }
                "zoom_out" -> { s.scale *= 2f - e; s.alpha *= p }
                "pop" -> { s.scale *= if (p < 0.7f) p / 0.7f * 1.15f else 1.15f - 0.15f * (p - 0.7f) / 0.3f }
                "spin" -> { s.rot += 360f * (1 - e); s.scale *= e }
                "typewriter" -> s.chars = (t.text.length * p).toInt()
                "bounce" -> { s.dy -= 0.12f * (1 - e) * kotlin.math.abs(sin(p * PI.toFloat() * 2.5f)); s.alpha *= min(1f, p * 3) }
            }
        }
        val left = t.endMs - nowMs
        if (t.animOut != "none" && left < am) {
            val p = left.toFloat() / am // 1 -> 0
            val e = 1f - p
            when (t.animOut) {
                "fade" -> s.alpha *= p
                "slide_up" -> { s.dy -= 0.15f * e * e; s.alpha *= p }
                "slide_down" -> { s.dy += 0.15f * e * e; s.alpha *= p }
                "zoom_out" -> { s.scale *= 1f - 0.7f * e; s.alpha *= p }
                "zoom_in" -> { s.scale *= 1f + e; s.alpha *= p }
                "spin" -> { s.rot -= 360f * e * e; s.scale *= p }
            }
        }
    }
}

object TextRenderer {
    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun key(t: TextItem, frameW: Int, chars: Int) = listOf(
        t.text, t.color, t.color2, t.sizePx, t.background, t.bgColor, t.font, t.strokeColor, t.strokeWidth,
        t.shadow, t.align, t.scale, t.letterSpacing, t.imageUri, frameW, chars,
    ).joinToString("|")

    fun render(ctx: Context, t: TextItem, frameW: Int, chars: Int = Int.MAX_VALUE): Bitmap {
        val c = if (chars >= t.text.length) Int.MAX_VALUE else chars
        val k = key(t, frameW, c)
        cache.get(k)?.let { return it }
        val bmp = if (t.imageUri != null) renderImage(ctx, t, frameW) else renderText(ctx, t, frameW, c)
        cache.put(k, bmp)
        return bmp
    }

    private fun renderImage(ctx: Context, t: TextItem, frameW: Int): Bitmap {
        val target = (t.sizePx * 3f * frameW / 1080f * t.scale).toInt().coerceIn(16, 4096)
        val src = Thumbs.decodeImage(ctx, Uri.parse(t.imageUri), target) ?: return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val s = target.toFloat() / max(src.width, src.height)
        val w = (src.width * s).toInt().coerceAtLeast(2)
        val h = (src.height * s).toInt().coerceAtLeast(2)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        p.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val r = min(w, h) * 0.06f
        cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, p)
        if (t.strokeWidth > 0f && t.strokeColor != 0L) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = min(w, h) * t.strokeWidth * 0.2f
                color = t.strokeColor.toInt()
            }
            val hw = sp.strokeWidth / 2
            cv.drawRoundRect(RectF(hw, hw, w - hw, h - hw), r, r, sp)
        }
        return out
    }

    private fun renderText(ctx: Context, t: TextItem, frameW: Int, chars: Int): Bitmap {
        val px = (t.sizePx * frameW / 1080f * t.scale).coerceIn(6f, 1200f)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        paint.typeface = FontManager.typeface(ctx, t.font)
        paint.textSize = px
        paint.letterSpacing = t.letterSpacing
        val full = t.text.ifEmpty { " " }
        val text = if (chars == Int.MAX_VALUE) full else full.take(chars.coerceAtLeast(0)).ifEmpty { " " }
        // width is measured on the full text so the typewriter does not jump around
        val maxW = (frameW * 0.92f).toInt().coerceAtLeast(10)
        val desired = full.split('\n').maxOf { ceil(paint.measureText(it)).toInt() }.coerceIn(1, maxW)
        val align = when (t.align) {
            0 -> Layout.Alignment.ALIGN_NORMAL
            2 -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_CENTER
        }
        fun layout(s: CharSequence) = StaticLayout.Builder.obtain(s, 0, s.length, paint, desired)
            .setAlignment(align).setIncludePad(true).setLineSpacing(0f, 1.05f).build()
        val fullLayout = layout(full)
        val lay = if (text === full) fullLayout else layout(text)
        val stroke = if (t.strokeColor != 0L) px * t.strokeWidth else 0f
        val pad = (if (t.background) px * 0.35f else px * 0.18f) + stroke
        val w = (desired + pad * 2).toInt().coerceAtLeast(2)
        val h = (fullLayout.height + pad * 2).toInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        if (t.background) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.bgColor.toInt() }
            val r = px * 0.3f
            cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, bp)
        }
        cv.save()
        cv.translate(pad, pad)
        if (stroke > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke * 2f
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = t.strokeColor.toInt()
            if (t.shadow) paint.setShadowLayer(px * 0.08f, 0f, px * 0.05f, 0x99000000.toInt())
            lay.draw(cv)
            paint.clearShadowLayer()
        }
        paint.style = Paint.Style.FILL
        paint.color = t.color.toInt()
        if (t.shadow && stroke == 0f) paint.setShadowLayer(px * 0.08f, 0f, px * 0.05f, 0x99000000.toInt())
        if (t.color2 != 0L) {
            paint.shader = LinearGradient(0f, 0f, 0f, fullLayout.height.toFloat(), t.color.toInt(), t.color2.toInt(), Shader.TileMode.CLAMP)
        }
        lay.draw(cv)
        cv.restore()
        return bmp
    }
}

/** Export overlay for a text / sticker / picture item, with animation. */
@UnstableApi
class AnimatedTextOverlay(
    private val ctx: Context,
    private val item: TextItem,
    private val frameW: Int,
) : BitmapOverlay() {
    private val st = TextAnims.State()
    private val ndcX = item.x * 2f - 1f
    private val ndcY = 1f - item.y * 2f

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        TextAnims.eval(item, presentationTimeUs / 1000, st)
        return TextRenderer.render(ctx, item, frameW, if (st.visible) st.chars else Int.MAX_VALUE)
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        TextAnims.eval(item, presentationTimeUs / 1000, st)
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor((ndcX + st.dx * 2f).coerceIn(-1f, 1f), (ndcY - st.dy * 2f).coerceIn(-1f, 1f))
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(st.scale.coerceAtLeast(0.01f), st.scale.coerceAtLeast(0.01f))
            .setRotationDegrees(-(item.rotation + st.rot))
            .setAlphaScale(if (st.visible) st.alpha.coerceIn(0f, 1f) else 0f)
            .build()
    }
}
