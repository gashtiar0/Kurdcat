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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextFields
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Thumbs
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.SoftPill
import com.professor.kurdcat.ui.Vazir
import kotlin.math.ceil
import kotlin.math.roundToInt

private val THUMB_W = 38.dp
private val CLIP_H = 50.dp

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

@UnstableApi
@Composable
fun TimelineCard(
    state: EditorState,
    ctrl: PreviewController,
    onAddClip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val project = state.project
    Column(modifier.padding(top = 12.dp)) {
        // Header: title, time pill, undo / redo
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("هێڵی کات", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            SoftPill("${formatShort(ctrl.positionMs)} / ${formatShort(project.durationMs)}")
            Spacer(Modifier.weight(1f))
            RoundIconButton(Icons.AutoMirrored.Rounded.Undo, size = 34.dp, enabled = state.canUndo) { state.undo() }
            RoundIconButton(Icons.AutoMirrored.Rounded.Redo, size = 34.dp, enabled = state.canRedo) { state.redo() }
        }
        Spacer(Modifier.height(4.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column {
                Tracks(state, ctrl, onAddClip)
                Transport(state, ctrl, onAddClip)
            }
        }
    }
}

@UnstableApi
@Composable
private fun Tracks(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit) {
    val project = state.project
    val density = LocalDensity.current
    var zoom by remember { mutableFloatStateOf(1f) }
    val dpPerSec = 52.dp * zoom
    val pxPerMs = with(density) { dpPerSec.toPx() } / 1000f
    val scroll = rememberScrollState()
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
    LaunchedEffect(ctrl.positionMs, pxPerMs) {
        if (!userScroll) scroll.scrollTo((ctrl.positionMs * pxPerMs).roundToInt())
    }
    LaunchedEffect(pxPerMs) {
        snapshotFlow { scroll.value }.collect { v ->
            if (userScroll) ctrl.seekTo((v / pxPerMs).toLong())
        }
    }

    val totalMs = project.durationMs
    fun msToDp(ms: Long): Dp = with(density) { (ms * pxPerMs).toDp() }
    val totalDp = msToDp(totalMs)

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(148.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            val z = ev.calculateZoom()
                            zoom = (zoom * z).coerceIn(0.25f, 6f)
                            ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
    ) {
        val half = maxWidth / 2
        Column(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scroll)
                .padding(horizontal = half)
        ) {
            Ruler(totalMs, dpPerSec, totalDp)
            Spacer(Modifier.height(4.dp))
            // Video clips row
            Row(verticalAlignment = Alignment.CenterVertically) {
                project.clips.forEach { c ->
                    ClipBox(
                        clip = c,
                        width = msToDp(c.outDurationMs),
                        dpPerSec = dpPerSec,
                        selected = c.id == state.selectedClipId,
                        onClick = {
                            state.selectedClipId = if (state.selectedClipId == c.id) null else c.id
                            state.selectedTextId = null
                            if (state.selectedClipId != null && state.tool == null) state.tool = Tool.Edit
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
            // dotted keyframe line like the reference
            Canvas(
                Modifier
                    .width(totalDp)
                    .height(8.dp)
            ) {
                var x = 0f
                val step = 7.dp.toPx()
                while (x < size.width) {
                    drawCircle(KC.Muted.copy(alpha = 0.6f), 1.3.dp.toPx(), Offset(x, size.height / 2))
                    x += step
                }
            }
            // Text / sticker track
            Box(
                Modifier
                    .width(totalDp)
                    .height(24.dp)
            ) {
                project.texts.forEach { t ->
                    val start = t.startMs.coerceAtMost(totalMs)
                    val end = t.endMs.coerceAtMost(totalMs)
                    if (end > start) {
                        val sel = t.id == state.selectedTextId
                        Row(
                            Modifier
                                .absoluteOffset(x = msToDp(start))
                                .width(msToDp(end - start))
                                .height(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(KC.textBrush)
                                .then(if (sel) Modifier.border(2.dp, KC.Navy, RoundedCornerShape(50)) else Modifier)
                                .clickable {
                                    state.selectedTextId = t.id
                                    state.selectedClipId = null
                                    state.tool = if (t.text.isEmoji()) Tool.Sticker else Tool.Text
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.TextFields, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t.text, color = Color.White, fontSize = 10.sp, fontFamily = Vazir, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            // Music track
            AudioTrack(state, totalDp)
        }
        // Playhead
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(2.dp)
                .fillMaxHeight()
                .padding(top = 10.dp)
                .background(KC.Navy)
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = 4.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.5.dp, KC.Navy, CircleShape)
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
            .height(22.dp)
    ) {
        val pxPerSec = dpPerSec.toPx()
        // label every n seconds depending on zoom
        val labelEvery = when {
            pxPerSec > 90 -> 1
            pxPerSec > 40 -> 2
            pxPerSec > 18 -> 5
            else -> 10
        }
        val totalSec = (totalMs / 1000).toInt() + 2
        val baseY = size.height - 2.dp.toPx()
        drawLine(KC.Line, Offset(0f, baseY), Offset(totalMs / 1000f * pxPerSec, baseY), 1.dp.toPx())
        for (s in 0..totalSec) {
            val x = s * pxPerSec
            if (s % labelEvery == 0) {
                drawLine(KC.Muted, Offset(x, baseY - 6.dp.toPx()), Offset(x, baseY), 1.dp.toPx())
                val label = formatShort(s * 1000L)
                val m = measurer.measure(label, style)
                drawText(m, topLeft = Offset(x - m.size.width / 2f, 0f))
            } else {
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
                .then(if (selected) Modifier.border(2.5.dp, KC.Navy, shape) else Modifier)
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
                if (clip.isImage) MiniTag(icon = true, text = "")
                if (clip.speed != 1f) MiniTag(text = "${trimFloat(clip.speed)}x")
            }
        }
        if (selected) {
            Handle(Icons.Rounded.ChevronLeft, Modifier.align(Alignment.CenterStart).offset(x = (-8).dp))
            Handle(Icons.Rounded.ChevronRight, Modifier.align(Alignment.CenterEnd).offset(x = 8.dp))
        }
    }
}

@Composable
private fun MiniTag(text: String, icon: Boolean = false) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xAA1B2232))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon) Icon(Icons.Rounded.Image, null, tint = Color.White, modifier = Modifier.size(11.dp))
        if (text.isNotEmpty()) Text(text, color = Color.White, fontSize = 9.sp)
    }
}

@Composable
private fun Handle(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Box(
        modifier
            .size(22.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(KC.Navy),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun AudioTrack(state: EditorState, totalDp: Dp) {
    val music = state.project.music
    if (music != null) {
        Row(
            Modifier
                .width(totalDp.coerceAtLeast(120.dp))
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(KC.audioBrush)
                .clickable { state.tool = Tool.Audio },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .padding(3.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            Text(
                music.name, color = Color.White, fontSize = 10.sp, fontFamily = Vazir, maxLines = 1,
                modifier = Modifier.width(90.dp)
            )
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp, horizontal = 6.dp)
            ) {
                val bar = 2.dp.toPx()
                val gap = 2.5.dp.toPx()
                var x = 0f
                var i = 0
                while (x < size.width) {
                    val h = size.height * (0.25f + 0.75f * waveform(i + music.name.length))
                    drawRoundRect(
                        Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(x, (size.height - h) / 2),
                        size = Size(bar, h),
                        cornerRadius = CornerRadius(bar, bar),
                    )
                    x += bar + gap
                    i++
                }
            }
        }
    } else {
        Row(
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(KC.Navy)
                .clickable { state.tool = Tool.Audio }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("زیادکردنی مۆسیقا", color = Color.White, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Bold)
        }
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

fun String.isEmoji(): Boolean = isNotEmpty() && all { !it.isLetterOrDigit() && !it.isWhitespace() }

@UnstableApi
@Composable
private fun Transport(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(48.dp)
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
            val prev = starts.lastOrNull { it < ctrl.positionMs - 300 } ?: 0L
            ctrl.seekTo(prev)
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
            Icon(
                if (ctrl.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null, tint = KC.Ink, modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        RoundIconButton(Icons.Rounded.SkipNext, size = 38.dp, tint = KC.Muted) {
            val starts = state.project.clipStarts()
            val next = starts.firstOrNull { it > ctrl.positionMs + 50 } ?: state.project.durationMs
            ctrl.seekTo(next)
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Rounded.Add, size = 34.dp, bg = KC.Navy, tint = Color.White) { onAddClip() }
    }
}
