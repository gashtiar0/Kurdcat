package com.professor.kurdcat.editor

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.AudioKind
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Crop
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.KSlider
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.Vazir
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ shared widgets

@Composable
fun ActionChip(icon: ImageVector, label: String, danger: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) KC.Navy else KC.CardSoft)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val c = when { active -> Color.White; danger -> KC.Red; else -> KC.Ink }
        Icon(icon, null, tint = c, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, fontFamily = Vazir, fontWeight = FontWeight.Medium, color = c, maxLines = 1)
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) KC.Navy else KC.CardSoft)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (selected) Color.White else KC.Ink, fontSize = 12.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        content()
    }
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
fun KRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    range: ClosedFloatingPointRange<Float>,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit,
) {
    RangeSlider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = KC.Navy, activeTrackColor = KC.Purple, inactiveTrackColor = Color(0xFFE1E3EA)),
    )
}

@Composable
fun TimeRangeRow(label: String, start: Long, end: Long, total: Long, onChange: (Long, Long) -> Unit) {
    val t = total.coerceAtLeast(1000).toFloat()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.weight(1f))
        Text("\u2066${formatShort(start)} — ${formatShort(end)}\u2069", style = MaterialTheme.typography.labelLarge)
    }
    KRangeSlider(start.toFloat().coerceIn(0f, t)..end.toFloat().coerceIn(0f, t), 0f..t) { r ->
        val s = r.start.toLong()
        onChange(s, r.endInclusive.toLong().coerceAtLeast(s + 200))
    }
}

/** Panel container with title and close button. */
@UnstableApi
@Composable
fun ToolPanel(
    state: EditorState,
    ctrl: PreviewController,
    onAddClip: () -> Unit,
    onPickAudio: () -> Unit,
    onPickImage: () -> Unit,
    onPickFonts: () -> Unit,
    onPickLut: () -> Unit,
    onRecordPermission: () -> Boolean,
    modifier: Modifier = Modifier,
    maxHeight: androidx.compose.ui.unit.Dp = 300.dp,
) {
    val tool = state.tool ?: return
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(panelTitle(tool), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            RoundIconButton(
                if (ctrl.isPlaying) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow,
                size = 30.dp, bg = KC.Navy, tint = Color.White,
            ) { ctrl.togglePlay() }
            Spacer(Modifier.width(6.dp))
            RoundIconButton(Icons.Rounded.Close, size = 30.dp, bg = KC.CardSoft) { state.tool = null }
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when (tool) {
                Tool.Edit -> EditPanel(state, ctrl, onAddClip)
                Tool.Audio -> AudioPanel(state, ctrl, onPickAudio, onRecordPermission)
                Tool.Text -> TextPanel(state, ctrl, onPickFonts)
                Tool.Sticker -> StickerPanel(state, ctrl)
                Tool.Overlay -> OverlayPanel(state, ctrl, onPickImage)
                Tool.Effects -> EffectsPanel(state, ctrl)
                Tool.Filter -> FilterPanel(state, ctrl, onPickLut)
                Tool.Color -> ColorPanel(state, ctrl)
                Tool.Motion -> MotionPanel(state, ctrl)
                Tool.Transition -> TransitionPanel(state)
                Tool.Speed -> SpeedPanel(state)
                Tool.Canvas -> CanvasPanel(state)
            }
        }
    }
}

private fun panelTitle(t: Tool) = when (t) {
    Tool.Edit -> "دەستکاریی کلیپ"
    Tool.Audio -> "دەنگ، مۆسیقا و ساوند ئێفێکت"
    Tool.Text -> "دەق"
    Tool.Sticker -> "ستیکەر"
    Tool.Overlay -> "وێنە لەسەر ڤیدیۆ (PIP)"
    Tool.Effects -> "ئێفێکتەکان"
    Tool.Filter -> "فلتەرەکان"
    Tool.Color -> "ڕێکخستنی ڕەنگ"
    Tool.Motion -> "جووڵە و کیفرەیم"
    Tool.Transition -> "ترانزیشن"
    Tool.Speed -> "خێرایی"
    Tool.Canvas -> "قەبارەی ڤیدیۆ"
}

// ------------------------------------------------------------------ Edit

