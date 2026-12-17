package com.professor.kurdcat.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.AdjustLayer
import com.professor.kurdcat.data.Grade
import com.professor.kurdcat.data.Thumbs
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.DarkPill
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.KSlider
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.SoftPill
import com.professor.kurdcat.ui.Vazir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/** The current frame as a small bitmap (used by filter cards and scopes). */
@UnstableApi
@Composable
private fun currentFrame(state: EditorState, ctrl: PreviewController): Bitmap? {
    val ctx = LocalContext.current
    val p = state.project
    val at = state.clipAt(ctrl.positionMs)
    val clip = at?.let { p.clips[it.first] }
    val src = if (clip != null && at != null) clip.startMs + (at.second * clip.speed).toLong() else 0L
    val bmp by produceState<Bitmap?>(null, clip?.uri, src / 1000) {
        value = clip?.let { Thumbs.get(ctx, it.uri, it.isImage, src) }
    }
    return bmp
}

// ------------------------------------------------------------------ Filter

@UnstableApi
@Composable
fun FilterPanel(state: EditorState, ctrl: PreviewController, onPickLut: () -> Unit) {
    val ctx = LocalContext.current
    val p = state.project
    val layer = state.selectedLayer
    val filterId = layer?.filterId ?: p.filterId
    val intensity = layer?.filterIntensity ?: p.filterIntensity
    fun setFilter(id: String, merge: Boolean = false, k: Float? = null) {
        if (layer != null) state.updateLayer(layer.id, merge) { it.copy(filterId = id, filterIntensity = k ?: if (it.filterId == id) it.filterIntensity else 1f) }
        else state.update(merge) { it.copy(filterId = id, filterIntensity = k ?: if (it.filterId == id) it.filterIntensity else 1f) }
    }
    var cat by remember { mutableIntStateOf(0) }
    val frame = currentFrame(state, ctrl)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SoftPill(Filters.byId(filterId).name)
        Spacer(Modifier.weight(1f))
        Text(if (layer != null) "بۆ چینی ڕێکخستن" else "${Filters.presets.size - 1} فلتەر • بۆ هەموو ڤیدیۆکە", style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(6.dp))
    ChipRow { Filters.categories.forEachIndexed { i, c -> Chip(c, cat == i) { cat = i } } }
    Spacer(Modifier.height(8.dp))
    val list = Filters.presets.filter { cat == 0 || it.category == Filters.categories[cat] || it.id == "none" }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items(list, key = { it.id }) { f ->
            val thumb by produceState<Bitmap?>(null, frame, f.id) {
                value = frame?.let { b -> withContext(Dispatchers.Default) { Look(filterId = f.id).applyTo(b) } }
            }
            val sel = f.id == filterId
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(74.dp)) {
                Box(
                    Modifier
                        .size(74.dp, 80.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .then(if (sel) Modifier.border(2.5.dp, KC.Navy, RoundedCornerShape(20.dp)) else Modifier)
                        .background(Color(0xFFD7DAE4))
                        .clickable { setFilter(f.id) }
                ) {
                    thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                    if (sel) {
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
                    DarkPill(f.code, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(f.name, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(f.category, fontSize = 9.sp, fontFamily = Vazir, color = KC.Muted, maxLines = 1)
            }
        }
    }
    if (filterId != "none") {
        Spacer(Modifier.height(6.dp))
        IntensityBar("بەهێزی", intensity) { v -> setFilter(filterId, true, v) }
    }
    if (layer == null) {
        Spacer(Modifier.height(8.dp))
        Text("LUT (.cube)", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        val luts = remember(p.lut) { CubeLut.list(ctx) }
        ChipRow {
            DarkPill("هاوردەکردن", icon = Icons.Rounded.FileUpload) { onPickLut() }
            Chip("بێ LUT", p.lut == null) { state.update { it.copy(lut = null) } }
            luts.forEach { l -> Chip(l.removeSuffix(".cube"), p.lut == l) { state.update { it.copy(lut = l) } } }
        }
        if (p.lut != null) IntensityBar("LUT", p.lutIntensity) { v -> state.update(true) { it.copy(lutIntensity = v) } }
    }
}

@Composable
fun IntensityBar(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(KC.BlueLight, KC.CardSoft)))
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
        KSlider(value, onChange, 0f..1f, Modifier.weight(1f))
        Text("${(value * 100).toInt()}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
    }
}

// ------------------------------------------------------------------ Colour

@UnstableApi
@Composable
fun ColorPanel(state: EditorState, ctrl: PreviewController) {
    var tab by remember { mutableIntStateOf(0) }
    val layer = state.selectedLayer
    val g = layer?.grade ?: state.project.grade
    fun set(merge: Boolean = true, f: (Grade) -> Grade) {
        if (layer != null) state.updateLayer(layer.id, merge) { it.copy(grade = f(it.grade)) }
        else state.update(merge) { it.copy(grade = f(it.grade)) }
    }
    ChipRow {
        listOf("بنەڕەتی", "چەرخی ڕەنگ", "سکۆپ", "چینەکان").forEachIndexed { i, n -> Chip(n, tab == i) { tab = i } }
    }
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (layer != null) "دەستکاری چینی ${formatShort(layer.startMs)}–${formatShort(layer.endMs)}" else "بۆ هەموو ڤیدیۆکە",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
        )
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(KC.CardSoft)
                .clickable { set(false) { Grade() } }
                .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp), tint = KC.Muted)
            Spacer(Modifier.width(3.dp))
            Text("گەڕاندنەوە", fontSize = 11.sp, fontFamily = Vazir, color = KC.Muted)
        }
    }
    when (tab) {
        0 -> {
            SettingSlider("ڕووناکی", g.brightness, { v -> set { it.copy(brightness = v) } })
            SettingSlider("ئێکسپۆژەر", g.exposure, { v -> set { it.copy(exposure = v) } })
            SettingSlider("دژایەتی", g.contrast, { v -> set { it.copy(contrast = v) } })
            SettingSlider("تێری ڕەنگ", g.saturation, { v -> set { it.copy(saturation = v) } })
            SettingSlider("ڤایبرەنس", g.vibrance, { v -> set { it.copy(vibrance = v) } })
            SettingSlider("گەرمی", g.warmth, { v -> set { it.copy(warmth = v) } })
            SettingSlider("ڕەنگدانەوە", g.tint, { v -> set { it.copy(tint = v) } })
            SettingSlider("ڕووناکییەکان", g.highlights, { v -> set { it.copy(highlights = v) } })
            SettingSlider("سێبەرەکان", g.shadows, { v -> set { it.copy(shadows = v) } })
            SettingSlider("سپییەکان", g.whites, { v -> set { it.copy(whites = v) } })
            SettingSlider("ڕەشەکان", g.blacks, { v -> set { it.copy(blacks = v) } })
            SettingSlider("کاڵکردنەوە", g.fade, { v -> set { it.copy(fade = v) } }, range = 0f..1f)
            SettingSlider("هیو", g.hue, { v -> set { it.copy(hue = v) } })
            SettingSlider("ڤینیێت", g.vignette, { v -> set { it.copy(vignette = v) } }, range = 0f..1f)
            SettingSlider("دانەویلە", g.grain, { v -> set { it.copy(grain = v) } }, range = 0f..1f)
            SettingSlider("تیژی", g.sharpen, { v -> set { it.copy(sharpen = v) } }, range = 0f..1f)
        }
        1 -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Wheel("سێبەر", g.shadowHue, g.shadowAmt, g.shadowLuma, { h, a -> set { it.copy(shadowHue = h, shadowAmt = a) } }, { l -> set { it.copy(shadowLuma = l) } })
                Wheel("ناوەڕاست", g.midHue, g.midAmt, g.midLuma, { h, a -> set { it.copy(midHue = h, midAmt = a) } }, { l -> set { it.copy(midLuma = l) } })
                Wheel("ڕووناکی", g.highHue, g.highAmt, g.highLuma, { h, a -> set { it.copy(highHue = h, highAmt = a) } }, { l -> set { it.copy(highLuma = l) } })
            }
            Hint("خاڵەکە ڕابکێشە بۆ گۆڕینی ڕەنگی سێبەر، ناوەڕاست و ڕووناکی. دووجار لێدان = گەڕاندنەوە.")
        }
        2 -> ScopesView(state, ctrl)
        else -> LayersTab(state, ctrl)
    }
}

