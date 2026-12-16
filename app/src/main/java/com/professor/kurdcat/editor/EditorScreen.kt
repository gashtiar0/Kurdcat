package com.professor.kurdcat.editor

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.MediaTools
import com.professor.kurdcat.data.MusicTrack
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.ui.DarkPill
import com.professor.kurdcat.ui.GradientBg
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.ToolItem
import com.professor.kurdcat.ui.Vazir
import com.professor.kurdcat.ui.WhiteCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

private fun toolIcon(t: Tool) = when (t) {
    Tool.Edit -> Icons.Rounded.ContentCut
    Tool.Audio -> Icons.Rounded.MusicNote
    Tool.Text -> Icons.Rounded.TextFields
    Tool.Sticker -> Icons.Rounded.EmojiEmotions
    Tool.Filter -> Icons.Rounded.AutoAwesome
    Tool.Adjust -> Icons.Rounded.Tune
    Tool.Speed -> Icons.Rounded.Speed
    Tool.Ratio -> Icons.Rounded.AspectRatio
}

@UnstableApi
@Composable
fun EditorScreen(initial: Project, initialTool: Tool?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(initial.id) {
        EditorState(ctx.applicationContext, scope, initial).also { it.tool = initialTool }
    }
    val ctrl = remember { PreviewController(ctx) }
    DisposableEffect(Unit) { onDispose { ctrl.release() } }

    val project = state.project
    LaunchedEffect(project.clips) {
        delay(120)
        ctrl.setClips(project.clips)
    }
    val params = Filters.params(project.filterId, project.filterIntensity, project.adjust)
    LaunchedEffect(params) {
        delay(250)
        ctrl.setEffects(Filters.effects(params))
    }
    LaunchedEffect(project.music) { ctrl.setMusic(project.music) }
    LaunchedEffect(Unit) {
        while (true) {
            ctrl.tick()
            delay(33)
        }
    }

    val addClips = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val clips = uris.mapNotNull { MediaTools.clipFromUri(ctx, it) }
            if (clips.isEmpty()) {
                Toast.makeText(ctx, "ناتوانرێت ئەم فایلە بکرێتەوە", Toast.LENGTH_SHORT).show()
            } else {
                val at = if (state.project.clips.isEmpty()) 0 else ctrl.currentIndex + 1
                state.addClips(clips, at)
            }
        }
    }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            MediaTools.takePermission(ctx, uri)
            val name = MediaTools.displayName(ctx, uri).substringBeforeLast('.')
            state.update { it.copy(music = MusicTrack(uri.toString(), name)) }
            state.tool = Tool.Audio
        }
    }
    val openAddClips = { addClips.launch(arrayOf("video/*", "image/*")) }
    val openMusic = { pickMusic.launch(arrayOf("audio/*", "video/*")) }

    LaunchedEffect(Unit) {
        if (initial.clips.isEmpty()) openAddClips()
    }

    val leave = {
        ctrl.pause()
        scope.launch {
            state.saveNow()
            onBack()
        }
        Unit
    }
    BackHandler {
        if (state.tool != null) state.tool = null else leave()
    }

    var showExport by remember { mutableStateOf(false) }

    GradientBg(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // ---------- top bar ----------
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, size = 40.dp) { leave() }
                Spacer(Modifier.weight(1f))
                DarkPill(project.aspect, trailing = Icons.Rounded.KeyboardArrowDown) {
                    state.tool = if (state.tool == Tool.Ratio) null else Tool.Ratio
                }
                Spacer(Modifier.weight(1f))
                DarkPill("ناردن", icon = Icons.Rounded.Upload) {
                    if (project.clips.isEmpty()) {
                        Toast.makeText(ctx, "سەرەتا ڤیدیۆیەک زیاد بکە", Toast.LENGTH_SHORT).show()
                    } else {
                        ctrl.pause()
                        showExport = true
                    }
                }
            }

            // ---------- preview ----------
            Preview(
                state, ctrl, params, openAddClips,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            // ---------- timeline card ----------
            WhiteCard(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
            ) {
                TimelineCard(state, ctrl, openAddClips)
            }

            AnimatedVisibility(state.tool != null) {
                WhiteCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp)
                ) {
                    ToolPanel(state, ctrl, openAddClips, openMusic)
                }
            }

            // ---------- bottom tools ----------
            Row(
                Modifier
                    .padding(10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.8f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Tool.entries.forEach { t ->
                    ToolItem(toolIcon(t), t.label, state.tool == t, onClick = {
                        state.tool = if (state.tool == t) null else t
                    })
                }
            }
        }
    }

    if (showExport) {
        ExportDialog(state.project, onDismiss = { showExport = false })
    }
}