@UnstableApi
@Composable
private fun ColumnScope.EditPanel(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = state.selectedClip
    ChipRow {
        ActionChip(Icons.Rounded.ContentCut, "لەتکردن") { ctrl.pause(); state.splitAt(ctrl.positionMs) }
        ActionChip(Icons.Rounded.Add, "زیادکردن") { onAddClip() }
        if (clip != null) {
            ActionChip(Icons.Rounded.ContentCopy, "دووبارە") { state.duplicateClip(clip.id) }
            ActionChip(Icons.AutoMirrored.Rounded.ArrowBack, "بۆ پێشەوە") { state.moveClip(clip.id, -1) }
            ActionChip(Icons.AutoMirrored.Rounded.ArrowForward, "بۆ دواوە") { state.moveClip(clip.id, 1) }
            if (!clip.isImage) {
                ActionChip(Icons.Rounded.AcUnit, "فریزفرەیم") {
                    ctrl.pause()
                    scope.launch {
                        val at = state.clipAt(ctrl.positionMs) ?: return@launch
                        val c = state.project.clips[at.first]
                        val src = c.startMs + (at.second * c.speed).toLong()
                        val uri = com.professor.kurdcat.data.MediaTools.grabFrame(ctx, c.uri, src)
                        if (uri == null) Toast.makeText(ctx, "نەتوانرا فرەیم وەربگیرێت", Toast.LENGTH_SHORT).show()
                        else state.insertFreeze(ctrl.positionMs, Clip(uri = uri.toString(), isImage = true, sourceDurationMs = 60_000, endMs = 2000))
                    }
                }
                ActionChip(Icons.Rounded.MusicNote, "جیاکردنەوەی دەنگ") {
                    val starts = state.project.clipStarts()
                    val i = state.project.clips.indexOfFirst { it.id == clip.id }
                    state.addAudio(
                        AudioItem(
                            uri = clip.uri, name = "دەنگی کلیپ", kind = AudioKind.EXTRACTED, startMs = starts[i],
                            trimStartMs = clip.startMs, lengthMs = clip.lengthMs, sourceMs = clip.sourceDurationMs,
                        )
                    )
                    state.updateClip(clip.id) { it.copy(volume = 0f) }
                    Toast.makeText(ctx, "دەنگەکە جیاکرایەوە بۆ ترەکێکی جیا", Toast.LENGTH_SHORT).show()
                }
            }
            ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteClip(clip.id) }
        }
    }
    Spacer(Modifier.height(8.dp))
    if (clip == null) {
        Hint("کلیپێک لە هێڵی کات هەڵبژێرە بۆ بڕین، سووڕاندن، کراپ و زۆری تر.")
        return
    }
    if (clip.isImage) {
        SettingSlider(
            "ماوە", clip.lengthMs / 1000f,
            { v -> state.updateClip(clip.id, merge = true) { it.copy(startMs = 0, endMs = (v * 1000).toLong()) } },
            range = 0.5f..20f,
            display = { String.format(java.util.Locale.US, "%.1fs", it) },
        )
    } else {
        TimeRangeRow("بڕین", clip.startMs, clip.endMs, clip.sourceDurationMs) { s, e ->
            state.updateClip(clip.id, merge = true) {
                it.copy(startMs = s.coerceIn(0, it.sourceDurationMs - 300), endMs = e.coerceIn(s + 300, it.sourceDurationMs))
            }
        }
        SettingSlider("دەنگ", clip.volume, { v -> state.updateClip(clip.id, merge = true) { it.copy(volume = v) } }, range = 0f..1.5f)
    }
    Spacer(Modifier.height(6.dp))
    Text("سووڕاندن و ئاوێنە", style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(4.dp))
    ChipRow {
        ActionChip(Icons.Rounded.RotateRight, "${clip.rotation}°") { state.updateClip(clip.id) { it.copy(rotation = (it.rotation + 90) % 360) } }
        ActionChip(Icons.Rounded.Flip, "ئاوێنەی ئاسۆیی", active = clip.flipH) { state.updateClip(clip.id) { it.copy(flipH = !it.flipH) } }
        ActionChip(Icons.Rounded.SwapVert, "ئاوێنەی ستوونی", active = clip.flipV) { state.updateClip(clip.id) { it.copy(flipV = !it.flipV) } }
        ActionChip(Icons.Rounded.FitScreen, if (clip.fill) "پڕکردنەوە" else "گونجاندن", active = clip.fill) { state.updateClip(clip.id) { it.copy(fill = !it.fill) } }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Crop, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("کراپ", style = MaterialTheme.typography.labelLarge)
    }
    ChipRow {
        val presets = listOf(
            "هیچ" to Crop(),
            "ناوەڕاست ١:١" to Crop(0.22f, 0f, 0.22f, 0f),
            "ناوەڕاست ٩:١٦" to Crop(0.34f, 0f, 0.34f, 0f),
            "پان ١٦:٩" to Crop(0f, 0.2f, 0f, 0.2f),
            "زوومی ١٠٪" to Crop(0.05f, 0.05f, 0.05f, 0.05f),
            "زوومی ٢٥٪" to Crop(0.125f, 0.125f, 0.125f, 0.125f),
        )
        presets.forEach { (n, cr) -> Chip(n, clip.crop == cr) { state.updateClip(clip.id) { it.copy(crop = cr) } } }
    }
    SettingSlider("چەپ", clip.crop.left, { v -> state.updateClip(clip.id, true) { it.copy(crop = it.crop.copy(left = v)) } }, range = 0f..0.45f)
    SettingSlider("ڕاست", clip.crop.right, { v -> state.updateClip(clip.id, true) { it.copy(crop = it.crop.copy(right = v)) } }, range = 0f..0.45f)
    SettingSlider("سەرەوە", clip.crop.top, { v -> state.updateClip(clip.id, true) { it.copy(crop = it.crop.copy(top = v)) } }, range = 0f..0.45f)
    SettingSlider("خوارەوە", clip.crop.bottom, { v -> state.updateClip(clip.id, true) { it.copy(crop = it.crop.copy(bottom = v)) } }, range = 0f..0.45f)
}

