package com.professor.kurdcat.editor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.professor.kurdcat.data.AdjustLayer
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.EffectLayer
import com.professor.kurdcat.data.Keyframe
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.ProjectStore
import com.professor.kurdcat.data.TextItem
import com.professor.kurdcat.data.Transform
import com.professor.kurdcat.data.newId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class Tool(val label: String) {
    Edit("دەستکاری"),
    Audio("دەنگ"),
    Text("دەق"),
    Sticker("ستیکەر"),
    Effects("ئێفێکت"),
    Filter("فلتەر"),
    Color("ڕەنگ"),
    Motion("جووڵە"),
    Transition("ترانزیشن"),
    Speed("خێرایی"),
    Overlay("وێنە"),
    Canvas("قەبارە"),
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
    var selectedAudioId by mutableStateOf<String?>(null)
    var selectedEffectId by mutableStateOf<String?>(null)
    var selectedLayerId by mutableStateOf<String?>(null)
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
    val selectedAudio: AudioItem? get() = project.audios.firstOrNull { it.id == selectedAudioId }
    val selectedEffect: EffectLayer? get() = project.effects.firstOrNull { it.id == selectedEffectId }
    val selectedLayer: AdjustLayer? get() = project.layers.firstOrNull { it.id == selectedLayerId }

    fun clearSelection() {
        selectedClipId = null; selectedTextId = null; selectedAudioId = null; selectedEffectId = null; selectedLayerId = null
    }

    /** Rapid successive changes (slider drags) are merged into one undo step when [merge] is true. */
    fun update(merge: Boolean = false, transform: (Project) -> Project) {
        val old = project
        val new = transform(old)
        if (new == old) return
        val now = System.currentTimeMillis()
        if (!merge || now - lastPush > 900) {
            undo.addLast(old)
            if (undo.size > 100) undo.removeFirst()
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
            delay(500)
            ProjectStore.save(ctx, project)
        }
    }

    suspend fun saveNow() {
        saveJob?.cancel()
        ProjectStore.save(ctx, project)
    }

    // ---------------- clips ----------------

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
            list.add(i + 1, list[i].copy(id = newId()))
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

    /** Index of the clip under [globalMs] and the local output time inside it. */
    fun clipAt(globalMs: Long): Pair<Int, Long>? {
        val p = project
        if (p.clips.isEmpty()) return null
        val starts = p.clipStarts()
        val idx = starts.indexOfLast { it <= globalMs }.coerceAtLeast(0)
        return idx to (globalMs - starts[idx]).coerceIn(0, p.clips[idx].outDurationMs)
    }

    fun splitAt(globalMs: Long): Boolean {
        val p = project
        val starts = p.clipStarts()
        val idx = p.clips.indices.firstOrNull { globalMs > starts[it] + 100 && globalMs < starts[it] + p.clips[it].outDurationMs - 100 }
            ?: return false
        val c = p.clips[idx]
        val local = globalMs - starts[idx]
        val cutSource = c.startMs + (local * c.speed).toLong()
        val a = c.copy(endMs = cutSource, keyframes = c.keyframes.filter { it.tMs <= local })
        val b = c.copy(
            id = newId(), startMs = cutSource, transitionIn = "none",
            keyframes = c.keyframes.filter { it.tMs >= local }.map { it.copy(id = newId(), tMs = it.tMs - local) },
        )
        update { pr ->
            val list = pr.clips.toMutableList()
            list[idx] = a
            list.add(idx + 1, b)
            pr.copy(clips = list)
        }
        selectedClipId = b.id
        return true
    }

    /** Inserts an image clip (freeze frame) at the playhead. */
    fun insertFreeze(globalMs: Long, frame: Clip) {
        splitAt(globalMs)
        val starts = project.clipStarts()
        val at = starts.indexOfFirst { it >= globalMs - 50 }.let { if (it < 0) project.clips.size else it }
        addClips(listOf(frame), at)
        selectedClipId = frame.id
    }

    /** Sets transform values for the selected clip, adding/updating a keyframe if it already has keyframes. */
    fun setTransform(clipId: String, localMs: Long, merge: Boolean, f: (Transform) -> Transform) = updateClip(clipId, merge) { c ->
        if (c.keyframes.isEmpty()) c.copy(base = f(c.base)) else {
            val cur = Keyframes.eval(c, localMs)
            val nt = f(cur)
            val existing = c.keyframes.firstOrNull { abs(it.tMs - localMs) < 80 }
            val kf = (existing ?: Keyframe(tMs = localMs)).copy(scale = nt.scale, x = nt.x, y = nt.y, rotation = nt.rotation, opacity = nt.opacity)
            c.copy(keyframes = c.keyframes.filterNot { it.id == kf.id } + kf)
        }
    }

    fun addKeyframe(clipId: String, localMs: Long) = updateClip(clipId) { c ->
        if (c.keyframes.any { abs(it.tMs - localMs) < 80 }) c else {
            val t = Keyframes.eval(c, localMs)
            c.copy(keyframes = c.keyframes + Keyframe(tMs = localMs, scale = t.scale, x = t.x, y = t.y, rotation = t.rotation, opacity = t.opacity))
        }
    }

    // ---------------- texts / stickers / overlays ----------------

    fun addText(item: TextItem) {
        update { p -> p.copy(texts = p.texts + item) }
        clearSelection()
        selectedTextId = item.id
    }

    fun updateText(id: String, merge: Boolean = false, f: (TextItem) -> TextItem) = update(merge) { p ->
        p.copy(texts = p.texts.map { if (it.id == id) f(it) else it })
    }

    fun deleteText(id: String) {
        update { p -> p.copy(texts = p.texts.filterNot { it.id == id }) }
        if (selectedTextId == id) selectedTextId = null
    }

    // ---------------- audio ----------------

    fun addAudio(a: AudioItem) {
        update { p -> p.copy(audios = p.audios + a) }
        clearSelection()
        selectedAudioId = a.id
    }

    fun updateAudio(id: String, merge: Boolean = false, f: (AudioItem) -> AudioItem) = update(merge) { p ->
        p.copy(audios = p.audios.map { if (it.id == id) f(it) else it })
    }

    fun deleteAudio(id: String) {
        update { p -> p.copy(audios = p.audios.filterNot { it.id == id }) }
        if (selectedAudioId == id) selectedAudioId = null
    }

    // ---------------- effects & layers ----------------

    fun addEffect(e: EffectLayer) {
        update { p -> p.copy(effects = p.effects + e) }
        clearSelection()
        selectedEffectId = e.id
    }

    fun updateEffect(id: String, merge: Boolean = false, f: (EffectLayer) -> EffectLayer) = update(merge) { p ->
        p.copy(effects = p.effects.map { if (it.id == id) f(it) else it })
    }

    fun deleteEffect(id: String) {
        update { p -> p.copy(effects = p.effects.filterNot { it.id == id }) }
        if (selectedEffectId == id) selectedEffectId = null
    }

    fun addLayer(l: AdjustLayer) {
        update { p -> p.copy(layers = p.layers + l) }
        clearSelection()
        selectedLayerId = l.id
    }

    fun updateLayer(id: String, merge: Boolean = false, f: (AdjustLayer) -> AdjustLayer) = update(merge) { p ->
        p.copy(layers = p.layers.map { if (it.id == id) f(it) else it })
    }

    fun deleteLayer(id: String) {
        update { p -> p.copy(layers = p.layers.filterNot { it.id == id }) }
        if (selectedLayerId == id) selectedLayerId = null
    }
}
