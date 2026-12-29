package com.aritraflix.app.engine.player

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.model.VideoScaleMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

private const val TAG = "AritraVideoGlRenderer"

/**
 * Battery-friendly OpenGL ES 3.0 renderer for LibVLC video frames.
 *
 * - Renders `GL_TEXTURE_EXTERNAL_OES` frames on demand (`RENDERMODE_WHEN_DIRTY`) when a new frame
 *   arrives via `SurfaceTexture.setOnFrameAvailableListener`.
 * - Only ticks continuously when an animated shader (`uTime`) is active and video is playing.
 * - Compiles, caches, and hot-swaps GL programs atomically on the GL thread with safe fallback to
 *   `VideoPicturePreset.OFF`.
 * - Applies aspect ratio (`Fit`, `Fill`, `Zoom`, `16:9`, `Original`) inside the GL vertex shader
 *   for zero-flicker scaling without touching Compose subtitles layered above this view.
 */
class AritraVideoGlRenderer(
    private val requestRenderCallback: () -> Unit,
    private val setRenderModeCallback: (Int) -> Unit,
    private val onSurfaceReady: (Surface, Int, Int) -> Unit,
    private val onSurfaceDestroyed: () -> Unit,
    private val onShaderError: (String) -> Unit
) : GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {

    private class CachedProgram(
        val programId: Int,
        val uStMatrix: Int,
        val uScaleX: Int,
        val uScaleY: Int,
        val uResolution: Int,
        val uTexelSize: Int,
        val uTime: Int,
        val uIntensity: Int,
        val uIsHdr: Int,
        val uApplyToneMap: Int,
        val uBypass: Int,
        val uBrightness: Int,
        val uContrast: Int,
        val uSaturation: Int
    ) {
        companion object {
            fun from(programId: Int): CachedProgram = CachedProgram(
                programId = programId,
                uStMatrix = GLES30.glGetUniformLocation(programId, "uStMatrix"),
                uScaleX = GLES30.glGetUniformLocation(programId, "uScaleX"),
                uScaleY = GLES30.glGetUniformLocation(programId, "uScaleY"),
                uResolution = GLES30.glGetUniformLocation(programId, "uResolution"),
                uTexelSize = GLES30.glGetUniformLocation(programId, "uTexelSize"),
                uTime = GLES30.glGetUniformLocation(programId, "uTime"),
                uIntensity = GLES30.glGetUniformLocation(programId, "uIntensity"),
                uIsHdr = GLES30.glGetUniformLocation(programId, "uIsHdr"),
                uApplyToneMap = GLES30.glGetUniformLocation(programId, "uApplyToneMap"),
                uBypass = GLES30.glGetUniformLocation(programId, "uBypass"),
                uBrightness = GLES30.glGetUniformLocation(programId, "uBrightness"),
                uContrast = GLES30.glGetUniformLocation(programId, "uContrast"),
                uSaturation = GLES30.glGetUniformLocation(programId, "uSaturation")
            )
        }
    }

    private data class VideoLayout(
        val visibleWidth: Int = 0,
        val visibleHeight: Int = 0,
        val sarNum: Int = 1,
        val sarDen: Int = 1,
        val fps: Float = 0f
    )

    private val quadVertices: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            -1f, -1f, 0f,
            1f, -1f, 0f,
            -1f, 1f, 0f,
            1f, 1f, 0f
        )
    )
    private val quadTexCoords: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )
    )

    private val stMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val frameAvailable = AtomicBoolean(false)
    private val configRef = AtomicReference(VideoPictureConfig())
    private val bypassRef = AtomicBoolean(false)
    private val isHdrContentRef = AtomicBoolean(false)
    private val hdrModeRef = AtomicReference(HdrHandlingMode.AUTO)
    private val displaySupportsHdrRef = AtomicBoolean(false)
    private val isPlayingRef = AtomicBoolean(false)
    private val scaleModeRef = AtomicReference(VideoScaleMode.AUTO)
    private val videoLayoutRef = AtomicReference(VideoLayout())

    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private var oesTextureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var videoSurface: Surface? = null
    private var lastAppliedFps = 0f
    private val startTimeMs = SystemClock.elapsedRealtime()

    private val programCache = HashMap<String, CachedProgram>()
    private var fallbackProgram: CachedProgram? = null
    private var activeProgramKey: String = ""
    private var activeProgram: CachedProgram? = null

    fun updatePictureConfig(config: VideoPictureConfig) {
        val clamped = config.clamped()
        configRef.set(clamped)
        syncRenderMode()
        requestRenderCallback()
    }

    fun setBypassOriginal(bypass: Boolean) {
        if (bypassRef.getAndSet(bypass) != bypass) {
            syncRenderMode()
            requestRenderCallback()
        }
    }

    fun updateHdrState(
        isHdrContent: Boolean,
        hdrMode: HdrHandlingMode,
        displaySupportsHdr: Boolean
    ) {
        isHdrContentRef.set(isHdrContent)
        hdrModeRef.set(hdrMode)
        displaySupportsHdrRef.set(displaySupportsHdr)
        requestRenderCallback()
    }

    fun setIsPlaying(playing: Boolean) {
        if (isPlayingRef.getAndSet(playing) != playing) {
            syncRenderMode()
            if (playing) requestRenderCallback()
        }
    }

    fun updateVideoScaleMode(mode: VideoScaleMode) {
        scaleModeRef.set(mode)
        requestRenderCallback()
    }

    fun updateVideoLayout(
        visibleWidth: Int,
        visibleHeight: Int,
        sarNum: Int,
        sarDen: Int,
        fps: Float = 0f
    ) {
        videoLayoutRef.set(VideoLayout(visibleWidth, visibleHeight, sarNum, sarDen, fps))
        if (fps > 1f && kotlin.math.abs(fps - lastAppliedFps) > 0.05f) {
            applySurfaceFrameRate(fps)
        }
        requestRenderCallback()
    }

    private fun applySurfaceFrameRate(fps: Float) {
        val surface = videoSurface ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && surface.isValid) {
            runCatching {
                surface.setFrameRate(
                    fps,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                    } else {
                        Surface.CHANGE_FRAME_RATE_ALWAYS
                    }
                )
                lastAppliedFps = fps
            }.onFailure {
                Log.w(TAG, "setFrameRate($fps) skipped: ${it.message}")
            }
        }
    }

    private fun syncRenderMode() {
        val cfg = configRef.get()
        val needsContinuous = !bypassRef.get() && isPlayingRef.get() && cfg.activeUsesTime
        setRenderModeCallback(
            if (needsContinuous) GLSurfaceView.RENDERMODE_CONTINUOUSLY
            else GLSurfaceView.RENDERMODE_WHEN_DIRTY
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        oesTextureId = createExternalOesTexture()

        releasePrograms()
        val offSource = VideoEffectShaderCompiler.buildFragmentShader(VideoPicturePreset.OFF)
        VideoEffectShaderCompiler.compileProgram(offSource)
            .onSuccess { progId ->
                val cached = CachedProgram.from(progId)
                fallbackProgram = cached
                programCache[VideoPicturePreset.OFF.name] = cached
                activeProgram = cached
                activeProgramKey = VideoPicturePreset.OFF.name
            }
            .onFailure { err ->
                Log.e(TAG, "Failed to compile fallback OFF shader: ${err.message}")
                onShaderError(err.message ?: "Failed to initialize video shader.")
            }

        releaseSurfaceObjects()
        val st = SurfaceTexture(oesTextureId).apply {
            setOnFrameAvailableListener(this@AritraVideoGlRenderer)
        }
        val surface = Surface(st)
        surfaceTexture = st
        videoSurface = surface
        lastAppliedFps = 0f
        syncRenderMode()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        videoSurface?.let { surface ->
            if (surface.isValid) {
                onSurfaceReady(surface, surfaceWidth, surfaceHeight)
            }
        }
        val fps = videoLayoutRef.get().fps
        if (fps > 1f) applySurfaceFrameRate(fps)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        val st = surfaceTexture ?: return
        if (frameAvailable.compareAndSet(true, false)) {
            runCatching {
                st.updateTexImage()
                st.getTransformMatrix(stMatrix)
            }.onFailure {
                Log.w(TAG, "updateTexImage failed: ${it.message}")
                return
            }
        }

        val cfg = configRef.get()
        val bypass = bypassRef.get()
        val effectivePreset = if (bypass) VideoPicturePreset.OFF else cfg.preset
        val desiredKey = buildCacheKey(effectivePreset, cfg.customEffectId, cfg.customShaderBody)
        val program = ensureProgram(desiredKey, effectivePreset, cfg.customShaderBody) ?: return

        GLES30.glUseProgram(program.programId)

        val layout = videoLayoutRef.get()
        val (scaleX, scaleY) = VlcOptionsBuilder.computeGlVertexScale(
            requested = scaleModeRef.get(),
            visibleWidth = layout.visibleWidth,
            visibleHeight = layout.visibleHeight,
            sarNum = layout.sarNum,
            sarDen = layout.sarDen,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight
        )

        val isHdr = isHdrContentRef.get()
        val hdrMode = hdrModeRef.get()
        val displayHdr = displaySupportsHdrRef.get()
        val applyToneMap = !bypass && when (hdrMode) {
            HdrHandlingMode.FILMIC_TONE_MAP -> isHdr
            HdrHandlingMode.NATIVE_HDR_PASSTHROUGH -> false
            HdrHandlingMode.AUTO -> isHdr && (!displayHdr || effectivePreset != VideoPicturePreset.OFF)
        }

        val elapsedSec = ((SystemClock.elapsedRealtime() - startTimeMs) / 1000.0).toFloat()

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)

        GLES30.glUniformMatrix4fv(program.uStMatrix, 1, false, stMatrix, 0)
        GLES30.glUniform1f(program.uScaleX, scaleX)
        GLES30.glUniform1f(program.uScaleY, scaleY)
        GLES30.glUniform2f(program.uResolution, surfaceWidth.toFloat(), surfaceHeight.toFloat())
        GLES30.glUniform2f(program.uTexelSize, 1f / surfaceWidth.toFloat(), 1f / surfaceHeight.toFloat())
        GLES30.glUniform1f(program.uTime, elapsedSec)
        GLES30.glUniform1f(program.uIntensity, cfg.intensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(program.uIsHdr, if (isHdr) 1f else 0f)
        GLES30.glUniform1f(program.uApplyToneMap, if (applyToneMap) 1f else 0f)
        GLES30.glUniform1f(program.uBypass, if (bypass) 1f else 0f)
        GLES30.glUniform1f(program.uBrightness, cfg.brightness)
        GLES30.glUniform1f(program.uContrast, cfg.contrast)
        GLES30.glUniform1f(program.uSaturation, cfg.saturation)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, quadVertices)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 0, quadTexCoords)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture?) {
        frameAvailable.set(true)
        requestRenderCallback()
    }

    fun release() {
        onSurfaceDestroyed()
        releaseSurfaceObjects()
        releasePrograms()
        if (oesTextureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
            oesTextureId = 0
        }
    }

    private fun buildCacheKey(preset: VideoPicturePreset, customId: String?, customBody: String?): String {
        return if (preset == VideoPicturePreset.CUSTOM && !customBody.isNullOrBlank()) {
            "CUSTOM:${customId.orEmpty()}:${customBody.hashCode()}"
        } else {
            preset.name
        }
    }

    private fun ensureProgram(
        key: String,
        preset: VideoPicturePreset,
        customBody: String?
    ): CachedProgram? {
        if (key == activeProgramKey && activeProgram != null) return activeProgram
        programCache[key]?.let { cached ->
            activeProgramKey = key
            activeProgram = cached
            return cached
        }
        val source = VideoEffectShaderCompiler.buildFragmentShader(preset, customBody)
        val compiled = VideoEffectShaderCompiler.compileProgram(source)
        return compiled.fold(
            onSuccess = { progId ->
                val cached = CachedProgram.from(progId)
                programCache[key] = cached
                activeProgramKey = key
                activeProgram = cached
                cached
            },
            onFailure = { err ->
                Log.e(TAG, "Shader error for $key: ${err.message}")
                onShaderError(err.message ?: "Failed to compile video effect shader.")
                activeProgramKey = VideoPicturePreset.OFF.name
                activeProgram = fallbackProgram
                fallbackProgram
            }
        )
    }

    private fun releaseSurfaceObjects() {
        runCatching { videoSurface?.release() }
        videoSurface = null
        runCatching {
            surfaceTexture?.setOnFrameAvailableListener(null)
            surfaceTexture?.release()
        }
        surfaceTexture = null
    }

    private fun releasePrograms() {
        programCache.values.forEach { prog ->
            runCatching { GLES30.glDeleteProgram(prog.programId) }
        }
        programCache.clear()
        fallbackProgram = null
        activeProgram = null
        activeProgramKey = ""
    }

    private fun createExternalOesTexture(): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        val id = textures[0]
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        return id
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
}

