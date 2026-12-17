package com.professor.kurdcat.editor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.AudioKind
import com.professor.kurdcat.data.MediaTools
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.ProjectStore
import com.professor.kurdcat.data.TextItem
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.ui.DarkPill
import com.professor.kurdcat.ui.GradientBg
import com.professor.kurdcat.ui.KC
import com.professor.kurdcat.ui.RoundIconButton
import com.professor.kurdcat.ui.ToolItem
import com.professor.kurdcat.ui.Vazir
import com.professor.kurdcat.ui.WhiteCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun toolIcon(t: Tool) = when (t) {
    Tool.Edit -> Icons.Rounded.ContentCut
    Tool.Audio -> Icons.Rounded.MusicNote
    Tool.Text -> Icons.Rounded.TextFields
    Tool.Sticker -> Icons.Rounded.EmojiEmotions
    Tool.Effects -> Icons.Rounded.AutoAwesome
    Tool.Filter -> Icons.Rounded.Palette
    Tool.Color -> Icons.Rounded.Tune
    Tool.Motion -> Icons.Rounded.Gesture
    Tool.Transition -> Icons.Rounded.SwapHoriz
    Tool.Speed -> Icons.Rounded.Speed
    Tool.Overlay -> Icons.Rounded.Image
    Tool.Canvas -> Icons.Rounded.AspectRatio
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
    LaunchedEffect(project) {
        delay(if (ctrl.isPlaying) 300 else 120)
        ctrl.setProject(project)
    }
    LaunchedEffect(Unit) {
        while (true) {
            ctrl.tick()
            delay(33)
        }
    }
    // render the audio mix for preview whenever audio layers change
    val mixKey = AudioMixer.key(project)
    LaunchedEffect(mixKey) {
        if (project.audios.isEmpty()) {
            ctrl.setMix(null)
            return@LaunchedEffect
        }
        delay(500)
        val dir = File(ctx.cacheDir, "mix").apply { mkdirs() }
        val f = File(dir, "mix_$mixKey.wav")
        val ok = f.exists() || runCatching { AudioMixer.render(ctx, project, f) }.getOrNull() != null
        if (ok) {
            dir.listFiles()?.filter { it != f }?.forEach { it.delete() }
            ctrl.setMix(f)
        }
    }

    val addClips = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val clips = uris.mapNotNull { MediaTools.clipFromUri(ctx, it) }
            if (clips.isEmpty()) Toast.makeText(ctx, "ناتوانرێت ئەم فایلە بکرێتەوە", Toast.LENGTH_SHORT).show()
            else state.addClips(clips, if (state.project.clips.isEmpty()) 0 else ctrl.currentIndex + 1)
        }
    }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            MediaTools.takePermission(ctx, uri)
            val name = MediaTools.displayName(ctx, uri).substringBeforeLast('.')
            val d = withContext(Dispatchers.IO) { AudioDecoder.durationMs(ctx, uri.toString()) }
            if (d <= 0) {
                Toast.makeText(ctx, "دەنگ لەم فایلەدا نەدۆزرایەوە", Toast.LENGTH_SHORT).show()
            } else {
                val start = ctrl.positionMs
                val total = state.project.durationMs.coerceAtLeast(1000)
                state.addAudio(
                    AudioItem(
                        uri = uri.toString(), name = name, kind = AudioKind.MUSIC, startMs = start,
                        lengthMs = min(d, (total - start).coerceAtLeast(1000)), sourceMs = d,
                    )
                )
                state.tool = Tool.Audio
            }
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            MediaTools.takePermission(ctx, uri)
            val total = state.project.durationMs.coerceAtLeast(1000)
            val s = ctrl.positionMs.coerceAtMost(total - 500).coerceAtLeast(0)
            state.addText(TextItem(text = "", imageUri = uri.toString(), sizePx = 140f, x = 0.7f, y = 0.3f, startMs = s, endMs = (s + 3000).coerceAtMost(total)))
            state.tool = Tool.Overlay
        }
    }
    val pickFonts = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val n = withContext(Dispatchers.IO) { FontManager.import(ctx, uris) }
            Toast.makeText(ctx, if (n > 0) "$n فۆنت زیادکرا" else "تەنها فایلی TTF یان OTF", Toast.LENGTH_SHORT).show()
            state.update { it.copy(updatedAt = System.currentTimeMillis()) }
        }
    }
    val pickLut = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) { CubeLut.import(ctx, uri, MediaTools.displayName(ctx, uri)) }
            if (name == null) Toast.makeText(ctx, "فایلی .cube دروست نییە", Toast.LENGTH_SHORT).show()
            else state.update { it.copy(lut = name, lutIntensity = 1f) }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Toast.makeText(ctx, "ئێستا دووبارە دابگرە بۆ تۆمارکردن", Toast.LENGTH_SHORT).show()
    }
    val hasMic = {
        val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!ok) micPermission.launch(Manifest.permission.RECORD_AUDIO)
        ok
    }
    val openAddClips = { addClips.launch(arrayOf("video/*", "image/*")) }

    LaunchedEffect(Unit) { if (initial.clips.isEmpty()) openAddClips() }

    val leave = {
        ctrl.pause()
        scope.launch {
            state.saveNow()
            onBack()
        }
        Unit
    }
    BackHandler { if (state.tool != null) state.tool = null else leave() }

    var showExport by remember { mutableStateOf(false) }

    GradientBg(Modifier.fillMaxSize()) {
      BoxWithConstraints(
          Modifier
              .fillMaxSize()
              .statusBarsPadding()
              .navigationBarsPadding()
              .imePadding()
      ) {
        val screenH = maxHeight
        val panelOpen = state.tool != null
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, size = 40.dp) { leave() }
                RoundIconButton(Icons.Rounded.Share, size = 38.dp) {
                    scope.launch {
                        state.saveNow()
                        val f = ProjectStore.exportPackage(ctx, state.project)
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        val i = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { ctx.startActivity(Intent.createChooser(i, "ناردنی پرۆژە (.kurdcat)")) }
                    }
                }
                Spacer(Modifier.weight(1f))
                DarkPill(project.aspect, trailing = Icons.Rounded.KeyboardArrowDown) {
                    state.tool = if (state.tool == Tool.Canvas) null else Tool.Canvas
                }
                Spacer(Modifier.weight(1f))
                DarkPill("ناردن", icon = Icons.Rounded.Upload) {
                    if (project.clips.isEmpty()) Toast.makeText(ctx, "سەرەتا ڤیدیۆیەک زیاد بکە", Toast.LENGTH_SHORT).show()
                    else { ctrl.pause(); showExport = true }
                }
            }

            Preview(state, ctrl, openAddClips, Modifier.weight(1f).fillMaxWidth())

            ctrl.errorText?.let { err ->
                Text(
                    err, color = Color.White, fontSize = 11.sp, fontFamily = Vazir, maxLines = 3,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KC.Red)
                        .clickable { ctrl.clearError() }
                        .padding(8.dp),
                )
            }

            WhiteCard(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
            ) { TimelineCard(state, ctrl, openAddClips, compact = panelOpen) }

            AnimatedVisibility(state.tool != null) {
                WhiteCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp)
                ) {
                    ToolPanel(
                        state, ctrl, openAddClips,
                        onPickAudio = { pickAudio.launch(arrayOf("audio/*", "video/*")) },
                        onPickImage = { pickImage.launch(arrayOf("image/*")) },
                        onPickFonts = { pickFonts.launch(arrayOf("*/*")) },
                        onPickLut = { pickLut.launch(arrayOf("*/*")) },
                        onRecordPermission = hasMic,
                        maxHeight = screenH * 0.38f,
                    )
                }
            }

            if (!panelOpen) Row(
                Modifier
                    .padding(10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.85f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Tool.entries.forEach { t ->
                    ToolItem(toolIcon(t), t.label, state.tool == t, onClick = { state.tool = if (state.tool == t) null else t })
                }
            }
        }
      }
    }

    if (showExport) ExportDialog(state, onDismiss = { showExport = false })
}