@Composable
private fun Wheel(label: String, hue: Float, amt: Float, luma: Float, onChange: (Float, Float) -> Unit, onLuma: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(100.dp)) {
        Box(
            Modifier
                .size(92.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onChange(0f, 0f) })
                }
                .pointerInput(Unit) {
                    fun handle(o: Offset) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dx = o.x - c.x
                        val dy = o.y - c.y
                        val r = size.width / 2f
                        val a = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                        val h = ((Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()) + 360f) % 360f
                        onChange(h, a)
                    }
                    detectDragGestures(onDragStart = { handle(it) }) { change, _ ->
                        change.consume()
                        handle(change.position)
                    }
                }
        ) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension / 2
                drawCircle(
                    Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)),
                    r,
                )
                drawCircle(Brush.radialGradient(listOf(Color(0xFFBFC3CC), Color(0x00BFC3CC)), center, r), r)
                drawCircle(Color.White, r, style = Stroke(2.dp.toPx()))
                val rad = Math.toRadians(hue.toDouble())
                val p = Offset(center.x + (cos(rad) * amt * r).toFloat(), center.y + (sin(rad) * amt * r).toFloat())
                drawCircle(Color.White, 7.dp.toPx(), p)
                drawCircle(KC.Navy, 7.dp.toPx(), p, style = Stroke(2.5.dp.toPx()))
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
        KSlider(luma, onLuma, -1f..1f, Modifier.fillMaxWidth())
    }
}

