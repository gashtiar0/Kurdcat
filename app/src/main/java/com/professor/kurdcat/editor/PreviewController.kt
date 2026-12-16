package com.professor.kurdcat.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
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
import com.professor.kurdcat.data.MusicTrack

@UnstableApi
class PreviewController(private val ctx: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(ctx).build()
    private val music: ExoPlayer = ExoPlayer.Builder(ctx).build().apply { repeatMode = Player.REPEAT_MODE_ONE }

    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var currentIndex by mutableStateOf(0)
        private set
    var imageFrame by mutableStateOf<Bitmap?>(null)
        private set

    private var clips: List<Clip> = emptyList()
    private var starts: List<Long> = emptyList()
    private var total = 0L
    private var structureKey: Any? = null
    private var effects: List<Effect> = emptyList()
    private var musicUri: String? = null
    private var musicVolume = 0.8f

    init {
        player.setVideoEffects(emptyList())
        player.setImageOutput(object : ImageOutput {
            override fun onImageAvailable(presentationTimeUs: Long, bitmap: Bitmap) {
                imageFrame = bitmap
            }

            override fun onDisabled() {}
        })
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                syncMusic()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyClipParams()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    player.pause()
                    music.pause()
                    positionMs = total
                }
            }
        })
    }

    fun setClips(list: List<Clip>) {
        clips = list
        val s = ArrayList<Long>()
        var acc = 0L
        list.forEach { s += acc; acc += it.outDurationMs }
        starts = s
        total = acc

        val key = list.map { listOf(it.id, it.uri, it.startMs, it.endMs) }
        if (key == structureKey) {
            applyClipParams()
            return
        }
        structureKey = key
        val keep = positionMs.coerceAtMost((total - 1).coerceAtLeast(0))
        if (list.isEmpty()) {
            player.clearMediaItems()
            positionMs = 0
            return
        }
        val items = list.map { c ->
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
        applyClipParams()
    }

    fun setEffects(list: List<Effect>) {
        if (list == effects) return
        effects = list
        val wasPlaying = player.isPlaying
        val pos = positionMs
        player.stop()
        player.setVideoEffects(list)
        if (player.mediaItemCount > 0) {
            player.prepare()
            seekTo(pos)
            if (wasPlaying) player.play()
        }
    }

    fun setMusic(track: MusicTrack?) {
        musicVolume = track?.volume ?: 0f
        music.volume = musicVolume
        if (track?.uri == musicUri) return
        musicUri = track?.uri
        if (track == null) {
            music.stop()
            music.clearMediaItems()
        } else {
            music.setMediaItem(MediaItem.fromUri(Uri.parse(track.uri)))
            music.prepare()
            syncMusic()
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
        currentIndex = idx
        val c = clips[idx]
        if (player.playbackState == Player.STATE_ENDED) {
            positionMs = total
            return
        }
        positionMs = (starts[idx] + (player.currentPosition / c.speed).toLong()).coerceIn(0, total)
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
        syncMusic()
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

    private fun syncMusic() {
        if (musicUri == null) return
        val d = music.duration
        if (d > 0) music.seekTo(positionMs % d) else music.seekTo(positionMs)
        if (player.isPlaying) music.play() else music.pause()
    }

    fun release() {
        player.release()
        music.release()
    }
}