@UnstableApi
@Composable
private fun Preview(
    state: EditorState,
    ctrl: PreviewController,
    params: Filters.Params,
    onAddClip: () -> Unit,
    modifier: Modifier,
) {
    val project = state.project
    val density = LocalDensity.current
    BoxWithConstraints(modifier.padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        val ar = AspectRatio.of(project.aspect).ratio
        val boxW = min(maxWidth.value, maxHeight.value * ar).dp
        val boxH = (boxW.value / ar).dp
        val pxW = with(density) { boxW.toPx() }
        val pxH = with(density) { boxH.toPx() }
        Box(
            Modifier
                .size(boxW, boxH)
                .shadow(18.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF0E111A))
        ) {
            if (project.clips.isEmpty()) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clickable { onAddClip() }
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.VideoLibrary, null, tint = Color.White, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("ڤیدیۆ یان وێنە زیاد بکە", color = Color.White, fontFamily = Vazir, fontWeight = FontWeight.Bold)
                }
            } else {
                AndroidView(
                    factory = { c ->
                        PlayerView(c).apply {
                            useController = false
                            player = ctrl.player
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setKeepContentOnPlayerReset(true)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                val cur = project.clips.getOrNull(ctrl.currentIndex)
                val frame = ctrl.imageFrame
                if (cur?.isImage == true && frame != null) {
                    Image(
                        frame.asImageBitmap(), null,
                        contentScale = ContentScale.Fit,
                        colorFilter = if (params.isIdentity) null else ColorFilter.colorMatrix(Filters.colorMatrix(params)),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0E111A)),
                    )
                }
                // tap to play / pause
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            state.selectedTextId = null
                            ctrl.togglePlay()
                        }
                )
            }

            // text & sticker overlays
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize()) {
                    project.texts.forEach { t ->
                        val visible = ctrl.positionMs in t.startMs until t.endMs || t.id == state.selectedTextId
                        if (visible) {
                            val fontPx = t.sizePx / 1080f * pxW
                            val selected = t.id == state.selectedTextId
                            Text(
                                t.text,
                                color = Color(t.color),
                                fontSize = with(density) { fontPx.toSp() },
                                lineHeight = with(density) { (fontPx * 1.35f).toSp() },
                                fontFamily = Vazir,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .layout { m, c ->
                                        val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = (pxW * 0.92f).roundToInt()))
                                        layout(p.width, p.height) {
                                            p.place(
                                                (t.x * pxW - p.width / 2f).roundToInt(),
                                                (t.y * pxH - p.height / 2f).roundToInt(),
                                            )
                                        }
                                    }
                                    .then(if (selected) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(6.dp)) else Modifier)
                                    .then(if (t.background) Modifier.background(Color(0xAA000000)) else Modifier)
                                    .pointerInput(t.id, pxW, pxH) {
                                        detectTapGestures {
                                            state.selectedTextId = t.id
                                            state.selectedClipId = null
                                            state.tool = if (t.text.isEmoji()) Tool.Sticker else Tool.Text
                                        }
                                    }
                                    .pointerInput(t.id, pxW, pxH, "drag") {
                                        detectDragGestures(onDragStart = {
                                            ctrl.pause()
                                            state.selectedTextId = t.id
                                        }) { change, drag ->
                                            change.consume()
                                            state.updateText(t.id, merge = true) {
                                                it.copy(
                                                    x = (it.x + drag.x / pxW).coerceIn(0f, 1f),
                                                    y = (it.y + drag.y / pxH).coerceIn(0f, 1f),
                                                )
                                            }
                                        }
                                    }
                                    .padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
            // small handle bar like the reference
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .size(56.dp, 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.7f))
            )
        }
    }
}

