package com.professor.kurdcat.editor

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import com.professor.kurdcat.data.AudioItem
import com.professor.kurdcat.data.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

@Serializable
data class LibSound(val id: String, val name: String, val file: String, val ms: Long, val mood: String = "")

@Serializable
data class LibIndex(val sfx: List<LibSound>, val music: List<LibSound>)

object AudioLibrary {
    @Volatile private var index: LibIndex? = null

    fun get(ctx: Context): LibIndex = index ?: synchronized(this) {
        index ?: runCatching {
            val text = ctx.assets.open("audio/library.json").use { it.readBytes().decodeToString() }
            Json { ignoreUnknownKeys = true }.decodeFromString(LibIndex.serializer(), text)
        }.getOrElse { LibIndex(emptyList(), emptyList()) }.also { index = it }
    }

    fun uri(s: LibSound) = "asset:///${s.file}"
}

/** Stereo 44.1 kHz float audio. */
class Pcm(val left: FloatArray, val right: FloatArray) {
    val frames get() = left.size
}

object AudioDecoder {
    const val SR = 44100
    private val cache = LinkedHashMap<String, Pcm>(8, 0.75f, true)
    private var cacheBytes = 0L

    private fun setSource(ctx: Context, ex: MediaExtractor, uri: String) {
        if (uri.startsWith("asset:///")) {
            val afd = ctx.assets.openFd(uri.removePrefix("asset:///"))
            ex.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
        } else {
            ex.setDataSource(ctx, Uri.parse(uri), null)
        }
    }

