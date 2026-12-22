package com.eva.assistant

import android.graphics.SurfaceTexture
import android.opengl.*
import android.view.TextureView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI

class EvaGLRenderer(
    private val isFloatingMode: Boolean
) : TextureView.SurfaceTextureListener {

    @Volatile var isRunning = false
    @Volatile var isScanning = false
    @Volatile var scanProgress = 0.99f

    private var renderThread: Thread? = null

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        isRunning = true
        renderThread = Thread {
            runGL(surface, width, height)
        }.apply {
            name = if (isFloatingMode) "EvaGL-Float" else "EvaGL-Dash"
            start()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        glWidth = width
        glHeight = height
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        isRunning = false
        try { renderThread?.join(400) } catch (_: Exception) {}
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    @Volatile private var glWidth = 1
    @Volatile private var glHeight = 1

    private fun runGL(surface: SurfaceTexture, initW: Int, initH: Int) {
        glWidth = initW
        glHeight = initH

        val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        val eglConfig = configs[0] ?: return

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        val eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        val eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0)

        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

        val prog = buildProgram(VERT_SHADER, FRAG_SHADER)
        val uResLoc = GLES30.glGetUniformLocation(prog, "uRes")
        val uTimeLoc = GLES30.glGetUniformLocation(prog, "uTime")
        val uModeLoc = GLES30.glGetUniformLocation(prog, "uMode")
        val uScanLoc = GLES30.glGetUniformLocation(prog, "uScan")

        val quad = floatArrayOf(
            -1f, -1f,  1f, -1f, -1f,  1f,
            -1f,  1f,  1f, -1f,  1f,  1f
        )
        val vb: FloatBuffer = ByteBuffer.allocateDirect(quad.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().put(quad).apply { position(0) }

        val t0 = System.nanoTime()
        while (isRunning) {
            val now = (System.nanoTime() - t0) / 1_000_000_000f
            GLES30.glViewport(0, 0, glWidth, glHeight)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

            GLES30.glUseProgram(prog)
            GLES30.glUniform2f(uResLoc, glWidth.toFloat(), glHeight.toFloat())
            GLES30.glUniform1f(uTimeLoc, now)
            GLES30.glUniform1f(uModeLoc, if (isFloatingMode) 1f else 0f)
            GLES30.glUniform1f(uScanLoc, if (isScanning) 1f else 0f)

            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, vb)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glDisableVertexAttribArray(0)

            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            try { Thread.sleep(16) } catch (_: Exception) { break }
        }

        GLES30.glDeleteProgram(prog)
        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(eglDisplay, eglSurface)
        EGL14.eglDestroyContext(eglDisplay, eglContext)
        EGL14.eglTerminate(eglDisplay)
    }

    private fun buildProgram(vSrc: String, fSrc: String): Int {
        val vs = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER).also {
            GLES30.glShaderSource(it, vSrc); GLES30.glCompileShader(it)
        }
        val fs = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER).also {
            GLES30.glShaderSource(it, fSrc); GLES30.glCompileShader(it)
        }
        return GLES30.glCreateProgram().also {
            GLES30.glAttachShader(it, vs)
            GLES30.glAttachShader(it, fs)
            GLES30.glLinkProgram(it)
        }
    }

    companion object {
        private const val VERT_SHADER = """#version 300 es
layout(location = 0) in vec2 aPos;
void main() {
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        private const val FRAG_SHADER = """#version 300 es
precision highp float;
out vec4 fragColor;
uniform vec2 uRes;
uniform float uTime;
uniform float uMode; // 0.0 = Dashboard, 1.0 = Floating Orb
uniform float uScan; // 1.0 = Active Scan Overdrive

mat2 rot(float a) {
    float s = sin(a), c = cos(a);
    return mat2(c, -s, s, c);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * noise(p);
        p = rot(0.65) * p * 2.05 + vec2(1.7, 9.2);
        amp *= 0.5;
    }
    return v;
}

