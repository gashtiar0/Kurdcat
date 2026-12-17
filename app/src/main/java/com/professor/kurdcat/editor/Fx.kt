package com.professor.kurdcat.editor

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/** A shader effect from the library. */
data class FxDef(
    val id: String,
    val name: String,
    val category: String,
    val kind: String,
    val p: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    /** Preview colours for the card. */
    val c1: Long = 0xFF8E7BF0,
    val c2: Long = 0xFF5B6CF0,
)

/** Supplies uniforms each frame. Time is in seconds, local to the effect. */
fun interface FxUniforms {
    fun at(presentationTimeUs: Long, out: FxFrame)
}

class FxFrame {
    var time = 0f
    var intensity = 1f
    val p = FloatArray(4)
    val q = FloatArray(4)
}

object FxShaders {
    const val VERT = """#version 100
attribute vec4 aFramePosition;
uniform mat4 uTransformationMatrix;
uniform mat4 uTexTransformationMatrix;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = uTransformationMatrix * aFramePosition;
  vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
  vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
}
"""

    private const val HEAD = """#version 100
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform float uTime;
uniform float uIntensity;
uniform vec2 uRes;
uniform vec4 uP;
uniform vec4 uQ;
varying vec2 vTexSamplingCoord;
float rand(vec2 c) { return fract(sin(dot(c, vec2(12.9898, 78.233))) * 43758.5453); }
float noise(vec2 p) {
  vec2 i = floor(p); vec2 f = fract(p);
  float a = rand(i); float b = rand(i + vec2(1.0, 0.0));
  float c = rand(i + vec2(0.0, 1.0)); float d = rand(i + vec2(1.0, 1.0));
  vec2 u = f * f * (3.0 - 2.0 * f);
  return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
}
vec4 tex(vec2 uv) { return texture2D(uTexSampler, clamp(uv, 0.001, 0.999)); }
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
vec3 hsv(float h, float s, float v) {
  vec3 k = clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
  return v * mix(vec3(1.0), k, s);
}
vec3 blur9(vec2 uv, float r) {
  vec2 px = r / uRes;
  vec3 s = tex(uv).rgb * 0.2;
  s += tex(uv + vec2(px.x, 0.0)).rgb * 0.1; s += tex(uv - vec2(px.x, 0.0)).rgb * 0.1;
  s += tex(uv + vec2(0.0, px.y)).rgb * 0.1; s += tex(uv - vec2(0.0, px.y)).rgb * 0.1;
  s += tex(uv + px).rgb * 0.1; s += tex(uv - px).rgb * 0.1;
  s += tex(uv + vec2(px.x, -px.y)).rgb * 0.1; s += tex(uv + vec2(-px.x, px.y)).rgb * 0.1;
  return s;
}
float sobel(vec2 uv) {
  vec2 px = 1.0 / uRes;
  float tl = luma(tex(uv + vec2(-px.x, px.y)).rgb); float t = luma(tex(uv + vec2(0.0, px.y)).rgb); float tr = luma(tex(uv + px).rgb);
  float l = luma(tex(uv - vec2(px.x, 0.0)).rgb); float r = luma(tex(uv + vec2(px.x, 0.0)).rgb);
  float bl = luma(tex(uv - px).rgb); float b = luma(tex(uv - vec2(0.0, px.y)).rgb); float br = luma(tex(uv + vec2(px.x, -px.y)).rgb);
  float gx = -tl - 2.0 * l - bl + tr + 2.0 * r + br;
  float gy = -bl - 2.0 * b - br + tl + 2.0 * t + tr;
  return sqrt(gx * gx + gy * gy);
}
void main() {
  vec2 uv = vTexSamplingCoord;
  vec4 src = tex(uv);
  float t = uTime;
  float asp = uRes.x / uRes.y;
  vec3 o = src.rgb;
"""

    private const val TAIL = """
  gl_FragColor = vec4(mix(src.rgb, clamp(o, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), 1.0);
}
"""

