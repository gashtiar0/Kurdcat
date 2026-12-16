package com.professor.kurdcat.editor

import androidx.compose.ui.graphics.ColorMatrix
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import com.professor.kurdcat.data.Adjust

data class FilterPreset(
    val id: String,
    val code: String,
    val name: String,
    val sub: String,
    val r: Float = 1f,
    val g: Float = 1f,
    val b: Float = 1f,
    val saturation: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
)

object Filters {
    val presets = listOf(
        FilterPreset("none", "--", "ئەسڵی", "بێ فلتەر"),
        FilterPreset("hawler", "HW-01", "هەولێر", "گەرم", r = 1.12f, g = 1.02f, b = 0.86f, saturation = 0.10f, contrast = 0.08f),
        FilterPreset("zagros", "ZG-21", "زاگرۆس", "سارد", r = 0.90f, g = 1.0f, b = 1.12f, saturation = 0.05f, contrast = 0.10f),
        FilterPreset("newroz", "NW-21", "نەورۆز", "ڕەنگاوڕەنگ", r = 1.05f, saturation = 0.45f, contrast = 0.15f),
        FilterPreset("slemani", "SL-07", "سلێمانی", "نەرم", r = 1.03f, b = 1.03f, saturation = -0.15f, contrast = -0.10f, brightness = 0.06f),
        FilterPreset("duhok", "DH-12", "دهۆک", "سەوزایی", r = 0.95f, g = 1.08f, b = 0.95f, saturation = 0.10f, contrast = 0.05f),
        FilterPreset("amedi", "AM-09", "ئامێدی", "زێڕین", r = 1.15f, g = 1.05f, b = 0.80f, saturation = 0.20f, contrast = 0.05f, brightness = 0.03f),
        FilterPreset("kirkuk", "KR-05", "کەرکووک", "ئاگرین", r = 1.18f, g = 0.98f, b = 0.85f, saturation = 0.25f, contrast = 0.20f),
        FilterPreset("qandil", "QN-30", "قەندیل", "بەفری", r = 0.98f, g = 1.0f, b = 1.08f, saturation = -0.25f, contrast = 0.05f, brightness = 0.08f),
        FilterPreset("kon", "KN-60", "کۆن", "ڤینتەیج", r = 1.10f, g = 1.0f, b = 0.80f, saturation = -0.45f, contrast = -0.05f, brightness = 0.03f),
        FilterPreset("shaw", "SH-00", "شەو", "تاریک", r = 0.85f, g = 0.95f, b = 1.15f, saturation = -0.05f, contrast = 0.20f, brightness = -0.08f),
        FilterPreset("rash", "RS-01", "ڕەش و سپی", "کلاسیک", saturation = -1f, contrast = 0.15f),
    )

    fun byId(id: String) = presets.firstOrNull { it.id == id } ?: presets.first()

    /** Final combined colour parameters from a preset at an intensity plus manual adjustments. */
    data class Params(
        val r: Float, val g: Float, val b: Float,
        val saturation: Float, val contrast: Float, val brightness: Float,
    ) {
        val isIdentity: Boolean
            get() = r == 1f && g == 1f && b == 1f && saturation == 0f && contrast == 0f && brightness == 0f
    }

    fun params(filterId: String, intensity: Float, adjust: Adjust): Params {
        val p = byId(filterId)
        val t = intensity.coerceIn(0f, 1f)
        var r = 1f + (p.r - 1f) * t
        var g = 1f + (p.g - 1f) * t
        var b = 1f + (p.b - 1f) * t
        r *= 1f + 0.18f * adjust.warmth
        b *= 1f - 0.18f * adjust.warmth
        g *= 1f - 0.12f * adjust.tint
        val sat = (p.saturation * t + adjust.saturation).coerceIn(-1f, 1f)
        val con = (p.contrast * t + adjust.contrast * 0.6f).coerceIn(-0.9f, 0.9f)
        val bri = (p.brightness * t + adjust.brightness * 0.35f).coerceIn(-0.9f, 0.9f)
        return Params(r.coerceAtLeast(0f), g.coerceAtLeast(0f), b.coerceAtLeast(0f), sat, con, bri)
    }

    /** Media3 effects for the preview player and exporter. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun effects(p: Params): List<Effect> {
        if (p.isIdentity) return emptyList()
        val list = ArrayList<Effect>()
        if (p.r != 1f || p.g != 1f || p.b != 1f) {
            list += RgbAdjustment.Builder().setRedScale(p.r).setGreenScale(p.g).setBlueScale(p.b).build()
        }
        if (p.saturation != 0f) {
            list += HslAdjustment.Builder().adjustSaturation(p.saturation * 100f).build()
        }
        if (p.contrast != 0f) list += Contrast(p.contrast)
        if (p.brightness != 0f) list += Brightness(p.brightness)
        return list
    }

    /** Equivalent Compose colour matrix, used for thumbnails and image previews. */
    fun colorMatrix(p: Params): ColorMatrix {
        var m = identity()
        m = compose(scale(p.r, p.g, p.b), m)
        m = compose(saturation(1f + p.saturation), m)
        m = compose(contrast(p.contrast), m)
        m = compose(brightness(p.brightness), m)
        return ColorMatrix(m)
    }

    private fun identity() = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    private fun scale(r: Float, g: Float, b: Float) = floatArrayOf(
        r, 0f, 0f, 0f, 0f,
        0f, g, 0f, 0f, 0f,
        0f, 0f, b, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    private fun saturation(s: Float): FloatArray {
        val lr = 0.2126f; val lg = 0.7152f; val lb = 0.0722f
        val i = 1f - s
        return floatArrayOf(
            lr * i + s, lg * i, lb * i, 0f, 0f,
            lr * i, lg * i + s, lb * i, 0f, 0f,
            lr * i, lg * i, lb * i + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun contrast(c: Float): FloatArray {
        val cc = c.coerceIn(-0.95f, 0.95f)
        val f = (1f + cc) / (1f - cc)
        val o = 127.5f * (1f - f)
        return floatArrayOf(
            f, 0f, 0f, 0f, o,
            0f, f, 0f, 0f, o,
            0f, 0f, f, 0f, o,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun brightness(b: Float): FloatArray {
        val o = b * 255f
        return floatArrayOf(
            1f, 0f, 0f, 0f, o,
            0f, 1f, 0f, 0f, o,
            0f, 0f, 1f, 0f, o,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /** after ∘ before for 4x5 colour matrices. */
    private fun compose(after: FloatArray, before: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 4) {
            for (j in 0 until 5) {
                var sum = 0f
                for (k in 0 until 4) sum += after[i * 5 + k] * before[k * 5 + j]
                if (j == 4) sum += after[i * 5 + 4]
                out[i * 5 + j] = sum
            }
        }
        return out
    }
}
