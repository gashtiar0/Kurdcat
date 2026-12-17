package com.professor.kurdcat.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.SingleColorLut
import com.professor.kurdcat.data.Grade
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A filter preset: a grade plus optional monochrome mixing. */
data class FilterPreset(
    val id: String,
    val code: String,
    val name: String,
    val category: String,
    val grade: Grade = Grade(),
    val mono: Boolean = false,
    val monoR: Float = 0.3f, val monoG: Float = 0.59f, val monoB: Float = 0.11f,
    val tintR: Float = 1f, val tintG: Float = 1f, val tintB: Float = 1f,
)

object Filters {
    val categories = listOf("هەموو", "کوردستان", "سینەمایی", "فیلم", "ڤینتەیج", "سروشت", "پۆرترێت", "خواردن", "شەو", "پاستێل", "دراماتیک", "ڕەش و سپی")

    val presets: List<FilterPreset> by lazy { build() }

    fun byId(id: String) = presets.firstOrNull { it.id == id } ?: presets.first()

    private fun build(): List<FilterPreset> {
        val out = ArrayList<FilterPreset>()
        out += FilterPreset("none", "--", "ئەسڵی", "هەموو")
        fun add(cat: String, prefix: String, names: List<String>, mono: Boolean = false, tint: (Int) -> Triple<Float, Float, Float> = { Triple(1f, 1f, 1f) }, gen: (Int, Float) -> Grade) {
            names.forEachIndexed { i, n ->
                val t = if (names.size == 1) 0.5f else i / (names.size - 1f)
                val (tr, tg, tb) = tint(i)
                out += FilterPreset(
                    id = "${prefix.lowercase()}$i", code = "$prefix-${(i + 1).toString().padStart(2, '0')}",
                    name = n, category = cat, grade = gen(i, t), mono = mono, tintR = tr, tintG = tg, tintB = tb,
                )
            }
        }
        // ---- Kurdistan (12)
        val kurd = listOf(
            "هەولێر" to Grade(warmth = 0.45f, contrast = 0.1f, saturation = 0.1f, highHue = 40f, highAmt = 0.2f),
            "سلێمانی" to Grade(fade = 0.25f, saturation = -0.15f, contrast = -0.1f, brightness = 0.08f),
            "دهۆک" to Grade(tint = -0.25f, saturation = 0.15f, shadowHue = 150f, shadowAmt = 0.2f),
            "زاگرۆس" to Grade(warmth = -0.4f, contrast = 0.15f, highlights = -0.2f, shadowHue = 210f, shadowAmt = 0.25f),
            "نەورۆز" to Grade(saturation = 0.45f, vibrance = 0.3f, contrast = 0.15f, warmth = 0.15f),
            "ئامێدی" to Grade(warmth = 0.55f, highHue = 35f, highAmt = 0.35f, saturation = 0.15f, exposure = 0.05f),
            "کەرکووک" to Grade(warmth = 0.6f, contrast = 0.25f, saturation = 0.25f, shadowHue = 10f, shadowAmt = 0.2f),
            "قەندیل" to Grade(warmth = -0.2f, saturation = -0.25f, exposure = 0.12f, highlights = 0.1f),
            "هەڵەبجە" to Grade(saturation = -0.3f, fade = 0.15f, warmth = 0.1f, contrast = 0.05f),
            "ڕەواندز" to Grade(vibrance = 0.4f, tint = -0.15f, shadows = 0.2f, contrast = 0.1f),
            "زاخۆ" to Grade(warmth = 0.25f, midHue = 30f, midAmt = 0.15f, contrast = 0.12f),
            "کۆیە" to Grade(fade = 0.2f, warmth = 0.2f, saturation = -0.1f, shadowHue = 30f, shadowAmt = 0.15f),
        )
        kurd.forEachIndexed { i, (n, g) -> out += FilterPreset("kr$i", "KR-${(i + 1).toString().padStart(2, '0')}", n, "کوردستان", g) }
        // ---- Cinematic (12): teal & orange family
        add("سینەمایی", "CN", listOf("هۆلیوود", "تیل و پرتەقاڵی", "ئەکشن", "دراما", "تریلەر", "مارڤڵ", "بیابان", "داهاتوو", "نوار", "ئێپیک", "ئاوابوون", "شەقام")) { i, t ->
            Grade(
                contrast = 0.15f + 0.15f * t, saturation = -0.1f + 0.2f * ((i * 7) % 5) / 4f,
                shadowHue = 190f + 20f * t, shadowAmt = 0.25f + 0.2f * t,
                highHue = 30f + 10f * ((i * 3) % 4), highAmt = 0.2f + 0.15f * (1 - t),
                highlights = -0.15f, blacks = -0.1f * t, fade = if (i % 4 == 3) 0.1f else 0f,
            )
        }
        // ---- Film emulation (12)
        add("فیلم", "FL", listOf("کۆداک", "فوجی", "پۆرترا", "ئێکتا", "ڤێلڤیا", "سینستیل", "ئیلفۆرد کاڵ", "ئەگفا", "پۆلارۆید", "ئینستاکس", "سوپەر ٨", "٣٥ میلیمەتر")) { i, t ->
            Grade(
                fade = 0.08f + 0.12f * ((i * 5) % 3) / 2f, contrast = 0.05f + 0.15f * t,
                warmth = listOf(0.25f, -0.1f, 0.15f, 0.05f, 0.1f, -0.2f, 0f, 0.2f, 0.3f, 0.1f, 0.35f, 0.15f)[i],
                tint = listOf(0f, -0.1f, 0.05f, 0f, -0.05f, 0.1f, 0f, -0.05f, 0.1f, 0.05f, 0f, 0f)[i],
                saturation = listOf(0.1f, 0.05f, -0.1f, 0.25f, 0.4f, 0f, -0.2f, 0.05f, -0.15f, 0.1f, -0.1f, 0f)[i],
                shadowHue = 200f + 40f * t, shadowAmt = 0.12f, highHue = 45f, highAmt = 0.12f,
                grain = 0.25f + 0.25f * t,
            )
        }
        // ---- Vintage (10)
        add("ڤینتەیج", "VN", listOf("کۆن", "ساڵانی ٧٠", "ساڵانی ٨٠", "ساڵانی ٩٠", "وێنەی باپیر", "کارتپۆستاڵ", "قاوەیی", "کاغەزی کۆن", "تەلەفزیۆنی کۆن", "بیرەوەری")) { i, t ->
            Grade(
                fade = 0.2f + 0.15f * t, saturation = -0.25f - 0.25f * t, warmth = 0.3f + 0.2f * ((i * 3) % 4) / 3f,
                contrast = -0.05f + 0.1f * ((i * 7) % 3) / 2f, highHue = 40f, highAmt = 0.25f,
                vignette = 0.3f + 0.3f * t, grain = 0.2f + 0.3f * t,
            )
        }
        // ---- Nature (10)
        add("سروشت", "NT", listOf("بەهار", "دارستان", "کێڵگە", "دەریاچە", "شاخ", "گوڵ", "ئاسمانی شین", "تاڤگە", "پاییز", "بەفر")) { i, t ->
            when (i) {
                8 -> Grade(warmth = 0.5f, saturation = 0.25f, midHue = 25f, midAmt = 0.2f)
                9 -> Grade(warmth = -0.35f, exposure = 0.15f, saturation = -0.2f)
                else -> Grade(vibrance = 0.3f + 0.3f * t, saturation = 0.1f, tint = -0.2f + 0.15f * ((i * 3) % 3), warmth = -0.15f + 0.3f * ((i * 5) % 4) / 3f, contrast = 0.1f, shadows = 0.1f)
            }
        }
        // ---- Portrait (10)
        add("پۆرترێت", "PT", listOf("پێستی نەرم", "گەرم", "ڕووناک", "سروشتی", "مۆد", "بووک", "پڕشنگدار", "ڕۆمانسی", "هێمن", "ستۆدیۆ")) { i, t ->
            Grade(
                warmth = 0.1f + 0.25f * ((i * 3) % 4) / 3f, exposure = 0.05f + 0.1f * t, contrast = -0.1f + 0.2f * ((i * 7) % 3) / 2f,
                saturation = -0.1f + 0.15f * ((i * 5) % 3) / 2f, highlights = -0.15f, shadows = 0.15f, tint = 0.08f,
                fade = if (i % 3 == 0) 0.08f else 0f,
            )
        }
        // ---- Food (8)
        add("خواردن", "FD", listOf("خواردنی گەرم", "شیرینی", "میوە", "چێشتخانە", "نان", "چا", "قاوە", "کەباب")) { i, t ->
            Grade(warmth = 0.2f + 0.3f * t, saturation = 0.2f + 0.2f * ((i * 3) % 3) / 2f, vibrance = 0.25f, contrast = 0.12f, exposure = 0.05f)
        }
        // ---- Night (8)
        add("شەو", "NG", listOf("شەوی شار", "نیۆن", "مانگەشەو", "سایبەرپەنک", "شەوی شین", "ئەستێرە", "چرا", "نیوەشەو")) { i, t ->
            Grade(
                warmth = -0.5f + 0.3f * ((i * 3) % 3) / 2f, tint = if (i == 1 || i == 3) 0.35f else 0f, contrast = 0.2f,
                exposure = -0.1f, saturation = 0.2f * ((i * 5) % 3) / 2f, shadowHue = 230f + 40f * t, shadowAmt = 0.35f,
                highHue = if (i == 3) 300f else 200f, highAmt = 0.2f,
            )
        }
        // ---- Pastel (8)
        add("پاستێل", "PS", listOf("پەمەیی", "شینی کاڵ", "یاسەمەن", "مینت", "هەور", "ڕۆژی بەهار", "خەون", "شەکر")) { i, t ->
            Grade(
                fade = 0.25f, contrast = -0.2f, exposure = 0.12f, saturation = -0.1f,
                midHue = (i * 45f) % 360f, midAmt = 0.25f, highHue = (i * 45f + 30f) % 360f, highAmt = 0.15f,
            )
        }
        // ---- Dramatic (8)
        add("دراماتیک", "DR", listOf("تۆفان", "تاریکی", "جەنگ", "هێز", "سارد و ڕەق", "ئاگر", "گەرماو", "سێبەر")) { i, t ->
            Grade(
                contrast = 0.35f + 0.2f * t, saturation = -0.3f + 0.6f * ((i * 3) % 3) / 2f, blacks = -0.2f, highlights = -0.25f,
                shadows = -0.15f, vignette = 0.45f, warmth = if (i == 5) 0.5f else if (i == 4) -0.4f else 0f, sharpen = 0.3f,
            )
        }
        // ---- B&W (10)
        add(
            "ڕەش و سپی", "BW", listOf("کلاسیک", "نوار", "نەرم", "دژایەتی بەرز", "سێپیا", "سیانۆتایپ", "سەلێنیۆم", "زێڕین", "ڕۆژنامە", "فیلمی بێدەنگ"),
            mono = true,
            tint = { i ->
                when (i) {
                    4 -> Triple(1.12f, 0.98f, 0.78f)
                    5 -> Triple(0.78f, 0.92f, 1.15f)
                    6 -> Triple(1.05f, 0.92f, 1.0f)
                    7 -> Triple(1.15f, 1.02f, 0.75f)
                    else -> Triple(1f, 1f, 1f)
                }
            },
        ) { i, _ ->
            Grade(
                contrast = listOf(0.15f, 0.45f, -0.1f, 0.6f, 0.1f, 0.15f, 0.2f, 0.1f, 0.3f, 0.2f)[i],
                fade = if (i == 2 || i == 9) 0.15f else 0f,
                grain = if (i >= 8) 0.4f else 0.1f,
                vignette = if (i == 9) 0.5f else 0.15f,
            )
        }
        return out
    }
}

