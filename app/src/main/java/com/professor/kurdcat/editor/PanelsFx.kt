package com.professor.kurdcat.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.Easing
import com.professor.kurdcat.data.EffectLayer
import com.professor.kurdcat.data.Keyframe
import com.professor.kurdcat.data.Transform
import com.professor.kurdcat.data.newId
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.Vazir
import kotlin.math.abs
import kotlin.math.hypot

// ------------------------------------------------------------------ Effects

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun EffectsPanel(state: EditorState, ctrl: PreviewController) {
    val sel = state.selectedEffect
    var cat by remember { mutableIntStateOf(0) }
    val p = state.project
    if (sel != null) {
        val def = FxLibrary.byId(sel.fxId)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(def?.name ?: "ئێفێکت", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            ActionChip(Icons.Rounded.ContentCopy, "دووبارە") {
                state.addEffect(sel.copy(id = newId(), startMs = sel.endMs, endMs = (sel.endMs + (sel.endMs - sel.startMs)).coerceAtMost(p.durationMs.coerceAtLeast(sel.endMs + 200))))
            }
            Spacer(Modifier.width(6.dp))
            ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteEffect(sel.id) }
        }
        SettingSlider("بەهێزی", sel.intensity, { v -> state.updateEffect(sel.id, true) { it.copy(intensity = v) } }, range = 0f..1f)
        TimeRangeRow("کات", sel.startMs, sel.endMs, p.durationMs) { s, e -> state.updateEffect(sel.id, true) { it.copy(startMs = s, endMs = e) } }
        Hint("ئێفێکتێکی تر هەڵبژێرە بۆ گۆڕینی ئەم ئێفێکتە.")
    } else {
        Hint("${FxLibrary.all.size} ئێفێکت • دابگرە بۆ زیادکردن لە شوێنی نیشاندەر.")
    }
    ChipRow { FxLibrary.categories.forEachIndexed { i, c -> Chip(c, cat == i) { cat = i } } }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FxLibrary.all.filter { cat == 0 || it.category == FxLibrary.categories[cat] }.forEach { fx ->
            val active = sel?.fxId == fx.id
            Column(
                Modifier
                    .width(66.dp)
                    .clickable {
                        if (sel != null) state.updateEffect(sel.id) { it.copy(fxId = fx.id) }
                        else {
                            val total = p.durationMs.coerceAtLeast(1000)
                            val s = ctrl.positionMs.coerceAtMost(total - 300).coerceAtLeast(0)
                            state.addEffect(EffectLayer(fxId = fx.id, startMs = s, endMs = (s + 3000).coerceAtMost(total)))
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Color(fx.c1), Color(fx.c2))))
                        .then(if (active) Modifier.border(2.5.dp, KC.Navy, RoundedCornerShape(18.dp)) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.height(2.dp))
                Text(fx.name, fontSize = 10.sp, fontFamily = Vazir, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 12.sp)
            }
        }
    }
}

