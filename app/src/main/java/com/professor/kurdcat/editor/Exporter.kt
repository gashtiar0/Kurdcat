package com.professor.kurdcat.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Spannable
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.professor.kurdcat.R
import com.professor.kurdcat.data.AspectRatio
import com.professor.kurdcat.data.Project
import com.professor.kurdcat.data.TextItem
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
private class TimedText(
    private val span: SpannableString,
    private val startUs: Long,
    private val endUs: Long,
    private val shown: OverlaySettings,
    private val hidden: OverlaySettings,
) : TextOverlay() {
    override fun getText(presentationTimeUs: Long): SpannableString = span
    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
        if (presentationTimeUs in startUs until endUs) shown else hidden
}

@UnstableApi
object Exporter {

    fun volumeProcessor(volume: Float): AudioProcessor {
        val p = ChannelMixingAudioProcessor()
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(volume))
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(volume))
        return p
    }

    private fun textOverlay(ctx: Context, t: TextItem, frameW: Int): TextureOverlay {
        val span = SpannableString(t.text.ifBlank { " " })
        val all = Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        val px = (t.sizePx * frameW / 1080f).toInt().coerceAtLeast(8)
        span.setSpan(AbsoluteSizeSpan(px), 0, span.length, all)
        span.setSpan(ForegroundColorSpan(t.color.toInt()), 0, span.length, all)
        if (t.background) span.setSpan(BackgroundColorSpan(0xAA000000.toInt()), 0, span.length, all)
        if (Build.VERSION.SDK_INT >= 28) {
            val tf: Typeface? = runCatching { ResourcesCompat.getFont(ctx, R.font.vazirmatn_bold) }.getOrNull()
            if (tf != null) span.setSpan(TypefaceSpan(tf), 0, span.length, all)
        }
        val ndcX = t.x * 2f - 1f
        val ndcY = 1f - t.y * 2f
        val shown = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .build()
        val hidden = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .setAlphaScale(0f)
            .build()
        return TimedText(span, t.startMs * 1000, t.endMs * 1000, shown, hidden)
    }

    fun buildComposition(ctx: Context, project: Project, shortSide: Int): Composition {
        val aspect = AspectRatio.of(project.aspect)
        val (w, h) = aspect.size(shortSide)
        val presentation = Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)

        val items = project.clips.map { c ->
            val uri = Uri.parse(c.uri)
            val video = ArrayList<Effect>()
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
            if (!c.isImage && c.speed != 1f) {
                video += SpeedChangeEffect(c.speed)
                audio += SonicAudioProcessor().apply { setSpeed(c.speed) }
            }
            if (!c.isImage && c.volume != 1f) audio += volumeProcessor(c.volume)
            video += presentation
            val b = EditedMediaItem.Builder(mediaItem).setEffects(Effects(audio, video))
            if (c.isImage) b.setFrameRate(30)
            b.build()
        }

        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences += EditedMediaItemSequence(items, false)
        project.music?.let { m ->
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(m.uri)))
                .setRemoveVideo(true)
                .setEffects(Effects(listOf(volumeProcessor(m.volume)), emptyList()))
                .build()
            sequences += EditedMediaItemSequence(listOf(musicItem), true)
        }

        val global = ArrayList<Effect>()
        global += Filters.effects(Filters.params(project.filterId, project.filterIntensity, project.adjust))
        if (project.texts.isNotEmpty()) {
            val overlays = project.texts.map { textOverlay(ctx, it, w) }
            global += OverlayEffect(ImmutableList.copyOf(overlays))
        }

        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), global))
            .experimentalSetForceAudioTrack(true)
            .build()
    }

    /** Runs the export and returns the saved gallery Uri. */
    suspend fun export(ctx: Context, project: Project, shortSide: Int, onProgress: (Int) -> Unit): Uri {
        val out = File(ctx.cacheDir, "kurdcat_export.mp4")
        out.delete()
        withContext(Dispatchers.Main) {
            val composition = buildComposition(ctx, project, shortSide)
            val done = CompletableDeferred<Unit>()
            val transformer = Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        done.complete(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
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
                            if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(holder.progress)
                            }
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