private sealed interface ExportStage {
    data object Idle : ExportStage
    data class Running(val progress: Int) : ExportStage
    data class Done(val uri: Uri) : ExportStage
    data class Failed(val message: String) : ExportStage
}

@UnstableApi
@Composable
private fun ExportDialog(project: Project, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<ExportStage>(ExportStage.Idle) }
    var quality by remember { mutableStateOf(1080) }
    var job by remember { mutableStateOf<Job?>(null) }
    val running = stage is ExportStage.Running

    Dialog(
        onDismissRequest = { if (!running) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !running, dismissOnClickOutside = !running),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            WhiteCard(radius = 30.dp) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (val s = stage) {
                        ExportStage.Idle -> {
                            Text("ناردنەدەرەوەی ڤیدیۆ", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "قەبارە ${project.aspect} • ${com.professor.kurdcat.data.formatShort(project.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf(720 to "720p", 1080 to "1080p").forEach { (q, l) ->
                                    val sel = q == quality
                                    Column(
                                        Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (sel) KC.Navy else KC.CardSoft)
                                            .clickable { quality = q }
                                            .padding(horizontal = 22.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(l, color = if (sel) Color.White else KC.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                        Text(if (q == 720) "خێراتر" else "کوالیتی بەرز", color = if (sel) Color.White.copy(0.7f) else KC.Muted, fontSize = 11.sp, fontFamily = Vazir)
                                    }
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            BigButton("دەستپێکردن") {
                                stage = ExportStage.Running(0)
                                job = scope.launch {
                                    stage = try {
                                        val uri = Exporter.export(ctx, project, quality) { p -> stage = ExportStage.Running(p) }
                                        ExportStage.Done(uri)
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        ExportStage.Idle
                                    } catch (e: Throwable) {
                                        ExportStage.Failed(e.message ?: e.javaClass.simpleName)
                                    }
                                }
                            }
                        }

                        is ExportStage.Running -> {
                            Text("خەریکی ئامادەکردنە…", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(16.dp))
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = { s.progress / 100f },
                                    modifier = Modifier.size(96.dp),
                                    color = KC.Purple,
                                    strokeWidth = 8.dp,
                                    trackColor = KC.CardSoft,
                                )
                                Text("${s.progress}%", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("تکایە ئەپەکە دامەخە", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "هەڵوەشاندنەوە",
                                color = KC.Red,
                                fontFamily = Vazir,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { job?.cancel() }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }

                        is ExportStage.Done -> {
                            Icon(Icons.Rounded.CheckCircle, null, tint = KC.Green, modifier = Modifier.size(64.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("ڤیدیۆکەت ئامادەیە!", style = MaterialTheme.typography.titleLarge)
                            Text("لە گەلەری پاشەکەوت کرا (Movies/Kurdcat)", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(16.dp))
                            BigButton("بینین") {
                                val i = Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, "video/mp4")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { ctx.startActivity(i) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(KC.CardSoft)
                                    .clickable {
                                        val i = Intent(Intent.ACTION_SEND).setType("video/mp4")
                                            .putExtra(Intent.EXTRA_STREAM, s.uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        runCatching { ctx.startActivity(Intent.createChooser(i, "هاوبەشکردن")) }
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("هاوبەشکردن", fontFamily = Vazir, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "داخستن", color = KC.Muted, fontFamily = Vazir,
                                modifier = Modifier
                                    .clickable { onDismiss() }
                                    .padding(8.dp)
                            )
                        }

                        is ExportStage.Failed -> {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = KC.Red, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("ناردنەدەرەوە سەرکەوتوو نەبوو", style = MaterialTheme.typography.titleMedium)
                            Text(s.message, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(14.dp))
                            BigButton("دووبارە هەوڵبدەرەوە") { stage = ExportStage.Idle }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(KC.Navy)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = Color.White, fontFamily = Vazir, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