// ------------------------------------------------------------------ Motion / keyframes

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun MotionPanel(state: EditorState, ctrl: PreviewController) {
    val p = state.project
    val clip = state.selectedClip
    if (clip == null) {
        val at = state.clipAt(ctrl.positionMs)
        Hint("کلیپێک هەڵبژێرە بۆ زووم، جووڵە، سووڕاندن و کیفرەیم.")
        if (at != null) Chip("کلیپی ئێستا هەڵبژێرە", false) { state.clearSelection(); state.selectedClipId = p.clips[at.first].id }
        return
    }
    val idx = p.clips.indexOfFirst { it.id == clip.id }
    val start = p.clipStarts()[idx]
    val local = (ctrl.positionMs - start).coerceIn(0, clip.outDurationMs)
    val t = Keyframes.eval(clip, local)
    val atKf = clip.keyframes.firstOrNull { abs(it.tMs - local) < 80 }
    val id = clip.id

    ChipRow {
        ActionChip(Icons.Rounded.Diamond, if (atKf != null) "کیفرەیم ✓" else "کیفرەیم", active = atKf != null) { state.addKeyframe(id, local) }
        if (atKf != null) ActionChip(Icons.Rounded.RemoveCircleOutline, "لابردنی کیفرەیم") {
            state.updateClip(id) { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == atKf.id }) }
        }
        ActionChip(Icons.Rounded.ChevronRight, "پێشوو") {
            clip.keyframes.map { it.tMs }.filter { it < local - 80 }.maxOrNull()?.let { ctrl.seekTo(start + it) }
        }
        ActionChip(Icons.Rounded.ChevronLeft, "دواتر") {
            clip.keyframes.map { it.tMs }.filter { it > local + 80 }.minOrNull()?.let { ctrl.seekTo(start + it) }
        }
        if (clip.keyframes.isNotEmpty() || clip.base != Transform()) {
            ActionChip(Icons.Rounded.ClearAll, "پاککردنەوە", danger = true) { state.updateClip(id) { it.copy(keyframes = emptyList(), base = Transform()) } }
        }
    }
    Hint(if (clip.keyframes.isEmpty()) "بێ کیفرەیم، گۆڕانکارییەکان بۆ هەموو کلیپەکەیە. ◆ دابنێ بۆ ئەنیمەیشن." else "${clip.keyframes.size} کیفرەیم • گۆڕانکاری لە شوێنی نیشاندەر کیفرەیم دروست دەکات.")
    SettingSlider("زووم", t.scale, { v -> state.setTransform(id, local, true) { it.copy(scale = v) } }, range = 0.1f..4f, display = { "${(it * 100).toInt()}%" })
    SettingSlider("ئاسۆیی", t.x, { v -> state.setTransform(id, local, true) { it.copy(x = v) } }, range = -1.5f..1.5f)
    SettingSlider("ستوونی", t.y, { v -> state.setTransform(id, local, true) { it.copy(y = v) } }, range = -1.5f..1.5f)
    SettingSlider("سووڕاندن", t.rotation, { v -> state.setTransform(id, local, true) { it.copy(rotation = v) } }, range = -180f..180f, display = { "${it.toInt()}°" })
    SettingSlider("ڕوونی", t.opacity, { v -> state.setTransform(id, local, true) { it.copy(opacity = v) } }, range = 0f..1f)

    Spacer(Modifier.height(6.dp))
    Text("ئەنیمەیشنی ئامادە", style = MaterialTheme.typography.labelLarge)
    ChipRow {
        val d = clip.outDurationMs
        fun two(a: Transform, b: Transform, e: Easing = Ease.presets[5]) = state.updateClip(id) {
            it.copy(keyframes = listOf(
                Keyframe(tMs = 0, scale = a.scale, x = a.x, y = a.y, rotation = a.rotation, opacity = a.opacity, ease = e),
                Keyframe(tMs = d, scale = b.scale, x = b.x, y = b.y, rotation = b.rotation, opacity = b.opacity, ease = e),
            ))
        }
        Chip("زووم بۆ ژوورەوە", false) { two(Transform(), Transform(scale = 1.3f)) }
        Chip("زووم بۆ دەرەوە", false) { two(Transform(scale = 1.3f), Transform()) }
        Chip("لادان ←", false) { two(Transform(scale = 1.3f, x = 0.15f), Transform(scale = 1.3f, x = -0.15f)) }
        Chip("لادان →", false) { two(Transform(scale = 1.3f, x = -0.15f), Transform(scale = 1.3f, x = 0.15f)) }
        Chip("بەرەو سەرەوە", false) { two(Transform(scale = 1.3f, y = 0.12f), Transform(scale = 1.3f, y = -0.12f)) }
        Chip("سووڕانەوەی نەرم", false) { two(Transform(scale = 1.2f, rotation = -4f), Transform(scale = 1.25f, rotation = 4f)) }
        Chip("دەرکەوتن", false) { two(Transform(opacity = 0f, scale = 1.1f), Transform(), Ease.presets[3]) }
        Chip("ونبوون", false) { two(Transform(), Transform(opacity = 0f, scale = 0.9f), Ease.presets[2]) }
    }

    // graph editor for the segment under the playhead
    val sorted = clip.keyframes.sortedBy { it.tMs }
    val seg = sorted.lastOrNull { it.tMs <= local + 80 }?.takeIf { k -> sorted.indexOf(k) < sorted.size - 1 }
    if (seg != null) {
        Spacer(Modifier.height(8.dp))
        Text("دەستکاری کەرڤی خێرایی (Graph Editor)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Ease.presets.forEach { e ->
                Chip(Ease.label(e.name), seg.ease.name == e.name) {
                    state.updateClip(id) { c -> c.copy(keyframes = c.keyframes.map { if (it.id == seg.id) it.copy(ease = e) else it }) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        GraphEditor(seg.ease) { e ->
            state.updateClip(id, true) { c -> c.copy(keyframes = c.keyframes.map { if (it.id == seg.id) it.copy(ease = e) else it }) }
        }
    }
}

@Composable
private fun GraphEditor(ease: Easing, onChange: (Easing) -> Unit) {
    val cur by rememberUpdatedState(ease)
    val change by rememberUpdatedState(onChange)
    val yMin = -0.6f
    val yMax = 1.6f
    Box(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF141824))
            .pointerInput(Unit) {
                var which = 0
                fun toPt(x: Float, y: Float) = Offset(x * size.width, (1 - (y - yMin) / (yMax - yMin)) * size.height)
                detectDragGestures(
                    onDragStart = { o ->
                        val p1 = toPt(cur.x1, cur.y1)
                        val p2 = toPt(cur.x2, cur.y2)
                        which = if (hypot(o.x - p1.x, o.y - p1.y) < hypot(o.x - p2.x, o.y - p2.y)) 1 else 2
                    },
                ) { c, _ ->
                    c.consume()
                    val x = (c.position.x / size.width).coerceIn(0f, 1f)
                    val y = (yMax - c.position.y / size.height * (yMax - yMin)).coerceIn(yMin, yMax)
                    change(if (which == 1) cur.copy(x1 = x, y1 = y, name = "custom") else cur.copy(x2 = x, y2 = y, name = "custom"))
                }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            fun pt(x: Float, y: Float) = Offset(x * size.width, (1 - (y - yMin) / (yMax - yMin)) * size.height)
            val grid = Color(0x22FFFFFF)
            for (i in 0..4) {
                val x = i / 4f * size.width
                drawLine(grid, Offset(x, 0f), Offset(x, size.height))
            }
            drawLine(Color(0x55FFFFFF), pt(0f, 0f), pt(1f, 0f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            drawLine(Color(0x55FFFFFF), pt(0f, 1f), pt(1f, 1f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            val path = Path()
            for (i in 0..60) {
                val x = i / 60f
                val y = Ease.eval(ease, x)
                val p = pt(x, y)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            val a = pt(0f, 0f)
            val b = pt(1f, 1f)
            val h1 = pt(ease.x1, ease.y1)
            val h2 = pt(ease.x2, ease.y2)
            drawLine(Color(0xFF8E7BF0), a, h1, strokeWidth = 2.dp.toPx())
            drawLine(Color(0xFF8E7BF0), b, h2, strokeWidth = 2.dp.toPx())
            drawPath(path, Color(0xFF7CFFB2), style = Stroke(3.dp.toPx()))
            drawCircle(Color.White, 8.dp.toPx(), h1)
            drawCircle(Color.White, 8.dp.toPx(), h2)
            drawCircle(KC.Purple, 5.dp.toPx(), h1)
            drawCircle(KC.Purple, 5.dp.toPx(), h2)
            drawCircle(Color.White, 4.dp.toPx(), a)
            drawCircle(Color.White, 4.dp.toPx(), b)
        }
        Text(
            "کات ←", color = Color(0x88FFFFFF), fontSize = 10.sp, fontFamily = Vazir,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        )
        Text(
            "بەها", color = Color(0x88FFFFFF), fontSize = 10.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
    }
}
