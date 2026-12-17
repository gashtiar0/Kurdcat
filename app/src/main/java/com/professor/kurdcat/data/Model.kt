package com.professor.kurdcat.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().take(12)

/** One keyframe of a clip's transform, in clip-local output time. */
@Serializable
data class Keyframe(
    val id: String = newId(),
    val tMs: Long,
    val scale: Float = 1f,
    val x: Float = 0f,          // -1..1 of half frame width
    val y: Float = 0f,          // -1..1 of half frame height
    val rotation: Float = 0f,   // degrees
    val opacity: Float = 1f,    // 0..1 (fades to the canvas)
    /** Easing used from this keyframe to the next one. */
    val ease: Easing = Easing(),
)

/** Cubic-bezier easing curve (like CSS / After Effects). */
@Serializable
data class Easing(
    val x1: Float = 0f,
    val y1: Float = 0f,
    val x2: Float = 1f,
    val y2: Float = 1f,
    val name: String = "linear",
)

@Serializable
data class Transform(
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
)

@Serializable
data class Crop(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    val isNone get() = left == 0f && top == 0f && right == 0f && bottom == 0f
}

@Serializable
data class Clip(
    val id: String = newId(),
    val uri: String,
    val isImage: Boolean = false,
    val sourceDurationMs: Long,
    val startMs: Long = 0,
    val endMs: Long = sourceDurationMs,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val rotation: Int = 0,          // 0, 90, 180, 270
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val crop: Crop = Crop(),
    val fill: Boolean = false,      // fill the canvas instead of fit
    val base: Transform = Transform(),
    val keyframes: List<Keyframe> = emptyList(),
    /** Transition played at the start of this clip (coming from the previous clip). */
    val transitionIn: String = "none",
    val transitionMs: Long = 600,
) {
    val lengthMs: Long get() = (endMs - startMs).coerceAtLeast(100)
    val outDurationMs: Long get() = (lengthMs / speed).toLong().coerceAtLeast(100)
}

@Serializable
data class TextItem(
    val id: String = newId(),
    val text: String = "دەقی کوردی",
    val color: Long = 0xFFFFFFFF,
    val color2: Long = 0,                 // gradient end colour (0 = none)
    val sizePx: Float = 80f,
    val x: Float = 0.5f,
    val y: Float = 0.78f,
    val startMs: Long = 0,
    val endMs: Long = 3000,
    val background: Boolean = false,
    val bgColor: Long = 0xAA000000,
    val font: String = "vazir_bold",
    val strokeColor: Long = 0,
    val strokeWidth: Float = 0f,          // relative to size, 0..0.3
    val shadow: Boolean = false,
    val align: Int = 1,                   // 0 start, 1 centre, 2 end
    val rotation: Float = 0f,
    val scale: Float = 1f,
    val letterSpacing: Float = 0f,
    val animIn: String = "none",
    val animOut: String = "none",
    val animMs: Long = 500,
    val isSticker: Boolean = false,
    val imageUri: String? = null,         // picture-in-picture image overlay
    val opacity: Float = 1f,
)

enum class AudioKind { MUSIC, SFX, VOICE, EXTRACTED }

@Serializable
data class AudioItem(
    val id: String = newId(),
    val uri: String,                 // content://, file:// or asset:///
    val name: String,
    val kind: AudioKind = AudioKind.MUSIC,
    val startMs: Long = 0,           // position on the timeline
    val trimStartMs: Long = 0,       // offset inside the source
    val lengthMs: Long,              // played length on the timeline
    val sourceMs: Long,
    val volume: Float = 1f,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    val loop: Boolean = false,
    val eqLow: Float = 0f,           // dB -12..12
    val eqMid: Float = 0f,
    val eqHigh: Float = 0f,
    val compressor: Float = 0f,      // 0..1
    val denoise: Float = 0f,         // 0..1 noise gate
)