/** CPU colour pipeline. Also used to bake 3-D LUTs for the GPU. */
object ColorMath {

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun hueRgb(h: Float): FloatArray {
        val hh = ((h % 360f) + 360f) % 360f / 60f
        val x = 1 - abs(hh % 2 - 1)
        val c = when (hh.toInt()) {
            0 -> floatArrayOf(1f, x, 0f)
            1 -> floatArrayOf(x, 1f, 0f)
            2 -> floatArrayOf(0f, 1f, x)
            3 -> floatArrayOf(0f, x, 1f)
            4 -> floatArrayOf(x, 0f, 1f)
            else -> floatArrayOf(1f, 0f, x)
        }
        val m = (c[0] + c[1] + c[2]) / 3f
        return floatArrayOf(c[0] - m, c[1] - m, c[2] - m)
    }

    /** Pre-computed wheel vectors for speed. */
    class Prepared(val g: Grade) {
        val sh = hueRgb(g.shadowHue)
        val mi = hueRgb(g.midHue)
        val hi = hueRgb(g.highHue)
        val expo = 2f.pow(g.exposure * 1.5f)
        val gamma = 1f / (1f + g.brightness * 0.7f).coerceAtLeast(0.2f)
        val hueCos = cos(Math.toRadians(g.hue * 180.0)).toFloat()
        val hueSin = sin(Math.toRadians(g.hue * 180.0)).toFloat()
    }

