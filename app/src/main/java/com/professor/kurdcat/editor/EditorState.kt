package com.professor.kurdcat.editor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.ProjectStore
import com.professor.kurdcat.data.TextItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tool(val label: String) {
    Edit("دەستکاری"),
    Audio("دەنگ"),
    Text("دەق"),
    Sticker("ستیکەر"),
    Filter("فلتەر"),
    Adjust("ڕێکخستن"),
    Speed("خێرایی"),
    Ratio("قەبارە"),
}

class EditorState(
    private val ctx: Context,
    private val scope: CoroutineScope,
    initial: Project,
) {
    var project by mutableStateOf(initial)
        private set

    var selectedClipId by mutableStateOf<String?>(null)
    var selectedTextId by mutableStateOf<String?>(null)
    var tool by mutableStateOf<Tool?>(null)

    private val undo = ArrayDeque<Project>()
    private val redo = ArrayDeque<Project>()
    private var lastPush = 0L
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var saveJob: Job? = null

    val selectedClip: Clip? get() = project.clips.firstOrNull { it.id == selectedClipId }
    val selectedText: TextItem? get() = project.texts.firstOrNull { it.id == selectedTextId }

    /**
     * Apply a change. Rapid successive changes (slider drags) are merged into a single
     * undo step so that one "undo" reverts the whole drag.
     */
    fun update(merge: Boolean = false, transform: (Project) -> Project) {
        val old = project
        val new = transform(old)
        if (new == old) return
        val now = System.currentTimeMillis()
        if (!merge || now - lastPush > 900) {
            undo.addLast(old)
            if (undo.size > 80) undo.removeFirst()
            redo.clear()
        }
        lastPush = now
        project = new.copy(updatedAt = now)
        refreshFlags()
        scheduleSave()
    }

    fun undo() {
        val prev = undo.removeLastOrNull() ?: return
        redo.addLast(project)
        project = prev
        lastPush = 0
        refreshFlags()
        scheduleSave()
    }

    fun redo() {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(project)
        project = next
        lastPush = 0
        refreshFlags()
        scheduleSave()
    }

    private fun refreshFlags() {
        canUndo = undo.isNotEmpty()
        canRedo = redo.isNotEmpty()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            ProjectStore.save(ctx, project)
        }
    }

    suspend fun saveNow() {
        saveJob?.cancel()
        ProjectStore.save(ctx, project)
    }

    // ---------------- clip operations ----------------

    fun updateClip(id: String, merge: Boolean = false, f: (Clip) -> Clip) = update(merge) { p ->
        p.copy(clips = p.clips.map { if (it.id == id) f(it) else it })
    }

    fun addClips(clips: List<Clip>, atIndex: Int? = null) = update { p ->
        val list = p.clips.toMutableList()
        val idx = (atIndex ?: list.size).coerceIn(0, list.size)
        list.addAll(idx, clips)
        p.copy(clips = list)
    }

    fun deleteClip(id: String) {
        update { p -> p.copy(clips = p.clips.filterNot { it.id == id }) }
        if (selectedClipId == id) selectedClipId = null
    }

    fun duplicateClip(id: String) = update { p ->
        val i = p.clips.indexOfFirst { it.id == id }
        if (i < 0) p else {
            val list = p.clips.toMutableList()
            list.add(i + 1, list[i].copy(id = com.professor.kurdcat.data.newId()))
            p.copy(clips = list)
        }
    }

    fun moveClip(id: String, delta: Int) = update { p ->
        val i = p.clips.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in p.clips.indices) p else {
            val list = p.clips.toMutableList()
            val c = list.removeAt(i)
            list.add(j, c)
            p.copy(clips = list)
        }
    }

    /** Split the clip that lies under [globalMs] (output time). Returns true if split. */
    fun splitAt(globalMs: Long): Boolean {
        val p = project
        val starts = p.clipStarts()
        val idx = p.clips.indices.firstOrNull { globalMs > starts[it] + 100 && globalMs < starts[it] + p.clips[it].outDurationMs - 100 }
            ?: return false
        val c = p.clips[idx]
        val cutSource = c.startMs + ((globalMs - starts[idx]) * c.speed).toLong()
        val a = c.copy(endMs = cutSource)
        val b = c.copy(id = com.professor.kurdcat.data.newId(), startMs = cutSource)
        update { pr ->
            val list = pr.clips.toMutableList()
            list[idx] = a
            list.add(idx + 1, b)
            pr.copy(clips = list)
        }
        selectedClipId = b.id
        return true
    }

    // ---------------- text ----------------

    fun addText(item: TextItem) {
        update { p -> p.copy(texts = p.texts + item) }
        selectedTextId = item.id
    }

    fun updateText(id: String, merge: Boolean = false, f: (TextItem) -> TextItem) = update(merge) { p ->
        p.copy(texts = p.texts.map { if (it.id == id) f(it) else it })
    }

    fun deleteText(id: String) {
        update { p -> p.copy(texts = p.texts.filterNot { it.id == id }) }
        if (selectedTextId == id) selectedTextId = null
    }
}
