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
        renderThread = Thread { runGL(surface, width, height) }.apply { name = "EvaGL-V8"; start() }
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
            GLES30.glClearColor(0.018f, 0.028f, 0.058f, 1f)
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

void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * uRes.xy) / min(uRes.x, uRes.y);
    float d = length(uv);
    float ang = atan(uv.y, uv.x);
    float t = uTime * mix(0.85, 1.9, uScan);

    vec3 cyan = vec3(0.0, 0.94, 1.0);
    vec3 sky = vec3(0.22, 0.68, 1.0);
    vec3 violet = vec3(0.66, 0.33, 0.97);
    vec3 pink = vec3(0.92, 0.28, 0.62);

    vec3 col = vec3(0.018, 0.028, 0.058);
    float orbR = 0.268;
    float outerR = orbR * 1.56;

    // Fine PCB circuit traces on left & right sides
    if (d > outerR * 1.04 && abs(uv.y) < 0.14) {
        float wave = abs(fract(uv.y * 24.0 + 0.5) - 0.5);
        float trace = smoothstep(0.045, 0.008, wave);
        float flow = 0.5 + 0.5 * sin(abs(uv.x) * 20.0 - t * 3.2);
        col += cyan * trace * flow * 0.16 * smoothstep(0.92, 0.44, abs(uv.x));
    }

    // Sweeping Radar Cone inside Compass Ring
    if (d < outerR && d > orbR * 0.96) {
        float sw = mod(ang + t * 2.0, 6.2831853);
        float beam = smoothstep(4.8, 6.2831853, sw);
        col += mix(violet, cyan, 0.72) * beam * 0.26;
    }

    // Precision Outer Ring
    col += cyan * smoothstep(0.0045, 0.001, abs(d - outerR)) * 0.85;

    // Ambient Volumetric Halo
    float halo = exp(-max(d - orbR * 0.88, 0.0) * 9.5);
    col += mix(cyan, violet, 0.5 + 0.5 * sin(ang * 2.0 + t)) * halo * 0.44;

    // 3D Volumetric Silky Plasma & Glass Dome
    if (d < orbR) {
        float z = sqrt(max(orbR * orbR - d * d, 0.0));
        vec3 N = normalize(vec3(uv, z));
        float fresnel = pow(1.0 - max(N.z, 0.0), 2.4);
        vec2 sUv = uv / (0.74 + 0.26 * (z / orbR));

        // Continuous analytical aurora ribbons (zero pixelation)
        float w1 = sin(sUv.x * 5.0 + sin(sUv.y * 4.5 + t * 1.4) * 1.6 + t * 1.2);
        float w2 = cos(sUv.y * 5.5 - cos(sUv.x * 4.2 - t * 1.1) * 1.6 - t * 1.0);
        float ribbon1 = exp(-w1 * w1 * 9.0);
        float ribbon2 = exp(-w2 * w2 * 9.0);

        // 3D Gyroscope Energy Rings
        vec2 o1 = rot(t * 0.7) * sUv;
        float ring1 = smoothstep(0.015, 0.002, abs(length(vec2(o1.x, o1.y * 2.25)) - orbR * 0.74));
        vec2 o2 = rot(-t * 0.6 + 1.05) * sUv;
        float ring2 = smoothstep(0.015, 0.002, abs(length(vec2(o2.x * 2.15, o2.y)) - orbR * 0.74));
        vec2 o3 = rot(t * 0.45 - 0.8) * sUv;
        float ring3 = smoothstep(0.012, 0.002, abs(length(vec2(o3.x * 1.5, o3.y * 1.5)) - orbR * 0.62));

        // Orbiting Stardust Particles
        float stars = 0.0;
        for (int s = 0; s < 16; s++) {
            float fs = float(s);
            float sa = fs * 2.39996 + t * 0.55;
            float sr = orbR * (0.25 + 0.62 * fract(fs * 0.618));
            vec2 sp = vec2(cos(sa), sin(sa) * 0.76) * sr;
            stars += smoothstep(0.009, 0.001, length(uv - sp)) * (0.65 + 0.35 * sin(t * 3.0 + fs));
        }

        vec3 base = mix(vec3(0.03, 0.11, 0.22), vec3(0.14, 0.06, 0.26), smoothstep(-0.22, 0.22, uv.x));
        vec3 plasma = base
            + cyan * ribbon1 * 0.78
            + mix(violet, pink, 0.45) * ribbon2 * 0.78
            + sky * ring1 * 0.70
            + violet * ring2 * 0.70
            + cyan * ring3 * 0.45
            + mix(cyan, pink, 0.45) * stars;

        // Smooth gradual radial vignette so center readout pops naturally without a dark patch
        float centerEase = mix(0.56, 1.0, smoothstep(0.0, 0.24, d));
        plasma *= centerEase;

        // Top-left 3D glass specular reflection + iridescent Fresnel rim
        float spec = pow(max(dot(reflect(-normalize(vec3(-0.55, 0.72, 0.85)), N), vec3(0.0, 0.0, 1.0)), 0.0), 22.0);
        plasma += mix(cyan, violet, smoothstep(-0.2, 0.2, uv.x)) * fresnel * 1.2 + vec3(1.0) * spec * 0.62;
        col = mix(col, plasma, 0.97);
    }

    // Horizontal Optical Laser Lens-Flare
    float flareMask = smoothstep(0.10, 0.22, abs(uv.x)) * smoothstep(outerR * 1.12, 0.22, abs(uv.x));
    col += cyan * smoothstep(0.011, 0.0, abs(uv.y)) * flareMask * 0.62;
    col += vec3(1.0) * smoothstep(0.0028, 0.0, abs(uv.y)) * flareMask * 0.85;

    fragColor = vec4(col, 1.0);
}"""
    }
}