    fun grade(p: Prepared, rgb: FloatArray) {
        val g = p.g
        var r = rgb[0] * p.expo
        var gg = rgb[1] * p.expo
        var b = rgb[2] * p.expo
        // white balance
        r *= 1f + 0.16f * g.warmth
        b *= 1f - 0.16f * g.warmth
        gg *= 1f - 0.12f * g.tint
        // colour wheels
        var l = 0.2126f * r + 0.7152f * gg + 0.0722f * b
        val lc = l.coerceIn(0f, 1f)
        val ws = (1 - lc) * (1 - lc)
        val wm = 4 * lc * (1 - lc)
        val wh = lc * lc
        val sa = g.shadowAmt * 0.35f * ws
        val ma = g.midAmt * 0.3f * wm
        val ha = g.highAmt * 0.3f * wh
        r += p.sh[0] * sa + p.mi[0] * ma + p.hi[0] * ha
        gg += p.sh[1] * sa + p.mi[1] * ma + p.hi[1] * ha
        b += p.sh[2] * sa + p.mi[2] * ma + p.hi[2] * ha
        val lumaShift = g.shadowLuma * 0.2f * ws + g.midLuma * 0.2f * wm + g.highLuma * 0.2f * wh
        r += lumaShift; gg += lumaShift; b += lumaShift
        // tone curve on luminance
        l = (0.2126f * r + 0.7152f * gg + 0.0722f * b).coerceAtLeast(0f)
        if (l > 1e-4f) {
            var t = l.coerceAtMost(1.5f)
            t += g.shadows * 0.22f * (1 - smooth(0f, 0.6f, t))
            t += g.highlights * 0.22f * smooth(0.4f, 1f, t)
            t += g.whites * 0.15f * t * t * t
            t += g.blacks * 0.12f * (1 - t).coerceAtLeast(0f).let { it * it * it }
            t = t.coerceAtLeast(0f).pow(p.gamma)
            val c = g.contrast
            if (c != 0f) {
                // smooth s-curve contrast
                val k = 1f + c * 0.9f
                t = ((t - 0.5f) * k + 0.5f)
            }
            t = t.coerceAtLeast(0f)
            val ratio = t / l
            r *= ratio; gg *= ratio; b *= ratio
        }
        // saturation and vibrance
        l = 0.2126f * r + 0.7152f * gg + 0.0722f * b
        var s = 1f + g.saturation
        if (g.vibrance != 0f) {
            val mx = max(r, max(gg, b))
            val mn = min(r, min(gg, b))
            val sat = (mx - mn).coerceIn(0f, 1f)
            s *= 1f + g.vibrance * (1f - sat) * 1.2f
        }
        r = l + (r - l) * s
        gg = l + (gg - l) * s
        b = l + (b - l) * s
        // hue rotation (YIQ)
        if (g.hue != 0f) {
            val y = 0.299f * r + 0.587f * gg + 0.114f * b
            val i = 0.596f * r - 0.274f * gg - 0.322f * b
            val q = 0.211f * r - 0.523f * gg + 0.312f * b
            val i2 = i * p.hueCos - q * p.hueSin
            val q2 = i * p.hueSin + q * p.hueCos
            r = y + 0.956f * i2 + 0.621f * q2
            gg = y - 0.272f * i2 - 0.647f * q2
            b = y - 1.106f * i2 + 1.703f * q2
        }
        // fade (lifted blacks)
        if (g.fade > 0f) {
            val f = g.fade
            r = r * (1 - f * 0.22f) + f * 0.1f
            gg = gg * (1 - f * 0.22f) + f * 0.1f
            b = b * (1 - f * 0.22f) + f * 0.1f
        }
        rgb[0] = r.coerceIn(0f, 1f)
        rgb[1] = gg.coerceIn(0f, 1f)
        rgb[2] = b.coerceIn(0f, 1f)
    }

