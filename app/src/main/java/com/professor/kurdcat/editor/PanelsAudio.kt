package com.professor.kurdcat.editor

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.AudioKind
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.data.newId
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.SettingSlider
import com.professor.kurdcat.ui.Vazir
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun AudioPanel(state: EditorState, ctrl: PreviewController, onPickAudio: () -> Unit, onRecordPermission: () -> Boolean) {
    val ctx = LocalContext.current
    val sel = state.selectedAudio
    var tab by remember { mutableStateOf(if (sel != null) -1 else 0) }
    if (sel != null && tab != -1) {
        LaunchedEffect(sel.id) { tab = -1 }
    }
    val lib = remember { AudioLibrary.get(ctx) }
    val preview = remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { preview.value?.release() } }

    fun play(file: String) {
        preview.value?.release()
        preview.value = null
        if (playing == file) { playing = null; return }
        runCatching {
            val afd = ctx.assets.openFd(file)
            val mp = MediaPlayer()
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.prepare()
            mp.setOnCompletionListener { playing = null }
            mp.start()
            preview.value = mp
            playing = file
        }
    }

    ChipRow {
        if (sel != null) Chip("دەستکاری", tab == -1) { tab = -1 }
        Chip("مۆسیقا", tab == 0) { tab = 0 }
        Chip("ساوند ئێفێکت", tab == 1) { tab = 1 }
        Chip("تۆمارکردن", tab == 2) { tab = 2 }
        Chip("فایلی خۆم", tab == 3) { tab = 3 }
    }
    Spacer(Modifier.height(8.dp))
    val total = state.project.durationMs.coerceAtLeast(1000)
    when (tab) {
        -1 -> if (sel != null) AudioEditor(state, ctrl, sel) else Hint("دەنگێک هەڵبژێرە")
        0 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lib.music.forEach { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(KC.CardSoft)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(KC.audioBrush)
                            .clickable { play(m.file) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (playing == m.file) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, tint = Color.White) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleSmall)
                        Text("${m.mood} • ${formatShort(m.ms)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(KC.Navy)
                            .clickable {
                                val start = if (state.project.audios.none { it.kind == AudioKind.MUSIC }) 0L else ctrl.positionMs
                                state.addAudio(
                                    AudioItem(
                                        uri = AudioLibrary.uri(m), name = m.name, kind = AudioKind.MUSIC, startMs = start,
                                        lengthMs = (total - start).coerceAtLeast(1000), sourceMs = m.ms, loop = true,
                                        volume = 0.8f, fadeOutMs = 1500,
                                    )
                                )
                                preview.value?.release(); preview.value = null; playing = null
                                tab = -1
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
        }
        1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lib.sfx.forEach { s ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(KC.CardSoft)
                        .padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE59CF2))
                            .clickable { play(s.file) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        s.name, fontSize = 12.sp, fontFamily = Vazir, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable {
                            state.addAudio(
                                AudioItem(
                                    uri = AudioLibrary.uri(s), name = s.name, kind = AudioKind.SFX, startMs = ctrl.positionMs,
                                    lengthMs = s.ms, sourceMs = s.ms,
                                )
                            )
                            Toast.makeText(ctx, "«${s.name}» زیادکرا", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
            Hint("لەسەر ناوەکە دابگرە بۆ زیادکردن لە شوێنی نیشاندەر. ▶ بۆ گوێگرتن.")
        }
        2 -> Recorder(state, ctrl, onRecordPermission)
        3 -> {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(KC.CardSoft)
                    .clickable { onPickAudio() }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FolderOpen, null)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("هەڵبژاردنی فایل", style = MaterialTheme.typography.titleSmall)
                    Text("MP3، M4A، WAV یان ڤیدیۆ (دەنگەکەی وەردەگیرێت)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun AudioEditor(state: EditorState, ctrl: PreviewController, a: AudioItem) {
    ChipRow {
        ActionChip(Icons.Rounded.ContentCut, "لەتکردن") {
            val cut = ctrl.positionMs - a.startMs
            if (cut in 200 until a.lengthMs - 200) {
                state.updateAudio(a.id) { it.copy(lengthMs = cut) }
                state.addAudio(a.copy(id = newId(), startMs = a.startMs + cut, trimStartMs = a.trimStartMs + cut, lengthMs = a.lengthMs - cut))
            }
        }
        ActionChip(Icons.Rounded.MyLocation, "بۆ نیشاندەر") { state.updateAudio(a.id) { it.copy(startMs = ctrl.positionMs) } }
        ActionChip(Icons.Rounded.Repeat, "دووبارەبوونەوە", active = a.loop) {
            state.updateAudio(a.id) { it.copy(loop = !it.loop, lengthMs = if (!it.loop) it.lengthMs else it.lengthMs.coerceAtMost(it.sourceMs - it.trimStartMs)) }
        }
        ActionChip(Icons.Rounded.ContentCopy, "دووبارە") { state.addAudio(a.copy(id = newId(), startMs = a.startMs + a.lengthMs)) }
        ActionChip(Icons.Rounded.Delete, "سڕینەوە", danger = true) { state.deleteAudio(a.id) }
    }
    Spacer(Modifier.height(6.dp))
    Text(a.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    SettingSlider("دەنگ", a.volume, { v -> state.updateAudio(a.id, true) { it.copy(volume = v) } }, range = 0f..2f)
    SettingSlider("fade دەستپێک", a.fadeInMs / 1000f, { v -> state.updateAudio(a.id, true) { it.copy(fadeInMs = (v * 1000).toLong()) } }, range = 0f..5f, display = { String.format(java.util.Locale.US, "%.1fs", it) })
    SettingSlider("fade کۆتایی", a.fadeOutMs / 1000f, { v -> state.updateAudio(a.id, true) { it.copy(fadeOutMs = (v * 1000).toLong()) } }, range = 0f..5f, display = { String.format(java.util.Locale.US, "%.1fs", it) })
    Spacer(Modifier.height(4.dp))
    Text("ئیکوالایزەر (EQ)", style = MaterialTheme.typography.labelLarge)
    val db = { v: Float -> String.format(java.util.Locale.US, "%+.0fdB", v) }
    SettingSlider("باس", a.eqLow, { v -> state.updateAudio(a.id, true) { it.copy(eqLow = v) } }, range = -12f..12f, display = db)
    SettingSlider("ناوەڕاست", a.eqMid, { v -> state.updateAudio(a.id, true) { it.copy(eqMid = v) } }, range = -12f..12f, display = db)
    SettingSlider("تریبڵ", a.eqHigh, { v -> state.updateAudio(a.id, true) { it.copy(eqHigh = v) } }, range = -12f..12f, display = db)
    ChipRow {
        listOf(
            "بنەڕەت" to Triple(0f, 0f, 0f), "دەنگی ڕوون" to Triple(-3f, 3f, 4f), "باسی بەهێز" to Triple(8f, 0f, -1f),
            "ڕادیۆ" to Triple(-10f, 6f, -6f), "گەرم" to Triple(4f, 1f, -3f), "پۆدکاست" to Triple(-2f, 4f, 2f),
        ).forEach { (n, v) ->
            Chip(n, a.eqLow == v.first && a.eqMid == v.second && a.eqHigh == v.third) {
                state.updateAudio(a.id) { it.copy(eqLow = v.first, eqMid = v.second, eqHigh = v.third) }
            }
        }
    }
    SettingSlider("کۆمپرێسەر", a.compressor, { v -> state.updateAudio(a.id, true) { it.copy(compressor = v) } }, range = 0f..1f)
    SettingSlider("کەمکردنی ژاوەژاو", a.denoise, { v -> state.updateAudio(a.id, true) { it.copy(denoise = v) } }, range = 0f..1f)
}

@UnstableApi
@Composable
private fun Recorder(state: EditorState, ctrl: PreviewController, onRecordPermission: () -> Boolean) {
    val ctx = LocalContext.current
    var rec by remember { mutableStateOf<VoiceRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var startPos by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    val r = rec
    LaunchedEffect(r) {
        while (r != null) {
            elapsed = System.currentTimeMillis() - r.startedAt
            level = r.level
            delay(80)
        }
    }
    DisposableEffect(Unit) { onDispose { rec?.stop() } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp + (level * 24).dp)
                .clip(CircleShape)
                .background(if (r != null) KC.Red else KC.Navy)
                .clickable {
                    if (r == null) {
                        if (!onRecordPermission()) return@clickable
                        val dir = File(ctx.filesDir, "voice").apply { mkdirs() }
                        val f = File(dir, "voice_${System.currentTimeMillis()}.wav")
                        val vr = VoiceRecorder(f)
                        if (vr.start()) {
                            file = f
                            startPos = ctrl.positionMs
                            rec = vr
                            if (!ctrl.isPlaying) ctrl.togglePlay()
                        } else {
                            Toast.makeText(ctx, "مایکرۆفۆن بەردەست نییە", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        val ms = r.stop()
                        rec = null
                        ctrl.pause()
                        val f = file
                        if (f != null && ms > 300) {
                            state.addAudio(
                                AudioItem(
                                    uri = android.net.Uri.fromFile(f).toString(), name = "دەنگی تۆمارکراو", kind = AudioKind.VOICE,
                                    startMs = startPos, lengthMs = ms, sourceMs = ms,
                                )
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (r != null) Icons.Rounded.Stop else Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (r != null) "خەریکی تۆمارکردنە… ${formatShort(elapsed)}" else "دابگرە بۆ دەستپێکردنی تۆمارکردن (ڤیدیۆکە لێدەدرێت)",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
