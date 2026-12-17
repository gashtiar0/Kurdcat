package com.professor.kurdcat.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.AudioKind
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Thumbs
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.SoftPill
import com.professor.kurdcat.ui.Vazir
import kotlin.math.ceil
import kotlin.math.roundToInt

private val THUMB_W = 36.dp
private val CLIP_H = 48.dp

@Composable
fun Thumb(uri: String, isImage: Boolean, timeMs: Long, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, uri, timeMs) {
        value = Thumbs.get(ctx, uri, isImage, timeMs)
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier.background(Color(0xFFD7DAE4)))
    }
}

/** Greedy lane assignment so overlapping items stack. */
private fun <T> lanes(items: List<T>, start: (T) -> Long, end: (T) -> Long): List<List<T>> {
    val out = ArrayList<MutableList<T>>()
    val ends = ArrayList<Long>()
    for (it in items.sortedBy(start)) {
        val i = ends.indexOfFirst { e -> e <= start(it) }
        if (i < 0) { out += mutableListOf(it); ends += end(it) } else { out[i] += it; ends[i] = end(it) }
    }
    return out
}

@UnstableApi
@Composable
fun TimelineCard(
    state: EditorState,
    ctrl: PreviewController,
    onAddClip: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val project = state.project
    Column(modifier.padding(top = if (compact) 4.dp else 10.dp)) {
        if (!compact) Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("هێڵی کات", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            TimePill(ctrl, project.durationMs)
            Spacer(Modifier.weight(1f))
            RoundIconButton(Icons.AutoMirrored.Rounded.Undo, size = 32.dp, enabled = state.canUndo) { state.undo() }
            RoundIconButton(Icons.AutoMirrored.Rounded.Redo, size = 32.dp, enabled = state.canRedo) { state.redo() }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column {
                Tracks(state, ctrl, onAddClip, if (compact) 84.dp else 168.dp)
                if (!compact) Transport(state, ctrl, onAddClip)
            }
        }
    }
}