    fun filter(f: FilterPreset, prep: Prepared, rgb: FloatArray) {
        if (f.mono) {
            val m = (rgb[0] * f.monoR + rgb[1] * f.monoG + rgb[2] * f.monoB)
            rgb[0] = (m * f.tintR).coerceIn(0f, 1f)
            rgb[1] = (m * f.tintG).coerceIn(0f, 1f)
            rgb[2] = (m * f.tintB).coerceIn(0f, 1f)
        }
        grade(prep, rgb)
    }
}

/** An imported .cube LUT. */
class CubeLut(val size: Int, val data: FloatArray) {
    fun sample(rgb: FloatArray) {
        val n = size - 1
        val fr = rgb[0].coerceIn(0f, 1f) * n
        val fg = rgb[1].coerceIn(0f, 1f) * n
        val fb = rgb[2].coerceIn(0f, 1f) * n
        val r0 = fr.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val g0 = fg.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val b0 = fb.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val dr = fr - r0; val dg = fg - g0; val db = fb - b0
        for (c in 0 until 3) {
            fun v(r: Int, g: Int, b: Int) = data[((r + g * size + b * size * size) * 3) + c]
            val c00 = v(r0, g0, b0) * (1 - dr) + v(r0 + 1, g0, b0) * dr
            val c10 = v(r0, g0 + 1, b0) * (1 - dr) + v(r0 + 1, g0 + 1, b0) * dr
            val c01 = v(r0, g0, b0 + 1) * (1 - dr) + v(r0 + 1, g0, b0 + 1) * dr
            val c11 = v(r0, g0 + 1, b0 + 1) * (1 - dr) + v(r0 + 1, g0 + 1, b0 + 1) * dr
            val c0 = c00 * (1 - dg) + c10 * dg
            val c1 = c01 * (1 - dg) + c11 * dg
            rgb[c] = c0 * (1 - db) + c1 * db
        }
    }

