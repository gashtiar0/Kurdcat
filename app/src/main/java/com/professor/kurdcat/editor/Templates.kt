package com.professor.kurdcat.editor

import android.content.Context
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.AudioKind
import com.professor.kurdcat.data.EffectLayer
import com.professor.kurdcat.data.Keyframe
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.TextItem

data class TemplateDef(
    val id: String,
    val name: String,
    val desc: String,
    val c1: Long,
    val c2: Long,
    val emoji: String,
)

object Templates {
    val all = listOf(
        TemplateDef("vlog", "ڤلۆگ", "فلتەری گەرم، زووم، مۆسیقای گەشت", 0xFFFF9966, 0xFFFF5E62, "🎒"),
        TemplateDef("newroz", "نەورۆز", "تیشکی ڕۆژ، فلاش، مۆسیقای جەژن", 0xFFF6B92B, 0xFFE0475B, "🔥"),
        TemplateDef("cinema", "سینەمایی", "بەندی سینەما، Ken Burns، ڕەشبوونەوە", 0xFF141E30, 0xFF243B55, "🎬"),
        TemplateDef("memory", "یادەوەری", "فیلمی کۆن، ڤینتەیج، مۆسیقای خەمگین", 0xFFC79081, 0xFFDFA579, "📼"),
        TemplateDef("dynamic", "داینامیک", "گلیچ، لەرزین، بیتی ئەلیکترۆنی", 0xFF8E2DE2, 0xFF4A00E0, "⚡"),
        TemplateDef("birthday", "لەدایکبوون", "ئەستێرە، دەقی پیرۆزبایی، مۆسیقای دڵخۆش", 0xFFFF6FD8, 0xFF3813C2, "🎂"),
        TemplateDef("travel", "گەشت و سروشت", "ڕەنگی شاخ، خلیسکان، مۆسیقای ئارام", 0xFF56AB2F, 0xFFA8E063, "⛰️"),
        TemplateDef("wedding", "شایی", "بۆکە، گۆڤەند، دەرکەوتنی نەرم", 0xFFE0C3FC, 0xFF8EC5FC, "💍"),
    )

    private fun fx(name: String) = FxLibrary.all.firstOrNull { it.name == name }?.id

    private fun music(ctx: Context, id: String, total: Long): AudioItem? {
        val m = AudioLibrary.get(ctx).music.firstOrNull { it.id == id } ?: return null
        return AudioItem(
            uri = AudioLibrary.uri(m), name = m.name, kind = AudioKind.MUSIC, lengthMs = total, sourceMs = m.ms,
            loop = true, volume = 0.8f, fadeInMs = 500, fadeOutMs = 1500,
        )
    }

    fun apply(ctx: Context, p: Project, id: String): Project {
        val total = p.durationMs.coerceAtLeast(1000)
        fun trans(t: String, ms: Long = 600) = p.clips.mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = t, transitionMs = ms) }
        fun kenBurns(alt: Boolean) = p.clips.mapIndexed { i, c ->
            val d = c.outDurationMs
            val (a, b) = if (!alt || i % 2 == 0) 1f to 1.25f else 1.25f to 1f
            c.copy(keyframes = listOf(Keyframe(tMs = 0, scale = a, ease = Ease.presets[5]), Keyframe(tMs = d, scale = b, ease = Ease.presets[5])))
        }
        fun title(text: String, preset: Int, anim: String = "pop") = TextPresets.apply(
            TextItem(text = text, sizePx = 120f, y = 0.42f, startMs = 0, endMs = minOf(3000, total), animIn = anim, animOut = "fade"),
            TextPresets.all[preset],
        )
        fun layer(name: String, k: Float = 1f, s: Long = 0, e: Long = total) = fx(name)?.let { EffectLayer(fxId = it, startMs = s, endMs = e, intensity = k) }
        return when (id) {
            "vlog" -> p.copy(
                filterId = "kr0", filterIntensity = 0.7f, clips = trans("zoom_in"),
                texts = p.texts + title("ڤلۆگی من", 4),
                audios = p.audios + listOfNotNull(music(ctx, "vlog", total)),
            )
            "newroz" -> p.copy(
                filterId = "kr4", filterIntensity = 0.8f, clips = trans("flash", 500),
                effects = p.effects + listOfNotNull(layer("ڕۆژی نەورۆز", 0.7f, 0, minOf(4000, total)), layer("ئاگری نەرم", 0.6f)),
                texts = p.texts + title("نەورۆزتان پیرۆز", 16),
                audios = p.audios + listOfNotNull(music(ctx, "newroz", total)),
            )
            "cinema" -> p.copy(
                filterId = "cn1", filterIntensity = 0.9f,
                clips = kenBurns(true).mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = "fade_black", transitionMs = 900) },
                effects = p.effects + listOfNotNull(layer("بەند سینەمایی"), layer("دانەویلەی فیلم", 0.6f)),
                texts = p.texts + title("چیرۆکێک", 23, "fade"),
                audios = p.audios + listOfNotNull(music(ctx, "cinematic", total)),
            )
            "memory" -> p.copy(
                filterId = "vn9", clips = trans("fade_white", 900),
                effects = p.effects + listOfNotNull(layer("فیلمی کۆنی نەرم", 0.8f)),
                texts = p.texts + title("بیرەوەرییەکان", 18, "typewriter"),
                audios = p.audios + listOfNotNull(music(ctx, "sad", total)),
            )
            "dynamic" -> p.copy(
                filterId = "dr3", filterIntensity = 0.7f,
                clips = p.clips.mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = if (i % 2 == 0) "glitch" else "shake", transitionMs = 400) },
                effects = p.effects + listOfNotNull(layer("بیت شەیک", 0.8f)),
                texts = p.texts + title("ENERGY", 3),
                audios = p.audios + listOfNotNull(music(ctx, "electro", total)),
            )
            "birthday" -> p.copy(
                filterId = "ps0", filterIntensity = 0.6f, clips = trans("bounce"),
                effects = p.effects + listOfNotNull(layer("ئەستێرەکان", 0.8f)),
                texts = p.texts + title("لەدایکبوونت پیرۆز 🎂", 21),
                audios = p.audios + listOfNotNull(music(ctx, "happy", total)),
            )
            "travel" -> p.copy(
                filterId = "nt4", filterIntensity = 0.8f,
                clips = kenBurns(false).mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = "slide_left") },
                texts = p.texts + title("گەشتەکەم", 12, "slide_up"),
                audios = p.audios + listOfNotNull(music(ctx, "zagros", total)),
            )
            "wedding" -> p.copy(
                filterId = "pt5", filterIntensity = 0.7f, clips = trans("fade_white", 800),
                effects = p.effects + listOfNotNull(layer("بۆکە", 0.6f)),
                texts = p.texts + title("شایی", 10, "zoom_in"),
                audios = p.audios + listOfNotNull(music(ctx, "govend", total)),
            )
            else -> p
        }
    }
}
