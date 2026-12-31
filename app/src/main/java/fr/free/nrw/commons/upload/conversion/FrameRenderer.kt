package fr.free.nrw.commons.upload.conversion

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

private const val EGL_RECORDABLE_ANDROID = 0x3142
private const val FRAME_WAIT_MS = 2_000L
private const val BYTES_PER_FLOAT = 4
private const val QUAD_STRIDE = 4 * BYTES_PER_FLOAT
private const val TEX_COORD_OFFSET = 2
private const val QUAD_VERTICES = 4
private const val COLOR_BITS = 8
private const val MATRIX_SIZE = 16
private const val NANOSECONDS_PER_MICROSECOND = 1_000L

// x, y, u, v of a triangle strip that covers the whole picture
private val QUAD =
    floatArrayOf(
        -1f,
        -1f,
        0f,
        0f,
        1f,
        -1f,
        1f,
        0f,
        -1f,
        1f,
        0f,
        1f,
        1f,
        1f,
        1f,
        1f,
    )

private const val VERTEX_SHADER = """
    uniform mat4 uSt;
    attribute vec4 aPosition;
    attribute vec4 aTexCoord;
    varying vec2 vTexCoord;
    void main() {
        gl_Position = aPosition;
        vTexCoord = (uSt * aTexCoord).xy;
    }
"""

private const val FRAGMENT_SHADER = """
    #extension GL_OES_EGL_image_external : require
    precision mediump float;
    varying vec2 vTexCoord;
    uniform samplerExternalOES sTexture;
    void main() {
        gl_FragColor = texture2D(sTexture, vTexCoord);
    }
"""

/**
 * Copies each decoded frame onto the encoder's input surface with OpenGL.
 *
 * The decoder draws into [decoderSurface]. Android already includes the rotation flag of the
 * video in the texture transform, so drawing the frame at the upright size is enough to turn it
 * upright; no rotation of our own is needed. Drawing through OpenGL also converts the decoder's
 * frames into a form any encoder accepts, so hardware decoders can feed software encoders.
 */
internal class FrameRenderer(
    encoderSurface: Surface,
    private val size: VideoSize,
) : Closeable {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: EGLContext
    private val eglSurface: EGLSurface
    private val program: Int
    private val texture: Int
    private val surfaceTexture: SurfaceTexture
    private val callbackThread = HandlerThread("FrameRenderer").apply { start() }
    private val lock = Object()
    private var frameAvailable = false
    private val textureMatrix = FloatArray(MATRIX_SIZE)
    private val quad: FloatBuffer =
        ByteBuffer
            .allocateDirect(QUAD.size * BYTES_PER_FLOAT)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(QUAD).position(0) }

    /** The surface the video decoder draws its frames into. */
    val decoderSurface: Surface

    init {
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw IOException("Could not initialise OpenGL")
        }
        val config = chooseConfig()
        context =
            EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0,
            )
        eglSurface = EGL14.eglCreateWindowSurface(display, config, encoderSurface, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
        program = buildProgram()
        texture = createTexture()
        surfaceTexture = SurfaceTexture(texture)
        surfaceTexture.setOnFrameAvailableListener({
            synchronized(lock) {
                frameAvailable = true
                lock.notifyAll()
            }
        }, Handler(callbackThread.looper))
        decoderSurface = Surface(surfaceTexture)
    }

    /**
     * Waits for the frame the decoder has just released, then draws it upright on the encoder's
     * surface with the given time.
     */
    fun drawFrame(presentationTimeUs: Long) {
        awaitFrame()
        surfaceTexture.updateTexImage()
        surfaceTexture.getTransformMatrix(textureMatrix)

        GLES20.glViewport(0, 0, size.width, size.height)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        bindAttribute("aPosition", 0)
        bindAttribute("aTexCoord", TEX_COORD_OFFSET)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uSt"), 1, false, textureMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, QUAD_VERTICES)

        EGLExt.eglPresentationTimeANDROID(display, eglSurface, presentationTimeUs * NANOSECONDS_PER_MICROSECOND)
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            throw IOException("Could not give the frame to the video encoder")
        }
    }

    override fun close() {
        decoderSurface.release()
        surfaceTexture.release()
        callbackThread.quitSafely()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, eglSurface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
        EGL14.eglTerminate(display)
    }

    private fun awaitFrame() {
        synchronized(lock) {
            val deadline = SystemClock.elapsedRealtime() + FRAME_WAIT_MS
            while (!frameAvailable) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) {
                    throw IOException("The video decoder did not deliver a frame")
                }
                lock.wait(left)
            }
            frameAvailable = false
        }
    }

    private fun chooseConfig(): EGLConfig {
        val attributes =
            intArrayOf(
                EGL14.EGL_RED_SIZE,
                COLOR_BITS,
                EGL14.EGL_GREEN_SIZE,
                COLOR_BITS,
                EGL14.EGL_BLUE_SIZE,
                COLOR_BITS,
                EGL14.EGL_RENDERABLE_TYPE,
                EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID,
                1,
                EGL14.EGL_NONE,
            )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0)
        return configs[0] ?: throw IOException("No OpenGL configuration can draw video frames")
    }

    private fun createTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        GLES20.glBindTexture(target, textures[0])
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return textures[0]
    }

    private fun bindAttribute(
        name: String,
        offset: Int,
    ) {
        val location = GLES20.glGetAttribLocation(program, name)
        quad.position(offset)
        GLES20.glVertexAttribPointer(location, 2, GLES20.GL_FLOAT, false, QUAD_STRIDE, quad)
        GLES20.glEnableVertexAttribArray(location)
    }

    private fun buildProgram(): Int {
        fun shader(
            type: Int,
            source: String,
        ) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, source)
            GLES20.glCompileShader(it)
        }
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER))
            GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER))
            GLES20.glLinkProgram(it)
        }
    }
}
