package com.professor.kurdcat.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().take(12)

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
) {
    val lengthMs: Long get() = (endMs - startMs).coerceAtLeast(100)
    val outDurationMs: Long get() = (lengthMs / speed).toLong().coerceAtLeast(100)
}

@Serializable
data class TextItem(
    val id: String = newId(),
    val text: String = "دەقی کوردی",
    val color: Long = 0xFFFFFFFF,
    val sizePx: Float = 80f,
    val x: Float = 0.5f,
    val y: Float = 0.78f,
    val startMs: Long = 0,
    val endMs: Long = 3000,
    val background: Boolean = false,
)

@Serializable
data class Adjust(
    val brightness: Float = 0f,  // -1..1
    val contrast: Float = 0f,    // -1..1
    val saturation: Float = 0f,  // -1..1
    val warmth: Float = 0f,      // -1..1
    val tint: Float = 0f,        // -1..1
) {
    val isDefault get() = this == Adjust()
}

@Serializable
data class MusicTrack(
    val uri: String,
    val name: String,
    val volume: Float = 0.8f,
)

@Serializable
data class Project(
    val id: String = newId(),
    val name: String = "پرۆژەی نوێ",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val clips: List<Clip> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    val music: MusicTrack? = null,
    val filterId: String = "none",
    val filterIntensity: Float = 1f,
    val adjust: Adjust = Adjust(),
    val aspect: String = "9:16",
) {
    val durationMs: Long get() = clips.sumOf { it.outDurationMs }

    /** Output-time start of every clip. */
    fun clipStarts(): List<Long> {
        val out = ArrayList<Long>(clips.size)
        var acc = 0L
        for (c in clips) { out += acc; acc += c.outDurationMs }
        return out
    }
}

enum class AspectRatio(val key: String, val w: Int, val h: Int, val label: String) {
    R9_16("9:16", 9, 16, "تیکتۆک"),
    R1_1("1:1", 1, 1, "چوارگۆشە"),
    R4_5("4:5", 4, 5, "ئینستاگرام"),
    R16_9("16:9", 16, 9, "یوتیوب"),
    R3_4("3:4", 3, 4, "پۆست");

    val ratio: Float get() = w.toFloat() / h

    /** Output size where the short side equals [shortSide]; both even. */
    fun size(shortSide: Int): Pair<Int, Int> {
        return if (w <= h) {
            val width = shortSide
            val height = (shortSide * h / w.toFloat()).toInt() / 2 * 2
            width to height
        } else {
            val height = shortSide
            val width = (shortSide * w / h.toFloat()).toInt() / 2 * 2
            width to height
        }
    }

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: R9_16
    }
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    val tenth = (ms % 1000) / 100
    return String.format(java.util.Locale.US, "%d:%02d.%d", m, s, tenth)
}

fun formatShort(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return String.format(java.util.Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}