void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * uRes.xy) / min(uRes.x, uRes.y);
    float d = length(uv);
    float ang = atan(uv.y, uv.x);
    float speed = mix(1.0, 2.3, uScan);
    float t = uTime * speed;

    vec3 col = vec3(0.0);
    float alpha = 0.0;

    vec3 cyan = vec3(0.0, 0.94, 1.0);
    vec3 blue = vec3(0.22, 0.65, 1.0);
    vec3 purple = vec3(0.66, 0.33, 0.97);
    vec3 magenta = vec3(0.93, 0.28, 0.60);

    float orbR = mix(0.265, 0.245, uMode);

    // 1. Dashboard Background Matrix Side Streams & PCB Circuit Lines
    if (uMode < 0.5) {
        col = vec3(0.020, 0.032, 0.062);
        alpha = 1.0;

        // Subtle left & right Matrix binary columns
        float edgeMask = smoothstep(0.32, 0.52, abs(uv.x));
        if (edgeMask > 0.01) {
            vec2 mGrid = vec2(floor(uv.x * 46.0), floor((uv.y + uTime * 0.25) * 26.0));
            float colSeed = hash(vec2(mGrid.x, 3.0));
            float stream = fract(uv.y * 1.4 + uTime * (0.25 + colSeed * 0.35) + colSeed * 6.0);
            float glyph = step(0.45, hash(mGrid + floor(uTime * 3.0)));
            float mGlow = pow(1.0 - stream, 4.0) * glyph * edgeMask * 0.42;
            col += cyan * mGlow;
        }

        // Horizontal PCB circuit lines radiating left & right of radar ring
        float outerR = orbR * 1.56;
        if (d > outerR * 1.03 && abs(uv.y) < 0.16) {
            float lane = abs(fract(uv.y * 22.0 + 0.5) - 0.5);
            float line = smoothstep(0.055, 0.01, lane);
            float pulse = 0.55 + 0.45 * sin(abs(uv.x) * 18.0 - t * 3.5);
            col += cyan * line * pulse * 0.22 * smoothstep(0.9, 0.42, abs(uv.x));
        }

        // Sweeping Radar Cone inside outer ring
        if (d < outerR && d > orbR * 0.96) {
            float sweepAng = mod(ang + t * 2.4, 6.2831853);
            float beam = smoothstep(4.6, 6.2831853, sweepAng);
            col += mix(purple, cyan, 0.65) * beam * 0.32;
        }

        // Outer glowing cyan ring & inner harmonic ring
        float rOuterLine = smoothstep(0.0055, 0.001, abs(d - outerR));
        col += cyan * rOuterLine * 0.85;

        // Horizontal Optical Laser Flare across Orb Equator
        float flareY = smoothstep(0.014, 0.0, abs(uv.y)) * smoothstep(outerR * 1.15, 0.0, abs(uv.x));
        float coreFlare = smoothstep(0.0035, 0.0, abs(uv.y)) * smoothstep(outerR * 0.95, 0.0, abs(uv.x));
        col += cyan * flareY * 0.65 + vec3(1.0) * coreFlare * 0.85;
    } else {
        // 2. Floating Mode: Expanding Translucent Sonar Ripple Waves
        for (int i = 0; i < 3; i++) {
            float phase = fract(uTime * 0.42 + float(i) * 0.333);
            float rWave = mix(orbR * 1.05, 0.48, phase);
            float wRing = smoothstep(0.006, 0.001, abs(d - rWave));
            float fade = (1.0 - phase) * 0.55;
            vec3 wCol = mix(cyan, purple, phase);
            col += wCol * wRing * fade;
            alpha = max(alpha, wRing * fade);
        }

        // Concentric HUD rings around floating orb
        float r1 = smoothstep(0.004, 0.001, abs(d - orbR * 1.28));
        float r2 = smoothstep(0.003, 0.001, abs(d - orbR * 1.46));
        col += cyan * r1 * 0.65 + purple * r2 * 0.45;
        alpha = max(alpha, max(r1 * 0.65, r2 * 0.45));
    }

    // 3. Ambient Volumetric Backlight Halo
    float halo = exp(-max(d - orbR * 0.85, 0.0) * 9.5);
    vec3 haloCol = mix(cyan, purple, 0.5 + 0.5 * sin(ang * 2.0 + t));
    col += haloCol * halo * 0.52;
    alpha = max(alpha, halo * 0.58);

    // 4. True 3D Volumetric Glass & Curl-Noise Plasma Sphere
    if (d < orbR) {
        float z = sqrt(max(orbR * orbR - d * d, 0.0));
        vec3 N = normalize(vec3(uv, z));
        vec3 V = vec3(0.0, 0.0, 1.0);
        float fresnel = pow(1.0 - max(dot(N, V), 0.0), 2.6);

        // 3D Spherical UV distortion for volumetric plasma depth
        vec2 sUv = uv / (0.65 + 0.35 * (z / orbR));
        float n1 = fbm(rot(t * 0.45) * sUv * 4.5 + vec2(t * 0.3, -t * 0.2));
        float n2 = fbm(rot(-t * 0.35) * sUv * 6.0 + vec2(n1 * 2.2));

        // Flowing iridescent plasma energy ribbons
        float wave1 = sin(sUv.x * 9.0 + n1 * 6.5 + t * 2.2) * cos(sUv.y * 8.0 - n2 * 5.0);
        float filament1 = smoothstep(0.18, 0.0, abs(wave1));

        float wave2 = cos((sUv.x - sUv.y) * 10.0 + n2 * 7.0 - t * 1.9);
        float filament2 = smoothstep(0.16, 0.0, abs(wave2));

        // Orbital 3D gyroscope energy rings inside sphere
        vec2 o1 = rot(t * 0.9) * sUv;
        float ringA = smoothstep(0.018, 0.002, abs(length(vec2(o1.x, o1.y * 2.3)) - orbR * 0.72));
        vec2 o2 = rot(-t * 0.75 + 1.1) * sUv;
        float ringB = smoothstep(0.018, 0.002, abs(length(vec2(o2.x * 2.2, o2.y)) - orbR * 0.72));

        // Galactic bright core (especially luminous in Floating Orb)
        float coreDist = length(uv);
        float coreGlow = exp(-coreDist * mix(16.0, 22.0, uMode));

        // Stardust micro-particles orbiting in 3D
        float stars = 0.0;
        for (int s = 0; s < 18; s++) {
            float fs = float(s);
            float sa = fs * 2.39996 + t * (0.6 + fract(fs * 0.37) * 0.8);
            float sr = orbR * (0.18 + 0.68 * fract(fs * 0.618));
            vec2 sp = vec2(cos(sa), sin(sa) * (0.55 + 0.45 * sin(fs))) * sr;
            float sd = length(uv - sp);
            stars += smoothstep(0.012, 0.001, sd) * (0.6 + 0.4 * sin(t * 4.0 + fs));
        }

        // Deep glass interior base
        vec3 glassBase = mix(vec3(0.03, 0.07, 0.16), vec3(0.14, 0.06, 0.26), sUv.x * 0.5 + 0.5);
        vec3 plasma = glassBase
            + cyan * filament1 * 0.95
            + mix(purple, magenta, n2) * filament2 * 0.95
            + blue * ringA * 0.85
            + purple * ringB * 0.85
            + mix(cyan, vec3(1.0), 0.6) * coreGlow * mix(0.55, 1.35, uMode)
            + mix(cyan, magenta, 0.4) * stars * 1.1;

        // Top-left 3D specular glass reflection + Fresnel rim
        float spec = pow(max(dot(reflect(-normalize(vec3(-0.6, 0.7, 0.8)), N), V), 0.0), 18.0);
        vec3 rimCol = mix(cyan, purple, smoothstep(-0.2, 0.2, uv.x));
        plasma += rimCol * fresnel * 1.25 + vec3(1.0) * spec * 0.65;

        col = mix(col, plasma, 0.94);
        alpha = 1.0;
    }

    fragColor = vec4(col * alpha, alpha);
}
"""
    }
}