    fun durationMs(ctx: Context, uri: String): Long {
        val ex = MediaExtractor()
        return try {
            setSource(ctx, ex, uri)
            (0 until ex.trackCount).map { ex.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.let { if (it.containsKey(MediaFormat.KEY_DURATION)) it.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L } ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            ex.release()
        }
    }

    /** Decodes up to [maxMs] of audio (or all when <= 0). */
    suspend fun decode(ctx: Context, uri: String, maxMs: Long = 0): Pcm? = withContext(Dispatchers.IO) {
        val key = "$uri@$maxMs"
        synchronized(cache) { cache[key] }?.let { return@withContext it }
        val pcm = runCatching { decodeInternal(ctx, uri, maxMs) }.getOrNull() ?: return@withContext null
        synchronized(cache) {
            cache[key] = pcm
            cacheBytes += pcm.frames * 8L
            while (cacheBytes > 120L * 1024 * 1024 && cache.size > 1) {
                val first = cache.entries.first()
                cacheBytes -= first.value.frames * 8L
                cache.remove(first.key)
            }
        }
        pcm
    }

    private suspend fun decodeInternal(ctx: Context, uri: String, maxMs: Long): Pcm? {
        val ex = MediaExtractor()
        setSource(ctx, ex, uri)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { ex.release(); return null }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var floatPcm = false
        val outL = FloatArrayBuilder()
        val outR = FloatArrayBuilder()
        val info = MediaCodec.BufferInfo()
        var inDone = false
        var outDone = false
        val limitFrames = if (maxMs > 0) (maxMs * sr / 1000) else Long.MAX_VALUE
        var produced = 0L
        try {
            while (!outDone) {
                coroutineContext.ensureActive()
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val buf = codec.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0 || produced > limitFrames) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 5000)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floatPcm = of.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    oi >= 0 -> {
                        val buf = codec.getOutputBuffer(oi)!!
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val bb = buf.slice().order(ByteOrder.nativeOrder())
                        if (floatPcm) {
                            val fb = bb.asFloatBuffer()
                            val frames = fb.remaining() / ch
                            for (f in 0 until frames) {
                                val l = fb.get(f * ch)
                                outL.add(l)
                                outR.add(if (ch > 1) fb.get(f * ch + 1) else l)
                            }
                            produced += frames
                        } else {
                            val sb = bb.asShortBuffer()
                            val frames = sb.remaining() / ch
                            for (f in 0 until frames) {
                                val l = sb.get(f * ch) / 32768f
                                outL.add(l)
                                outR.add(if (ch > 1) sb.get(f * ch + 1) / 32768f else l)
                            }
                            produced += frames
                        }
                        codec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
        var l = outL.toArray()
        var r = outR.toArray()
        if (sr != SR && l.isNotEmpty()) {
            l = resample(l, sr, SR)
            r = resample(r, sr, SR)
        }
        return Pcm(l, r)
    }

    private fun resample(x: FloatArray, from: Int, to: Int): FloatArray {
        val n = (x.size.toLong() * to / from).toInt()
        val out = FloatArray(n)
        val step = from.toDouble() / to
        for (i in 0 until n) {
            val p = i * step
            val i0 = p.toInt()
            val f = (p - i0).toFloat()
            val a = x[min(i0, x.size - 1)]
            val b = x[min(i0 + 1, x.size - 1)]
            out[i] = a + (b - a) * f
        }
        return out
    }

    private class FloatArrayBuilder {
        private var a = FloatArray(1 shl 16)
        private var n = 0
        fun add(v: Float) {
            if (n == a.size) a = a.copyOf(a.size * 2)
            a[n++] = v
        }
        fun toArray() = a.copyOf(n)
    }
}

/** RBJ biquad filter. */
private class Biquad(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
    private val c0 = (b0 / a0).toFloat()
    private val c1 = (b1 / a0).toFloat()
    private val c2 = (b2 / a0).toFloat()
    private val d1 = (a1 / a0).toFloat()
    private val d2 = (a2 / a0).toFloat()
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f

    fun process(x: Float): Float {
        val y = c0 * x + c1 * x1 + c2 * x2 - d1 * y1 - d2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    companion object {
        private const val SR = AudioDecoder.SR.toDouble()
        fun lowShelf(f: Double, db: Float): Biquad {
            val a = 10.0.pow(db / 40.0); val w = 2 * PI * f / SR; val cs = cos(w); val sn = sin(w)
            val al = sn / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * al
            return Biquad(a * ((a + 1) - (a - 1) * cs + sa), 2 * a * ((a - 1) - (a + 1) * cs), a * ((a + 1) - (a - 1) * cs - sa),
                (a + 1) + (a - 1) * cs + sa, -2 * ((a - 1) + (a + 1) * cs), (a + 1) + (a - 1) * cs - sa)
        }
        fun highShelf(f: Double, db: Float): Biquad {
            val a = 10.0.pow(db / 40.0); val w = 2 * PI * f / SR; val cs = cos(w); val sn = sin(w)
            val al = sn / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * al
            return Biquad(a * ((a + 1) + (a - 1) * cs + sa), -2 * a * ((a - 1) + (a + 1) * cs), a * ((a + 1) + (a - 1) * cs - sa),
                (a + 1) - (a - 1) * cs + sa, 2 * ((a - 1) - (a + 1) * cs), (a + 1) - (a - 1) * cs - sa)
        }
        fun peak(f: Double, q: Double, db: Float): Biquad {
            val a = 10.0.pow(db / 40.0); val w = 2 * PI * f / SR; val al = sin(w) / (2 * q); val cs = cos(w)
            return Biquad(1 + al * a, -2 * cs, 1 - al * a, 1 + al / a, -2 * cs, 1 - al / a)
        }
    }
}

object AudioMixer {
    fun key(p: Project) = (p.audios.joinToString("#") { it.toString() } + "@" + p.durationMs).hashCode()

    /** Renders all audio layers of [p] into a stereo WAV covering the whole timeline. */
    suspend fun render(ctx: Context, p: Project, out: File): File? = withContext(Dispatchers.Default) {
        if (p.audios.isEmpty() || p.durationMs <= 0) return@withContext null
        val sr = AudioDecoder.SR
        val total = (p.durationMs * sr / 1000).toInt() + 1
        val mixL = FloatArray(total)
        val mixR = FloatArray(total)
        for (a in p.audios) {
            ensureActive()
            val need = if (a.loop) 0L else a.trimStartMs + a.lengthMs
            val pcm = AudioDecoder.decode(ctx, a.uri, need) ?: continue
            if (pcm.frames == 0) continue
            mixItem(a, pcm, mixL, mixR, sr, total)
        }
        // soft limiter
        for (i in 0 until total) {
            mixL[i] = softClip(mixL[i])
            mixR[i] = softClip(mixR[i])
        }
        writeWav(out, mixL, mixR, sr)
        out
    }

    private fun softClip(x: Float): Float = if (abs(x) < 0.8f) x else (0.8f + 0.2f * tanh((abs(x) - 0.8f) / 0.2f)) * if (x < 0) -1f else 1f

    private fun mixItem(a: AudioItem, pcm: Pcm, outL: FloatArray, outR: FloatArray, sr: Int, total: Int) {
        val start = (a.startMs * sr / 1000).toInt()
        val len = (a.lengthMs * sr / 1000).toInt()
        val trim = (a.trimStartMs * sr / 1000).toInt()
        val fi = (a.fadeInMs * sr / 1000).toInt()
        val fo = (a.fadeOutMs * sr / 1000).toInt()
        val eq = a.eqLow != 0f || a.eqMid != 0f || a.eqHigh != 0f
        val lsL = Biquad.lowShelf(120.0, a.eqLow); val lsR = Biquad.lowShelf(120.0, a.eqLow)
        val pkL = Biquad.peak(1000.0, 0.9, a.eqMid); val pkR = Biquad.peak(1000.0, 0.9, a.eqMid)
        val hsL = Biquad.highShelf(7000.0, a.eqHigh); val hsR = Biquad.highShelf(7000.0, a.eqHigh)
        // compressor
        val comp = a.compressor
        val thr = 10f.pow((-8f - 22f * comp) / 20f)
        val ratio = 1f + 5f * comp
        val makeup = if (comp > 0) 10f.pow(((8f + 22f * comp) * (1 - 1 / ratio) * 0.5f) / 20f) else 1f
        val att = exp(-1.0 / (0.005 * sr)).toFloat()
        val rel = exp(-1.0 / (0.08 * sr)).toFloat()
        var env = 0f
        // gate
        val gateThr = 0.004f + 0.05f * a.denoise
        var gateEnv = 0f
        var gateGain = 1f
        for (i in 0 until len) {
            val o = start + i
            if (o >= total) break
            if (o < 0) continue
            var s = trim + i
            if (s >= pcm.frames) {
                if (!a.loop) break
                s %= pcm.frames
            }
            var l = pcm.left[s]
            var r = pcm.right[s]
            if (eq) {
                l = hsL.process(pkL.process(lsL.process(l)))
                r = hsR.process(pkR.process(lsR.process(r)))
            }
            if (a.denoise > 0f) {
                val lvl = max(abs(l), abs(r))
                gateEnv = if (lvl > gateEnv) lvl else gateEnv * 0.9995f
                val target = if (gateEnv > gateThr) 1f else 0.08f
                gateGain += (target - gateGain) * 0.002f
                l *= gateGain; r *= gateGain
            }
            if (comp > 0f) {
                val lvl = max(abs(l), abs(r))
                env = if (lvl > env) att * env + (1 - att) * lvl else rel * env + (1 - rel) * lvl
                val g = if (env > thr) (thr * (env / thr).pow(1f / ratio)) / env else 1f
                l *= g * makeup; r *= g * makeup
            }
            var gain = a.volume
            if (fi > 0 && i < fi) gain *= i.toFloat() / fi
            if (fo > 0 && i > len - fo) gain *= (len - i).toFloat() / fo
            outL[o] += l * gain
            outR[o] += r * gain
        }
    }

    fun writeWav(f: File, l: FloatArray, r: FloatArray, sr: Int) {
        val n = l.size
        val dataBytes = n * 4
        DataOutputStream(FileOutputStream(f).buffered(1 shl 16)).use { out ->
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.writeBytes("RIFF"); le32(36 + dataBytes); out.writeBytes("WAVE")
            out.writeBytes("fmt "); le32(16); le16(1); le16(2); le32(sr); le32(sr * 4); le16(4); le16(16)
            out.writeBytes("data"); le32(dataBytes)
            val buf = ByteBuffer.allocate(4096 * 4).order(ByteOrder.LITTLE_ENDIAN)
            var i = 0
            while (i < n) {
                buf.clear()
                var k = 0
                while (k < 4096 && i < n) {
                    buf.putShort((l[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                    buf.putShort((r[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                    k++; i++
                }
                out.write(buf.array(), 0, buf.position())
            }
        }
    }
}

/** Simple voice recorder writing a mono WAV file. */
class VoiceRecorder(private val file: File) {
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile var level = 0f
        private set
    var startedAt = 0L
        private set

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val sr = 44100
        val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 8192) * 2)
        }.getOrNull() ?: return false
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        rec = r
        running = true
        startedAt = System.currentTimeMillis()
        r.startRecording()
        thread = Thread {
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0)
                raf.write(ByteArray(44))
                val buf = ShortArray(2048)
                val bytes = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
                var total = 0
                while (running) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    bytes.clear()
                    var peak = 0
                    for (i in 0 until n) { bytes.putShort(buf[i]); peak = max(peak, abs(buf[i].toInt())) }
                    level = peak / 32768f
                    raf.write(bytes.array(), 0, n * 2)
                    total += n * 2
                }
                // header
                raf.seek(0)
                val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                h.put("RIFF".toByteArray()); h.putInt(36 + total); h.put("WAVE".toByteArray())
                h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1); h.putInt(sr); h.putInt(sr * 2); h.putShort(2); h.putShort(16)
                h.put("data".toByteArray()); h.putInt(total)
                raf.write(h.array())
            }
        }.also { it.start() }
        return true
    }

    fun stop(): Long {
        running = false
        runCatching { rec?.stop() }
        thread?.join(2000)
        rec?.release()
        rec = null
        return System.currentTimeMillis() - startedAt
    }
}
