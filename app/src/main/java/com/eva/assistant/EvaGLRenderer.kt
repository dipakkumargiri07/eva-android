package com.eva.assistant

import android.graphics.SurfaceTexture
import android.opengl.*
import android.view.TextureView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class EvaGLRenderer(private val isFloatingMode: Boolean) : TextureView.SurfaceTextureListener {
    @Volatile var isRunning = false
    @Volatile var isScanning = false
    @Volatile var scanProgress = 0.99f
    private var renderThread: Thread? = null
    @Volatile private var glWidth = 1
    @Volatile private var glHeight = 1

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        isRunning = true
        renderThread = Thread { runGL(surface, width, height) }.apply { name = "EvaGL-Core"; start() }
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) { glWidth = width; glHeight = height }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        isRunning = false; try { renderThread?.join(350) } catch (_: Exception) {}; return true
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    private fun runGL(surface: SurfaceTexture, initW: Int, initH: Int) {
        glWidth = initW; glHeight = initH
        val disp = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        EGL14.eglInitialize(disp, IntArray(2), 0, IntArray(2), 1)
        val cfgList = arrayOfNulls<EGLConfig>(1)
        EGL14.eglChooseConfig(disp, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE), 0, cfgList, 0, 1, IntArray(1), 0)
        val cfg = cfgList[0] ?: return
        val ctx = EGL14.eglCreateContext(disp, cfg, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        val surf = EGL14.eglCreateWindowSurface(disp, cfg, surface, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(disp, surf, surf, ctx)

        val vs = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER).also { GLES30.glShaderSource(it, VERT); GLES30.glCompileShader(it) }
        val fs = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER).also { GLES30.glShaderSource(it, FRAG); GLES30.glCompileShader(it) }
        val prog = GLES30.glCreateProgram().also { GLES30.glAttachShader(it, vs); GLES30.glAttachShader(it, fs); GLES30.glLinkProgram(it) }

        val uRes = GLES30.glGetUniformLocation(prog, "uRes")
        val uTime = GLES30.glGetUniformLocation(prog, "uTime")
        val uScan = GLES30.glGetUniformLocation(prog, "uScan")
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f, 1f)
        val vb: FloatBuffer = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(quad).apply { position(0) }

        val t0 = System.nanoTime()
        while (isRunning) {
            val now = (System.nanoTime() - t0) / 1_000_000_000f
            GLES30.glViewport(0, 0, glWidth, glHeight)
            GLES30.glClearColor(0.02f, 0.031f, 0.063f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glUseProgram(prog)
            GLES30.glUniform2f(uRes, glWidth.toFloat(), glHeight.toFloat())
            GLES30.glUniform1f(uTime, now)
            GLES30.glUniform1f(uScan, if (isScanning) 1f else 0f)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, vb)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glDisableVertexAttribArray(0)
            EGL14.eglSwapBuffers(disp, surf)
            try { Thread.sleep(16) } catch (_: Exception) { break }
        }
        GLES30.glDeleteProgram(prog)
        EGL14.eglMakeCurrent(disp, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(disp, surf); EGL14.eglDestroyContext(disp, ctx); EGL14.eglTerminate(disp)
    }

    companion object {
        private const val VERT = """#version 300 es
layout(location = 0) in vec2 aPos;
void main() { gl_Position = vec4(aPos, 0.0, 1.0); }"""

        private const val FRAG = """#version 300 es
precision highp float;
out vec4 fragColor;
uniform vec2 uRes;
uniform float uTime;
uniform float uScan;

mat2 rot(float a) { float s = sin(a), c = cos(a); return mat2(c, -s, s, c); }
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) { v += a * noise(p); p = rot(0.6) * p * 2.02; a *= 0.5; }
    return v;
}

void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * uRes.xy) / min(uRes.x, uRes.y);
    float d = length(uv);
    float ang = atan(uv.y, uv.x);
    float t = uTime * mix(0.85, 1.85, uScan);

    vec3 cyan = vec3(0.0, 0.94, 1.0);
    vec3 blue = vec3(0.22, 0.68, 1.0);
    vec3 purple = vec3(0.66, 0.33, 0.97);
    vec3 magenta = vec3(0.92, 0.30, 0.65);

    vec3 col = vec3(0.020, 0.031, 0.063);
    float orbR = 0.268;
    float outerR = orbR * 1.56;

    // Sweeping Radar Sector inside Compass Ring
    if (d < outerR && d > orbR * 0.96) {
        float sw = mod(ang + t * 2.1, 6.2831853);
        float beam = smoothstep(4.7, 6.2831853, sw);
        col += mix(purple, cyan, 0.68) * beam * 0.28;
    }

    // Outer Cyan Ring
    col += cyan * smoothstep(0.005, 0.001, abs(d - outerR)) * 0.85;

    // Ambient Volumetric Backlight Halo
    float halo = exp(-max(d - orbR * 0.88, 0.0) * 9.0);
    col += mix(cyan, purple, 0.5 + 0.5 * sin(ang * 2.0 + t)) * halo * 0.45;

    // 3D Silky Aurora Glass Sphere
    if (d < orbR) {
        float z = sqrt(max(orbR * orbR - d * d, 0.0));
        vec3 N = normalize(vec3(uv, z));
        float fresnel = pow(1.0 - max(N.z, 0.0), 2.5);

        vec2 sUv = uv / (0.72 + 0.28 * (z / orbR));
        float n1 = fbm(rot(t * 0.35) * sUv * 2.6 + vec2(t * 0.2, -t * 0.15));
        float n2 = fbm(rot(-t * 0.28) * sUv * 3.2 + vec2(n1 * 1.5));

        // Smooth silky plasma ribbons (no harsh jagged cracks)
        float silk1 = exp(-pow(sin(sUv.y * 5.2 + n1 * 3.8 + t * 1.5), 2.0) * 7.5);
        float silk2 = exp(-pow(cos((sUv.x - sUv.y) * 5.5 + n2 * 3.6 - t * 1.3), 2.0) * 7.5);

        // Two clean orbital gyroscope arcs
        vec2 o1 = rot(t * 0.65) * sUv;
        float ringA = smoothstep(0.016, 0.002, abs(length(vec2(o1.x, o1.y * 2.2)) - orbR * 0.74));
        vec2 o2 = rot(-t * 0.55 + 1.0) * sUv;
        float ringB = smoothstep(0.016, 0.002, abs(length(vec2(o2.x * 2.1, o2.y)) - orbR * 0.74));

        // Soft stardust dots
        float stars = 0.0;
        for (int s = 0; s < 14; s++) {
            float fs = float(s);
            float sa = fs * 2.39996 + t * 0.55;
            float sr = orbR * (0.28 + 0.58 * fract(fs * 0.618));
            vec2 sp = vec2(cos(sa), sin(sa) * 0.75) * sr;
            stars += smoothstep(0.010, 0.001, length(uv - sp)) * 0.75;
        }

        vec3 base = mix(vec3(0.04, 0.12, 0.24), vec3(0.16, 0.07, 0.28), smoothstep(-0.2, 0.2, uv.x));
        vec3 plasma = base
            + cyan * silk1 * 0.72
            + mix(purple, magenta, n2) * silk2 * 0.72
            + blue * ringA * 0.65
            + purple * ringB * 0.65
            + mix(cyan, magenta, 0.5) * stars;

        // Darken center slightly so 99% & HARDWARE HEALTH text stays 100% crisp!
        float textGuard = smoothstep(0.03, 0.21, d);
        plasma *= mix(0.32, 1.0, textGuard);

        float spec = pow(max(dot(reflect(-normalize(vec3(-0.6, 0.7, 0.8)), N), vec3(0.0, 0.0, 1.0)), 0.0), 18.0);
        plasma += mix(cyan, purple, smoothstep(-0.2, 0.2, uv.x)) * fresnel * 1.15 + vec3(1.0) * spec * 0.55;
        col = mix(col, plasma, 0.96);
    }

    // Horizontal Optical Laser Flare across Orb Equator (faded behind center text)
    float flareMask = smoothstep(0.12, 0.24, abs(uv.x)) * smoothstep(outerR * 1.12, 0.22, abs(uv.x));
    float flareY = smoothstep(0.012, 0.0, abs(uv.y)) * flareMask;
    float coreF = smoothstep(0.003, 0.0, abs(uv.y)) * flareMask;
    col += cyan * flareY * 0.65 + vec3(1.0) * coreF * 0.85;

    fragColor = vec4(col, 1.0);
}"""
    }
}