    companion object {
        fun parse(text: String): CubeLut? {
            var size = 0
            val vals = ArrayList<Float>()
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach
                when {
                    line.startsWith("LUT_3D_SIZE") -> size = line.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull() ?: 0
                    line[0].isDigit() || line[0] == '-' || line[0] == '.' -> {
                        val p = line.split(Regex("\\s+"))
                        if (p.size >= 3) {
                            vals += p[0].toFloatOrNull() ?: 0f
                            vals += p[1].toFloatOrNull() ?: 0f
                            vals += p[2].toFloatOrNull() ?: 0f
                        }
                    }
                }
            }
            if (size < 2 || vals.size < size * size * size * 3) return null
            return CubeLut(size, vals.toFloatArray())
        }

        private val cache = HashMap<String, CubeLut?>()

        fun dir(ctx: Context) = File(ctx.filesDir, "luts").apply { mkdirs() }

        fun load(ctx: Context, name: String): CubeLut? = synchronized(cache) {
            cache.getOrPut(name) {
                val f = File(dir(ctx), name)
                if (f.exists()) runCatching { parse(f.readText()) }.getOrNull() else null
            }
        }

        fun import(ctx: Context, uri: Uri, displayName: String): String? {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return null
            if (parse(text) == null) return null
            val name = displayName.replace(Regex("[^A-Za-z0-9_.\\-]"), "_").let { if (it.endsWith(".cube", true)) it else "$it.cube" }
            File(dir(ctx), name).writeText(text)
            synchronized(cache) { cache.remove(name) }
            return name
        }

        fun list(ctx: Context): List<String> = dir(ctx).listFiles()?.map { it.name }?.sorted().orEmpty()
    }
}

