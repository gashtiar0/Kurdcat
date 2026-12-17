package com.professor.kurdcat

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.verticalScroll
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.editor.EditorScreen
import com.professor.kurdcat.editor.Tool
import com.professor.kurdcat.ui.HomeScreen
import com.professor.kurdcat.ui.KurdcatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashFile = java.io.File(filesDir, "crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashFile.writeText(android.util.Log.getStackTraceString(e).take(6000)) }
            previous?.uncaughtException(t, e)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            KurdcatTheme { App() }
        }
    }
}

private data class EditorRoute(val project: Project, val tool: Tool?)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun App() {
    var route by remember { mutableStateOf<EditorRoute?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var crash by remember {
        mutableStateOf(java.io.File(ctx.filesDir, "crash.txt").takeIf { it.exists() }?.readText())
    }
    crash?.let { text ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null },
            title = { androidx.compose.material3.Text("ئەپەکە پێشتر داخرا") },
            text = {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    androidx.compose.material3.Text("تکایە ئەم زانیارییە کۆپی بکە و بینێرە بۆ چاککردن:")
                    androidx.compose.material3.Text(text, fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp))
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Kurdcat crash", text))
                    java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null
                }) { androidx.compose.material3.Text("کۆپیکردن") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null }) {
                    androidx.compose.material3.Text("داخستن")
                }
            },
        )
    }
    val r = route
    if (r == null) {
        HomeScreen(onOpen = { p, tool -> route = EditorRoute(p, tool) })
    } else {
        EditorScreen(r.project, r.tool, onBack = { route = null })
    }
}
