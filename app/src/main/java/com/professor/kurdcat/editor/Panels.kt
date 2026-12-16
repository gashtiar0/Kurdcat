package com.professor.kurdcat.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.Adjust
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.TextItem
import com.professor.kurdcat.data.Thumbs
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.DarkPill
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.KSlider
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.SoftPill
import com.professor.kurdcat.ui.Vazir

@UnstableApi
@Composable
fun ToolPanel(
    state: EditorState,
    ctrl: PreviewController,
    onAddClip: () -> Unit,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tool = state.tool ?: return
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = 270.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(panelTitle(tool), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            RoundIconButton(Icons.Rounded.Close, size = 32.dp, bg = KC.CardSoft) { state.tool = null }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when (tool) {
                Tool.Edit -> EditPanel(state, ctrl, onAddClip)
                Tool.Audio -> AudioPanel(state, onPickMusic)
                Tool.Text -> TextPanel(state, ctrl)
                Tool.Sticker -> StickerPanel(state, ctrl)
                Tool.Filter -> FilterPanel(state, ctrl)
                Tool.Adjust -> AdjustPanel(state)
                Tool.Speed -> SpeedPanel(state)
                Tool.Ratio -> RatioPanel(state)
            }
        }
    }
}

private fun panelTitle(t: Tool) = when (t) {
    Tool.Edit -> "دەستکاریی کلیپ"
    Tool.Audio -> "دەنگ و مۆسیقا"
    Tool.Text -> "دەق"
    Tool.Sticker -> "ستیکەر"
    Tool.Filter -> "فلتەرە ئامادەکان"
    Tool.Adjust -> "ڕێکخستنی وێنە"
    Tool.Speed -> "خێرایی"
    Tool.Ratio -> "قەبارەی ڤیدیۆ"
}

@Composable
private fun ActionChip(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(KC.CardSoft)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (danger) KC.Red else KC.Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Medium, color = if (danger) KC.Red else KC.Ink)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun KRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    range: ClosedFloatingPointRange<Float>,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit,
) {
    RangeSlider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = KC.Navy,
            activeTrackColor = KC.Purple,
            inactiveTrackColor = Color(0xFFE1E3EA),
        ),
    )
}

// ------------------------------------------------------------------ Edit

@UnstableApi
@Composable
private fun EditPanel(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit) {
    val clip = state.selectedClip
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ActionChip(Icons.Rounded.ContentCut, "لەتکردن") {
            ctrl.pause()
            state.splitAt(ctrl.positionMs)
        }
        ActionChip(Icons.Rounded.Add, "زیادکردن") { onAddClip() }
        if (clip != null) {
            ActionChip(Icons.Rounded.ContentCopy, "دووبارە") { state.duplicateClip(clip.id) }
            ActionChip(Icons.Rounded.ArrowForward, "بۆ پێشەوە") { state.moveClip(clip.id, -1) }
            ActionChip(Icons.Rounded.ArrowBack, "بۆ دواوە") { state.moveClip(clip.id, 1) }
            ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteClip(clip.id) }
        }
    }
    Spacer(Modifier.height(10.dp))
    if (clip == null) {
        Hint("کلیپێک لە هێڵی کات هەڵبژێرە بۆ بڕین و دەستکاری.")
        return
    }
    if (clip.isImage) {
        SettingSlider(
            "ماوە", clip.lengthMs / 1000f,
            { v -> state.updateClip(clip.id, merge = true) { it.copy(startMs = 0, endMs = (v * 1000).toLong()) } },
            range = 0.5f..15f,
            display = { String.format(java.util.Locale.US, "%.1fs", it) },
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("بڕین", style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.weight(1f))
            Text(
                "${formatShort(clip.startMs)} — ${formatShort(clip.endMs)}",
                style = MaterialTheme.typography.labelLarge,
            )
        }
        KRangeSlider(
            clip.startMs.toFloat()..clip.endMs.toFloat(),
            0f..clip.sourceDurationMs.toFloat(),
        ) { r ->
            var s = r.start.toLong()
            var e = r.endInclusive.toLong()
            if (e - s < 300) {
                if (s != clip.startMs) s = e - 300 else e = s + 300
            }
            state.updateClip(clip.id, merge = true) {
                it.copy(startMs = s.coerceIn(0, it.sourceDurationMs - 300), endMs = e.coerceIn(300, it.sourceDurationMs))
            }
        }
        SettingSlider(
            "دەنگ", clip.volume,
            { v -> state.updateClip(clip.id, merge = true) { it.copy(volume = v) } },
            range = 0f..1.5f,
        )
    }
}