    /** Fragment bodies; they read uv/src/t/asp/uP and write `o`. */
    val bodies: Map<String, String> = mapOf(
        "vignette" to """
  float d = distance(uv, vec2(0.5)) * 1.41;
  o = src.rgb * (1.0 - smoothstep(1.0 - uP.y, 1.0, d) * uP.x);
""",
        "grain" to """
  float n = rand(uv * uRes + fract(t * 7.0) * 113.0) - 0.5;
  o = src.rgb + n * uP.x;
""",
        "sharpen" to """
  vec3 b = blur9(uv, 1.0);
  o = src.rgb + (src.rgb - b) * uP.x * 2.0;
""",
        "scanlines" to """
  float s = sin(uv.y * uRes.y * 3.14159 / uP.x) * 0.5 + 0.5;
  o = src.rgb * (1.0 - uP.y * s);
""",
        "rgbsplit" to """
  float a = uP.x * (uP.y > 0.5 ? (0.5 + 0.5 * sin(t * 9.0)) : 1.0);
  vec2 dir = vec2(cos(uP.z), sin(uP.z)) * a;
  o = vec3(tex(uv + dir).r, src.g, tex(uv - dir).b);
""",
        "glitch" to """
  float line = floor(uv.y * uP.x);
  float r = rand(vec2(line, floor(t * uP.y)));
  float shift = r > 0.75 ? (r - 0.75) * uP.z : 0.0;
  float burst = step(0.6, rand(vec2(floor(t * uP.y), 3.0)));
  vec2 u2 = uv + vec2(shift * burst, 0.0);
  o = vec3(tex(u2 + vec2(0.012 * r * burst, 0.0)).r, tex(u2).g, tex(u2 - vec2(0.012 * r * burst, 0.0)).b);
""",
        "vhs" to """
  vec2 u2 = uv + vec2(sin(uv.y * 60.0 + t * 4.0) * 0.0015 + (noise(vec2(t * 30.0, uv.y * 80.0)) - 0.5) * 0.004 * uP.x, 0.0);
  vec3 c = vec3(tex(u2 + vec2(0.004, 0.0)).r, tex(u2).g, tex(u2 - vec2(0.004, 0.0)).b);
  c = mix(vec3(luma(c)), c, 0.75);
  c *= 0.9 + 0.1 * sin(uv.y * uRes.y * 1.5);
  c += (rand(uv * t) - 0.5) * 0.08 * uP.x;
  float band = smoothstep(0.0, 0.02, abs(fract(uv.y - t * 0.15) - 0.5));
  o = c * (0.85 + 0.15 * band);
""",
        "pixelate" to """
  vec2 cells = uRes / uP.x;
  o = tex((floor(uv * cells) + 0.5) / cells).rgb;
""",
        "posterize" to """
  o = floor(src.rgb * uP.x + 0.5) / uP.x;
""",
        "mirror" to """
  vec2 u2 = uv;
  if (uP.x < 0.5) { u2.x = u2.x > 0.5 ? 1.0 - u2.x : u2.x; }
  else if (uP.x < 1.5) { u2.x = u2.x < 0.5 ? 1.0 - u2.x : u2.x; }
  else if (uP.x < 2.5) { u2.y = u2.y > 0.5 ? 1.0 - u2.y : u2.y; }
  else { u2 = 0.5 - abs(u2 - 0.5); }
  o = tex(u2).rgb;
""",
        "kaleido" to """
  vec2 d = uv - 0.5; d.x *= asp;
  float r = length(d);
  float a = atan(d.y, d.x) + t * uP.y;
  float seg = 6.28318 / uP.x;
  a = mod(a, seg); a = abs(a - seg * 0.5);
  vec2 u2 = vec2(cos(a), sin(a)) * r; u2.x /= asp;
  o = tex(u2 + 0.5).rgb;
""",
        "shake" to """
  vec2 off = vec2(noise(vec2(t * uP.y, 1.3)) - 0.5, noise(vec2(4.7, t * uP.y)) - 0.5) * uP.x;
  o = tex((uv - 0.5) / (1.0 + uP.x * 1.2) + 0.5 + off).rgb;
""",
        "zoompulse" to """
  float beat = pow(0.5 + 0.5 * cos(t * uP.y * 6.28318), 4.0);
  float s = 1.0 + uP.x * beat;
  o = tex((uv - 0.5) / s + 0.5).rgb;
""",
        "swirl" to """
  vec2 d = uv - 0.5; d.x *= asp;
  float r = length(d);
  float a = uP.x * (1.0 - smoothstep(0.0, 0.6, r)) * (uP.y > 0.5 ? sin(t * 1.5) : 1.0);
  float s = sin(a); float c = cos(a);
  vec2 u2 = vec2(d.x * c - d.y * s, d.x * s + d.y * c); u2.x /= asp;
  o = tex(u2 + 0.5).rgb;
""",
        "bulge" to """
  vec2 d = uv - 0.5;
  float r = length(d);
  float k = uP.x * (uP.y > 0.5 ? (0.5 + 0.5 * sin(t * 3.0)) : 1.0);
  o = tex(0.5 + d * (1.0 - k * (0.5 - r) * (0.5 - r) * 4.0)).rgb;
""",
        "wave" to """
  vec2 u2 = uv;
  u2.x += sin(uv.y * uP.y + t * uP.z) * uP.x;
  u2.y += cos(uv.x * uP.y * 0.7 + t * uP.z) * uP.x * uP.w;
  o = tex(u2).rgb;
""",
        "zoomblur" to """
  vec2 dir = (uv - 0.5) * uP.x * (uP.y > 0.5 ? (0.5 + 0.5 * sin(t * 4.0)) : 1.0);
  vec3 acc = vec3(0.0);
  for (int i = 0; i < 10; i++) { acc += tex(uv - dir * (float(i) / 10.0)).rgb; }
  o = acc / 10.0;
""",
        "motionblur" to """
  vec2 dir = vec2(cos(uP.y), sin(uP.y)) * uP.x;
  vec3 acc = vec3(0.0);
  for (int i = 0; i < 10; i++) { acc += tex(uv + dir * (float(i) / 9.0 - 0.5)).rgb; }
  o = acc / 10.0;
""",
        "glow" to """
  vec3 b = (blur9(uv, uP.x) + blur9(uv, uP.x * 2.0)) * 0.5;
  o = src.rgb + max(b - uP.z, 0.0) * uP.y;
""",
        "dreamy" to """
  vec3 b = blur9(uv, uP.x);
  o = mix(src.rgb, max(src.rgb, b), 0.7) * (1.0 + uP.y * 0.2) + vec3(0.04, 0.02, 0.06) * uP.y;
""",
        "sketch" to """
  float e = sobel(uv);
  o = vec3(1.0 - clamp(e * uP.x, 0.0, 1.0));
  if (uP.y > 0.5) o *= mix(vec3(1.0), src.rgb * 1.4, 0.5);
""",
        "neon" to """
  float e = clamp(sobel(uv) * uP.x, 0.0, 1.0);
  vec3 col = hsv(fract(uP.y + t * uP.z + uv.y * 0.3), 0.9, 1.0);
  o = src.rgb * 0.25 + col * e * 1.6;
""",
        "emboss" to """
  vec2 px = 1.0 / uRes;
  float a = luma(tex(uv - px).rgb); float b = luma(tex(uv + px).rgb);
  o = vec3(0.5 + (b - a) * uP.x);
""",
        "invert" to """
  o = 1.0 - src.rgb;
""",
        "thermal" to """
  float l = luma(src.rgb);
  vec3 a = vec3(0.0, 0.0, 0.5); vec3 b = vec3(0.0, 0.9, 0.9); vec3 c = vec3(1.0, 1.0, 0.0); vec3 d = vec3(1.0, 0.1, 0.0);
  o = l < 0.33 ? mix(a, b, l / 0.33) : (l < 0.66 ? mix(b, c, (l - 0.33) / 0.33) : mix(c, d, (l - 0.66) / 0.34));
""",
        "nightvision" to """
  float l = luma(src.rgb) * 1.6 + (rand(uv * t) - 0.5) * 0.25;
  float v = 1.0 - smoothstep(0.35, 0.75, distance(uv, vec2(0.5)));
  o = vec3(0.1, 1.0, 0.2) * l * v * (0.9 + 0.1 * sin(uv.y * uRes.y));
""",
        "duotone" to """
  float l = smoothstep(0.05, 0.95, luma(src.rgb));
  o = mix(hsv(uP.x, 0.8, 0.25), hsv(uP.y, 0.6, 1.0), l);
""",
        "oldfilm" to """
  float l = luma(src.rgb);
  vec3 c = vec3(l) * vec3(1.07, 0.74, 0.43) * 1.1;
  c *= 0.92 + 0.08 * rand(vec2(floor(t * 18.0), 1.0));
  float sx = rand(vec2(floor(t * 6.0), 2.0));
  c *= 1.0 - 0.6 * smoothstep(0.0015, 0.0, abs(uv.x - sx)) * step(0.5, rand(vec2(floor(t * 6.0), 3.0)));
  c += (rand(uv * uRes + t) - 0.5) * 0.12;
  c *= 1.0 - smoothstep(0.45, 0.85, distance(uv, vec2(0.5)));
  o = mix(src.rgb, c, uP.x);
""",
        "lightleak" to """
  vec2 p1 = vec2(0.15 + 0.2 * sin(t * 0.7), 0.8 + 0.1 * cos(t * 0.5));
  vec2 p2 = vec2(0.9 + 0.1 * cos(t * 0.6), 0.2 + 0.2 * sin(t * 0.4));
  float a = smoothstep(0.7, 0.0, distance(uv, p1)); float b = smoothstep(0.6, 0.0, distance(uv, p2));
  o = src.rgb + hsv(uP.x, 0.75, 1.0) * a * 0.6 + hsv(uP.y, 0.7, 1.0) * b * 0.5;
""",
        "sparkle" to """
  vec2 g = uv * vec2(uP.x * asp, uP.x);
  vec2 id = floor(g); vec2 f = fract(g) - 0.5;
  float rnd = rand(id);
  vec2 jitter = vec2(rand(id + 1.7), rand(id + 3.1)) - 0.5;
  float tw = 0.5 + 0.5 * sin(t * (2.0 + rnd * 4.0) + rnd * 6.28);
  float d = length(f - jitter * 0.6);
  float star = smoothstep(0.08 * uP.y, 0.0, d) + smoothstep(0.02, 0.0, abs(f.x - jitter.x * 0.6)) * smoothstep(0.25, 0.0, abs(f.y - jitter.y * 0.6)) * 0.4 + smoothstep(0.02, 0.0, abs(f.y - jitter.y * 0.6)) * smoothstep(0.25, 0.0, abs(f.x - jitter.x * 0.6)) * 0.4;
  o = src.rgb + hsv(uP.z + rnd * 0.1, 0.4, 1.0) * star * tw * step(0.55, rnd);
""",
        "bokeh" to """
  vec3 acc = vec3(0.0);
  for (int i = 0; i < 14; i++) {
    float fi = float(i);
    vec2 c = vec2(rand(vec2(fi, 1.0)), fract(rand(vec2(fi, 2.0)) + t * 0.03 * (0.5 + rand(vec2(fi, 3.0)))));
    float r = 0.04 + 0.08 * rand(vec2(fi, 4.0));
    vec2 d = uv - c; d.x *= asp;
    acc += hsv(uP.x + rand(vec2(fi, 5.0)) * 0.15, 0.6, 1.0) * smoothstep(r, r * 0.85, length(d)) * 0.25;
  }
  o = src.rgb * 0.85 + acc;
""",
        "snow" to """
  vec3 c = src.rgb;
  for (int k = 0; k < 3; k++) {
    float fk = float(k) + 1.0;
    vec2 g = vec2(uv.x * asp, uv.y + t * 0.12 * fk) * (6.0 * fk);
    g.x += sin(t * 0.8 + g.y * 0.5) * 0.3;
    vec2 id = floor(g); vec2 f = fract(g) - 0.5;
    float r = rand(id);
    float d = length(f - (vec2(rand(id + 2.0), rand(id + 5.0)) - 0.5) * 0.7);
    c += vec3(smoothstep(0.08 / fk, 0.0, d) * step(0.6, r) * uP.x);
  }
  o = c;
""",
        "rain" to """
  vec3 c = src.rgb * 0.85;
  vec2 g = vec2(uv.x * 60.0 * asp + uv.y * 8.0, uv.y * 4.0 + t * uP.y);
  vec2 id = floor(g); vec2 f = fract(g);
  float r = rand(vec2(id.x, id.y));
  float drop = step(0.85, r) * smoothstep(0.0, 0.1, f.x) * smoothstep(0.2, 0.1, f.x) * smoothstep(1.0, 0.0, f.y);
  o = c + vec3(0.7, 0.8, 1.0) * drop * uP.x;
""",
        "strobe" to """
  float f = step(0.5, fract(t * uP.x));
  o = mix(src.rgb, vec3(1.0), f * uP.y);
""",
        "chroma" to """
  vec2 d = (uv - 0.5) * uP.x;
  o = vec3(tex(uv + d).r, src.g, tex(uv - d).b);
""",
        "halftone" to """
  float s = uP.x;
  vec2 g = uv * uRes / s;
  vec2 c = (floor(g) + 0.5) * s / uRes;
  float l = luma(tex(c).rgb);
  float d = length(fract(g) - 0.5);
  float dt = smoothstep(0.5 * sqrt(1.0 - l) + 0.05, 0.5 * sqrt(1.0 - l), d);
  o = uP.y > 0.5 ? tex(c).rgb * (1.0 - dt) + dt : vec3(dt);
""",
        "crt" to """
  vec2 d = uv - 0.5;
  vec2 u2 = 0.5 + d * (1.0 + dot(d, d) * uP.x);
  vec3 c = vec3(tex(u2 + vec2(0.002, 0.0)).r, tex(u2).g, tex(u2 - vec2(0.002, 0.0)).b);
  c *= 0.85 + 0.15 * sin(u2.y * uRes.y * 1.6);
  c *= 1.0 - smoothstep(0.42, 0.52, max(abs(u2.x - 0.5), abs(u2.y - 0.5)));
  o = c;
""",
        "split" to """
  vec2 g = uv * uP.x;
  o = tex(fract(g)).rgb;
  if (uP.y > 0.5) { float m = mod(floor(g.x) + floor(g.y), 2.0); o = mix(o, vec3(luma(o)), m); }
""",
        "letterbox" to """
  float b = uP.x;
  o = (uv.y < b || uv.y > 1.0 - b) ? vec3(0.0) : src.rgb;
""",
        "sunrays" to """
  vec2 d = uv - vec2(uP.z, uP.w); d.x *= asp;
  float r = length(d);
  float a = atan(d.y, d.x) + t * uP.y;
  float rays = smoothstep(0.3, 1.0, 0.5 + 0.5 * cos(a * 21.0));
  float fall = exp(-r * 2.2);
  float core = smoothstep(0.16, 0.0, r);
  o = src.rgb + vec3(1.0, 0.75, 0.2) * (rays * fall * uP.x + core * 0.8);
""",
        "huecycle" to """
  vec3 c = src.rgb;
  float a = t * uP.x * 6.28318;
  float y = dot(c, vec3(0.299, 0.587, 0.114));
  float i = dot(c, vec3(0.596, -0.274, -0.322));
  float q = dot(c, vec3(0.211, -0.523, 0.312));
  float i2 = i * cos(a) - q * sin(a); float q2 = i * sin(a) + q * cos(a);
  o = vec3(y + 0.956 * i2 + 0.621 * q2, y - 0.272 * i2 - 0.647 * q2, y - 1.106 * i2 + 1.703 * q2);
""",
        "tiltshift" to """
  float amt = smoothstep(uP.y, 0.5, abs(uv.y - 0.5));
  vec3 b = (blur9(uv, uP.x) + blur9(uv, uP.x * 2.5)) * 0.5;
  o = mix(src.rgb, b, amt) * (1.0 + 0.15 * amt);
  o = mix(vec3(luma(o)), o, 1.25);
""",
        "colorpop" to """
  vec3 c = src.rgb;
  float mx = max(c.r, max(c.g, c.b)); float mn = min(c.r, min(c.g, c.b));
  float h = 0.0;
  if (mx > mn) {
    if (mx == c.r) h = mod((c.g - c.b) / (mx - mn), 6.0);
    else if (mx == c.g) h = (c.b - c.r) / (mx - mn) + 2.0;
    else h = (c.r - c.g) / (mx - mn) + 4.0;
  }
  h /= 6.0;
  float dh = abs(h - uP.x); dh = min(dh, 1.0 - dh);
  float keep = smoothstep(uP.y, uP.y * 0.5, dh) * smoothstep(0.1, 0.25, mx - mn);
  o = mix(vec3(luma(c)), c * 1.1, keep);
""",
        "heat" to """
  vec2 u2 = uv + vec2(noise(vec2(uv.y * 20.0, t * 3.0)) - 0.5, noise(vec2(uv.x * 20.0, t * 2.0)) - 0.5) * uP.x;
  o = tex(u2).rgb;
""",
        "frame" to """
  vec2 d = abs(uv - 0.5) * vec2(asp, 1.0);
  vec2 hs = vec2(0.5 * asp, 0.5) - uP.x;
  float rr = uP.y;
  float dist = length(max(d - hs + rr, 0.0)) - rr;
  vec3 col = uP.z > 0.5 ? hsv(fract(t * 0.2), 0.7, 1.0) : vec3(1.0);
  o = dist > 0.0 ? col : src.rgb;
""",
        "spotlight" to """
  vec2 c = vec2(0.5 + 0.25 * sin(t * uP.y), 0.5 + 0.2 * cos(t * uP.y * 1.3));
  vec2 d = uv - c; d.x *= asp;
  o = src.rgb * mix(1.0 - uP.x, 1.15, smoothstep(0.35, 0.15, length(d)));
""",
        "jelly" to """
  vec2 d = uv - 0.5;
  float s = 1.0 + sin(t * 8.0) * uP.x;
  d.x /= s; d.y *= s;
  o = tex(d + 0.5).rgb;
""",
        "flag" to """
  float l = luma(src.rgb);
  vec3 band = uv.y > 0.6667 ? vec3(0.85, 0.15, 0.2) : (uv.y > 0.3333 ? vec3(1.0) : vec3(0.15, 0.65, 0.3));
  vec2 d = uv - 0.5; d.x *= asp;
  float sun = smoothstep(0.14, 0.12, length(d));
  float rays = step(0.0, cos(atan(d.y, d.x) * 21.0 + t)) * smoothstep(0.24, 0.14, length(d)) * smoothstep(0.1, 0.14, length(d));
  vec3 c = mix(src.rgb, band * (0.4 + 0.8 * l), uP.x);
  o = mix(c, vec3(1.0, 0.78, 0.15), max(sun, rays) * uP.y);
""",
        "dust" to """
  vec3 c = src.rgb;
  for (int i = 0; i < 24; i++) {
    float fi = float(i);
    vec2 p = vec2(fract(rand(vec2(fi, 0.3)) + t * 0.02 * (rand(vec2(fi, 0.9)) - 0.5)), fract(rand(vec2(fi, 1.7)) + t * 0.015 * rand(vec2(fi, 2.3))));
    vec2 d = uv - p; d.x *= asp;
    c += vec3(1.0, 0.9, 0.7) * smoothstep(0.006, 0.0, length(d)) * (0.5 + 0.5 * sin(t * 2.0 + fi)) * uP.x;
  }
  o = c;
""",
        "fadecolor" to """
  o = mix(src.rgb, hsv(uP.x, uP.y, uP.z), 0.5 + 0.5 * sin(t * uP.w));
""",
        "rgbshake" to """
  float k = pow(0.5 + 0.5 * cos(t * uP.y * 6.28318), 6.0) * uP.x;
  vec2 u2 = (uv - 0.5) / (1.0 + k * 2.0) + 0.5;
  o = vec3(tex(u2 + vec2(k, 0.0)).r, tex(u2).g, tex(u2 - vec2(k, 0.0)).b) + k * 2.0;
""",
        "mosaic" to """
  vec2 g = uv * vec2(uP.x * asp, uP.x);
  vec2 id = floor(g);
  vec2 c = (id + 0.5) / vec2(uP.x * asp, uP.x);
  vec2 f = fract(g) - 0.5;
  o = tex(c).rgb * (1.0 - smoothstep(0.42, 0.5, max(abs(f.x), abs(f.y))) * 0.35);
""",
        "comic" to """
  vec3 c = floor(src.rgb * 4.0 + 0.5) / 4.0;
  float e = clamp(sobel(uv) * uP.x, 0.0, 1.0);
  o = c * (1.0 - e);
""",
        "fisheye" to """
  vec2 d = (uv - 0.5) * 2.0;
  float r = length(d);
  float th = atan(d.y, d.x);
  float nr = r * (1.0 - uP.x) + uP.x * r * r;
  o = r < 1.0 ? tex(0.5 + 0.5 * nr * vec2(cos(th), sin(th))).rgb : vec3(0.0);
""",
        "ripple" to """
  vec2 d = uv - 0.5; d.x *= asp;
  float r = length(d);
  vec2 u2 = uv + normalize(d + 0.0001) * sin(r * uP.y - t * uP.z) * uP.x * smoothstep(0.7, 0.0, r);
  o = tex(u2).rgb;
""",
        "fire" to """
  vec2 p = vec2(uv.x * asp * 3.0, uv.y * 2.0 - t * 1.5);
  float n = noise(p * 2.0) * 0.6 + noise(p * 4.0) * 0.3 + noise(p * 8.0) * 0.1;
  float f = smoothstep(0.55, 0.1, uv.y) * n * 1.6;
  o = src.rgb + vec3(1.0, 0.45, 0.05) * f * uP.x + vec3(1.0, 0.9, 0.3) * pow(f, 3.0) * uP.x;
""",
        "hearts" to """
  vec2 g = vec2(uv.x * 6.0 * asp, uv.y * 6.0 - t * 0.6);
  vec2 id = floor(g); vec2 f = fract(g) - 0.5;
  float r = rand(id);
  f += (vec2(rand(id + 1.0), rand(id + 2.0)) - 0.5) * 0.4;
  f *= 2.6; f.y = -f.y + 0.25;
  float hb = f.x * f.x + f.y * f.y - 0.3;
  float h = hb * hb * hb - f.x * f.x * f.y * f.y * f.y;
  float heart = step(h, 0.0) * step(0.7, r);
  o = mix(src.rgb, vec3(1.0, 0.25, 0.45), heart * uP.x);
""",
    )