@UnstableApi
@Composable
private fun Tracks(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit, height: Dp) {
    val project = state.project
    val density = LocalDensity.current
    var zoom by remember { mutableFloatStateOf(1f) }
    val dpPerSec = 50.dp * zoom
    val pxPerMs = with(density) { dpPerSec.toPx() } / 1000f
    val scroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val dragged by scroll.interactionSource.collectIsDraggedAsState()
    var userScroll by remember { mutableStateOf(false) }

    LaunchedEffect(dragged) {
        if (dragged) {
            userScroll = true
            ctrl.pause()
        }
    }
    LaunchedEffect(scroll.isScrollInProgress) {
        if (!scroll.isScrollInProgress) userScroll = false
    }
    LaunchedEffect(pxPerMs) {
        snapshotFlow { ctrl.positionMs }.collect { pos ->
            if (!userScroll) scroll.scrollTo((pos * pxPerMs).roundToInt())
        }
    }
    LaunchedEffect(pxPerMs) {
        snapshotFlow { scroll.value }.collect { v ->
            if (userScroll) ctrl.seekTo((v / pxPerMs).toLong())
        }
    }

    val totalMs = project.durationMs
    fun msToDp(ms: Long): Dp = with(density) { (ms * pxPerMs).toDp() }
    val totalDp = msToDp(totalMs)
    val starts = project.clipStarts()

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            zoom = (zoom * ev.calculateZoom()).coerceIn(0.2f, 8f)
                            ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
    ) {
        val half = maxWidth / 2
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(vScroll)
        ) {
            Column(
                Modifier
                    .horizontalScroll(scroll)
                    .padding(start = half, end = half, bottom = 8.dp)
            ) {
                Ruler(totalMs, dpPerSec, totalDp)
                Spacer(Modifier.height(4.dp))
                // ---- clips
                Box {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        project.clips.forEachIndexed { i, c ->
                            ClipBox(
                                clip = c,
                                width = msToDp(c.outDurationMs),
                                dpPerSec = dpPerSec,
                                selected = c.id == state.selectedClipId,
                                onClick = {
                                    val wasSel = state.selectedClipId == c.id
                                    state.clearSelection()
                                    if (!wasSel) {
                                        state.selectedClipId = c.id
                                        if (state.tool == null) state.tool = Tool.Edit
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(CLIP_H - 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .border(1.dp, KC.Line, RoundedCornerShape(12.dp))
                                .clickable { onAddClip() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, null, tint = KC.Ink) }
                    }
                    // transition buttons between clips
                    project.clips.forEachIndexed { i, c ->
                        if (i > 0) {
                            val x = msToDp(starts[i]) - 11.dp
                            Box(
                                Modifier
                                    .absoluteOffset(x = x, y = (CLIP_H - 22.dp) / 2)
                                    .size(22.dp)
                                    .shadow(2.dp, RoundedCornerShape(7.dp))
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (c.transitionIn != "none") KC.Purple else Color.White)
                                    .clickable {
                                        state.clearSelection()
                                        state.selectedClipId = c.id
                                        state.tool = Tool.Transition
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.SwapHoriz, null,
                                    tint = if (c.transitionIn != "none") Color.White else KC.Ink,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                // keyframes of the selected clip
                Box(
                    Modifier
                        .width(totalDp)
                        .height(10.dp)
                ) {
                    val sel = state.selectedClip
                    val si = project.clips.indexOfFirst { it.id == sel?.id }
                    if (sel != null && si >= 0) {
                        sel.keyframes.forEach { k ->
                            Box(
                                Modifier
                                    .absoluteOffset(x = msToDp(starts[si] + k.tMs) - 4.dp, y = 1.dp)
                                    .size(8.dp)
                                    .rotate(45f)
                                    .background(KC.Sun)
                                    .clickable { ctrl.seekTo(starts[si] + k.tMs) }
                            )
                        }
                    } else {
                        Canvas(Modifier.fillMaxSize()) {
                            var x = 0f
                            val step = 7.dp.toPx()
                            while (x < size.width) {
                                drawCircle(KC.Muted.copy(alpha = 0.5f), 1.2.dp.toPx(), Offset(x, size.height / 2))
                                x += step
                            }
                        }
                    }
                }
                // ---- adjustment layers + effects
                lanes(project.layers, { it.startMs }, { it.endMs }).forEach { lane ->
                    LaneBox(totalDp) {
                        lane.forEach { l ->
                            TrackPill(
                                startMs = l.startMs, endMs = l.endMs, pxPerMs = pxPerMs,
                                brush = Brush.horizontalGradient(listOf(Color(0xFF2FB36B), Color(0xFF9BE15D))),
                                label = "ڕێکخستن", icon = Icons.Rounded.Tune,
                                selected = l.id == state.selectedLayerId,
                                onClick = { state.clearSelection(); state.selectedLayerId = l.id; state.tool = Tool.Color },
                                onMove = { d -> state.updateLayer(l.id, true) { it.copy(startMs = (it.startMs + d).coerceAtLeast(0), endMs = (it.endMs + d).coerceAtLeast(200)) } },
                                onTrimStart = { d -> state.updateLayer(l.id, true) { it.copy(startMs = (it.startMs + d).coerceIn(0, it.endMs - 200)) } },
                                onTrimEnd = { d -> state.updateLayer(l.id, true) { it.copy(endMs = (it.endMs + d).coerceAtLeast(it.startMs + 200)) } },
                            )
                        }
                    }
                }
                lanes(project.effects, { it.startMs }, { it.endMs }).forEach { lane ->
                    LaneBox(totalDp) {
                        lane.forEach { e ->
                            val def = FxLibrary.byId(e.fxId)
                            TrackPill(
                                startMs = e.startMs, endMs = e.endMs, pxPerMs = pxPerMs,
                                brush = Brush.horizontalGradient(listOf(Color(def?.c1 ?: 0xFFFF9800), Color(def?.c2 ?: 0xFFFFC107))),
                                label = def?.name ?: "ئێفێکت", icon = Icons.Rounded.AutoAwesome,
                                selected = e.id == state.selectedEffectId,
                                onClick = { state.clearSelection(); state.selectedEffectId = e.id; state.tool = Tool.Effects },
                                onMove = { d -> state.updateEffect(e.id, true) { it.copy(startMs = (it.startMs + d).coerceAtLeast(0), endMs = (it.endMs + d).coerceAtLeast(200)) } },
                                onTrimStart = { d -> state.updateEffect(e.id, true) { it.copy(startMs = (it.startMs + d).coerceIn(0, it.endMs - 200)) } },
                                onTrimEnd = { d -> state.updateEffect(e.id, true) { it.copy(endMs = (it.endMs + d).coerceAtLeast(it.startMs + 200)) } },
                            )
                        }
                    }
                }
                // ---- texts / stickers / pictures
                lanes(project.texts, { it.startMs }, { it.endMs }).forEach { lane ->
                    LaneBox(totalDp) {
                        lane.forEach { t ->
                            val (icon, brush) = when {
                                t.imageUri != null -> Icons.Rounded.Image to Brush.horizontalGradient(listOf(Color(0xFF00B4DB), Color(0xFF83E0F5)))
                                t.isSticker -> Icons.Rounded.EmojiEmotions to Brush.horizontalGradient(listOf(Color(0xFFF6B92B), Color(0xFFFFE082)))
                                else -> Icons.Rounded.TextFields to KC.textBrush
                            }
                            TrackPill(
                                startMs = t.startMs, endMs = t.endMs, pxPerMs = pxPerMs, brush = brush,
                                label = if (t.imageUri != null) "وێنە" else t.text, icon = icon,
                                selected = t.id == state.selectedTextId,
                                onClick = {
                                    state.clearSelection(); state.selectedTextId = t.id
                                    state.tool = when { t.imageUri != null -> Tool.Overlay; t.isSticker -> Tool.Sticker; else -> Tool.Text }
                                },
                                onMove = { d -> state.updateText(t.id, true) { it.copy(startMs = (it.startMs + d).coerceAtLeast(0), endMs = (it.endMs + d).coerceAtLeast(200)) } },
                                onTrimStart = { d -> state.updateText(t.id, true) { it.copy(startMs = (it.startMs + d).coerceIn(0, it.endMs - 200)) } },
                                onTrimEnd = { d -> state.updateText(t.id, true) { it.copy(endMs = (it.endMs + d).coerceAtLeast(it.startMs + 200)) } },
                            )
                        }
                    }
                }
                // ---- audio
                if (project.audios.isEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(50))
                            .background(KC.Navy)
                            .clickable { state.clearSelection(); state.tool = Tool.Audio }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("زیادکردنی دەنگ", color = Color.White, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold)
                    }
                }
                lanes(project.audios, { it.startMs }, { it.startMs + it.lengthMs }).forEach { lane ->
                    LaneBox(totalDp, 30.dp) {
                        lane.forEach { a ->
                            val (icon, brush) = when (a.kind) {
                                AudioKind.SFX -> Icons.Rounded.GraphicEq to Brush.horizontalGradient(listOf(Color(0xFFE59CF2), Color(0xFFFFB3D9)))
                                AudioKind.VOICE -> Icons.Rounded.Mic to Brush.horizontalGradient(listOf(Color(0xFF5B6CF0), Color(0xFF9FB0FF)))
                                AudioKind.EXTRACTED -> Icons.Rounded.MusicNote to Brush.horizontalGradient(listOf(Color(0xFF26A69A), Color(0xFF80CBC4)))
                                else -> Icons.Rounded.MusicNote to KC.audioBrush
                            }
                            TrackPill(
                                startMs = a.startMs, endMs = a.startMs + a.lengthMs, pxPerMs = pxPerMs, brush = brush,
                                label = a.name, icon = icon, selected = a.id == state.selectedAudioId, wave = true, height = 28.dp,
                                onClick = { state.clearSelection(); state.selectedAudioId = a.id; state.tool = Tool.Audio },
                                onMove = { d -> state.updateAudio(a.id, true) { it.copy(startMs = (it.startMs + d).coerceAtLeast(0)) } },
                                onTrimStart = { d ->
                                    state.updateAudio(a.id, true) {
                                        val nd = d.coerceIn(-it.trimStartMs, it.lengthMs - 200).coerceAtLeast(-it.startMs)
                                        it.copy(startMs = it.startMs + nd, trimStartMs = it.trimStartMs + nd, lengthMs = it.lengthMs - nd)
                                    }
                                },
                                onTrimEnd = { d ->
                                    state.updateAudio(a.id, true) {
                                        val max = if (it.loop) Long.MAX_VALUE else it.sourceMs - it.trimStartMs
                                        it.copy(lengthMs = (it.lengthMs + d).coerceIn(200, max))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        // Playhead
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(2.dp)
                .fillMaxHeight()
                .padding(top = 8.dp)
                .background(KC.Navy)
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.5.dp, KC.Navy, CircleShape)
        )
    }
}

@Composable
private fun LaneBox(totalDp: Dp, height: Dp = 26.dp, content: @Composable () -> Unit) {
    Box(
        Modifier
            .padding(top = 3.dp)
            .width(totalDp.coerceAtLeast(10.dp))
            .height(height)
    ) { content() }
}

@Composable
private fun TrackPill(
    startMs: Long,
    endMs: Long,
    pxPerMs: Float,
    brush: Brush,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    onMove: (Long) -> Unit,
    onTrimStart: (Long) -> Unit,
    onTrimEnd: (Long) -> Unit,
    wave: Boolean = false,
    height: Dp = 24.dp,
) {
    val density = LocalDensity.current
    val x = with(density) { (startMs * pxPerMs).toDp() }
    val w = with(density) { ((endMs - startMs).coerceAtLeast(1) * pxPerMs).toDp() }.coerceAtLeast(16.dp)
    val move by rememberUpdatedState(onMove)
    val ts by rememberUpdatedState(onTrimStart)
    val te by rememberUpdatedState(onTrimEnd)
    val ppm by rememberUpdatedState(pxPerMs)
    Box(
        Modifier
            .absoluteOffset(x = x)
            .width(w)
            .height(height)
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(50))
                .background(brush)
                .then(if (selected) Modifier.border(2.dp, KC.Navy, RoundedCornerShape(50)) else Modifier)
                .clickable { onClick() }
                .then(
                    if (selected) Modifier.pointerInput(Unit) {
                        var acc = 0f
                        detectHorizontalDragGestures(onDragStart = { acc = 0f }) { change, dx ->
                            change.consume()
                            acc += dx
                            val ms = (acc / ppm).toLong()
                            if (ms != 0L) { move(ms); acc -= ms * ppm }
                        }
                    } else Modifier
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = Color.White, fontSize = 10.sp, fontFamily = Vazir, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            if (wave) {
                Spacer(Modifier.width(4.dp))
                Canvas(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 6.dp)
                ) {
                    val bar = 2.dp.toPx()
                    val gap = 2.5.dp.toPx()
                    var xx = 0f
                    var i = label.length
                    while (xx < size.width) {
                        val hh = size.height * (0.25f + 0.75f * waveform(i))
                        drawRoundRect(Color.White.copy(alpha = 0.8f), Offset(xx, (size.height - hh) / 2), Size(bar, hh), CornerRadius(bar, bar))
                        xx += bar + gap
                        i++
                    }
                }
            }
        }
        if (selected) {
            Handle(Modifier.align(Alignment.CenterStart)) { dx -> ts((dx / ppm).toLong()) }
            Handle(Modifier.align(Alignment.CenterEnd)) { dx -> te((dx / ppm).toLong()) }
        }
    }
}

@Composable
private fun Handle(modifier: Modifier, onDrag: (Float) -> Unit) {
    val d by rememberUpdatedState(onDrag)
    Box(
        modifier
            .width(12.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(KC.Navy)
            .pointerInput(Unit) {
                var acc = 0f
                detectHorizontalDragGestures(onDragStart = { acc = 0f }) { change, dx ->
                    change.consume()
                    d(dx)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(2.dp, 10.dp)
                .background(Color.White)
        )
    }
}

@Composable
private fun Ruler(totalMs: Long, dpPerSec: Dp, totalDp: Dp) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 9.sp, color = KC.Muted, fontWeight = FontWeight.Medium)
    Canvas(
        Modifier
            .width(totalDp + 40.dp)
            .height(20.dp)
    ) {
        val pxPerSec = dpPerSec.toPx()
        val labelEvery = when {
            pxPerSec > 90 -> 1
            pxPerSec > 40 -> 2
            pxPerSec > 18 -> 5
            pxPerSec > 8 -> 10
            else -> 30
        }
        val totalSec = (totalMs / 1000).toInt() + 2
        val baseY = size.height - 2.dp.toPx()
        drawLine(KC.Line, Offset(0f, baseY), Offset(totalMs / 1000f * pxPerSec, baseY), 1.dp.toPx())
        for (s in 0..totalSec) {
            val x = s * pxPerSec
            if (s % labelEvery == 0) {
                drawLine(KC.Muted, Offset(x, baseY - 6.dp.toPx()), Offset(x, baseY), 1.dp.toPx())
                val m = measurer.measure(formatShort(s * 1000L), style)
                drawText(m, topLeft = Offset(x - m.size.width / 2f, 0f))
            } else if (pxPerSec > 12) {
                drawLine(KC.Line, Offset(x, baseY - 3.dp.toPx()), Offset(x, baseY), 1.dp.toPx())
            }
        }
    }
}

@Composable
private fun ClipBox(clip: Clip, width: Dp, dpPerSec: Dp, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .width(width)
            .height(CLIP_H)
            .padding(horizontal = 1.dp)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable { onClick() }
        ) {
            val count = ceil(width / THUMB_W).toInt().coerceIn(1, 60)
            val msPerThumb = (THUMB_W.value / dpPerSec.value * 1000f * clip.speed).toLong()
            Row(Modifier.fillMaxSize()) {
                for (i in 0 until count) {
                    Thumb(
                        clip.uri, clip.isImage, clip.startMs + i * msPerThumb,
                        Modifier
                            .width(THUMB_W)
                            .fillMaxHeight()
                    )
                }
            }
            if (selected) Box(Modifier.fillMaxSize().border(2.5.dp, KC.Navy, shape))
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (clip.isImage) MiniTag("", Icons.Rounded.Image)
                if (clip.speed != 1f) MiniTag("${trimFloat(clip.speed)}x")
                if (clip.keyframes.isNotEmpty()) MiniTag("◆${clip.keyframes.size}")
                if (clip.volume == 0f) MiniTag("🔇")
            }
        }
    }
}

@Composable
private fun MiniTag(text: String, icon: ImageVector? = null) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xAA1B2232))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(11.dp))
        if (text.isNotEmpty()) Text(text, color = Color.White, fontSize = 9.sp)
    }
}

