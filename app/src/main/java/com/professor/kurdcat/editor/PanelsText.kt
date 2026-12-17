package com.professor.kurdcat.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.TextItem
import com.professor.kurdcat.data.newId
import com.professor.kurdcat.ui.DarkPill
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.Vazir

val palette = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF1B2232, 0xFFF6B92B, 0xFFFFD600, 0xFFE0475B, 0xFFFF3D00, 0xFF2FB36B,
    0xFF00C853, 0xFF5B6CF0, 0xFF00B8FF, 0xFF8E7BF0, 0xFFE59CF2, 0xFFFF80AB, 0xFF795548, 0xFF9E9E9E,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDots(selected: Long, allowNone: Boolean = false, onPick: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (allowNone) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(if (selected == 0L) 3.dp else 1.dp, if (selected == 0L) KC.Purple else KC.Line, CircleShape)
                    .clickable { onPick(0L) },
                contentAlignment = Alignment.Center,
            ) { Text("✕", fontSize = 11.sp, color = KC.Muted) }
        }
        palette.forEach { c ->
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (selected == c) 3.dp else 1.dp, if (selected == c) KC.Purple else KC.Line, CircleShape)
                    .clickable { onPick(c) }
            )
        }
    }
}

@UnstableApi
private fun newItemAt(state: EditorState, ctrl: PreviewController, base: TextItem): TextItem {
    val total = state.project.durationMs.coerceAtLeast(1000)
    val start = ctrl.positionMs.coerceAtMost(total - 500).coerceAtLeast(0)
    return base.copy(id = newId(), startMs = start, endMs = (start + 3000).coerceAtMost(total))
}