// ------------------------------------------------------------------ Speed

@Composable
private fun SpeedPanel(state: EditorState) {
    val clip = state.selectedClip
    val current = clip?.speed ?: state.project.clips.firstOrNull()?.speed ?: 1f
    fun apply(v: Float, merge: Boolean) {
        if (clip != null) {
            state.updateClip(clip.id, merge) { if (it.isImage) it else it.copy(speed = v) }
        } else {
            state.update(merge) { p -> p.copy(clips = p.clips.map { if (it.isImage) it else it.copy(speed = v) }) }
        }
    }
    Hint(if (clip != null) "خێرایی کلیپی هەڵبژێردراو" else "هیچ کلیپێک هەڵنەبژێردراوە — بۆ هەموو کلیپەکان دەگۆڕێت")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${trimFloat(current)}x", fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.width(80.dp))
        KSlider(current, { v -> apply((v * 20).toInt() / 20f, true) }, 0.25f..4f, Modifier.weight(1f))
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f).forEach { v ->
            val sel = v == current
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) KC.Navy else KC.CardSoft)
                    .clickable { apply(v, false) }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) { Text("${trimFloat(v)}x", color = if (sel) Color.White else KC.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ------------------------------------------------------------------ Filter

@UnstableApi
@Composable
private fun FilterPanel(state: EditorState, ctrl: PreviewController) {
    val p = state.project
    val idx = ctrl.currentIndex.coerceIn(0, (p.clips.size - 1).coerceAtLeast(0))
    val clip = p.clips.getOrNull(idx)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SoftPill(Filters.byId(p.filterId).name)
        Spacer(Modifier.weight(1f))
        Text("بۆ هەموو ڤیدیۆکە", style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Filters.presets, key = { it.id }) { f ->
            FilterCard(
                preset = f,
                clipUri = clip?.uri,
                isImage = clip?.isImage ?: false,
                timeMs = clip?.startMs ?: 0,
                selected = f.id == p.filterId,
            ) { state.update { it.copy(filterId = f.id, filterIntensity = if (it.filterId == f.id) it.filterIntensity else 1f) } }
        }
    }
    if (p.filterId != "none") {
        Spacer(Modifier.height(8.dp))
        IntensityBar(p.filterIntensity) { v -> state.update(merge = true) { it.copy(filterIntensity = v) } }
    }
}

@Composable
private fun IntensityBar(value: Float, onChange: (Float) -> Unit) {
    // Two-tone bar like the "Intensity" option of the reference
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KC.CardSoft)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("بەهێزی", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
        KSlider(value, onChange, 0f..1f, Modifier.weight(1f))
        Text("${(value * 100).toInt()}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun FilterCard(
    preset: FilterPreset,
    clipUri: String?,
    isImage: Boolean,
    timeMs: Long,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, clipUri, timeMs) {
        value = clipUri?.let { Thumbs.get(ctx, it, isImage, timeMs) }
    }
    val matrix = Filters.colorMatrix(Filters.params(preset.id, 1f, Adjust()))
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
        Box(
            Modifier
                .size(78.dp, 84.dp)
                .clip(RoundedCornerShape(22.dp))
                .then(if (selected) Modifier.border(2.5.dp, KC.Navy, RoundedCornerShape(22.dp)) else Modifier)
                .background(Color(0xFFD7DAE4))
                .clickable { onClick() }
        ) {
            val b = bmp
            if (b != null) {
                Image(
                    b.asImageBitmap(), null,
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(matrix),
                    modifier = Modifier.matchParentSize()
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(KC.Green),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
            }
            DarkPill(
                preset.code,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(preset.name, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(preset.sub, fontSize = 10.sp, fontFamily = Vazir, color = KC.Muted, maxLines = 1)
    }
}


// ------------------------------------------------------------------ Adjust

@Composable
private fun AdjustPanel(state: EditorState) {
    val a = state.project.adjust
    fun set(merge: Boolean = true, f: (Adjust) -> Adjust) = state.update(merge) { it.copy(adjust = f(it.adjust)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Icons.AutoMirrored.Rounded.Undo, size = 30.dp, enabled = state.canUndo) { state.undo() }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(KC.CardSoft)
                .clickable(enabled = !a.isDefault) { set(false) { Adjust() } }
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp), tint = KC.Muted)
            Spacer(Modifier.width(4.dp))
            Text("گەڕاندنەوە", fontSize = 12.sp, fontFamily = Vazir, color = KC.Muted)
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.AutoMirrored.Rounded.Redo, size = 30.dp, enabled = state.canRedo) { state.redo() }
    }
    SettingSlider("ڕووناکی", a.brightness, { v -> set { it.copy(brightness = v) } })
    SettingSlider("دژایەتی", a.contrast, { v -> set { it.copy(contrast = v) } })
    SettingSlider("تێری ڕەنگ", a.saturation, { v -> set { it.copy(saturation = v) } })
    SettingSlider("گەرمی", a.warmth, { v -> set { it.copy(warmth = v) } })
    SettingSlider("ڕەنگدانەوە", a.tint, { v -> set { it.copy(tint = v) } })
}

// ------------------------------------------------------------------ Ratio

@Composable
private fun RatioPanel(state: EditorState) {
    val cur = AspectRatio.of(state.project.aspect)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AspectRatio.entries.forEach { r ->
            val sel = r == cur
            Column(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (sel) KC.Navy else KC.CardSoft)
                    .clickable { state.update { it.copy(aspect = r.key) } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    val w = if (r.w >= r.h) 34.dp else 34.dp * r.ratio
                    val h = if (r.w >= r.h) 34.dp / r.ratio else 34.dp
                    Box(
                        Modifier
                            .size(w, h)
                            .border(2.dp, if (sel) Color.White else KC.Ink, RoundedCornerShape(6.dp))
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(r.key, color = if (sel) Color.White else KC.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(r.label, color = if (sel) Color.White.copy(alpha = 0.7f) else KC.Muted, fontSize = 10.sp, fontFamily = Vazir)
            }
        }
    }
}

// ------------------------------------------------------------------ Audio

@Composable
private fun AudioPanel(state: EditorState, onPickMusic: () -> Unit) {
    val music = state.project.music
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionChip(Icons.Rounded.LibraryMusic, if (music == null) "زیادکردنی مۆسیقا" else "گۆڕینی مۆسیقا") { onPickMusic() }
        if (music != null) {
            ActionChip(Icons.Rounded.Delete, "لابردنی مۆسیقا", danger = true) { state.update { it.copy(music = null) } }
        }
        val allMuted = state.project.clips.isNotEmpty() && state.project.clips.all { it.volume == 0f }
        ActionChip(if (allMuted) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, if (allMuted) "دەنگ بکەرەوە" else "بێدەنگکردن") {
            val v = if (allMuted) 1f else 0f
            state.update { p -> p.copy(clips = p.clips.map { it.copy(volume = v) }) }
        }
    }
    Spacer(Modifier.height(8.dp))
    Hint("دەتوانیت فایلی دەنگ یان ڤیدیۆ هەڵبژێریت؛ دەنگەکەی وەردەگیرێت.")
    if (music != null) {
        Text(music.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        SettingSlider(
            "مۆسیقا", music.volume,
            { v -> state.update(merge = true) { p -> p.copy(music = p.music?.copy(volume = v)) } },
            range = 0f..1.5f,
        )
    }
    val avg = state.project.clips.map { it.volume }.average().takeIf { !it.isNaN() }?.toFloat() ?: 1f
    SettingSlider(
        "دەنگی ڤیدیۆ", avg,
        { v -> state.update(merge = true) { p -> p.copy(clips = p.clips.map { it.copy(volume = v) }) } },
        range = 0f..1.5f,
    )
}

// ------------------------------------------------------------------ Text

private val textColors = listOf(
    0xFFFFFFFF, 0xFF1B2232, 0xFFF6B92B, 0xFFE0475B, 0xFF2FB36B, 0xFF5B6CF0, 0xFF8E7BF0, 0xFFE59CF2, 0xFFFF8A3D,
)

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
private fun TextPanel(state: EditorState, ctrl: PreviewController) {
    val t = state.selectedText?.takeIf { !it.text.isEmoji() }
    val texts = state.project.texts.filter { !it.text.isEmoji() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DarkPill("دەقی نوێ", icon = Icons.Rounded.Add) {
            val total = state.project.durationMs.coerceAtLeast(1000)
            val start = ctrl.positionMs.coerceAtMost(total - 500).coerceAtLeast(0)
            state.addText(TextItem(startMs = start, endMs = (start + 3000).coerceAtMost(total)))
        }
        texts.forEach { item ->
            val sel = item.id == t?.id
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) KC.Blue else KC.CardSoft)
                    .clickable { state.selectedTextId = item.id }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(item.text.take(14), fontSize = 12.sp, fontFamily = Vazir, color = if (sel) Color.White else KC.Ink, maxLines = 1)
            }
        }
    }
    if (t == null) {
        Hint("دەقێکی نوێ زیاد بکە، پاشان لەسەر ڤیدیۆکە ڕایبکێشە بۆ شوێنی دڵخوازت.")
        return
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = t.text,
        onValueChange = { v -> state.updateText(t.id, merge = true) { it.copy(text = v) } },
        modifier = Modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KC.Navy, unfocusedBorderColor = KC.Line),
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        textColors.forEach { c ->
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (t.color == c) 3.dp else 1.dp, if (t.color == c) KC.Purple else KC.Line, CircleShape)
                    .clickable { state.updateText(t.id) { it.copy(color = c) } }
            )
        }
        Box(
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(if (t.background) KC.Navy else KC.CardSoft)
                .clickable { state.updateText(t.id) { it.copy(background = !it.background) } }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Text("پاشبنەما", fontSize = 12.sp, fontFamily = Vazir, color = if (t.background) Color.White else KC.Ink) }
    }
    SettingSlider("قەبارە", t.sizePx, { v -> state.updateText(t.id, merge = true) { it.copy(sizePx = v) } }, range = 30f..220f, display = { "${it.toInt()}" })
    PositionPresets { y -> state.updateText(t.id) { it.copy(x = 0.5f, y = y) } }
    TimeRange(state, t)
    Spacer(Modifier.height(4.dp))
    ActionChip(Icons.Rounded.Delete, "سڕینەوەی دەق", danger = true) { state.deleteText(t.id) }
}