private fun waveform(i: Int): Float {
    val v = kotlin.math.sin(i * 0.9) * 0.5 + kotlin.math.sin(i * 2.3) * 0.3 + kotlin.math.sin(i * 0.31) * 0.2
    return ((v + 1) / 2).toFloat().coerceIn(0f, 1f)
}

fun trimFloat(f: Float): String {
    val r = (f * 100).roundToInt() / 100f
    return if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
}

@UnstableApi
@Composable
private fun Transport(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE9EBF1))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(Icons.Rounded.ContentCut, size = 36.dp, tint = KC.Muted) {
            ctrl.pause()
            state.splitAt(ctrl.positionMs)
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Rounded.SkipPrevious, size = 38.dp, tint = KC.Muted) {
            val starts = state.project.clipStarts()
            ctrl.seekTo(starts.lastOrNull { it < ctrl.positionMs - 300 } ?: 0L)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(40.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
                .clickable { ctrl.togglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (ctrl.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = KC.Ink, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(8.dp))
        RoundIconButton(Icons.Rounded.SkipNext, size = 38.dp, tint = KC.Muted) {
            val starts = state.project.clipStarts()
            ctrl.seekTo(starts.firstOrNull { it > ctrl.positionMs + 50 } ?: state.project.durationMs)
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Rounded.Add, size = 34.dp, bg = KC.Navy, tint = Color.White) { onAddClip() }
    }
}

@UnstableApi
@Composable
private fun TimePill(ctrl: PreviewController, total: Long) {
    SoftPill("\u2066${formatShort(ctrl.positionMs)} / ${formatShort(total)}\u2069")
}