// ------------------------------------------------------------------ Speed

@Composable
private fun SpeedPanel(state: EditorState) {
    val clip = state.selectedClip
    val current = clip?.speed ?: state.project.clips.firstOrNull()?.speed ?: 1f
    fun apply(v: Float, merge: Boolean) {
        if (clip != null) state.updateClip(clip.id, merge) { if (it.isImage) it else it.copy(speed = v) }
        else state.update(merge) { p -> p.copy(clips = p.clips.map { if (it.isImage) it else it.copy(speed = v) }) }
    }
    Hint(if (clip != null) "خێرایی کلیپی هەڵبژێردراو (دەنگ بە بێ گۆڕینی تۆن)" else "هیچ کلیپێک هەڵنەبژێردراوە — بۆ هەموو کلیپەکان دەگۆڕێت")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${trimFloat(current)}x", fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.width(80.dp))
        KSlider(current, { v -> apply((v * 20).toInt() / 20f, true) }, 0.1f..10f, Modifier.weight(1f))
    }
    ChipRow {
        listOf(0.1f, 0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 5f, 10f).forEach { v ->
            Chip("${trimFloat(v)}x", v == current) { apply(v, false) }
        }
    }
}

// ------------------------------------------------------------------ Canvas

@Composable
private fun CanvasPanel(state: EditorState) {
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
                    Box(Modifier.size(w, h).border(2.dp, if (sel) Color.White else KC.Ink, RoundedCornerShape(6.dp)))
                }
                Spacer(Modifier.height(4.dp))
                Text(r.key, color = if (sel) Color.White else KC.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(r.label, color = if (sel) Color.White.copy(alpha = 0.7f) else KC.Muted, fontSize = 10.sp, fontFamily = Vazir)
            }
        }
    }
    Hint("بۆ پڕکردنەوەی چوارچێوە بەبێ بەندی ڕەش، لە «دەستکاری» دوگمەی «پڕکردنەوە» بەکاربهێنە.")
}

// ------------------------------------------------------------------ Transition

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransitionPanel(state: EditorState) {
    val p = state.project
    val clip = state.selectedClip
    val idx = p.clips.indexOfFirst { it.id == clip?.id }
    if (clip == null || idx <= 0) {
        Hint("لە هێڵی کات دوگمەی ⇄ لە نێوان دوو کلیپ دابگرە بۆ دانانی ترانزیشن.")
        if (p.clips.size > 1) {
            Spacer(Modifier.height(4.dp))
            Text("بۆ هەموو کلیپەکان:", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Transitions.all.forEach { t ->
                    Chip(t.name, false) {
                        state.update { pr -> pr.copy(clips = pr.clips.mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = t.id) }) }
                    }
                }
            }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Transitions.all.forEach { t ->
            Chip(t.name, clip.transitionIn == t.id) { state.updateClip(clip.id) { it.copy(transitionIn = t.id) } }
        }
    }
    Spacer(Modifier.height(6.dp))
    SettingSlider(
        "ماوە", clip.transitionMs / 1000f,
        { v -> state.updateClip(clip.id, true) { it.copy(transitionMs = (v * 1000).toLong()) } },
        range = 0.2f..2f, display = { String.format(java.util.Locale.US, "%.1fs", it) },
    )
    Chip("بۆ هەموو کلیپەکان دابنێ", false) {
        state.update { pr -> pr.copy(clips = pr.clips.mapIndexed { i, c -> if (i == 0) c else c.copy(transitionIn = clip.transitionIn, transitionMs = clip.transitionMs) }) }
    }
}