    fun fragment(kind: String): String = HEAD + (bodies[kind] ?: "") + TAIL

    // ---- clip effect: transitions & opacity, driven from Kotlin
    const val CLIP_FRAG = """#version 100
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uRes;
uniform vec4 uP;   // x: black, y: white, z: blur, w: glitch
uniform vec4 uQ;   // x: pixel, y: iris, z: wipe (signed), w: time
varying vec2 vTexSamplingCoord;
float rand(vec2 c) { return fract(sin(dot(c, vec2(12.9898, 78.233))) * 43758.5453); }
vec4 tex(vec2 uv) { return texture2D(uTexSampler, clamp(uv, 0.001, 0.999)); }
void main() {
  vec2 uv = vTexSamplingCoord;
  if (uQ.x > 0.0) { vec2 cells = uRes / (1.0 + uQ.x * 60.0); uv = (floor(uv * cells) + 0.5) / cells; }
  vec3 c;
  if (uP.z > 0.0) {
    vec2 dir = (uv - 0.5) * uP.z * 0.25; vec3 acc = vec3(0.0);
    for (int i = 0; i < 10; i++) { acc += tex(uv - dir * (float(i) / 10.0)).rgb; }
    c = acc / 10.0;
  } else { c = tex(uv).rgb; }
  if (uP.w > 0.0) {
    float line = floor(uv.y * 24.0);
    float r = rand(vec2(line, floor(uQ.w * 20.0)));
    float sh = (r - 0.5) * uP.w * 0.12;
    c = vec3(tex(uv + vec2(sh + uP.w * 0.02, 0.0)).r, tex(uv + vec2(sh, 0.0)).g, tex(uv + vec2(sh - uP.w * 0.02, 0.0)).b);
  }
  float a = 1.0;
  if (uQ.y > 0.0) { vec2 d = uv - 0.5; d.x *= uRes.x / uRes.y; a *= step(length(d), (1.0 - uQ.y) * 1.2); }
  if (uQ.z > 0.0) { a *= step(uv.x, 1.0 - uQ.z); }
  if (uQ.z < 0.0) { a *= step(-uQ.z, uv.x); }
  c = mix(c, vec3(0.0), uP.x);
  c = mix(c, vec3(1.0), uP.y);
  gl_FragColor = vec4(c * a, 1.0);
}
"""
}