/** A complete colour look: filter + LUT + grade, baked to a 3-D LUT. */
data class Look(
    val filterId: String = "none",
    val filterIntensity: Float = 1f,
    val lut: CubeLut? = null,
    val lutIntensity: Float = 1f,
    val grade: Grade = Grade(),
) {
    val isIdentity get() = (filterId == "none" || filterIntensity == 0f) && (lut == null || lutIntensity == 0f) && grade.colourOnly.isNeutral

    /** Returns a function that maps RGB in place. */
    fun mapper(): (FloatArray) -> Unit {
        val f = Filters.byId(filterId)
        val fPrep = ColorMath.Prepared(f.grade.colourOnly)
        val gPrep = ColorMath.Prepared(grade.colourOnly)
        val tmp = FloatArray(3)
        val useFilter = f.id != "none" && filterIntensity > 0f
        val useLut = lut != null && lutIntensity > 0f
        val useGrade = !grade.colourOnly.isNeutral
        return { rgb ->
            if (useFilter) {
                tmp[0] = rgb[0]; tmp[1] = rgb[1]; tmp[2] = rgb[2]
                ColorMath.filter(f, fPrep, tmp)
                val k = filterIntensity
                rgb[0] += (tmp[0] - rgb[0]) * k; rgb[1] += (tmp[1] - rgb[1]) * k; rgb[2] += (tmp[2] - rgb[2]) * k
            }
            if (useLut) {
                tmp[0] = rgb[0]; tmp[1] = rgb[1]; tmp[2] = rgb[2]
                lut!!.sample(tmp)
                val k = lutIntensity
                rgb[0] += (tmp[0] - rgb[0]) * k; rgb[1] += (tmp[1] - rgb[1]) * k; rgb[2] += (tmp[2] - rgb[2]) * k
            }
            if (useGrade) ColorMath.grade(gPrep, rgb)
        }
    }

    fun cube(n: Int): Array<Array<IntArray>> {
        val map = mapper()
        val rgb = FloatArray(3)
        return Array(n) { r ->
            Array(n) { g ->
                IntArray(n) { b ->
                    rgb[0] = r / (n - 1f); rgb[1] = g / (n - 1f); rgb[2] = b / (n - 1f)
                    map(rgb)
                    (0xFF shl 24) or ((rgb[0] * 255f + 0.5f).toInt() shl 16) or ((rgb[1] * 255f + 0.5f).toInt() shl 8) or (rgb[2] * 255f + 0.5f).toInt()
                }
            }
        }
    }

    @UnstableApi
    fun toLutEffect(): SingleColorLut = SingleColorLut.createFromCube(cube(33))

    /** Applies the look to a (small) bitmap on the CPU – used for thumbnails and scopes. */
    fun applyTo(src: Bitmap): Bitmap {
        if (isIdentity) return src
        val n = 17
        val c = cube(n)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val k = (n - 1) / 255f
        for (i in px.indices) {
            val p = px[i]
            // nearest-neighbour in the cube is enough for thumbnails
            val r = (((p shr 16) and 0xFF) * k + 0.5f).toInt()
            val g = (((p shr 8) and 0xFF) * k + 0.5f).toInt()
            val b = ((p and 0xFF) * k + 0.5f).toInt()
            px[i] = c[r][g][b]
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** Colour scopes computed from a frame. */
class Scopes(val hist: Array<IntArray>, val wave: Array<IntArray>, val vector: Array<IntArray>) {
    companion object {
        const val WAVE_COLS = 96
        const val WAVE_ROWS = 64
        const val VEC = 64

        fun compute(bmp: Bitmap): Scopes {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val hist = Array(3) { IntArray(64) }
            val wave = Array(WAVE_COLS) { IntArray(WAVE_ROWS) }
            val vec = Array(VEC) { IntArray(VEC) }
            for (y in 0 until h) for (x in 0 until w) {
                val p = px[y * w + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                hist[0][r shr 2]++; hist[1][g shr 2]++; hist[2][b shr 2]++
                val l = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
                val col = x * WAVE_COLS / w
                wave[col][((1 - l) * (WAVE_ROWS - 1)).toInt().coerceIn(0, WAVE_ROWS - 1)]++
                val cb = (-0.1146f * r - 0.3854f * g + 0.5f * b) / 255f
                val cr = (0.5f * r - 0.4542f * g - 0.0458f * b) / 255f
                val vx = ((cb + 0.5f) * (VEC - 1)).toInt().coerceIn(0, VEC - 1)
                val vy = ((0.5f - cr) * (VEC - 1)).toInt().coerceIn(0, VEC - 1)
                vec[vy][vx]++
            }
            return Scopes(hist, wave, vec)
        }
    }
}
