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
    /** Optional 3x3 channel mixer, row-major (r', g', b'). */
    val mixer: FloatArray? = null,
    /** Optional tone curves as x,y pairs (0..1): master, red, green, blue. */
    val curve: FloatArray? = null,
    val curveR: FloatArray? = null,
    val curveG: FloatArray? = null,
    val curveB: FloatArray? = null,
)

object Filters {
    val categories = listOf("All", "Featured", "Life", "Food", "Movies", "Retro", "Nature", "Style", "Night", "B&W", "Kurdistan")

    val presets: List<FilterPreset> by lazy { build() }

    fun byId(id: String) = presets.firstOrNull { it.id == id } ?: presets.first()

    // curve helpers
    private fun pts(vararg v: Float) = v
    private fun s(k: Float) = pts(0f, 0f, 0.25f, 0.25f - k, 0.75f, 0.75f + k, 1f, 1f)
    private fun matte(lift: Float, top: Float = 0.96f) = pts(0f, lift, 0.25f, 0.25f + lift * 0.4f, 0.75f, 0.74f, 1f, top)

    private fun build(): List<FilterPreset> {
        val out = ArrayList<FilterPreset>()
        out += FilterPreset("none", "--", "Original", "All")
        val counters = HashMap<String, Int>()
        val prefix = mapOf(
            "Featured" to "FT", "Life" to "LF", "Food" to "FD", "Movies" to "MV", "Retro" to "RT",
            "Nature" to "NT", "Style" to "ST", "Night" to "NG", "B&W" to "BW", "Kurdistan" to "KR",
        )
        fun f(
            cat: String, name: String, g: Grade = Grade(), mono: Boolean = false,
            monoMix: Triple<Float, Float, Float> = Triple(0.3f, 0.59f, 0.11f),
            tint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
            mixer: FloatArray? = null, curve: FloatArray? = null,
            r: FloatArray? = null, gc: FloatArray? = null, b: FloatArray? = null,
        ) {
            val n = (counters[cat] ?: 0) + 1
            counters[cat] = n
            val pre = prefix[cat] ?: "FX"
            out += FilterPreset(
                id = pre.lowercase() + n, code = "$pre-${n.toString().padStart(2, '0')}", name = name, category = cat,
                grade = g, mono = mono, monoR = monoMix.first, monoG = monoMix.second, monoB = monoMix.third,
                tintR = tint.first, tintG = tint.second, tintB = tint.third,
                mixer = mixer, curve = curve, curveR = r, curveG = gc, curveB = b,
            )
        }
        // ---- Featured
        f("Featured", "Clear", Grade(contrast = 0.12f, vibrance = 0.25f, sharpen = 0.35f))
        f("Featured", "Vivid", Grade(saturation = 0.4f, contrast = 0.15f))
        f("Featured", "Pure", Grade(exposure = 0.08f, saturation = -0.1f, warmth = -0.05f, highlights = -0.25f, shadows = 0.25f))
        f("Featured", "Warm", Grade(warmth = 0.45f, tint = 0.05f, vibrance = 0.1f))
        f("Featured", "Cool", Grade(warmth = -0.45f, contrast = 0.05f))
        f("Featured", "Matte", Grade(saturation = -0.15f), curve = matte(0.12f))
        f("Featured", "Glow", Grade(exposure = 0.14f, highlights = 0.2f, saturation = 0.15f, warmth = 0.1f))
        f("Featured", "Teal Orange", Grade(shadowHue = 195f, shadowAmt = 0.55f, highHue = 30f, highAmt = 0.45f, contrast = 0.15f))
        // ---- Life
        f("Life", "Daily", Grade(vibrance = 0.25f, warmth = 0.1f, shadows = 0.1f))
        f("Life", "Rosy", Grade(tint = 0.25f, midHue = 340f, midAmt = 0.25f, exposure = 0.05f))
        f("Life", "Sweet", Grade(saturation = -0.2f, midHue = 320f, midAmt = 0.2f, exposure = 0.1f), curve = matte(0.1f))
        f("Life", "Soft", Grade(contrast = -0.25f, highlights = -0.2f, shadows = 0.3f))
        f("Life", "Spring", Grade(tint = -0.15f, vibrance = 0.35f, warmth = 0.1f, exposure = 0.05f))
        f("Life", "Latte", Grade(warmth = 0.3f, saturation = -0.35f, midHue = 30f, midAmt = 0.3f), curve = matte(0.08f))
        f("Life", "Bright", Grade(exposure = 0.25f, contrast = -0.1f, highlights = -0.15f))
        // ---- Food
        f("Food", "Tasty", Grade(warmth = 0.3f, saturation = 0.35f, contrast = 0.12f))
        f("Food", "Fresh", Grade(tint = -0.1f, vibrance = 0.45f, exposure = 0.06f, warmth = -0.05f))
        f("Food", "Dessert", Grade(tint = 0.15f, exposure = 0.12f, saturation = 0.1f, fade = 0.1f))
        f("Food", "Grill", Grade(warmth = 0.55f, contrast = 0.3f, shadows = -0.1f, saturation = 0.2f))
        f("Food", "Tea", Grade(warmth = 0.4f, midHue = 25f, midAmt = 0.3f, contrast = 0.1f, saturation = -0.05f))
        // ---- Movies
        f("Movies", "Hollywood", Grade(shadowHue = 190f, shadowAmt = 0.7f, highHue = 32f, highAmt = 0.55f, contrast = 0.3f, blacks = -0.15f))
        f("Movies", "Bleach", Grade(saturation = -0.55f, contrast = 0.45f, sharpen = 0.3f))
        f("Movies", "Matrix", Grade(shadowHue = 120f, shadowAmt = 0.55f, highHue = 100f, highAmt = 0.3f, saturation = -0.2f, contrast = 0.2f))
        f("Movies", "Desert", Grade(warmth = 0.6f, saturation = 0.25f, contrast = 0.3f, highHue = 30f, highAmt = 0.4f))
        f("Movies", "Blue Film", Grade(warmth = -0.35f, saturation = -0.25f, contrast = 0.3f, shadowHue = 210f, shadowAmt = 0.45f))
        f("Movies", "Pastel Film", Grade(tint = 0.1f, midHue = 40f, midAmt = 0.3f, saturation = 0.1f, highHue = 330f, highAmt = 0.2f), curve = matte(0.1f))
        f("Movies", "Epic", Grade(contrast = 0.4f, saturation = -0.1f, vignette = 0.45f, shadowHue = 220f, shadowAmt = 0.3f, highHue = 40f, highAmt = 0.3f))
        f("Movies", "Drama", Grade(contrast = 0.35f, saturation = -0.35f, exposure = -0.05f, vignette = 0.35f))
        // ---- Retro
        f("Retro", "70s", Grade(warmth = 0.3f, grain = 0.35f), r = pts(0f, 0.08f, 0.5f, 0.56f, 1f, 1f), b = pts(0f, 0.12f, 0.5f, 0.45f, 1f, 0.82f), curve = matte(0.06f))
        f("Retro", "Polaroid", Grade(shadowHue = 180f, shadowAmt = 0.45f, highHue = 50f, highAmt = 0.3f, contrast = -0.1f), curve = matte(0.14f, 0.92f))
        f("Retro", "Kodachrome", Grade(saturation = 0.4f, contrast = 0.25f, warmth = 0.1f), mixer = floatArrayOf(1.15f, -0.1f, -0.05f, -0.05f, 1.05f, 0f, 0f, -0.1f, 1.1f))
        f("Retro", "Cross", r = s(0.08f), gc = s(0.04f), b = pts(0f, 0.2f, 0.5f, 0.5f, 1f, 0.8f), g = Grade(saturation = 0.15f))
        f("Retro", "80s", Grade(tint = 0.3f, shadowHue = 260f, shadowAmt = 0.45f, saturation = 0.2f))
        f("Retro", "VHS", Grade(saturation = -0.2f, fade = 0.2f, warmth = 0.1f, tint = -0.1f, grain = 0.4f))
        f("Retro", "Old Paper", Grade(warmth = 0.6f, saturation = -0.6f, fade = 0.2f, vignette = 0.3f))
        f("Retro", "Lomo", Grade(vignette = 0.7f, contrast = 0.35f, saturation = 0.35f, shadowHue = 220f, shadowAmt = 0.25f))
        // ---- Nature
        f("Nature", "Green", Grade(tint = -0.3f, vibrance = 0.3f), mixer = floatArrayOf(1f, 0f, 0f, -0.05f, 1.15f, -0.05f, 0f, 0f, 1f))
        f("Nature", "Sky", Grade(highHue = 210f, highAmt = 0.2f, vibrance = 0.35f, highlights = -0.25f))
        f("Nature", "Autumn", Grade(hue = -0.06f, warmth = 0.4f, saturation = 0.25f))
        f("Nature", "Winter", Grade(warmth = -0.4f, exposure = 0.1f, saturation = -0.3f, highlights = 0.1f))
        f("Nature", "Sunset", Grade(highHue = 25f, highAmt = 0.6f, shadowHue = 280f, shadowAmt = 0.3f, warmth = 0.35f, saturation = 0.25f))
        f("Nature", "Mountain", Grade(contrast = 0.25f, sharpen = 0.5f, saturation = -0.05f, warmth = -0.1f, shadows = 0.2f))
        f("Nature", "Ocean", Grade(tint = -0.05f, warmth = -0.2f, midHue = 185f, midAmt = 0.3f, vibrance = 0.3f))
        // ---- Style
        f("Style", "Cyberpunk", Grade(shadowHue = 280f, shadowAmt = 0.65f, highHue = 190f, highAmt = 0.55f, contrast = 0.3f, saturation = 0.3f))
        f("Style", "Neon", Grade(tint = 0.4f, warmth = -0.3f, saturation = 0.5f, contrast = 0.2f))
        f("Style", "Infrared", Grade(highlights = 0.15f, contrast = 0.1f), mixer = floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
        f("Style", "Ice", Grade(warmth = -0.3f, saturation = -0.2f), curve = matte(0.15f))
        f("Style", "Split Tone", Grade(shadowHue = 240f, shadowAmt = 0.65f, highHue = 45f, highAmt = 0.65f, saturation = -0.4f))
        f("Style", "Moody", Grade(exposure = -0.15f, contrast = 0.2f, saturation = -0.3f, shadowHue = 200f, shadowAmt = 0.3f, fade = 0.1f))
        f("Style", "High Key", Grade(exposure = 0.3f, contrast = -0.2f, saturation = -0.2f, highlights = -0.1f))
        f("Style", "Chrome", Grade(saturation = 0.2f, contrast = 0.2f), mixer = floatArrayOf(1.1f, -0.05f, -0.05f, -0.05f, 1f, 0.05f, -0.05f, -0.05f, 1.1f))
        // ---- Night
        f("Night", "City Night", Grade(warmth = -0.3f, tint = 0.15f, contrast = 0.2f, exposure = 0.05f, highHue = 40f, highAmt = 0.3f))
        f("Night", "Moonlight", Grade(exposure = -0.2f, warmth = -0.6f, saturation = -0.4f))
        f("Night", "Street Lamp", Grade(warmth = 0.5f, shadowHue = 220f, shadowAmt = 0.3f, exposure = 0.1f))
        f("Night", "Midnight", Grade(contrast = 0.35f, blacks = -0.2f, shadowHue = 250f, shadowAmt = 0.4f, saturation = 0.1f))
        f("Night", "Night Bright", Grade(exposure = 0.3f, shadows = 0.4f, highlights = -0.3f, saturation = 0.1f))
        // ---- B&W
        f("B&W", "Classic", Grade(contrast = 0.1f), mono = true)
        f("B&W", "Noir", Grade(contrast = 0.55f, blacks = -0.2f, vignette = 0.4f), mono = true)
        f("B&W", "Soft", Grade(contrast = -0.15f), mono = true, curve = matte(0.1f))
        f("B&W", "Red Filter", Grade(contrast = 0.2f), mono = true, monoMix = Triple(0.9f, 0.1f, 0f))
        f("B&W", "Blue Filter", Grade(contrast = 0.1f), mono = true, monoMix = Triple(0.1f, 0.2f, 0.7f))
        f("B&W", "Sepia", Grade(contrast = 0.1f), mono = true, tint = Triple(1.12f, 0.98f, 0.78f))
        f("B&W", "Cyanotype", Grade(contrast = 0.15f), mono = true, tint = Triple(0.78f, 0.92f, 1.15f))
        f("B&W", "Selenium", Grade(contrast = 0.2f), mono = true, tint = Triple(1.05f, 0.92f, 1.02f))
        f("B&W", "Newspaper", Grade(contrast = 0.5f, grain = 0.5f), mono = true)
        // ---- Kurdistan
        f("Kurdistan", "Erbil", Grade(warmth = 0.45f, contrast = 0.1f, highHue = 40f, highAmt = 0.35f, saturation = 0.1f))
        f("Kurdistan", "Newroz", Grade(saturation = 0.5f, vibrance = 0.3f, contrast = 0.2f, warmth = 0.2f, highHue = 15f, highAmt = 0.25f))
        f("Kurdistan", "Zagros", Grade(warmth = -0.25f, tint = -0.15f, contrast = 0.2f, shadowHue = 170f, shadowAmt = 0.35f))
        f("Kurdistan", "Citadel", Grade(warmth = 0.4f, midHue = 35f, midAmt = 0.3f, saturation = -0.1f), curve = matte(0.06f))
        f("Kurdistan", "Slemani", Grade(saturation = -0.15f, exposure = 0.08f, midHue = 300f, midAmt = 0.15f), curve = matte(0.1f))
        f("Kurdistan", "Duhok", Grade(vibrance = 0.35f, tint = -0.25f, shadows = 0.15f), mixer = floatArrayOf(1f, 0f, 0f, -0.05f, 1.1f, -0.05f, 0f, 0f, 1f))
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

    private fun curve(c: FloatArray?, x: Float): Float {
        if (c == null || c.size < 4) return x
        val xx = x.coerceIn(0f, 1f)
        var i = 0
        while (i + 3 < c.size && c[i + 2] < xx) i += 2
        val x0 = c[i]; val y0 = c[i + 1]; val x1 = c[i + 2]; val y1 = c[i + 3]
        val t = if (x1 > x0) ((xx - x0) / (x1 - x0)).coerceIn(0f, 1f) else 0f
        val st = t * t * (3 - 2 * t) * 0.35f + t * 0.65f
        return y0 + (y1 - y0) * st
    }

    fun filter(f: FilterPreset, prep: Prepared, rgb: FloatArray) {
        f.mixer?.let { m ->
            val r = rgb[0]; val g = rgb[1]; val b = rgb[2]
            rgb[0] = (m[0] * r + m[1] * g + m[2] * b).coerceIn(0f, 1f)
            rgb[1] = (m[3] * r + m[4] * g + m[5] * b).coerceIn(0f, 1f)
            rgb[2] = (m[6] * r + m[7] * g + m[8] * b).coerceIn(0f, 1f)
        }
        if (f.curve != null || f.curveR != null || f.curveG != null || f.curveB != null) {
            rgb[0] = curve(f.curveR, curve(f.curve, rgb[0]))
            rgb[1] = curve(f.curveG, curve(f.curve, rgb[1]))
            rgb[2] = curve(f.curveB, curve(f.curve, rgb[2]))
        }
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