@UnstableApi
@Composable
private fun LayerCommon(state: EditorState, t: TextItem, sizeRange: ClosedFloatingPointRange<Float>) {
    SettingSlider("قەبارە", t.sizePx, { v -> state.updateText(t.id, true) { it.copy(sizePx = v) } }, range = sizeRange, display = { "${it.toInt()}" })
    SettingSlider("سووڕاندن", t.rotation, { v -> state.updateText(t.id, true) { it.copy(rotation = v) } }, range = -180f..180f, display = { "${it.toInt()}°" })
    SettingSlider("ڕوونی", t.opacity, { v -> state.updateText(t.id, true) { it.copy(opacity = v) } }, range = 0f..1f)
    Spacer(Modifier.height(4.dp))
    Text("ئەنیمەیشنی هاتن", style = MaterialTheme.typography.labelLarge)
    ChipRow { TextAnims.ins.forEach { a -> Chip(a.name, t.animIn == a.id) { state.updateText(t.id) { it.copy(animIn = a.id) } } } }
    Spacer(Modifier.height(4.dp))
    Text("ئەنیمەیشنی ڕۆیشتن", style = MaterialTheme.typography.labelLarge)
    ChipRow { TextAnims.outs.forEach { a -> Chip(a.name, t.animOut == a.id) { state.updateText(t.id) { it.copy(animOut = a.id) } } } }
    SettingSlider("ماوەی ئەنیمەیشن", t.animMs / 1000f, { v -> state.updateText(t.id, true) { it.copy(animMs = (v * 1000).toLong()) } }, range = 0.1f..2f, display = { String.format(java.util.Locale.US, "%.1fs", it) })
    Spacer(Modifier.height(4.dp))
    ChipRow {
        listOf("سەرەوە" to 0.15f, "ناوەڕاست" to 0.5f, "خوارەوە" to 0.82f).forEach { (l, y) ->
            Chip(l, false) { state.updateText(t.id) { it.copy(x = 0.5f, y = y) } }
        }
    }
    TimeRangeRow("کاتی دەرکەوتن", t.startMs, t.endMs, state.project.durationMs) { s, e -> state.updateText(t.id, true) { it.copy(startMs = s, endMs = e) } }
    ChipRow {
        ActionChip(Icons.Rounded.ContentCopy, "دووبارە") { state.addText(t.copy(id = newId(), y = (t.y + 0.08f).coerceAtMost(0.95f))) }
        ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteText(t.id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun TextPanel(state: EditorState, ctrl: PreviewController, onPickFonts: () -> Unit) {
    val ctx = LocalContext.current
    val t = state.selectedText?.takeIf { !it.isSticker && it.imageUri == null }
    val texts = state.project.texts.filter { !it.isSticker && it.imageUri == null }
    ChipRow {
        DarkPill("دەقی نوێ", icon = Icons.Rounded.Add) { state.addText(newItemAt(state, ctrl, TextItem())) }
        DarkPill("ژێرنووس", icon = Icons.Rounded.Add) {
            state.addText(newItemAt(state, ctrl, TextPresets.apply(TextItem(text = "ژێرنووس لێرە بنووسە", sizePx = 54f, y = 0.86f), TextPresets.all[5])))
        }
        DarkPill("ناونیشان", icon = Icons.Rounded.Add) {
            state.addText(newItemAt(state, ctrl, TextPresets.apply(TextItem(text = "ناونیشان", sizePx = 130f, y = 0.4f, animIn = "pop", animOut = "fade"), TextPresets.all[3])))
        }
        texts.forEach { item ->
            Chip(item.text.take(12).ifBlank { "…" }, item.id == t?.id) { state.clearSelection(); state.selectedTextId = item.id }
        }
    }
    if (t == null) {
        Hint("دەقێک زیاد بکە، پاشان لەسەر ڤیدیۆکە بە پەنجە ڕایبکێشە بۆ شوێنی دڵخواز.")
        return
    }
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = t.text,
        onValueChange = { v -> state.updateText(t.id, merge = true) { it.copy(text = v) } },
        modifier = Modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KC.Navy, unfocusedBorderColor = KC.Line),
    )
    var tab by remember { mutableIntStateOf(0) }
    Spacer(Modifier.height(6.dp))
    ChipRow {
        listOf("ستایل", "فۆنت", "ڕەنگ", "ئەنیمەیشن و ڕێکخستن").forEachIndexed { i, n -> Chip(n, tab == i) { tab = i } }
    }
    Spacer(Modifier.height(6.dp))
    when (tab) {
        0 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextPresets.all.forEach { p ->
                val tf = remember(p.font) { FontFamily(FontManager.typeface(ctx, p.font ?: "vazir_bold")) }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (p.background) Color(p.bgColor) else Color(0xFF3A4152))
                        .clickable { state.updateText(t.id) { TextPresets.apply(it, p) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(p.name, fontFamily = tf, color = Color(p.color), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        1 -> {
            ChipRow {
                DarkPill("هاوردەکردنی فۆنت", icon = Icons.Rounded.FileUpload) { onPickFonts() }
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FontManager.all(ctx).forEach { f ->
                    val fam = remember(f.id) { FontFamily(FontManager.typeface(ctx, f.id)) }
                    val sel = t.font == f.id
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) KC.Navy else KC.CardSoft)
                            .clickable { state.updateText(t.id) { it.copy(font = f.id) } }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("${f.label} کوردی", fontFamily = fam, fontSize = 15.sp, color = if (sel) Color.White else KC.Ink)
                    }
                }
            }
        }
        2 -> {
            Text("ڕەنگی دەق", style = MaterialTheme.typography.labelLarge)
            ColorDots(t.color) { c -> state.updateText(t.id) { it.copy(color = c) } }
            Spacer(Modifier.height(6.dp))
            Text("گرادیێنت", style = MaterialTheme.typography.labelLarge)
            ColorDots(t.color2, allowNone = true) { c -> state.updateText(t.id) { it.copy(color2 = c) } }
            Spacer(Modifier.height(6.dp))
            Text("هێڵکاری (Stroke)", style = MaterialTheme.typography.labelLarge)
            ColorDots(t.strokeColor, allowNone = true) { c -> state.updateText(t.id) { it.copy(strokeColor = c, strokeWidth = if (c != 0L && it.strokeWidth == 0f) 0.1f else it.strokeWidth) } }
            SettingSlider("ئەستووری", t.strokeWidth, { v -> state.updateText(t.id, true) { it.copy(strokeWidth = v) } }, range = 0f..0.3f)
            Spacer(Modifier.height(6.dp))
            Text("پاشبنەما", style = MaterialTheme.typography.labelLarge)
            ColorDots(if (t.background) t.bgColor else 0L, allowNone = true) { c ->
                state.updateText(t.id) { it.copy(background = c != 0L, bgColor = if (c == 0L) it.bgColor else (c and 0x00FFFFFF) or 0xDD000000) }
            }
            ChipRow {
                Chip("سێبەر", t.shadow) { state.updateText(t.id) { it.copy(shadow = !it.shadow) } }
                Chip("ڕاست", t.align == 0) { state.updateText(t.id) { it.copy(align = 0) } }
                Chip("ناوەڕاست", t.align == 1) { state.updateText(t.id) { it.copy(align = 1) } }
                Chip("چەپ", t.align == 2) { state.updateText(t.id) { it.copy(align = 2) } }
            }
            SettingSlider("بۆشایی پیت", t.letterSpacing, { v -> state.updateText(t.id, true) { it.copy(letterSpacing = v) } }, range = -0.05f..0.4f)
        }
        else -> LayerCommon(state, t, 24f..260f)
    }
}

private val stickers = listOf(
    "☀️", "🌞", "❤️", "💚", "💛", "🧡", "💜", "🔥", "⭐", "✨", "🎉", "🎊", "🎶", "🎵", "😍", "😂",
    "🤣", "😎", "🥰", "😢", "😮", "🤔", "👏", "👍", "🙏", "💪", "👀", "🌹", "🌷", "🌸", "🌻", "🍃",
    "⛰️", "🏔️", "🕊️", "💐", "🎂", "🎁", "📸", "🎬", "💯", "✅", "❌", "⚡", "📍", "🌙", "☕", "🍉",
    "🌈", "☁️", "❄️", "💧", "🌊", "🚗", "✈️", "🏆", "🎯", "💡", "📢", "🔔", "⬆️", "➡️", "⬇️", "⬅️",
)

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun StickerPanel(state: EditorState, ctrl: PreviewController) {
    val sel = state.selectedText?.takeIf { it.isSticker }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        stickers.forEach { s ->
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KC.CardSoft)
                    .clickable {
                        state.addText(newItemAt(state, ctrl, TextItem(text = s, sizePx = 160f, x = 0.5f, y = 0.4f, isSticker = true, animIn = "pop")))
                    },
                contentAlignment = Alignment.Center,
            ) { Text(s, fontSize = 22.sp) }
        }
    }
    if (sel != null) {
        Spacer(Modifier.height(8.dp))
        LayerCommon(state, sel, 40f..500f)
    }
}

@UnstableApi
@Composable
fun OverlayPanel(state: EditorState, ctrl: PreviewController, onPickImage: () -> Unit) {
    val sel = state.selectedText?.takeIf { it.imageUri != null }
    ChipRow {
        ActionChip(Icons.Rounded.AddPhotoAlternate, "زیادکردنی وێنە") { onPickImage() }
    }
    if (sel == null) {
        Hint("وێنە، لۆگۆ یان PNG زیاد بکە بۆ سەر ڤیدیۆکە؛ پاشان ڕایبکێشە بۆ شوێنی دڵخواز.")
        return
    }
    Spacer(Modifier.height(6.dp))
    Text("چوارچێوە", style = MaterialTheme.typography.labelLarge)
    ColorDots(sel.strokeColor, allowNone = true) { c -> state.updateText(sel.id) { it.copy(strokeColor = c, strokeWidth = if (c != 0L && it.strokeWidth == 0f) 0.15f else it.strokeWidth) } }
    LayerCommon(state, sel, 40f..400f)
}