@UnstableApi
@Composable
private fun Preview(state: EditorState, ctrl: PreviewController, onAddClip: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val project = state.project
    val density = LocalDensity.current
    BoxWithConstraints(modifier.padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        val ar = AspectRatio.of(project.aspect).ratio
        val boxW = min(maxWidth.value, maxHeight.value * ar).dp
        val boxH = (boxW.value / ar).dp
        val pxW = with(density) { boxW.toPx() }
        val pxH = with(density) { boxH.toPx() }
        LaunchedEffect(boxW, boxH) {
            delay(250)
            ctrl.refreshFrame()
        }
        Box(
            Modifier
                .size(boxW, boxH)
                .shadow(18.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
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
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setKeepContentOnPlayerReset(true)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                ImageClipPreview(state, ctrl, pxW, pxH)
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            state.selectedTextId = null
                            ctrl.togglePlay()
                        }
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize()) {
                    val now = ctrl.positionMs
                    val st = remember { TextAnims.State() }
                    project.texts.forEach { t ->
                        TextAnims.eval(t, now, st)
                        val selected = t.id == state.selectedTextId
                        if (st.visible || selected) {
                            val chars = if (st.visible) st.chars else Int.MAX_VALUE
                            val bmp = remember(t, chars) { TextRenderer.render(ctx, t, 1080, chars) }
                            val k = pxW / 1080f
                            val wDp = with(density) { (bmp.width * k).toDp() }
                            val hDp = with(density) { (bmp.height * k).toDp() }
                            val alpha = if (st.visible) st.alpha else 0.4f
                            val sc = if (st.visible) st.scale else 1f
                            val rot = t.rotation + if (st.visible) st.rot else 0f
                            val dx = if (st.visible) st.dx else 0f
                            val dy = if (st.visible) st.dy else 0f
                            Box(
                                Modifier
                                    .layout { m, c ->
                                        val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = 100_000, maxHeight = 100_000))
                                        layout(p.width, p.height) {
                                            p.place(
                                                ((t.x + dx) * pxW - p.width / 2f).roundToInt(),
                                                ((t.y + dy) * pxH - p.height / 2f).roundToInt(),
                                            )
                                        }
                                    }
                                    .size(wDp, hDp)
                                    .pointerInput(t.id) {
                                        detectTapGestures {
                                            state.clearSelection()
                                            state.selectedTextId = t.id
                                            state.tool = when { t.imageUri != null -> Tool.Overlay; t.isSticker -> Tool.Sticker; else -> Tool.Text }
                                        }
                                    }
                                    .pointerInput(t.id, pxW, pxH) {
                                        detectTransformGestures { _, pan, zoom, rotation ->
                                            ctrl.pause()
                                            if (state.selectedTextId != t.id) { state.clearSelection(); state.selectedTextId = t.id }
                                            state.updateText(t.id, merge = true) {
                                                it.copy(
                                                    x = (it.x + pan.x / pxW).coerceIn(0f, 1f),
                                                    y = (it.y + pan.y / pxH).coerceIn(0f, 1f),
                                                    sizePx = (it.sizePx * zoom).coerceIn(12f, 600f),
                                                    rotation = it.rotation + rotation,
                                                )
                                            }
                                        }
                                    }
                                    .graphicsLayer {
                                        this.alpha = alpha.coerceIn(0f, 1f)
                                        scaleX = sc
                                        scaleY = sc
                                        rotationZ = rot
                                    }
                                    .then(if (selected) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                            ) {
                                Image(bmp.asImageBitmap(), null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            }
                        }
                    }
                }
            }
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

/** Image clips are drawn by Compose (with the colour look and motion applied on the CPU). */
@UnstableApi
@Composable
private fun ImageClipPreview(state: EditorState, ctrl: PreviewController, pxW: Float, pxH: Float) {
    val ctx = LocalContext.current
    val p = state.project
    val idx = ctrl.currentIndex
    val clip = p.clips.getOrNull(idx) ?: return
    if (!clip.isImage) return
    val frame = ctrl.imageFrame
    val graded by produceState<Bitmap?>(null, frame, p.filterId, p.filterIntensity, p.grade, p.lut, p.lutIntensity) {
        val f = frame
        value = if (f == null) null else withContext(Dispatchers.Default) {
            val s = 720f / max(f.width, f.height)
            val small = if (s < 1f) Bitmap.createScaledBitmap(f, (f.width * s).toInt().coerceAtLeast(1), (f.height * s).toInt().coerceAtLeast(1), true) else f
            Pipeline.look(ctx, p).applyTo(small)
        }
    }
    val g = graded ?: return
    val start = p.clipStarts()[idx]
    val next = p.clips.getOrNull(idx + 1)
    val animator = remember(clip, next?.transitionIn, next?.transitionMs) {
        ClipAnimator(clip, clip.outDurationMs, next?.transitionIn ?: "none", next?.transitionMs ?: 0)
    }
    val ts = remember { TState() }
    val t = animator.state(ctrl.positionMs - start, ts)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0E111A))
    ) {
        Image(
            g.asImageBitmap(), null,
            contentScale = if (clip.fill) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = t.scale * ts.scale
                    scaleX = s * ts.scaleX * (if (clip.flipH) -1f else 1f)
                    scaleY = s * (if (clip.flipV) -1f else 1f)
                    rotationZ = t.rotation + ts.rot + clip.rotation
                    translationX = (t.x + ts.x) * pxW / 2f
                    translationY = (t.y + ts.y) * pxH / 2f
                    alpha = (t.opacity * (1f - ts.black)).coerceIn(0f, 1f)
                },
        )
        if (ts.white > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = ts.white.coerceIn(0f, 1f))))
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
private fun ExportDialog(state: EditorState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val project = state.project
    var stage by remember { mutableStateOf<ExportStage>(ExportStage.Idle) }
    var settings by remember { mutableStateOf(project.export) }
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
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (val s = stage) {
                        ExportStage.Idle -> {
                            Text("ناردنەدەرەوەی ڤیدیۆ", style = MaterialTheme.typography.titleLarge)
                            Text("بێ لۆگۆ • بەخۆڕایی • ${project.aspect} • ${formatShort(project.durationMs)}", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(12.dp))
                            OptionRow("کوالیتی", listOf(480 to "480p", 720 to "720p", 1080 to "1080p", 1440 to "2K", 2160 to "4K"), settings.shortSide) { settings = settings.copy(shortSide = it) }
                            OptionRow("فرەیم", listOf(24 to "24", 25 to "25", 30 to "30", 60 to "60"), settings.fps) { settings = settings.copy(fps = it) }
                            OptionRow("بیتڕەیت", listOf(0 to "کەم", 1 to "ئاسایی", 2 to "بەرز", 3 to "زۆر بەرز"), settings.bitrate) { settings = settings.copy(bitrate = it) }
                            OptionRow("کۆدێک", listOf(0 to "H.264", 1 to "H.265"), if (settings.hevc) 1 else 0) { settings = settings.copy(hevc = it == 1) }
                            val (w, h) = Pipeline.size(project, settings.shortSide)
                            Text("${w}×${h} • ${settings.fps}fps", style = MaterialTheme.typography.bodySmall)
                            if (settings.shortSide >= 1440 || settings.fps == 60) {
                                Text("تێبینی: 4K و 60fps پێویستیان بە مۆبایلێکی بەهێزە. 60fps تەنها ئەگەر ڤیدیۆی سەرچاوە 60fps بێت.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                            }
                            Spacer(Modifier.height(14.dp))
                            BigButton("دەستپێکردن") {
                                state.update { it.copy(export = settings) }
                                stage = ExportStage.Running(0)
                                job = scope.launch {
                                    stage = try {
                                        val uri = Exporter.export(ctx, state.project, settings) { p -> stage = ExportStage.Running(p) }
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
                                    color = KC.Purple, strokeWidth = 8.dp, trackColor = KC.CardSoft,
                                )
                                Text("${s.progress}%", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("تکایە ئەپەکە دامەخە", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "هەڵوەشاندنەوە", color = KC.Red, fontFamily = Vazir, fontWeight = FontWeight.Bold,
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
                            Spacer(Modifier.height(14.dp))
                            BigButton("بینین") {
                                val i = Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { ctx.startActivity(i) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(KC.CardSoft)
                                    .clickable {
                                        val i = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, s.uri)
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
                            Text("داخستن", color = KC.Muted, fontFamily = Vazir, modifier = Modifier.clickable { onDismiss() }.padding(8.dp))
                        }

                        is ExportStage.Failed -> {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = KC.Red, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("ناردنەدەرەوە سەرکەوتوو نەبوو", style = MaterialTheme.typography.titleMedium)
                            Text(s.message, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                            Text("هەوڵبدە کوالیتی یان فرەیم کەمتر بکەیتەوە.", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(12.dp))
                            BigButton("دووبارە هەوڵبدەرەوە") { stage = ExportStage.Idle }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, options: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            options.forEach { (v, l) -> Chip(l, v == selected) { onPick(v) } }
        }
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
        Text(text, color = Color.White, fontFamily = Vazir, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