@UnstableApi
@Composable
private fun ScopesView(state: EditorState, ctrl: PreviewController) {
    val ctx = LocalContext.current
    val frame = currentFrame(state, ctrl)
    val p = state.project
    val scopes by produceState<Scopes?>(null, frame, p.filterId, p.filterIntensity, p.grade, p.lut, p.lutIntensity) {
        value = frame?.let { b -> withContext(Dispatchers.Default) { Scopes.compute(Pipeline.look(ctx, p).applyTo(b)) } }
    }
    val s = scopes
    if (s == null) {
        Hint("ڤیدیۆیەک زیاد بکە بۆ بینینی سکۆپەکان.")
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("هیستۆگرام", style = MaterialTheme.typography.labelMedium)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141824))
            ) {
                val maxV = s.hist.maxOf { h -> h.max() }.coerceAtLeast(1)
                val cols = listOf(Color(0x99FF4B4B), Color(0x9944DD66), Color(0x994B7BFF))
                for (c in 0 until 3) {
                    val path = Path()
                    path.moveTo(0f, size.height)
                    val h = s.hist[c]
                    for (i in h.indices) {
                        val x = i / (h.size - 1f) * size.width
                        val y = size.height - (ln(1f + h[i]) / ln(1f + maxV)) * size.height
                        path.lineTo(x, y)
                    }
                    path.lineTo(size.width, size.height)
                    path.close()
                    drawPath(path, cols[c])
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Waveform", style = MaterialTheme.typography.labelMedium)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141824))
            ) {
                val cw = size.width / Scopes.WAVE_COLS
                val rh = size.height / Scopes.WAVE_ROWS
                val m = s.wave.maxOf { it.max() }.coerceAtLeast(1)
                for (x in 0 until Scopes.WAVE_COLS) for (y in 0 until Scopes.WAVE_ROWS) {
                    val v = s.wave[x][y]
                    if (v > 0) drawRect(Color(0xFF7CFFB2).copy(alpha = (0.15f + 0.85f * v / m).coerceAtMost(1f)), Offset(x * cw, y * rh), androidx.compose.ui.geometry.Size(cw, rh))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ڤێکتۆرسکۆپ", style = MaterialTheme.typography.labelMedium)
            Canvas(
                Modifier
                    .size(130.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF141824))
            ) {
                val n = Scopes.VEC
                val c = size.width / n
                val m = s.vector.maxOf { it.max() }.coerceAtLeast(1)
                drawCircle(Color(0x33FFFFFF), size.width / 2, style = Stroke(1.dp.toPx()))
                drawCircle(Color(0x22FFFFFF), size.width / 4, style = Stroke(1.dp.toPx()))
                for (y in 0 until n) for (x in 0 until n) {
                    val v = s.vector[y][x]
                    if (v > 0) drawRect(Color.White.copy(alpha = (0.2f + 0.8f * ln(1f + v) / ln(1f + m)).coerceAtMost(1f)), Offset(x * c, y * c), androidx.compose.ui.geometry.Size(c, c))
                }
            }
        }
    }
    Hint("سکۆپەکان لەسەر فرەیمی ئێستا و دوای ڕەنگ ڕێکخستن هەژمار دەکرێن.")
}

@UnstableApi
@Composable
private fun LayersTab(state: EditorState, ctrl: PreviewController) {
    val p = state.project
    ChipRow {
        DarkPill("چینی نوێ", icon = Icons.Rounded.Add) {
            val clip = state.selectedClip
            val starts = p.clipStarts()
            val (s, e) = if (clip != null) {
                val i = p.clips.indexOfFirst { it.id == clip.id }
                starts[i] to starts[i] + clip.outDurationMs
            } else ctrl.positionMs to (ctrl.positionMs + 3000).coerceAtMost(p.durationMs)
            if (e > s) state.addLayer(AdjustLayer(startMs = s, endMs = e))
        }
        p.layers.forEach { l ->
            Chip("${formatShort(l.startMs)}–${formatShort(l.endMs)}", l.id == state.selectedLayerId) {
                state.clearSelection(); state.selectedLayerId = l.id
            }
        }
    }
    val l = state.selectedLayer
    if (l == null) {
        Hint("چینی ڕێکخستن ڕەنگ و فلتەر تەنها لەسەر بەشێکی کات دادەنێت. چینێک زیاد بکە، پاشان لە بەشی «بنەڕەتی» و «فلتەر» دەستکاری بکە.")
        return
    }
    TimeRangeRow("کات", l.startMs, l.endMs, p.durationMs) { s, e -> state.updateLayer(l.id, true) { it.copy(startMs = s, endMs = e) } }
    ChipRow {
        Chip("فلتەر: ${Filters.byId(l.filterId).name}", false) { state.tool = Tool.Filter }
        ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteLayer(l.id) }
    }
}