@Composable
private fun PositionPresets(onPick: (Float) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("سەرەوە" to 0.15f, "ناوەڕاست" to 0.5f, "خوارەوە" to 0.82f).forEach { (label, y) ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KC.CardSoft)
                    .clickable { onPick(y) }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) { Text(label, fontSize = 12.sp, fontFamily = Vazir) }
        }
    }
}

@Composable
private fun TimeRange(state: EditorState, t: TextItem) {
    val total = state.project.durationMs.coerceAtLeast(1000).toFloat()
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("کاتی دەرکەوتن", style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.weight(1f))
        Text("${formatShort(t.startMs)} — ${formatShort(t.endMs)}", style = MaterialTheme.typography.labelLarge)
    }
    KRangeSlider(
        t.startMs.toFloat().coerceIn(0f, total)..t.endMs.toFloat().coerceIn(0f, total),
        0f..total,
    ) { r ->
        val s = r.start.toLong()
        val e = r.endInclusive.toLong().coerceAtLeast(s + 200)
        state.updateText(t.id, merge = true) { it.copy(startMs = s, endMs = e) }
    }
}

// ------------------------------------------------------------------ Stickers

private val stickers = listOf(
    "☀️", "🌞", "❤️", "💚", "💛", "🔥", "⭐", "✨", "🎉", "🎶", "😍", "😂",
    "😎", "🥰", "👏", "👍", "🙏", "💪", "🌹", "🌷", "🌸", "🍃", "⛰️", "🏔️",
    "🕊️", "💐", "🎂", "🎁", "📸", "🎬", "💯", "✅", "📍", "🌙", "☕", "🍉",
)

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
private fun StickerPanel(state: EditorState, ctrl: PreviewController) {
    val sel = state.selectedText?.takeIf { it.text.isEmoji() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        stickers.forEach { s ->
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(KC.CardSoft)
                    .clickable {
                        val total = state.project.durationMs.coerceAtLeast(1000)
                        val start = ctrl.positionMs.coerceAtMost(total - 500).coerceAtLeast(0)
                        state.addText(
                            TextItem(
                                text = s, sizePx = 150f, x = 0.5f, y = 0.4f,
                                startMs = start, endMs = (start + 3000).coerceAtMost(total),
                            )
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { Text(s, fontSize = 22.sp) }
        }
    }
    if (sel != null) {
        Spacer(Modifier.height(8.dp))
        SettingSlider("قەبارە", sel.sizePx, { v -> state.updateText(sel.id, merge = true) { it.copy(sizePx = v) } }, range = 50f..400f, display = { "${it.toInt()}" })
        TimeRange(state, sel)
        ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteText(sel.id) }
    }
}