/** Generic shader effect. */
@UnstableApi
class ShaderFx(
    private val fragment: String,
    private val uniforms: FxUniforms,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ShaderFxProgram(fragment, uniforms)
}

@UnstableApi
class ShaderFxProgram(fragment: String, private val uniforms: FxUniforms) :
    BaseGlShaderProgram(/* useHighPrecisionColorComponents= */ false, /* texturePoolCapacity= */ 1) {

    private val program: GlProgram
    private val frame = FxFrame()
    private var res = floatArrayOf(1f, 1f)
    private val timeArr = FloatArray(1)
    private val intArr = FloatArray(1)

    init {
        try {
            program = GlProgram(FxShaders.VERT, fragment)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val id = GlUtil.create4x4IdentityMatrix()
        program.setFloatsUniform("uTransformationMatrix", id)
        program.setFloatsUniform("uTexTransformationMatrix", id)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        res = floatArrayOf(inputWidth.toFloat(), inputHeight.toFloat())
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            uniforms.at(presentationTimeUs, frame)
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniformIfPresent("uRes", res)
            program.setFloatsUniformIfPresent("uP", frame.p)
            program.setFloatsUniformIfPresent("uQ", frame.q)
            timeArr[0] = frame.time
            intArr[0] = frame.intensity
            program.setFloatsUniformIfPresent("uTime", timeArr)
            program.setFloatsUniformIfPresent("uIntensity", intArr)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }
}

object FxLibrary {
    val categories = listOf("هەموو", "بنەڕەتی", "گلیچ", "ڕێترۆ", "جووڵە", "ڕووناکی", "کەشوهەوا", "هونەری", "دیمەن", "کوردی")

    val all: List<FxDef> by lazy { build() }

    fun byId(id: String) = all.firstOrNull { it.id == id }

    private fun build(): List<FxDef> {
        val l = ArrayList<FxDef>()
        var n = 0
        fun fx(name: String, cat: String, kind: String, a: Float = 0f, b: Float = 0f, c: Float = 0f, d: Float = 0f, c1: Long = 0xFF8E7BF0, c2: Long = 0xFF5B6CF0) {
            l += FxDef("fx${n++}_$kind", name, cat, kind, floatArrayOf(a, b, c, d), c1, c2)
        }
        // Basic (14)
        fx("ڤینیێت", "بنەڕەتی", "vignette", 0.7f, 0.5f, c1 = 0xFF111111, c2 = 0xFF666666)
        fx("ڤینیێتی بەهێز", "بنەڕەتی", "vignette", 1f, 0.8f, c1 = 0xFF000000, c2 = 0xFF444444)
        fx("دانەویلەی فیلم", "بنەڕەتی", "grain", 0.15f, c1 = 0xFF777777, c2 = 0xFFBBBBBB)
        fx("دانەویلەی زبر", "بنەڕەتی", "grain", 0.3f, c1 = 0xFF555555, c2 = 0xFF999999)
        fx("تیژکردنەوە", "بنەڕەتی", "sharpen", 0.6f, c1 = 0xFF3A7BD5, c2 = 0xFF00D2FF)
        fx("تیژی بەهێز", "بنەڕەتی", "sharpen", 1.2f, c1 = 0xFF1E3C72, c2 = 0xFF2A5298)
        fx("پێچەوانە", "بنەڕەتی", "invert", c1 = 0xFFFFFFFF, c2 = 0xFF000000)
        fx("پۆستەر", "بنەڕەتی", "posterize", 4f, c1 = 0xFFFF6A00, c2 = 0xFFEE0979)
        fx("پۆستەری نەرم", "بنەڕەتی", "posterize", 7f, c1 = 0xFFF7971E, c2 = 0xFFFFD200)
        fx("پیکسەڵ", "بنەڕەتی", "pixelate", 14f, c1 = 0xFF00B09B, c2 = 0xFF96C93D)
        fx("پیکسەڵی گەورە", "بنەڕەتی", "pixelate", 32f, c1 = 0xFF11998E, c2 = 0xFF38EF7D)
        fx("مۆزاییک", "بنەڕەتی", "mosaic", 18f, c1 = 0xFFDA22FF, c2 = 0xFF9733EE)
        fx("بەند سینەمایی", "بنەڕەتی", "letterbox", 0.11f, c1 = 0xFF000000, c2 = 0xFF333333)
        fx("بەندی پان", "بنەڕەتی", "letterbox", 0.18f, c1 = 0xFF000000, c2 = 0xFF222222)
        // Glitch (14)
        fx("گلیچ", "گلیچ", "glitch", 40f, 12f, 0.25f, c1 = 0xFFFF0080, c2 = 0xFF00FFFF)
        fx("گلیچی بەهێز", "گلیچ", "glitch", 24f, 20f, 0.6f, c1 = 0xFFFF0040, c2 = 0xFF40FFFF)
        fx("گلیچی ورد", "گلیچ", "glitch", 90f, 8f, 0.15f, c1 = 0xFFFF4D9E, c2 = 0xFF4DFFE1)
        fx("ڕەنگ جیاکەرەوە", "گلیچ", "rgbsplit", 0.008f, 0f, 0f, c1 = 0xFFFF0000, c2 = 0xFF0000FF)
        fx("ڕەنگ جیاکەرەوەی جووڵاو", "گلیچ", "rgbsplit", 0.012f, 1f, 0.8f, c1 = 0xFFFF2200, c2 = 0xFF0044FF)
        fx("ڕەنگی ستوونی", "گلیچ", "rgbsplit", 0.01f, 1f, 1.57f, c1 = 0xFFFF0066, c2 = 0xFF00CCFF)
        fx("کرۆماتیک", "گلیچ", "chroma", 0.02f, c1 = 0xFFFF5500, c2 = 0xFF0055FF)
        fx("کرۆماتیکی بەهێز", "گلیچ", "chroma", 0.05f, c1 = 0xFFFF3300, c2 = 0xFF3300FF)
        fx("لەرزینی ڕەنگ", "گلیچ", "rgbshake", 0.02f, 2f, c1 = 0xFFE100FF, c2 = 0xFF7F00FF)
        fx("بیت شەیک", "گلیچ", "rgbshake", 0.035f, 1f, c1 = 0xFFFC466B, c2 = 0xFF3F5EFB)
        fx("گەرمای هەوا", "گلیچ", "heat", 0.012f, c1 = 0xFFF83600, c2 = 0xFFF9D423)
        fx("شێواو", "گلیچ", "heat", 0.03f, c1 = 0xFFEB3349, c2 = 0xFFF45C43)
        fx("تەلەفزیۆنی تێکچوو", "گلیچ", "vhs", 1.5f, c1 = 0xFF434343, c2 = 0xFF000000)
        fx("پیکسەڵی گلیچ", "گلیچ", "pixelate", 8f, c1 = 0xFF0F2027, c2 = 0xFF2C5364)
        // Retro (12)
        fx("VHS", "ڕێترۆ", "vhs", 0.8f, c1 = 0xFF8E2DE2, c2 = 0xFF4A00E0)
        fx("فیلمی کۆن", "ڕێترۆ", "oldfilm", 1f, c1 = 0xFFC79081, c2 = 0xFFDFA579)
        fx("فیلمی کۆنی نەرم", "ڕێترۆ", "oldfilm", 0.55f, c1 = 0xFFD7B98E, c2 = 0xFFB08D57)
        fx("هێڵی تەلەفزیۆن", "ڕێترۆ", "scanlines", 2f, 0.25f, c1 = 0xFF232526, c2 = 0xFF414345)
        fx("هێڵی ورد", "ڕێترۆ", "scanlines", 1.2f, 0.15f, c1 = 0xFF3E5151, c2 = 0xFFDECBA4)
        fx("CRT", "ڕێترۆ", "crt", 0.4f, c1 = 0xFF136A8A, c2 = 0xFF267871)
        fx("CRTی کەوانەیی", "ڕێترۆ", "crt", 0.9f, c1 = 0xFF0B486B, c2 = 0xFFF56217)
        fx("نیو تۆن", "ڕێترۆ", "halftone", 8f, 0f, c1 = 0xFF000000, c2 = 0xFFFFFFFF)
        fx("نیو تۆنی ڕەنگاوڕەنگ", "ڕێترۆ", "halftone", 7f, 1f, c1 = 0xFFF12711, c2 = 0xFFF5AF19)
        fx("کۆمیک", "ڕێترۆ", "comic", 2.5f, c1 = 0xFFFFE000, c2 = 0xFF799F0C)
        fx("دوو ڕەنگ: شین/پرتەقاڵی", "ڕێترۆ", "duotone", 0.62f, 0.08f, c1 = 0xFF1A2A6C, c2 = 0xFFFDBB2D)
        fx("دوو ڕەنگ: مۆر/پەمەیی", "ڕێترۆ", "duotone", 0.75f, 0.92f, c1 = 0xFF5F2C82, c2 = 0xFFF8A5C2)
        // Motion (16)
        fx("لەرزینی کامێرا", "جووڵە", "shake", 0.01f, 8f, c1 = 0xFF654EA3, c2 = 0xFFEAAFC8)
        fx("لەرزینی بەهێز", "جووڵە", "shake", 0.025f, 14f, c1 = 0xFF8360C3, c2 = 0xFF2EBF91)
        fx("زەمینلەرزە", "جووڵە", "shake", 0.045f, 22f, c1 = 0xFF603813, c2 = 0xFFB29F94)
        fx("زووم لەگەڵ ڕیتم", "جووڵە", "zoompulse", 0.08f, 2f, c1 = 0xFFFF512F, c2 = 0xFFDD2476)
        fx("زوومی خێرا", "جووڵە", "zoompulse", 0.12f, 4f, c1 = 0xFFFF416C, c2 = 0xFFFF4B2B)
        fx("لێدانی دڵ", "جووڵە", "zoompulse", 0.05f, 1.2f, c1 = 0xFFED213A, c2 = 0xFF93291E)
        fx("زووم تەمومژ", "جووڵە", "zoomblur", 0.12f, 0f, c1 = 0xFF1D4350, c2 = 0xFFA43931)
        fx("زووم تەمومژی جووڵاو", "جووڵە", "zoomblur", 0.18f, 1f, c1 = 0xFF283C86, c2 = 0xFF45A247)
        fx("تەمومژی جووڵە", "جووڵە", "motionblur", 0.03f, 0f, c1 = 0xFF4B79A1, c2 = 0xFF283E51)
        fx("تەمومژی ستوونی", "جووڵە", "motionblur", 0.03f, 1.5708f, c1 = 0xFF2C3E50, c2 = 0xFF4CA1AF)
        fx("شەپۆل", "جووڵە", "wave", 0.008f, 20f, 3f, 0f, c1 = 0xFF2193B0, c2 = 0xFF6DD5ED)
        fx("شەپۆلی ئاو", "جووڵە", "wave", 0.006f, 30f, 2f, 1f, c1 = 0xFF00C6FF, c2 = 0xFF0072FF)
        fx("بازنەی ئاو", "جووڵە", "ripple", 0.01f, 40f, 6f, c1 = 0xFF43C6AC, c2 = 0xFF191654)
        fx("جێلی", "جووڵە", "jelly", 0.04f, c1 = 0xFFF953C6, c2 = 0xFFB91D73)
        fx("گێژاو", "جووڵە", "swirl", 2.5f, 1f, c1 = 0xFF7F00FF, c2 = 0xFFE100FF)
        fx("ئاوسان", "جووڵە", "bulge", 0.6f, 1f, c1 = 0xFFFC5C7D, c2 = 0xFF6A82FB)
        // Light (14)
        fx("درەوشانەوە", "ڕووناکی", "glow", 3f, 0.6f, 0.5f, c1 = 0xFFFFF6B7, c2 = 0xFFF6416C)
        fx("درەوشانەوەی بەهێز", "ڕووناکی", "glow", 5f, 1.2f, 0.35f, c1 = 0xFFFFE259, c2 = 0xFFFFA751)
        fx("خەون", "ڕووناکی", "dreamy", 4f, 0.8f, c1 = 0xFFE0C3FC, c2 = 0xFF8EC5FC)
        fx("خەونی نەرم", "ڕووناکی", "dreamy", 2.5f, 0.4f, c1 = 0xFFFBC2EB, c2 = 0xFFA6C1EE)
        fx("تیشکی گەرم", "ڕووناکی", "lightleak", 0.06f, 0.12f, c1 = 0xFFFF9966, c2 = 0xFFFF5E62)
        fx("تیشکی پەمەیی", "ڕووناکی", "lightleak", 0.92f, 0.85f, c1 = 0xFFFF6FD8, c2 = 0xFF3813C2)
        fx("تیشکی شین", "ڕووناکی", "lightleak", 0.55f, 0.6f, c1 = 0xFF00D2FF, c2 = 0xFF3A47D5)
        fx("بۆکە", "ڕووناکی", "bokeh", 0.12f, c1 = 0xFFF2994A, c2 = 0xFFF2C94C)
        fx("بۆکەی شین", "ڕووناکی", "bokeh", 0.58f, c1 = 0xFF56CCF2, c2 = 0xFF2F80ED)
        fx("ئەستێرەکان", "ڕووناکی", "sparkle", 10f, 1f, 0.13f, c1 = 0xFFFFD700, c2 = 0xFFFFFFFF)
        fx("ئەستێرەی زۆر", "ڕووناکی", "sparkle", 18f, 0.8f, 0.6f, c1 = 0xFFB3FFAB, c2 = 0xFF12FFF7)
        fx("فلاش", "ڕووناکی", "strobe", 4f, 0.6f, c1 = 0xFFFFFFFF, c2 = 0xFFDDDDDD)
        fx("فلاشی خێرا", "ڕووناکی", "strobe", 9f, 0.45f, c1 = 0xFFFFFFFF, c2 = 0xFFAAAAAA)
        fx("ڕووناکی سەکۆ", "ڕووناکی", "spotlight", 0.7f, 0.8f, c1 = 0xFF000000, c2 = 0xFFFFF59D)
        // Weather (10)
        fx("بەفر", "کەشوهەوا", "snow", 0.9f, c1 = 0xFFE6DADA, c2 = 0xFF274046)
        fx("بەفری کەم", "کەشوهەوا", "snow", 0.5f, c1 = 0xFFFFFFFF, c2 = 0xFF8E9EAB)
        fx("باران", "کەشوهەوا", "rain", 0.6f, 6f, c1 = 0xFF4B6CB7, c2 = 0xFF182848)
        fx("بارانی بەخوڕ", "کەشوهەوا", "rain", 0.9f, 10f, c1 = 0xFF2C3E50, c2 = 0xFF3498DB)
        fx("تەپوتۆز", "کەشوهەوا", "dust", 0.8f, c1 = 0xFFD3CBB8, c2 = 0xFF6D6027)
        fx("ئاگر", "کەشوهەوا", "fire", 0.9f, c1 = 0xFFF12711, c2 = 0xFFF5AF19)
        fx("ئاگری نەرم", "کەشوهەوا", "fire", 0.45f, c1 = 0xFFFF8008, c2 = 0xFFFFC837)
        fx("دڵەکان", "کەشوهەوا", "hearts", 0.9f, c1 = 0xFFFF0844, c2 = 0xFFFFB199)
        fx("گەرمی هاوین", "کەشوهەوا", "heat", 0.006f, c1 = 0xFFF09819, c2 = 0xFFEDDE5D)
        fx("ڕەنگی گۆڕاو", "کەشوهەوا", "fadecolor", 0.08f, 0.6f, 1f, 1.5f, c1 = 0xFFFF7E5F, c2 = 0xFFFEB47B)
        // Artistic (14)
        fx("وێنەی قەڵەم", "هونەری", "sketch", 3f, 0f, c1 = 0xFFFFFFFF, c2 = 0xFF888888)
        fx("قەڵەمی ڕەنگاوڕەنگ", "هونەری", "sketch", 2.5f, 1f, c1 = 0xFFFFE29F, c2 = 0xFFFF719A)
        fx("نیۆن", "هونەری", "neon", 3f, 0.8f, 0.1f, c1 = 0xFF00F260, c2 = 0xFF0575E6)
        fx("نیۆنی پەمەیی", "هونەری", "neon", 3f, 0.9f, 0f, c1 = 0xFFFF00CC, c2 = 0xFF333399)
        fx("هەڵکەندن", "هونەری", "emboss", 4f, c1 = 0xFFBDC3C7, c2 = 0xFF2C3E50)
        fx("گەرمی کامێرا", "هونەری", "thermal", c1 = 0xFF0000FF, c2 = 0xFFFF0000)
        fx("بینینی شەو", "هونەری", "nightvision", c1 = 0xFF00FF00, c2 = 0xFF003300)
        fx("ڕەنگی هەڵبژاردە: سوور", "هونەری", "colorpop", 0f, 0.12f, c1 = 0xFFFF0000, c2 = 0xFF555555)
        fx("ڕەنگی هەڵبژاردە: شین", "هونەری", "colorpop", 0.6f, 0.12f, c1 = 0xFF0066FF, c2 = 0xFF555555)
        fx("ڕەنگی هەڵبژاردە: سەوز", "هونەری", "colorpop", 0.33f, 0.12f, c1 = 0xFF00CC44, c2 = 0xFF555555)
        fx("ڕەنگی هەڵبژاردە: زەرد", "هونەری", "colorpop", 0.15f, 0.1f, c1 = 0xFFFFCC00, c2 = 0xFF555555)
        fx("کالیدۆسکۆپ", "هونەری", "kaleido", 6f, 0.3f, c1 = 0xFFC471F5, c2 = 0xFFFA71CD)
        fx("کالیدۆسکۆپی ٨", "هونەری", "kaleido", 8f, 0f, c1 = 0xFF12C2E9, c2 = 0xFFF64F59)
        fx("ڕەنگی سووڕاو", "هونەری", "huecycle", 0.25f, c1 = 0xFFFF0000, c2 = 0xFF00FF00)
        // Scene (12)
        fx("ئاوێنە ←", "دیمەن", "mirror", 0f, c1 = 0xFF74EBD5, c2 = 0xFFACB6E5)
        fx("ئاوێنە →", "دیمەن", "mirror", 1f, c1 = 0xFFACB6E5, c2 = 0xFF74EBD5)
        fx("ئاوێنەی ستوونی", "دیمەن", "mirror", 2f, c1 = 0xFF1FA2FF, c2 = 0xFFA6FFCB)
        fx("ئاوێنەی چوار", "دیمەن", "mirror", 3f, c1 = 0xFF00C9FF, c2 = 0xFF92FE9D)
        fx("دابەشکردن ٢", "دیمەن", "split", 2f, 0f, c1 = 0xFF4568DC, c2 = 0xFFB06AB3)
        fx("دابەشکردن ٣", "دیمەن", "split", 3f, 0f, c1 = 0xFF0083B0, c2 = 0xFF00B4DB)
        fx("دابەشکردن ٤", "دیمەن", "split", 4f, 1f, c1 = 0xFF6A3093, c2 = 0xFFA044FF)
        fx("چاوی ماسی", "دیمەن", "fisheye", 0.5f, c1 = 0xFF009FFF, c2 = 0xFFEC2F4B)
        fx("مینیاتۆر", "دیمەن", "tiltshift", 2.5f, 0.15f, c1 = 0xFF56AB2F, c2 = 0xFFA8E063)
        fx("چوارچێوەی سپی", "دیمەن", "frame", 0.03f, 0.05f, 0f, c1 = 0xFFFFFFFF, c2 = 0xFFEEEEEE)
        fx("چوارچێوەی ڕەنگاوڕەنگ", "دیمەن", "frame", 0.03f, 0.08f, 1f, c1 = 0xFFFF0080, c2 = 0xFF7928CA)
        fx("ئاوسانی جووڵاو", "دیمەن", "bulge", -0.6f, 1f, c1 = 0xFF8E54E9, c2 = 0xFF4776E6)
        // Kurdish (6)
        fx("تیشکی ڕۆژ", "کوردی", "sunrays", 0.6f, 0.3f, 0.5f, 0.75f, c1 = 0xFFF6B92B, c2 = 0xFFFFE57F)
        fx("ڕۆژی نەورۆز", "کوردی", "sunrays", 1f, 0.6f, 0.5f, 0.5f, c1 = 0xFFFFB300, c2 = 0xFFE0475B)
        fx("ئاڵای کوردستان", "کوردی", "flag", 0.5f, 0.9f, c1 = 0xFFE0475B, c2 = 0xFF2FB36B)
        fx("ڕەنگی ئاڵا", "کوردی", "flag", 0.35f, 0f, c1 = 0xFFFFFFFF, c2 = 0xFF2FB36B)
        fx("ئاگری نەورۆز", "کوردی", "fire", 1f, c1 = 0xFFF5AF19, c2 = 0xFFE0475B)
        fx("شەوی نەورۆز", "کوردی", "sparkle", 14f, 1.2f, 0.1f, c1 = 0xFF141E30, c2 = 0xFFF6B92B)
        return l
    }

    /** Uniform supplier for a library effect. [localTime] converts a timestamp to effect-local seconds. */
    @UnstableApi
    fun effect(def: FxDef, intensity: Float, localTime: (Long) -> Float): ShaderFx =
        ShaderFx(FxShaders.fragment(def.kind)) { pts, f ->
            f.time = localTime(pts)
            f.intensity = intensity
            def.p.copyInto(f.p)
        }
}