/**
 * EGL ES 3.0 `GLSurfaceView` configured with lazy rendering (`RENDERMODE_WHEN_DIRTY`) and
 * 10-bit `RGBA1010102` config preference (falling back gracefully to 8-bit `RGBA8888`).
 */
class AritraVideoGlView(
    context: Context,
    prefer10BitHdr: Boolean,
    onSurfaceReady: (Surface, Int, Int) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onShaderError: (String) -> Unit,
    onEglUnavailable: (String) -> Unit = onShaderError
) : GLSurfaceView(context) {

    val renderer: AritraVideoGlRenderer

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(HdrAwareEglConfigChooser(prefer10BitHdr) { reason ->
            post { onEglUnavailable(reason) }
        })
        preserveEGLContextOnPause = true
        renderer = AritraVideoGlRenderer(
            requestRenderCallback = { post { requestRender() } },
            setRenderModeCallback = { mode -> post { if (renderMode != mode) renderMode = mode } },
            onSurfaceReady = onSurfaceReady,
            onSurfaceDestroyed = onSurfaceDestroyed,
            onShaderError = onShaderError
        )
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun releaseRenderer() {
        queueEvent { renderer.release() }
    }

    private class HdrAwareEglConfigChooser(
        private val prefer10Bit: Boolean,
        private val onConfigFallbackError: (String) -> Unit
    ) : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            if (prefer10Bit) {
                val hdrAttribs = intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                    EGL10.EGL_RED_SIZE, 10,
                    EGL10.EGL_GREEN_SIZE, 10,
                    EGL10.EGL_BLUE_SIZE, 10,
                    EGL10.EGL_ALPHA_SIZE, 2,
                    EGL14.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_NONE
                )
                findConfig(egl, display, hdrAttribs)?.let { return it }
            }
            val fallbackAttribs = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_NONE
            )
            findConfig(egl, display, fallbackAttribs)?.let { return it }
            // Last-resort RGB888 without alpha bit before signaling SurfaceView fallback
            val rgbAttribs = intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_NONE
            )
            findConfig(egl, display, rgbAttribs)?.let {
                onConfigFallbackError("Limited EGL ES 3.0 config; switching to compatible SurfaceView playback")
                return it
            }
            onConfigFallbackError("No compatible OpenGL ES 3.0 EGLConfig found")
            val anyConfig = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            egl.eglGetConfigs(display, anyConfig, 1, count)
            return anyConfig.firstOrNull()
                ?: throw IllegalStateException("No EGLConfig available")
        }

        private fun findConfig(egl: EGL10, display: EGLDisplay, attribs: IntArray): EGLConfig? {
            val numConfig = IntArray(1)
            if (!egl.eglChooseConfig(display, attribs, null, 0, numConfig) || numConfig[0] <= 0) {
                return null
            }
            val configs = arrayOfNulls<EGLConfig>(numConfig[0])
            egl.eglChooseConfig(display, attribs, configs, numConfig[0], numConfig)
            return configs.firstOrNull()
        }
    }
}
