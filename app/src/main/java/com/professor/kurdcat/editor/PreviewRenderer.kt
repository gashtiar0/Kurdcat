package com.professor.kurdcat.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.professor.kurdcat.data.Crop
import com.professor.kurdcat.data.Project
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Everything the renderer needs, built on the main thread from the project. Immutable. */
class PreviewScene(
    val canvasAspect: Float,
    val clips: List<SceneClip>,
    val lut: IntArray?,               // N^3 ARGB, index r + g*N + b*N*N
    val layers: List<SceneLayer>,
    val passes: List<ScenePass>,
) {
    fun clipAt(ms: Long): SceneClip? {
        if (clips.isEmpty()) return null
        var lo = 0
        var hi = clips.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (clips[mid].startMs <= ms) lo = mid else hi = mid - 1
        }
        return clips[lo]
    }

    companion object {
        const val LUT_N = 25

        private var lutCache: Pair<Look, IntArray?>? = null

        private fun bake(look: Look): IntArray? {
            if (look.isIdentity) return null
            lutCache?.let { if (it.first == look) return it.second }
            val n = LUT_N
            val map = look.mapper()
            val rgb = FloatArray(3)
            val out = IntArray(n * n * n)
            for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
                rgb[0] = r / (n - 1f); rgb[1] = g / (n - 1f); rgb[2] = b / (n - 1f)
                map(rgb)
                out[r + g * n + b * n * n] = (0xFF shl 24) or ((rgb[0] * 255f + 0.5f).toInt() shl 16) or
                    ((rgb[1] * 255f + 0.5f).toInt() shl 8) or (rgb[2] * 255f + 0.5f).toInt()
            }
            lutCache = look to out
            return out
        }

        fun build(ctx: Context, p: Project): PreviewScene {
            val starts = p.clipStarts()
            val clips = p.clips.mapIndexed { i, c ->
                val next = p.clips.getOrNull(i + 1)
                SceneClip(
                    startMs = starts[i], durMs = c.outDurationMs, isImage = c.isImage, fill = c.fill,
                    rotation = c.rotation, flipH = c.flipH, flipV = c.flipV, crop = c.crop,
                    animator = ClipAnimator(c, c.outDurationMs, next?.transitionIn ?: "none", next?.transitionMs ?: 0),
                )
            }
            val passes = ArrayList<ScenePass>()
            fun spatial(sp: Pipeline.Spatial, s: Long, e: Long) {
                if (sp.sharpen > 0f) passes += ScenePass("sharpen", floatArrayOf(sp.sharpen, 0f, 0f, 0f), 1f, s, e, "تیژی")
                if (sp.vignette > 0f) passes += ScenePass("vignette", floatArrayOf(sp.vignette, 0.6f, 0f, 0f), 1f, s, e, "ڤینیێت")
                if (sp.grain > 0f) passes += ScenePass("grain", floatArrayOf(sp.grain * 0.25f, 0f, 0f, 0f), 1f, s, e, "دانەویلە")
            }
            spatial(Pipeline.spatial(p.filterId, p.filterIntensity, p.grade), Long.MIN_VALUE, Long.MAX_VALUE)
            val layers = p.layers.mapNotNull { l ->
                spatial(Pipeline.spatial(l.filterId, l.filterIntensity, l.grade), l.startMs, l.endMs)
                bake(Pipeline.layerLook(l))?.let { SceneLayer(l.startMs, l.endMs, it) }
            }
            for (fx in p.effects) {
                val def = FxLibrary.byId(fx.fxId) ?: continue
                passes += ScenePass(def.kind, def.p, fx.intensity, fx.startMs, fx.endMs, def.name)
            }
            return PreviewScene(
                canvasAspect = com.professor.kurdcat.data.AspectRatio.of(p.aspect).ratio,
                clips = clips,
                lut = bake(Pipeline.look(ctx, p)),
                layers = layers,
                passes = passes,
            )
        }
    }
}