/** Colour grade. Every value is roughly -1..1 with 0 = neutral. */
@Serializable
data class Grade(
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val fade: Float = 0f,
    val hue: Float = 0f,
    // colour wheels: hue in degrees, amount 0..1, luma -1..1
    val shadowHue: Float = 0f, val shadowAmt: Float = 0f, val shadowLuma: Float = 0f,
    val midHue: Float = 0f, val midAmt: Float = 0f, val midLuma: Float = 0f,
    val highHue: Float = 0f, val highAmt: Float = 0f, val highLuma: Float = 0f,
    // spatial (shader based)
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val sharpen: Float = 0f,
) {
    val isNeutral get() = this == Grade()
    val colourOnly get() = copy(vignette = 0f, grain = 0f, sharpen = 0f)
}

/** An effect layer on the timeline (CapCut "effects"). */
@Serializable
data class EffectLayer(
    val id: String = newId(),
    val fxId: String,
    val startMs: Long,
    val endMs: Long,
    val intensity: Float = 1f,
)

/** Adjustment layer – a colour grade applied over a time range only. */
@Serializable
data class AdjustLayer(
    val id: String = newId(),
    val startMs: Long,
    val endMs: Long,
    val filterId: String = "none",
    val filterIntensity: Float = 1f,
    val grade: Grade = Grade(),
)

@Serializable
data class ExportSettings(
    val shortSide: Int = 1080,
    val fps: Int = 30,
    val bitrate: Int = 1,     // 0 low, 1 normal, 2 high, 3 max
    val hevc: Boolean = false,
)

@Serializable
data class MusicTrack(val uri: String, val name: String, val volume: Float = 0.8f)

@Serializable
data class Project(
    val id: String = newId(),
    val name: String = "پرۆژەی نوێ",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val clips: List<Clip> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    val audios: List<AudioItem> = emptyList(),
    val effects: List<EffectLayer> = emptyList(),
    val layers: List<AdjustLayer> = emptyList(),
    val filterId: String = "none",
    val filterIntensity: Float = 1f,
    val grade: Grade = Grade(),
    val lut: String? = null,
    val lutIntensity: Float = 1f,
    val aspect: String = "9:16",
    val export: ExportSettings = ExportSettings(),
    // v1 fields, kept only for migration
    val music: MusicTrack? = null,
    val adjust: LegacyAdjust? = null,
) {
    val durationMs: Long get() = clips.sumOf { it.outDurationMs }

    fun clipStarts(): List<Long> {
        val out = ArrayList<Long>(clips.size)
        var acc = 0L
        for (c in clips) { out += acc; acc += c.outDurationMs }
        return out
    }

    fun migrate(): Project {
        var p = this
        music?.let { m ->
            val d = durationMs.coerceAtLeast(1000)
            p = p.copy(
                music = null,
                audios = p.audios + AudioItem(
                    uri = m.uri, name = m.name, kind = AudioKind.MUSIC,
                    lengthMs = d, sourceMs = d, volume = m.volume, loop = true,
                ),
            )
        }
        adjust?.let { a ->
            p = p.copy(
                adjust = null,
                grade = p.grade.copy(
                    brightness = a.brightness, contrast = a.contrast, saturation = a.saturation,
                    warmth = a.warmth, tint = a.tint,
                ),
            )
        }
        return p
    }
}

@Serializable
data class LegacyAdjust(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
)

enum class AspectRatio(val key: String, val w: Int, val h: Int, val label: String) {
    R9_16("9:16", 9, 16, "تیکتۆک"),
    R1_1("1:1", 1, 1, "چوارگۆشە"),
    R4_5("4:5", 4, 5, "ئینستاگرام"),
    R16_9("16:9", 16, 9, "یوتیوب"),
    R3_4("3:4", 3, 4, "پۆست"),
    R4_3("4:3", 4, 3, "کلاسیک"),
    R21_9("21:9", 21, 9, "سینەما"),
    R2_3("2:3", 2, 3, "پینتەرێست");

    val ratio: Float get() = w.toFloat() / h

    fun size(shortSide: Int): Pair<Int, Int> {
        return if (w <= h) {
            shortSide to ((shortSide * h / w.toFloat()).toInt() / 2 * 2)
        } else {
            ((shortSide * w / h.toFloat()).toInt() / 2 * 2) to shortSide
        }
    }

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: R9_16
    }
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val tenth = (ms % 1000) / 100
    return String.format(java.util.Locale.US, "%d:%02d.%d", totalSec / 60, totalSec % 60, tenth)
}

fun formatShort(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return String.format(java.util.Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}
