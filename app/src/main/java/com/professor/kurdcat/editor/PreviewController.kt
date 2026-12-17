package com.professor.kurdcat.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.image.ImageOutput
import com.professor.kurdcat.data.Clip
import com.professor.kurdcat.data.Project
import java.io.File

@UnstableApi
class PreviewController(private val ctx: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(ctx).build()
    private val mixPlayer: ExoPlayer = ExoPlayer.Builder(ctx).build()

    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var currentIndex by mutableStateOf(0)
        private set
    var imageFrame by mutableStateOf<Bitmap?>(null)
        private set
    var errorText by mutableStateOf<String?>(null)
        private set
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Our own GL preview (colour, effects, motion, transitions). */
    val renderer = PreviewRenderer(
        clock = { clock() },
        onSurface = { s -> if (!released) { if (s == null) player.clearVideoSurface() else player.setVideoSurface(s) } },
        onError = { msg -> mainHandler.post { errorText = msg } },
    )

    fun clearError() { errorText = null }

    @Volatile private var basePos = 0L
    @Volatile private var baseAt = 0L
    @Volatile private var running = false

    /** Live output-time position, safe to call from the GL thread. */
    fun clock(): Long = if (running) basePos + (SystemClock.elapsedRealtime() - baseAt) else basePos

    private var project: Project? = null
    private var clips: List<Clip> = emptyList()
    private var starts: List<Long> = emptyList()
    private var total = 0L
    private var structureKey: Any? = null
    private var effectsKey: Any? = null
    private var activeKey = ""
    private var mixFile: File? = null

    init {
        player.setImageOutput(object : ImageOutput {
            override fun onImageAvailable(presentationTimeUs: Long, bitmap: Bitmap) {
                imageFrame = bitmap
                renderer.setImage(bitmap)
            }

            override fun onDisabled() {}
        })
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                rebase()
                running = playing
                syncMix()
                renderer.setContinuous(playing)
                renderer.requestRender()
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    renderer.videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt()
                    renderer.videoH = videoSize.height
                    renderer.requestRender()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyClipParams()
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val pos = positionMs
                errorText = "هەڵەی لێدان: " + (error.cause?.message ?: error.message ?: error.errorCodeName)
                player.prepare()
                seekTo(pos)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    player.pause()
                    mixPlayer.pause()
                    positionMs = total
                    running = false
                }
            }
        })
    }

    private fun rebase() {
        basePos = positionMs
        baseAt = SystemClock.elapsedRealtime()
    }

    fun setProject(p: Project) {
        project = p
        clips = p.clips
        val s = ArrayList<Long>()
        var acc = 0L
        p.clips.forEach { s += acc; acc += it.outDurationMs }
        starts = s
        total = acc

        val key = p.clips.map { listOf(it.id, it.uri, it.startMs, it.endMs) }
        if (key != structureKey) {
            structureKey = key
            val keep = positionMs.coerceAtMost((total - 1).coerceAtLeast(0))
            if (p.clips.isEmpty()) {
                player.clearMediaItems()
                positionMs = 0
            } else {
                val items = p.clips.map { c ->
                    val b = MediaItem.Builder().setUri(Uri.parse(c.uri))
                    if (c.isImage) {
                        val mime = runCatching { ctx.contentResolver.getType(Uri.parse(c.uri)) }.getOrNull() ?: "image/jpeg"
                        b.setMimeType(mime).setImageDurationMs(c.lengthMs)
                    } else {
                        b.setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(c.startMs)
                                .setEndPositionMs(c.endMs)
                                .build()
                        )
                    }
                    b.build()
                }
                player.setMediaItems(items)
                player.prepare()
                seekTo(keep)
            }
        }
        applyClipParams()
        updateEffects()
    }

    private fun updateEffects() {
        val p = project ?: return
        val motionKey = p.clips.map {
            listOf(it.outDurationMs, it.keyframes, it.base, it.transitionIn, it.transitionMs, it.rotation, it.flipH, it.flipV, it.crop, it.fill, it.isImage)
        }
        val key = listOf(motionKey, p.filterId, p.filterIntensity, p.grade, p.lut, p.lutIntensity, p.aspect, p.layers, p.effects)
        if (key == effectsKey) return
        effectsKey = key
        renderer.scene = PreviewScene.build(ctx, p)
    }

    /** Re-renders the current frame (a paused player does not redraw by itself). */
    fun refreshFrame() {
        renderer.requestRender()
    }

    fun refreshEffects() {
        effectsKey = null
        updateEffects()
    }

    fun setMix(file: File?) {
        mixFile = file
        if (file == null) {
            mixPlayer.stop()
            mixPlayer.clearMediaItems()
        } else {
            mixPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            mixPlayer.prepare()
            syncMix()
        }
    }

    private fun applyClipParams() {
        val idx = player.currentMediaItemIndex
        currentIndex = idx
        val c = clips.getOrNull(idx) ?: return
        player.playbackParameters = PlaybackParameters(c.speed)
        player.volume = c.volume.coerceIn(0f, 1f)
        if (!c.isImage) imageFrame = null
    }

    fun tick() {
        if (clips.isEmpty()) return
        val idx = player.currentMediaItemIndex.coerceIn(0, clips.size - 1)
        if (idx != currentIndex) {
            currentIndex = idx
            applyClipParams()
        }
        val c = clips[idx]
        positionMs = if (player.playbackState == Player.STATE_ENDED) total
        else (starts[idx] + (player.currentPosition / c.speed).toLong()).coerceIn(0, total)
        rebase()
        if (!running) renderer.requestRender()
    }

    fun seekTo(ms: Long) {
        if (clips.isEmpty()) return
        val t = ms.coerceIn(0, (total - 1).coerceAtLeast(0))
        var idx = starts.indexOfLast { it <= t }
        if (idx < 0) idx = 0
        val within = ((t - starts[idx]) * clips[idx].speed).toLong()
        player.seekTo(idx, within)
        positionMs = t
        currentIndex = idx
        rebase()
        syncMix()
        updateEffects()
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (positionMs >= total - 80) seekTo(0)
            player.play()
        }
    }

    fun pause() {
        player.pause()
    }

    private fun syncMix() {
        if (mixFile == null) return
        mixPlayer.seekTo(positionMs)
        if (player.isPlaying) mixPlayer.play() else mixPlayer.pause()
    }

    private var released = false

    fun release() {
        released = true
        player.clearVideoSurface()
        renderer.release()
        player.release()
        mixPlayer.release()
    }
}