class SceneClip(
    val startMs: Long, val durMs: Long, val isImage: Boolean, val fill: Boolean,
    val rotation: Int, val flipH: Boolean, val flipV: Boolean, val crop: Crop,
    val animator: ClipAnimator,
)

class SceneLayer(val startMs: Long, val endMs: Long, val lut: IntArray)

class ScenePass(val kind: String, val p: FloatArray, val intensity: Float, val startMs: Long, val endMs: Long, val name: String)

/**
 * Our own OpenGL preview. ExoPlayer only decodes into a SurfaceTexture; colour, effects, motion and
 * transitions are drawn here every frame, so changes appear instantly and nothing is rebuilt while playing.
 */
class PreviewRenderer(
    private val clock: () -> Long,
    private val onSurface: (Surface?) -> Unit,
    private val onError: (String) -> Unit,
) : GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {

    @Volatile var scene: PreviewScene? = null
        set(v) { field = v; requestRender() }
    @Volatile var videoW = 0
    @Volatile var videoH = 0
    @Volatile private var pendingImage: Bitmap? = null
    @Volatile private var frameAvailable = false
    var view: GLSurfaceView? = null

    private val main = Handler(Looper.getMainLooper())
    private var st: SurfaceTexture? = null
    private var surface: Surface? = null
    private var oesTex = 0
    private var imageTex = 0
    private var imageW = 0
    private var imageH = 0
    private val stMatrix = FloatArray(16)
    private val flipY = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)
    private val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

    private var viewW = 1
    private var viewH = 1
    private var fbW = 0
    private var fbH = 0
    private val fbTex = IntArray(2)
    private val fb = IntArray(2)

    private var lutTex = 0
    private var lutUploaded: IntArray? = null
    private var layerTex = 0
    private var layerUploaded: IntArray? = null

    private var progOes: Prog? = null
    private var progImg: Prog? = null
    private var progLut: Prog? = null
    private var progCopy: Prog? = null
    private val fxProgs = HashMap<String, Prog?>()
    private val reported = HashSet<String>()

    private val quad: FloatBuffer = floatBuffer(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 0f, 1f, -1f, 1f, 0f, 1f, 1f, 1f, 0f, 1f))
    private val srcPos: FloatBuffer = floatBuffer(FloatArray(8))
    private val srcUv: FloatBuffer = floatBuffer(FloatArray(8))
    private val ts = TState()
    private val p4 = FloatArray(4)
    private val q4 = FloatArray(4)

    fun requestRender() { view?.requestRender() }

    @Volatile private var lastImage: Bitmap? = null

    fun setImage(b: Bitmap?) {
        lastImage = b
        pendingImage = b
        requestRender()
    }

    fun setContinuous(on: Boolean) {
        main.post { view?.renderMode = if (on) GLSurfaceView.RENDERMODE_CONTINUOUSLY else GLSurfaceView.RENDERMODE_WHEN_DIRTY }
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture?) {
        frameAvailable = true
        requestRender()
    }

    // ------------------------------------------------------------------ GL lifecycle

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        fxProgs.clear()
        lutUploaded = null; layerUploaded = null; lutTex = 0; layerTex = 0
        imageTex = 0; fbW = 0; fbH = 0
        oesTex = genTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        val old = surface
        st?.release()
        val t = SurfaceTexture(oesTex)
        t.setOnFrameAvailableListener(this)
        st = t
        val s = Surface(t)
        surface = s
        main.post {
            onSurface(s)
            old?.release()
        }
        progOes = Prog.make(SRC_VERT, SRC_FRAG_OES) { onError("OES: $it") }
        progImg = Prog.make(SRC_VERT, SRC_FRAG_IMG) { onError("IMG: $it") }
        progLut = Prog.make(FxShaders.VERT, LUT_FRAG) { onError("LUT: $it") }
        progCopy = Prog.make(FxShaders.VERT, COPY_FRAG) { onError("COPY: $it") }
        pendingImage = lastImage // re-upload after the GL context was recreated
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
    }

    fun release() {
        view = null
        st?.release()
        st = null
    }

    // ------------------------------------------------------------------ drawing

    override fun onDrawFrame(gl: GL10?) {
        val tex = st
        if (frameAvailable && tex != null) {
            frameAvailable = false
            runCatching {
                tex.updateTexImage()
                tex.getTransformMatrix(stMatrix)
            }
        }
        pendingImage?.let { b ->
            pendingImage = null
            if (!b.isRecycled) {
                if (imageTex == 0) imageTex = genTexture(GLES20.GL_TEXTURE_2D)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, imageTex)
                runCatching { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0) }
                imageW = b.width
                imageH = b.height
            }
        }
        val sc = scene
        // frame buffer size: view size capped to 720 on the short side
        val k = min(1f, 720f / min(viewW, viewH))
        ensureFbos((viewW * k).toInt().coerceAtLeast(2), (viewH * k).toInt().coerceAtLeast(2))

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[0])
        GLES20.glViewport(0, 0, fbW, fbH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        var cur = 0
        if (sc != null) {
            val now = clock()
            val clip = sc.clipAt(now)
            if (clip != null) drawSource(sc, clip, now)
            if (sc.lut != null) {
                uploadLut(sc.lut, main = true)
                cur = lutPass(cur, lutTex)
            }
            for (l in sc.layers) {
                if (now < l.startMs || now >= l.endMs) continue
                uploadLut(l.lut, main = false)
                cur = lutPass(cur, layerTex)
                break
            }
            for (pass in sc.passes) {
                if (now < pass.startMs || now >= pass.endMs) continue
                val prog = fxProgram(pass) ?: continue
                val out = 1 - cur
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[out])
                GLES20.glViewport(0, 0, fbW, fbH)
                prog.use()
                bindQuad(prog)
                prog.matrix("uTransformationMatrix", identity)
                prog.matrix("uTexTransformationMatrix", identity)
                prog.tex("uTexSampler", fbTex[cur], 0, GLES20.GL_TEXTURE_2D)
                prog.f1("uTime", if (pass.startMs == Long.MIN_VALUE) now / 1000f else (now - pass.startMs) / 1000f)
                prog.f1("uIntensity", pass.intensity)
                prog.f2("uRes", fbW.toFloat(), fbH.toFloat())
                prog.f4("uP", pass.p)
                q4.fill(0f)
                prog.f4("uQ", q4)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                cur = out
            }
        }
        // to screen
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewW, viewH)
        val copy = progCopy ?: return
        copy.use()
        bindQuad(copy)
        copy.matrix("uTransformationMatrix", identity)
        copy.matrix("uTexTransformationMatrix", identity)
        copy.tex("uTexSampler", fbTex[cur], 0, GLES20.GL_TEXTURE_2D)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun lutPass(cur: Int, lut: Int): Int {
        val prog = progLut ?: return cur
        val out = 1 - cur
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[out])
        GLES20.glViewport(0, 0, fbW, fbH)
        prog.use()
        bindQuad(prog)
        prog.matrix("uTransformationMatrix", identity)
        prog.matrix("uTexTransformationMatrix", identity)
        prog.tex("uTexSampler", fbTex[cur], 0, GLES20.GL_TEXTURE_2D)
        prog.tex("uLut", lut, 1, GLES20.GL_TEXTURE_2D)
        prog.f1("uN", PreviewScene.LUT_N.toFloat())
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        return out
    }

    private fun drawSource(sc: PreviewScene, clip: SceneClip, now: Long) {
        val isImg = clip.isImage
        val prog = (if (isImg) progImg else progOes) ?: return
        val srcW = if (isImg) imageW else videoW
        val srcH = if (isImg) imageH else videoH
        if (srcW <= 0 || srcH <= 0 || (isImg && imageTex == 0)) return

        val t = clip.animator.state((now - clip.startMs).coerceIn(0, clip.durMs), ts)
        val cr = clip.crop
        val cw = (1f - cr.left - cr.right).coerceAtLeast(0.05f)
        val ch = (1f - cr.top - cr.bottom).coerceAtLeast(0.05f)
        var va = (srcW * cw) / (srcH * ch)
        val rotSteps = ((clip.rotation / 90) % 4 + 4) % 4
        if (rotSteps % 2 == 1) va = 1f / va
        val a = sc.canvasAspect
        // half extents of the picture in NDC
        var hw: Float
        var hh: Float
        if ((va > a) xor clip.fill) { hw = 1f; hh = a / va } else { hh = 1f; hw = va / a }
        val scale = (t.scale * ts.scale).coerceAtLeast(0.01f)
        val sx = ts.scaleX
        hw *= scale * sx
        hh *= scale
        val ang = Math.toRadians(-(t.rotation + ts.rot).toDouble())
        val ca = cos(ang).toFloat()
        val sa = sin(ang).toFloat()
        val tx = t.x + ts.x
        val ty = -(t.y + ts.y)
        // corners: bottom-left, bottom-right, top-left, top-right (triangle strip)
        val cxs = floatArrayOf(-1f, 1f, -1f, 1f)
        val cys = floatArrayOf(-1f, -1f, 1f, 1f)
        val pos = FloatArray(8)
        val uv = FloatArray(8)
        for (i in 0 until 4) {
            // aspect-corrected rotation
            val px = cxs[i] * hw * a
            val py = cys[i] * hh
            val rx = px * ca - py * sa
            val ry = px * sa + py * ca
            pos[i * 2] = rx / a + tx
            pos[i * 2 + 1] = ry + ty
            // display uv -> undo flip -> undo rotation -> crop
            var u = (cxs[i] + 1f) / 2f
            var v = (cys[i] + 1f) / 2f
            if (clip.flipH) u = 1f - u
            if (clip.flipV) v = 1f - v
            repeat(rotSteps) {
                val nu = 1f - v
                val nv = u
                u = nu; v = nv
            }
            uv[i * 2] = cr.left + u * cw
            uv[i * 2 + 1] = cr.bottom + v * ch
        }
        srcPos.position(0); srcPos.put(pos); srcPos.position(0)
        srcUv.position(0); srcUv.put(uv); srcUv.position(0)

        prog.use()
        prog.attrib("aPos", srcPos, 2)
        prog.attrib("aUv", srcUv, 2)
        prog.matrix("uST", if (isImg) flipY else stMatrix)
        if (isImg) prog.tex("uTex", imageTex, 0, GLES20.GL_TEXTURE_2D)
        else prog.tex("uTex", oesTex, 0, GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        p4[0] = (1f - (1f - ts.black) * t.opacity.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        p4[1] = ts.white.coerceIn(0f, 1f)
        p4[2] = ts.blur
        p4[3] = ts.glitch
        q4[0] = ts.pixel
        q4[1] = ts.iris
        q4[2] = ts.wipe
        q4[3] = (now - clip.startMs) / 1000f
        prog.f4("uP", p4)
        prog.f4("uQ", q4)
        prog.f2("uCanvas", fbW.toFloat(), fbH.toFloat())
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun fxProgram(pass: ScenePass): Prog? {
        if (fxProgs.containsKey(pass.kind)) return fxProgs[pass.kind]
        val p = Prog.make(FxShaders.VERT, FxShaders.fragment(pass.kind)) {
            if (reported.add(pass.kind)) onError("ئێفێکتی «${pass.name}» لەسەر ئەم مۆبایلە کار ناکات: $it")
        }
        fxProgs[pass.kind] = p
        return p
    }

    private fun uploadLut(data: IntArray, main: Boolean) {
        if (main && data === lutUploaded && lutTex != 0) return
        if (!main && data === layerUploaded && layerTex != 0) return
        val n = PreviewScene.LUT_N
        val bb = ByteBuffer.allocateDirect(n * n * n * 4).order(ByteOrder.nativeOrder())
        // texture layout: x = r + b*N, y = g
        for (g in 0 until n) for (b in 0 until n) for (r in 0 until n) {
            val c = data[r + g * n + b * n * n]
            bb.put(((c shr 16) and 0xFF).toByte()); bb.put(((c shr 8) and 0xFF).toByte()); bb.put((c and 0xFF).toByte()); bb.put(0xFF.toByte())
        }
        bb.position(0)
        if (main) {
            if (lutTex == 0) lutTex = genTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
            lutUploaded = data
        } else {
            if (layerTex == 0) layerTex = genTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, layerTex)
            layerUploaded = data
        }
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n * n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bb)
    }

    private fun ensureFbos(w: Int, h: Int) {
        if (w == fbW && h == fbH && fb[0] != 0) return
        if (fb[0] != 0) {
            GLES20.glDeleteFramebuffers(2, fb, 0)
            GLES20.glDeleteTextures(2, fbTex, 0)
        }
        fbW = w; fbH = h
        GLES20.glGenFramebuffers(2, fb, 0)
        for (i in 0 until 2) {
            fbTex[i] = genTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fbTex[i])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[i])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fbTex[i], 0)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun bindQuad(p: Prog) {
        quad.position(0)
        p.attrib("aFramePosition", quad, 4)
    }

    private fun genTexture(target: Int): Int {
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        GLES20.glBindTexture(target, t[0])
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return t[0]
    }

    /** Small GL program wrapper with cached locations. */
    class Prog private constructor(private val id: Int) {
        private val locs = HashMap<String, Int>()
        private fun u(n: String) = locs.getOrPut("u:$n") { GLES20.glGetUniformLocation(id, n) }
        private fun a(n: String) = locs.getOrPut("a:$n") { GLES20.glGetAttribLocation(id, n) }

        fun use() = GLES20.glUseProgram(id)
        fun attrib(n: String, buf: FloatBuffer, size: Int) {
            val l = a(n)
            if (l < 0) return
            buf.position(0)
            GLES20.glEnableVertexAttribArray(l)
            GLES20.glVertexAttribPointer(l, size, GLES20.GL_FLOAT, false, 0, buf)
        }
        fun matrix(n: String, m: FloatArray) { val l = u(n); if (l >= 0) GLES20.glUniformMatrix4fv(l, 1, false, m, 0) }
        fun f1(n: String, v: Float) { val l = u(n); if (l >= 0) GLES20.glUniform1f(l, v) }
        fun f2(n: String, a: Float, b: Float) { val l = u(n); if (l >= 0) GLES20.glUniform2f(l, a, b) }
        fun f4(n: String, v: FloatArray) { val l = u(n); if (l >= 0) GLES20.glUniform4f(l, v[0], v[1], v[2], v[3]) }
        fun tex(n: String, tex: Int, unit: Int, target: Int) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(target, tex)
            val l = u(n)
            if (l >= 0) GLES20.glUniform1i(l, unit)
        }

        companion object {
            private fun shader(type: Int, src: String, err: (String) -> Unit): Int {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, src)
                GLES20.glCompileShader(s)
                val ok = IntArray(1)
                GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                if (ok[0] == 0) {
                    err(GLES20.glGetShaderInfoLog(s).take(300))
                    GLES20.glDeleteShader(s)
                    return 0
                }
                return s
            }

            fun make(vs: String, fs: String, err: (String) -> Unit): Prog? {
                val v = shader(GLES20.GL_VERTEX_SHADER, vs, err)
                if (v == 0) return null
                val f = shader(GLES20.GL_FRAGMENT_SHADER, fs, err)
                if (f == 0) return null
                val p = GLES20.glCreateProgram()
                GLES20.glAttachShader(p, v)
                GLES20.glAttachShader(p, f)
                GLES20.glLinkProgram(p)
                val ok = IntArray(1)
                GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
                if (ok[0] == 0) {
                    err(GLES20.glGetProgramInfoLog(p).take(300))
                    return null
                }
                return Prog(p)
            }
        }
    }

    companion object {
        private fun floatBuffer(a: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

        private const val PREC = """#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

        const val SRC_VERT = """attribute vec2 aPos;
attribute vec2 aUv;
uniform mat4 uST;
varying vec2 vUv;
void main() {
  gl_Position = vec4(aPos, 0.0, 1.0);
  vUv = (uST * vec4(aUv, 0.0, 1.0)).xy;
}
"""

        private const val SRC_BODY = """
uniform vec4 uP;
uniform vec4 uQ;
uniform vec2 uCanvas;
varying vec2 vUv;
float rand(vec2 c) { return fract(sin(dot(c, vec2(12.9898, 78.233))) * 43758.5453); }
vec3 tx(vec2 uv) { return texture2D(uTex, uv).rgb; }
void main() {
  vec2 uv = vUv;
  if (uQ.x > 0.0) { float cells = 1.0 / (0.002 + uQ.x * 0.05); uv = (floor(uv * cells) + 0.5) / cells; }
  vec3 c;
  if (uP.z > 0.0) {
    vec2 dir = (uv - 0.5) * uP.z * 0.25;
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 8; i++) { acc += tx(uv - dir * (float(i) / 8.0)); }
    c = acc / 8.0;
  } else {
    c = tx(uv);
  }
  if (uP.w > 0.0) {
    float line = floor(gl_FragCoord.y / (uCanvas.y / 24.0));
    float r = rand(vec2(line, floor(uQ.w * 20.0)));
    float sh = (r - 0.5) * uP.w * 0.12;
    c = vec3(tx(uv + vec2(sh + uP.w * 0.02, 0.0)).r, tx(uv + vec2(sh, 0.0)).g, tx(uv + vec2(sh - uP.w * 0.02, 0.0)).b);
  }
  vec2 cp = gl_FragCoord.xy / uCanvas;
  float a = 1.0;
  if (uQ.y > 0.0) { vec2 d = cp - 0.5; d.x *= uCanvas.x / uCanvas.y; a *= step(length(d), (1.0 - uQ.y) * 1.2); }
  if (uQ.z > 0.0) { a *= step(cp.x, 1.0 - uQ.z); }
  if (uQ.z < 0.0) { a *= step(-uQ.z, cp.x); }
  c = mix(c, vec3(0.0), uP.x);
  c = mix(c, vec3(1.0), uP.y);
  gl_FragColor = vec4(c * a, 1.0);
}
"""

        const val SRC_FRAG_OES = "#extension GL_OES_EGL_image_external : require\n" + PREC +
            "uniform samplerExternalOES uTex;\n" + SRC_BODY

        const val SRC_FRAG_IMG = PREC + "uniform sampler2D uTex;\n" + SRC_BODY

        const val LUT_FRAG = "#version 100\n" + PREC + """uniform sampler2D uTexSampler;
uniform sampler2D uLut;
uniform float uN;
varying vec2 vTexSamplingCoord;
void main() {
  vec3 col = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  vec3 c = clamp(col, 0.0, 1.0) * (uN - 1.0);
  float b0 = floor(c.b);
  float b1 = min(b0 + 1.0, uN - 1.0);
  float f = c.b - b0;
  float w = uN * uN;
  vec2 u0 = vec2((c.r + 0.5 + b0 * uN) / w, (c.g + 0.5) / uN);
  vec2 u1 = vec2((c.r + 0.5 + b1 * uN) / w, (c.g + 0.5) / uN);
  gl_FragColor = vec4(mix(texture2D(uLut, u0).rgb, texture2D(uLut, u1).rgb, f), 1.0);
}
"""

        const val COPY_FRAG = "#version 100\n" + PREC + """uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
void main() { gl_FragColor = vec4(texture2D(uTexSampler, vTexSamplingCoord).rgb, 1.0); }
"""
    }
}
