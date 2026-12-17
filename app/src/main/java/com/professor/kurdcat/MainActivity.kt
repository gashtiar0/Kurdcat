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
import androidx.media3.common.util.UnstableApi
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.editor.EditorScreen
import com.professor.kurdcat.editor.Tool
import com.professor.kurdcat.ui.HomeScreen
import com.professor.kurdcat.ui.KurdcatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            KurdcatTheme { App() }
        }
    }
}

private data class EditorRoute(val project: Project, val tool: Tool?, val template: String?)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun App() {
    var route by remember { mutableStateOf<EditorRoute?>(null) }
    val r = route
    if (r == null) {
        HomeScreen(onOpen = { p, tool, template -> route = EditorRoute(p, tool, template) })
    } else {
        EditorScreen(r.project, r.tool, r.template, onBack = { route = null })
    }
}
