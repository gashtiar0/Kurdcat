package com.professor.kurdcat.editor

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.professor.kurdcat.data.ExportSettings
import com.professor.kurdcat.data.Project
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

@UnstableApi
object Exporter {

    fun volumeProcessor(volume: Float): AudioProcessor {
        val p = ChannelMixingAudioProcessor()
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(volume))
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(volume))
        return p
    }

    private fun bitrate(w: Int, h: Int, fps: Int, level: Int): Int {
        val bpp = when (level) { 0 -> 0.06; 1 -> 0.1; 2 -> 0.16; else -> 0.24 }
        return (w.toLong() * h * fps.coerceAtLeast(24) * bpp).toLong().coerceIn(1_000_000L, 120_000_000L).toInt()
    }

    fun buildComposition(ctx: Context, project: Project, settings: ExportSettings, mixWav: File?): Composition {
        val (w, h) = Pipeline.size(project, settings.shortSide)
        val starts = project.clipStarts()

        val items = project.clips.mapIndexed { i, c ->
            val uri = Uri.parse(c.uri)
            val audio = ArrayList<AudioProcessor>()
            val mediaItem = if (c.isImage) {
                val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull() ?: MimeTypes.IMAGE_JPEG
                MediaItem.Builder().setUri(uri).setMimeType(mime).setImageDurationMs(c.lengthMs).build()
            } else {
                MediaItem.Builder().setUri(uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(c.startMs)
                            .setEndPositionMs(c.endMs)
                            .build()
                    ).build()
            }
            if (!c.isImage && c.speed != 1f) audio += SonicAudioProcessor().apply { setSpeed(c.speed) }
            if (!c.isImage && c.volume != 1f) audio += volumeProcessor(c.volume)
            val start = starts[i]
            val video: List<Effect> = Pipeline.clipEffects(project, i, w, h, forExport = true) { pts -> pts / 1000 - start }
            val b = EditedMediaItem.Builder(mediaItem).setEffects(Effects(audio, video))
            if (c.isImage) b.setFrameRate(30)
            b.build()
        }

        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences += EditedMediaItemSequence(items, false)
        if (mixWav != null && mixWav.exists()) {
            val mix = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(mixWav))).setRemoveVideo(true).build()
            sequences += EditedMediaItemSequence(listOf(mix), false)
        }

        val global = ArrayList<Effect>()
        global += Pipeline.exportGlobal(ctx, project, w)
        if (settings.fps in 1..59) global += FrameDropEffect.createDefaultFrameDropEffect(settings.fps.toFloat())

        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), global))
            .experimentalSetForceAudioTrack(true)
            .build()
    }

    /** Runs the export and returns the saved gallery Uri. */
    suspend fun export(ctx: Context, project: Project, settings: ExportSettings, onProgress: (Int) -> Unit): Uri {
        val out = File(ctx.cacheDir, "kurdcat_export.mp4")
        out.delete()
        onProgress(0)
        val mix = if (project.audios.isNotEmpty()) {
            AudioMixer.render(ctx, project, File(ctx.cacheDir, "kurdcat_export_mix.wav"))
        } else null
        withContext(Dispatchers.Main) {
            val composition = buildComposition(ctx, project, settings, mix)
            val (w, h) = Pipeline.size(project, settings.shortSide)
            val done = CompletableDeferred<Unit>()
            val encoder = DefaultEncoderFactory.Builder(ctx)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(bitrate(w, h, settings.fps, settings.bitrate)).build()
                )
                .setEnableFallback(true)
                .build()
            val transformer = Transformer.Builder(ctx)
                .setVideoMimeType(if (settings.hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoder)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        done.complete(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        done.completeExceptionally(exportException)
                    }
                })
                .build()
            transformer.start(composition, out.absolutePath)
            try {
                coroutineScope {
                    val poll = launch {
                        val holder = ProgressHolder()
                        while (isActive) {
                            if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                            delay(250)
                        }
                    }
                    done.await()
                    poll.cancel()
                }
            } catch (e: Throwable) {
                transformer.cancel()
                throw e
            }
        }
        onProgress(100)
        return saveToGallery(ctx, out)
    }

    private suspend fun saveToGallery(ctx: Context, file: File): Uri = withContext(Dispatchers.IO) {
        val name = "Kurdcat_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Kurdcat")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: error("پاشەکەوتکردن سەرکەوتوو نەبوو")
            resolver.openOutputStream(uri)?.use { os -> file.inputStream().use { it.copyTo(os) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            file.delete()
            uri
        } else {
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: ctx.filesDir
            val dest = File(dir, name)
            file.copyTo(dest, overwrite = true)
            file.delete()
            suspendCancellableCoroutine { cont ->
                MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf("video/mp4")) { _, uri ->
                    cont.resume(uri ?: Uri.fromFile(dest))
                }
            }
        }
    }
}
