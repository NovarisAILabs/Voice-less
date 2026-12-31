package com.example.ui.orb

import android.content.Context
import android.opengl.GLES20
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Lightweight real-time glass sphere renderer. Uses a ray/sphere intersection in
 * an OpenGL ES 2.0 fragment shader, so it works on the app's minSdk 24 devices.
 */
class AuroraGlassCoreView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {
    private val coreRenderer = GlassCoreRenderer()

    fun setAudioState(state: String, level: Float) {
        coreRenderer.setAudioState(state, level.coerceIn(0f, 1f))
        requestRender()
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(true)
        setRenderer(coreRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
        setZOrderOnTop(false)
    }

    override fun onResume() {
        super.onResume()
    }

    fun setMotionEnabled(enabled: Boolean) {
        renderMode = if (enabled) RENDERMODE_CONTINUOUSLY else RENDERMODE_WHEN_DIRTY
    }

    private class GlassCoreRenderer : Renderer {
        private var program = 0
        private var time = 0f
        private var lastNanos = 0L\n        private var lastFrameNanos = 0L
        @Volatile private var voiceState = "IDLE"
        @Volatile private var voiceLevel = 0.12f

        fun setAudioState(state: String, level: Float) {
            voiceState = state.uppercase()
            voiceLevel = level.coerceIn(0f, 1f)
        }
        private lateinit var vertices: FloatBuffer

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            val vertexShader = compile(GLES20.GL_VERTEX_SHADER, VERTEX)
            val fragmentShader = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT)
            program = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, vertexShader)
                GLES20.glAttachShader(it, fragmentShader)
                GLES20.glLinkProgram(it)
            }
            val quad = floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f)
            vertices = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer().apply { put(quad); position(0) }
            lastNanos = System.nanoTime()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            GLES20.glViewport(0, 0, width, height)
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = System.nanoTime()
            val delta = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            time += delta
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            val position = GLES20.glGetAttribLocation(program, "aPosition")
            GLES20.glEnableVertexAttribArray(position)
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, vertices)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTime"), time)
            val stateCode = when (voiceState) {
                "LISTENING" -> 1f
                "THINKING" -> 2f
                "SPEAKING" -> 3f
                else -> 0f
            }
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uState"), stateCode)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uAudioLevel"), voiceLevel)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(position)
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) {
                "Glass Core shader compilation failed: " + GLES20.glGetShaderInfoLog(shader)
            }
            return shader
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec2 aPosition;
            varying vec2 vUv;
            void main() {
                vUv = aPosition * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        // Ray-traced sphere with a glass Fresnel rim, animated internal energy,
        // specular highlights and two restrained orbital rings.
        const val FRAGMENT = """
            precision highp float;
            varying vec2 vUv;
            uniform float uTime;
            uniform float uState;
            uniform float uAudioLevel;
            const float PI = 3.14159265359;

            float hash(vec3 p) {
                p = fract(p * 0.3183099 + vec3(.1,.2,.3));
                p *= 17.0;
                return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
            }
            float noise(vec3 x) {
                vec3 i = floor(x), f = fract(x);
                f = f*f*(3.0-2.0*f);
                return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),
                               mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),
                           mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),
                               mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z);
            }
            void main() {
                vec2 p = (vUv - 0.5) * vec2(1.0, 1.0);
                float aspect = 1.0;
                p.x *= aspect;
                vec3 ro = vec3(0.0, 0.0, 2.75);
                vec3 rd = normalize(vec3(p * 1.72, -2.15));
                float b = dot(ro, rd);
                float c = dot(ro, ro) - 0.78;
                float h = b*b - c;
                vec3 col = vec3(0.008,0.014,0.04);
                float alpha = 0.0;

                if (h > 0.0) {
                    float t = -b - sqrt(h);
                    vec3 pos = ro + rd*t;
                    vec3 n = normalize(pos);
                    vec3 viewDir = normalize(-rd);
                    float fresnel = pow(1.0 - max(dot(n,viewDir),0.0), 3.0);
                    float longitude = atan(n.z,n.x);
                    float latitude = asin(clamp(n.y,-1.0,1.0));
                    vec3 q = vec3(longitude*1.7, latitude*2.0, uTime*.18);
                    float flow = noise(q + vec3(sin(uTime*.22), cos(uTime*.17), 0.0));
                    float wave = sin(longitude*3.2 + latitude*5.0 - uTime*.72 + flow*5.0);
                    float filament = smoothstep(.48,.96, wave*.5+.5);
                    float inner = smoothstep(.12,.92, flow*.72 + filament*.36);
                    vec3 blue = vec3(.025,.34,1.0);
                    vec3 violet = vec3(.42,.08,1.0);
                    vec3 cyan = vec3(.08,.78,1.0);
                    vec3 energy = mix(blue, violet, .5 + .5*sin(longitude*2.0 + uTime*.25));
                    energy = mix(energy, cyan, inner*.54);
                    float activity = uState > 0.5 ? (0.35 + uAudioLevel * 0.9) : 0.0;
                    float coreGlow = .12 + inner*.65 + filament*.32 + activity*.22;
                    float statePulse = 1.0 + activity * (0.25 + 0.18*sin(uTime*5.0));
                    float diffuse = .28 + .72*max(dot(n,normalize(vec3(-.5,.7,1.0))),0.0);
                    float spec = pow(max(dot(reflect(-normalize(vec3(-.5,.7,1.0)),n),viewDir),0.0),48.0);
                    float rim = pow(1.0-max(dot(n,viewDir),0.0),2.4);
                    col = energy * coreGlow * diffuse * statePulse;
                    col += vec3(.24,.55,1.0)*spec*1.5;
                    col += mix(vec3(.04,.38,1.0),vec3(.58,.12,1.0),.5+.5*sin(uTime*.2))*rim*(.95 + activity*.3);
                    col += vec3(.6,.78,1.0)*pow(fresnel,5.0)*.8;
                    alpha = .55 + fresnel*.42;
                }

                // Thin elliptical orbital rings with a soft blue/violet glow.
                float ringA = abs(length(vec2(p.x, p.y*.43 + .055*sin(uTime*.12))) - .57);
                float ringB = abs(length(vec2(p.x*.82 + p.y*.12, p.y*.34)) - .62);
                float ring = exp(-ringA*95.0)*.32 + exp(-ringB*110.0)*.22;
                ring *= 1.0 + (uState > 0.5 ? uAudioLevel*.28 : .0);
                col += vec3(.12,.42,1.0)*ring;
                col += vec3(.42,.12,1.0)*exp(-ringB*42.0)*.10;

                float vignette = 1.0 - smoothstep(.12,.92,length(p));
                col *= vignette;
                gl_FragColor = vec4(col, max(alpha, ring*.5));
            }
        """
    }
}
