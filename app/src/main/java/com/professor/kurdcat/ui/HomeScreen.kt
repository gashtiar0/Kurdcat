package com.professor.kurdcat.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.ProjectStore
import com.professor.kurdcat.data.formatShort
import com.professor.kurdcat.editor.Thumb
import com.professor.kurdcat.editor.Tool
import com.professor.kurdcat.editor.Templates
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.rounded.AutoFixHigh
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(onOpen: (Project, Tool?, String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val projects by produceState(emptyList<Project>(), refresh) { value = ProjectStore.list(ctx) }
    var menuFor by remember { mutableStateOf<Project?>(null) }
    var renameFor by remember { mutableStateOf<Project?>(null) }
    var showAbout by remember { mutableStateOf(false) }

    fun newProject(tool: Tool?, template: String? = null) {
        val n = projects.size + 1
        onOpen(Project(name = "پرۆژەی $n"), tool, template)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val p = ProjectStore.importPackage(ctx, uri)
            if (p == null) android.widget.Toast.makeText(ctx, "فایلی .kurdcat دروست نییە", android.widget.Toast.LENGTH_SHORT).show()
            else onOpen(p, null, null)
        }
    }

    GradientBg(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SunLogo(34.dp)
                    Spacer(Modifier.width(8.dp))
                    Row {
                        Text("Kurd", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = KC.Ink, fontFamily = Vazir)
                        Text("cat", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = KC.Purple, fontFamily = Vazir)
                    }
                    Spacer(Modifier.weight(1f))
                    RoundIconButton(Icons.Rounded.Info, bg = Color.White) { showAbout = true }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Hero { newProject(null) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                QuickTools { tool -> newProject(tool) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تێمپلەیتەکان", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        SoftPill("${Templates.all.size} تێمپلەیت")
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        lazyItems(Templates.all) { t ->
                            Column(
                                Modifier
                                    .width(118.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Brush.linearGradient(listOf(Color(t.c1), Color(t.c2))))
                                    .clickable { newProject(null, t.id) }
                                    .padding(12.dp)
                            ) {
                                Text(t.emoji, fontSize = 26.sp)
                                Spacer(Modifier.height(18.dp))
                                Text(t.name, color = Color.White, fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                Text(t.desc, color = Color.White.copy(alpha = 0.85f), fontFamily = Vazir, fontSize = 10.sp, maxLines = 2, lineHeight = 13.sp)
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text("پرۆژەکانم", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    SoftPill("هاوردەکردنی .kurdcat") { importer.launch(arrayOf("*/*")) }
                    if (projects.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        SoftPill("${projects.size} پرۆژە")
                    }
                }
            }
            if (projects.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    WhiteCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SunLogo(56.dp, KC.Sun.copy(alpha = 0.8f))
                            Spacer(Modifier.height(10.dp))
                            Text("هێشتا هیچ پرۆژەیەکت نییە", style = MaterialTheme.typography.titleMedium)
                            Text("یەکەم ڤیدیۆی خۆت دروست بکە", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { p ->
                    ProjectCard(p, onClick = { onOpen(p, null, null) }, onLong = { menuFor = p })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("دروستکراوە لەلایەن گەشتیار یوسف و تیمی پرۆفیسۆر", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "t.me/professorkurdish",
                        style = MaterialTheme.typography.bodySmall.copy(color = KC.Blue),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/professorkurdish"))) }
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    menuFor?.let { p ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(p.name, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    MenuRow(Icons.Rounded.Edit, "گۆڕینی ناو") { renameFor = p; menuFor = null }
                    MenuRow(Icons.Rounded.Delete, "سڕینەوەی پرۆژە", KC.Red) {
                        scope.launch {
                            ProjectStore.delete(ctx, p.id)
                            refresh++
                        }
                        menuFor = null
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("داخستن", fontFamily = Vazir) } },
            containerColor = Color.White,
        )
    }

    renameFor?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renameFor = null },
            title = { Text("ناوی پرۆژە", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge)
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        ProjectStore.save(ctx, p.copy(name = name.ifBlank { p.name }))
                        refresh++
                    }
                    renameFor = null
                }) { Text("پاشەکەوت", fontFamily = Vazir, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { renameFor = null }) { Text("پاشگەزبوونەوە", fontFamily = Vazir) } },
            containerColor = Color.White,
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            icon = { SunLogo(48.dp) },
            title = { Text("Kurdcat", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "ئەپی ئیدیتی ڤیدیۆ بە زمانی کوردی، بەخۆڕایی و بێ لۆگۆ، بەبێ ئینتەرنێت.\n\n• ${com.professor.kurdcat.editor.Filters.presets.size - 1} فلتەر + LUT\n• ${com.professor.kurdcat.editor.FxLibrary.all.size} ئێفێکت\n• ${com.professor.kurdcat.editor.Transitions.all.size - 1} ترانزیشن\n• کیفرەیم و Graph Editor\n• Color Wheels و سکۆپ\n• ${com.professor.kurdcat.editor.FontManager.bundled.size} فۆنتی کوردی + هاوردەکردنی فۆنت\n• مۆسیقا و ساوند ئێفێکت، EQ و کۆمپرێسەر\n• ناردنەدەرەوە تا 4K\n\nدروستکراوە لەلایەن گەشتیار یوسف و تیمی پرۆفیسۆر.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("باشە", fontFamily = Vazir, fontWeight = FontWeight.Bold) } },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, tint: Color = KC.Ink, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(12.dp))
        Text(label, color = tint, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Hero(onNew: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(KC.Navy)
    ) {
        // decorative timeline strip & sun in the corner
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(KC.Purple.copy(alpha = 0.35f), h * 0.55f, Offset(w * 0.05f, h * 0.1f))
            drawCircle(KC.Lime.copy(alpha = 0.18f), h * 0.4f, Offset(w * 0.95f, h * 1.0f))
            val wave = Path()
            wave.moveTo(0f, h * 0.72f)
            var x = 0f
            while (x <= w) {
                wave.lineTo(x, h * 0.72f + kotlin.math.sin(x / 26f) * 10f)
                x += 6f
            }
            drawPath(wave, KC.PurpleLight.copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
        }
        Column(Modifier.padding(22.dp)) {
            Text("ڤیدیۆکانت بە کوردی", color = Color.White, fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text("دەستکاری بکە", color = KC.Lime, fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "بڕین، فلتەر، دەق، مۆسیقا و زۆری تر — هەمووی بە ئاسانی.",
                color = Color.White.copy(alpha = 0.7f), fontFamily = Vazir, fontSize = 13.sp,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KC.Lime)
                    .clickable { onNew() }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(KC.Navy),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(10.dp))
                Text("پرۆژەی نوێ", color = KC.Navy, fontFamily = Vazir, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun QuickTools(onTool: (Tool?) -> Unit) {
    val tools = listOf(
        Triple(Icons.Rounded.ContentCut, "بڕین", Tool.Edit),
        Triple(Icons.Rounded.Speed, "خێرایی", Tool.Speed),
        Triple(Icons.Rounded.AutoAwesome, "فلتەر", Tool.Filter),
        Triple(Icons.Rounded.TextFields, "دەق", Tool.Text),
        Triple(Icons.Rounded.MusicNote, "مۆسیقا", Tool.Audio),
        Triple(Icons.Rounded.AutoFixHigh, "ئێفێکت", Tool.Effects),
    )
    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                tools.forEach { (icon, label, tool) ->
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onTool(tool) }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(KC.LimeSoft),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, null, tint = KC.Navy, modifier = Modifier.size(22.dp)) }
                        Spacer(Modifier.height(4.dp))
                        Text(label, fontSize = 11.sp, fontFamily = Vazir, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(p: Project, onClick: () -> Unit, onLong: () -> Unit) {
    val date = remember(p.updatedAt) { SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(p.updatedAt)) }
    Column(
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFFD7DAE4))
        ) {
            val first = p.clips.firstOrNull()
            if (first != null) {
                Thumb(first.uri, first.isImage, first.startMs, Modifier.matchParentSize())
            } else {
                Icon(Icons.Rounded.MovieCreation, null, tint = KC.Muted, modifier = Modifier.align(Alignment.Center).size(36.dp))
            }
            DarkPill(
                formatShort(p.durationMs),
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
        Text(date, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
