package com.aritraflix.app.engine.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import org.videolan.libvlc.util.VLCVideoLayout

private const val TAG = "VideoPictureEffects"

/**
 * Native HWUI GPU video effects engine running directly on LibVLC's `VLCVideoLayout`
 * child `TextureView` — zero custom EGL contexts, zero `SurfaceTexture` hijacking,
 * zero black screens or flashing frames.
 *
 * Tiered rendering strategy:
 * - `OFF` + neutral sliders -> `setRenderEffect(null)` (zero GPU overhead).
 * - `HORIZONTAL_MIRROR` -> pure `vlcVideoLayout.scaleX = -zoom` transform (subtitles stay normal).
 * - Android 13+ (API 33+) -> cached AGSL [RuntimeShader] via `RenderEffect.createRuntimeShaderEffect(shader, "inputShader")`
 *   for spatial/non-linear presets (`Cinema HDR Punch`, `Enhance`, `Vivid colors`, `More contrast`,
 *   `Sharpen`, `Brighten dark scenes`, `Old film`, `VHS`, `CRT TV`, `Night vision`, `Thermal`),
 *   with automatic `try/catch (Throwable)` fallback to `ColorMatrixColorFilter`.
 * - Android 12 (API 31–32) -> `RenderEffect.createColorFilterEffect(ColorMatrixColorFilter)`.
 * - Android 11 & below -> `Paint` with `ColorMatrixColorFilter` on `View.LAYER_TYPE_HARDWARE`.
 */
object VideoPictureEffects {

    private val IDENTITY_4X5 = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    fun usesRuntimeShader(preset: VideoPicturePreset): Boolean = when (preset) {
        VideoPicturePreset.OFF,
        VideoPicturePreset.HORIZONTAL_MIRROR,
        VideoPicturePreset.WARM_COLORS,
        VideoPicturePreset.BLACK_AND_WHITE,
        VideoPicturePreset.COLOR_BLIND_DEUTERANOPIA,
        VideoPicturePreset.COLOR_BLIND_PROTANOPIA,
        VideoPicturePreset.COLOR_BLIND_TRITANOPIA -> false
        VideoPicturePreset.CINEMA_HDR_PUNCH,
        VideoPicturePreset.ENHANCE_LOW,
        VideoPicturePreset.ENHANCE_MEDIUM,
        VideoPicturePreset.ENHANCE_HIGH,
        VideoPicturePreset.VIVID_COLORS,
        VideoPicturePreset.MORE_CONTRAST,
        VideoPicturePreset.SHARPEN,
        VideoPicturePreset.BRIGHTEN_DARK_SCENES,
        VideoPicturePreset.OLD_FILM,
        VideoPicturePreset.VHS_TAPE,
        VideoPicturePreset.CRT_TV,
        VideoPicturePreset.NIGHT_VISION,
        VideoPicturePreset.THERMAL_CAMERA,
        VideoPicturePreset.CUSTOM -> true
    }

    /**
     * Finds LibVLC's internal `TextureView` inside [VLCVideoLayout] so effects target
     * only the video picture without affecting PGS/VobSub subtitle surfaces.
     */
    fun findTargetVideoView(layout: VLCVideoLayout): View =
        findTextureViewRecursive(layout) ?: layout

    private fun findTextureViewRecursive(view: View): TextureView? {
        if (view is TextureView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findTextureViewRecursive(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    /**
     * Computes `second * first` for two 4x5 RGBA ColorMatrix arrays (`first` runs on input RGB,
     * `second` applies on top of `first`'s output).
     */
    fun composeMatrices4x5(second: FloatArray, first: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0..3) {
            val rOff = row * 5
            val s0 = second[rOff]
            val s1 = second[rOff + 1]
            val s2 = second[rOff + 2]
            val s3 = second[rOff + 3]
            val s4 = second[rOff + 4]
            for (col in 0..3) {
                out[rOff + col] =
                    s0 * first[col] +
                        s1 * first[5 + col] +
                        s2 * first[10 + col] +
                        s3 * first[15 + col]
            }
            out[rOff + 4] =
                s0 * first[4] +
                    s1 * first[9] +
                    s2 * first[14] +
                    s3 * first[19] +
                    s4
        }
        return out
    }

    private fun lerpMatrix4x5(from: FloatArray, to: FloatArray, t: Float): FloatArray {
        val alpha = t.coerceIn(0f, 1f)
        return FloatArray(20) { i -> from[i] + (to[i] - from[i]) * alpha }
    }

    /**
     * Machado, Oliveira & Fernandes (2009) error-compensation matrix:
     * `out = c + E * (c - M * c) = (I + E * (I - M)) * c`.
     */
    private fun buildDaltonizationMatrix(sim: FloatArray, isTritanopia: Boolean): FloatArray {
        val err = if (isTritanopia) {
            floatArrayOf(
                1f, 0f, 0.7f,
                0f, 1f, 0.7f,
                0f, 0f, 0f
            )
        } else {
            floatArrayOf(
                0f, 0f, 0f,
                0.7f, 1f, 0f,
                0.7f, 0f, 1f
            )
        }
        val d = FloatArray(9)
        for (i in 0..8) {
            val id = if (i % 4 == 0) 1f else 0f
            d[i] = id - sim[i]
        }
        val res = FloatArray(9)
        for (r in 0..2) {
            for (c in 0..2) {
                val id = if (r == c) 1f else 0f
                val prod = err[r * 3] * d[c] +
                    err[r * 3 + 1] * d[3 + c] +
                    err[r * 3 + 2] * d[6 + c]
                res[r * 3 + c] = id + prod
            }
        }
        return floatArrayOf(
            res[0], res[1], res[2], 0f, 0f,
            res[3], res[4], res[5], 0f, 0f,
            res[6], res[7], res[8], 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /**
     * Exact linear 4x5 matrix for linear presets, plus graceful fallback matrices
     * for AGSL presets if an OEM GPU driver rejects shader compilation.
     */
    fun buildPresetMatrix4x5(preset: VideoPicturePreset): FloatArray = when (preset) {
        VideoPicturePreset.OFF,
        VideoPicturePreset.HORIZONTAL_MIRROR,
        VideoPicturePreset.CRT_TV,
        VideoPicturePreset.CUSTOM -> IDENTITY_4X5.copyOf()
        VideoPicturePreset.CINEMA_HDR_PUNCH -> VlcOptionsBuilder.buildVideoColorMatrix(1.01f, 1.12f, 1.14f)
        VideoPicturePreset.WARM_COLORS -> floatArrayOf(
            1.00f, 0f, 0f, 0f, 0f,
            0f, 0.86f, 0f, 0f, 0f,
            0f, 0f, 0.66f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoPicturePreset.BLACK_AND_WHITE -> floatArrayOf(
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoPicturePreset.OLD_FILM -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoPicturePreset.VHS_TAPE -> VlcOptionsBuilder.buildVideoColorMatrix(1.02f, 0.96f, 1.10f)
        VideoPicturePreset.NIGHT_VISION -> floatArrayOf(
            0.05f, 0.18f, 0.03f, 0f, 0f,
            0.30f, 0.95f, 0.12f, 0f, 0f,
            0.05f, 0.18f, 0.03f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoPicturePreset.THERMAL_CAMERA -> VlcOptionsBuilder.buildVideoColorMatrix(1.05f, 1.30f, 1.40f)
        VideoPicturePreset.COLOR_BLIND_DEUTERANOPIA -> buildDaltonizationMatrix(
            sim = floatArrayOf(
                0.367322f, 0.860646f, -0.227968f,
                0.280085f, 0.672501f, 0.047413f,
                -0.011820f, 0.042940f, 0.968881f
            ),
            isTritanopia = false
        )
        VideoPicturePreset.COLOR_BLIND_PROTANOPIA -> buildDaltonizationMatrix(
            sim = floatArrayOf(
                0.152286f, 1.052583f, -0.204868f,
                0.114503f, 0.786281f, 0.099216f,
                -0.003882f, -0.048116f, 1.051998f
            ),
            isTritanopia = false
        )
        VideoPicturePreset.COLOR_BLIND_TRITANOPIA -> buildDaltonizationMatrix(
            sim = floatArrayOf(
                1.255528f, -0.076749f, -0.178779f,
                -0.078411f, 0.930809f, 0.147602f,
                0.004733f, 0.691367f, 0.303900f
            ),
            isTritanopia = true
        )
        VideoPicturePreset.ENHANCE_LOW -> VlcOptionsBuilder.buildVideoColorMatrix(1.01f, 1.06f, 1.12f)
        VideoPicturePreset.ENHANCE_MEDIUM -> VlcOptionsBuilder.buildVideoColorMatrix(1.02f, 1.11f, 1.24f)
        VideoPicturePreset.ENHANCE_HIGH -> VlcOptionsBuilder.buildVideoColorMatrix(1.03f, 1.16f, 1.36f)
        VideoPicturePreset.VIVID_COLORS -> VlcOptionsBuilder.buildVideoColorMatrix(1.0f, 1.03f, 1.35f)
        VideoPicturePreset.MORE_CONTRAST -> VlcOptionsBuilder.buildVideoColorMatrix(1.0f, 1.24f, 1.04f)
        VideoPicturePreset.SHARPEN -> VlcOptionsBuilder.buildVideoColorMatrix(1.0f, 1.08f, 1.02f)
        VideoPicturePreset.BRIGHTEN_DARK_SCENES -> VlcOptionsBuilder.buildVideoColorMatrix(1.18f, 0.94f, 1.05f)
    }

    fun buildCombinedColorMatrix(config: VideoPictureConfig): FloatArray {
        val c = config.clamped()
        if (c.isNeutral) return IDENTITY_4X5.copyOf()
        val rawPreset = buildPresetMatrix4x5(c.preset)
        val blendedPreset = lerpMatrix4x5(IDENTITY_4X5, rawPreset, c.intensity)
        val effSat = if (c.preset == VideoPicturePreset.BLACK_AND_WHITE && c.intensity > 0.5f) 1.0f else c.saturation
        val tuneMat = VlcOptionsBuilder.buildVideoColorMatrix(c.brightness, c.contrast, effSat)
        return composeMatrices4x5(tuneMat, blendedPreset)
    }

    // Shared AGSL header targeting Android 13+ RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
    private const val AGSL_COMMON = """
        uniform shader inputShader;
        uniform float uIntensity;
        uniform float uIsHdr;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;

        half luma(half3 c) {
            return dot(c, half3(0.2126, 0.7152, 0.0722));
        }

        half hdrGuard() {
            return (uIsHdr > 0.5) ? half(0.60) : half(1.0);
        }

        half3 adjustSat(half3 c, half amount) {
            return clamp(mix(half3(luma(c)), c, amount), half3(0.0), half3(1.0));
        }

        // Skin-tone-safe vibrance with automatic HDR oversaturation guard
        half3 applyVibrance(half3 c, half amount) {
            half eff = amount * hdrGuard();
            half mx = max(c.r, max(c.g, c.b));
            half mn = min(c.r, min(c.g, c.b));
            half sat = mx - mn;
            half skinMask = smoothstep(half(0.02), half(0.18), c.r - c.g) *
                smoothstep(half(0.02), half(0.20), c.g - c.b);
            half amt = eff * (half(1.0) - clamp(sat, half(0.0), half(1.0))) * (half(1.0) - half(0.55) * skinMask);
            return adjustSat(c, half(1.0) + amt);
        }

        half3 applyFilmicContrast(half3 c, half contrast, half blackToe) {
            half toe = max(blackToe, half(0.0));
            half3 x = clamp((c - toe) / max(half(1.0) - toe, half(0.001)), half3(0.0), half3(1.0));
            half effContrast = half(1.0) + (contrast - half(1.0)) * hdrGuard();
            half3 sCurve = x * x * (half(3.0) - half(2.0) * x);
            half3 curved = mix(x, sCurve, clamp((effContrast - half(1.0)) * half(1.4), half(0.0), half(0.85)));
            return clamp((curved - half3(0.5)) * effContrast + half3(0.5), half3(0.0), half3(1.0));
        }

        // ACES filmic tone curve with gentle highlight roll-off and 0.008 OLED black toe
        half3 applyAcesFilmic(half3 c) {
            half3 x = max((c - half3(0.008)) / half(0.992), half3(0.0001));
            half3 lin = pow(x, half3(2.2));
            half3 mapped = clamp(
                (lin * (half(2.51) * lin + half(0.03))) /
                    (lin * (half(2.43) * lin + half(0.59)) + half(0.14)),
                half3(0.0001),
                half3(1.0)
            );
            return clamp(pow(mapped, half3(1.0 / 2.2)), half3(0.0), half3(1.0));
        }

        // 5-tap FidelityFX-style Contrast Adaptive Sharpening
        half3 applyCAS(float2 coord, half sharpness) {
            half3 c = inputShader.eval(coord).rgb;
            if (sharpness <= half(0.001)) return c;
            half3 n = inputShader.eval(coord + float2(0.0, -1.0)).rgb;
            half3 s = inputShader.eval(coord + float2(0.0, 1.0)).rgb;
            half3 e = inputShader.eval(coord + float2(1.0, 0.0)).rgb;
            half3 w = inputShader.eval(coord + float2(-1.0, 0.0)).rgb;
            half mn = min(luma(c), min(min(luma(n), luma(s)), min(luma(e), luma(w))));
            half mx = max(luma(c), max(max(luma(n), luma(s)), max(luma(e), luma(w))));
            half amp = clamp(min(mn, half(1.0) - mx) / max(mx, half(0.001)), half(0.0), half(1.0));
            half weight = -sqrt(amp) * mix(half(0.08), half(0.24), clamp(sharpness, half(0.0), half(1.0)));
            return clamp((c + (n + s + e + w) * weight) / max(half(1.0) + half(4.0) * weight, half(0.001)), half3(0.0), half3(1.0));
        }

        half4 finish(half3 baseRgb, half3 effectRgb, half a) {
            half3 blended = mix(baseRgb, effectRgb, clamp(half(uIntensity), half(0.0), half(1.0)));
            half3 c = adjustSat(blended, half(uSaturation));
            c = clamp((c - half3(0.5)) * half(uContrast) + half3(0.5), half3(0.0), half3(1.0));
            c = clamp(c * half(uBrightness), half3(0.0), half3(1.0));
            return half4(c, a);
        }
    """

    internal const val CINEMA_HDR_PUNCH_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half3 c = applyCAS(coord, half(0.20));
            c = applyAcesFilmic(c);
            c = applyVibrance(c, half(0.12));
            c = applyFilmicContrast(c, half(1.12), half(0.008));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val ENHANCE_AGSL = """
        $AGSL_COMMON
        uniform float uStrength;
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half s = clamp(half(uStrength), half(0.0), half(1.0));
            half3 c = applyCAS(coord, mix(half(0.22), half(0.60), s));
            c = applyVibrance(c, mix(half(0.10), half(0.25), s));
            c = applyFilmicContrast(c, mix(half(1.06), half(1.18), s), mix(half(0.004), half(0.014), s));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val VIVID_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half3 c = applyVibrance(src.rgb, half(0.38));
            half satBoost = half(1.0) + half(0.12) * hdrGuard();
            c = adjustSat(c, satBoost);
            c = applyFilmicContrast(c, half(1.08), half(0.008));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val MORE_CONTRAST_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half3 c = applyFilmicContrast(src.rgb, half(1.24), half(0.03));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val SHARPEN_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half3 c = applyCAS(coord, half(0.65));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val BRIGHTEN_DARK_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half3 c = max(src.rgb, half3(0.0));
            float l = max(float(luma(c)), 0.001);
            float brightened = mix(pow(l, 0.58), l, smoothstep(0.20, 0.70, l));
            float brightest = max(float(c.r), max(float(c.g), float(c.b)));
            float gain = min(min(brightened / l, 1.0 / max(brightest, 0.001)), 3.5);
            c = clamp(c * half(gain), half3(0.0), half3(1.0));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val OLD_FILM_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half y = luma(src.rgb);
            half3 sepia = half3(
                min(y * half(1.12), half(1.0)),
                min(y * half(0.92), half(1.0)),
                min(y * half(0.68), half(1.0))
            );
            sepia = applyFilmicContrast(sepia, half(1.10), half(0.02));
            return finish(src.rgb, sepia, src.a);
        }
    """

    internal const val VHS_TAPE_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half r = inputShader.eval(coord + float2(2.0, 0.0)).r;
            half b = inputShader.eval(coord + float2(-2.0, 0.0)).b;
            half3 c = half3(r, src.g, b);
            c = mix(half3(luma(c)), c, half(1.08));
            c = applyFilmicContrast(c, half(0.95), half(0.025));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val CRT_TV_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half scan = half(0.84) + half(0.16) * half(step(0.5, fract(coord.y * 0.25)));
            half3 c = clamp(src.rgb * scan * half(1.06), half3(0.0), half3(1.0));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val NIGHT_VISION_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half y = pow(max(luma(src.rgb), half(0.001)), half(0.75));
            half3 c = clamp(half3(y * half(0.22), y * half(1.15), y * half(0.28)), half3(0.0), half3(1.0));
            return finish(src.rgb, c, src.a);
        }
    """

    internal const val THERMAL_CAMERA_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            half t = clamp(luma(src.rgb), half(0.0), half(1.0));
            half3 c = mix(half3(0.05, 0.02, 0.35), half3(0.85, 0.10, 0.30), smoothstep(half(0.0), half(0.5), t));
            c = mix(c, half3(1.0, 0.92, 0.22), smoothstep(half(0.45), half(1.0), t));
            return finish(src.rgb, c, src.a);
        }
    """
}

/**
 * Caches compiled AGSL [RuntimeShader] objects across slider drags and preset switches
 * so tuning stays instantaneous on HWUI with zero frame drops or shader recompilation spikes.
 */
class VideoPictureRenderEffectCache {
    private val shaderCache = HashMap<String, RuntimeShader>()
    private val failedTemplates = HashSet<String>()
    private val legacyPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun buildRenderEffect(
        config: VideoPictureConfig,
        isHdrContent: Boolean = false
    ): RenderEffect? {
        val c = config.clamped()
        if (c.isNeutral || c.preset == VideoPicturePreset.HORIZONTAL_MIRROR) return null

        if (VideoPictureEffects.usesRuntimeShader(c.preset) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val (key, source, strength) = when (c.preset) {
                VideoPicturePreset.CINEMA_HDR_PUNCH -> Triple("cinema_hdr", VideoPictureEffects.CINEMA_HDR_PUNCH_AGSL, null)
                VideoPicturePreset.ENHANCE_LOW -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 0.0f)
                VideoPicturePreset.ENHANCE_MEDIUM -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 0.5f)
                VideoPicturePreset.ENHANCE_HIGH -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 1.0f)
                VideoPicturePreset.VIVID_COLORS -> Triple("vivid", VideoPictureEffects.VIVID_AGSL, null)
                VideoPicturePreset.MORE_CONTRAST -> Triple("contrast", VideoPictureEffects.MORE_CONTRAST_AGSL, null)
                VideoPicturePreset.SHARPEN -> Triple("sharpen", VideoPictureEffects.SHARPEN_AGSL, null)
                VideoPicturePreset.BRIGHTEN_DARK_SCENES -> Triple("brighten_dark", VideoPictureEffects.BRIGHTEN_DARK_AGSL, null)
                VideoPicturePreset.OLD_FILM -> Triple("old_film", VideoPictureEffects.OLD_FILM_AGSL, null)
                VideoPicturePreset.VHS_TAPE -> Triple("vhs_tape", VideoPictureEffects.VHS_TAPE_AGSL, null)
                VideoPicturePreset.CRT_TV -> Triple("crt_tv", VideoPictureEffects.CRT_TV_AGSL, null)
                VideoPicturePreset.NIGHT_VISION -> Triple("night_vision", VideoPictureEffects.NIGHT_VISION_AGSL, null)
                VideoPicturePreset.THERMAL_CAMERA -> Triple("thermal_camera", VideoPictureEffects.THERMAL_CAMERA_AGSL, null)
                else -> Triple("", "", null)
            }
            if (key.isNotEmpty() && key !in failedTemplates) {
                val effect = try {
                    val shader = shaderCache.getOrPut(key) { RuntimeShader(source) }
                    shader.setFloatUniform("uIntensity", c.intensity)
                    shader.setFloatUniform("uIsHdr", if (isHdrContent) 1.0f else 0.0f)
                    shader.setFloatUniform("uBrightness", c.brightness)
                    shader.setFloatUniform("uContrast", c.contrast)
                    shader.setFloatUniform("uSaturation", c.saturation)
                    if (strength != null) {
                        shader.setFloatUniform("uStrength", strength)
                    }
                    RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
                } catch (t: Throwable) {
                    Log.w(TAG, "AGSL shader '$key' failed on this GPU; falling back to ColorMatrix: ${t.message}")
                    failedTemplates += key
                    null
                }
                if (effect != null) return effect
            }
        }

        // Fixed-function ColorMatrix fallback / fast path for linear presets
        val mat = ColorMatrix(VideoPictureEffects.buildCombinedColorMatrix(c))
        return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(mat))
    }

    /**
     * Applies the active video effect cleanly to LibVLC's `VLCVideoLayout` (targeting its child
     * `TextureView` when present) using API-appropriate HWUI primitives, plus pure View mirroring
     * for [VideoPicturePreset.HORIZONTAL_MIRROR] (subtitles & HUD stay unaffected).
     */
    fun applyToVideoLayout(
        layout: VLCVideoLayout,
        config: VideoPictureConfig,
        isHdrContent: Boolean,
        isComparingOriginal: Boolean,
        useHardwareSurfaceView: Boolean,
        zoomScale: Float = 1.0f
    ) {
        val c = config.clamped()
        val isMirrored = !isComparingOriginal && !useHardwareSurfaceView && c.preset == VideoPicturePreset.HORIZONTAL_MIRROR
        val safeZoom = zoomScale.coerceIn(1.0f, 2.5f)
        val desiredScaleX = (if (isMirrored) -1f else 1f) * safeZoom
        if (layout.scaleX != desiredScaleX) layout.scaleX = desiredScaleX
        if (layout.scaleY != safeZoom) layout.scaleY = safeZoom

        val targetView = VideoPictureEffects.findTargetVideoView(layout)
        val clearAll = isComparingOriginal || useHardwareSurfaceView || c.isNeutral || c.preset == VideoPicturePreset.HORIZONTAL_MIRROR

        // Clear any leftover effect from the container if applying directly to a child TextureView
        if (targetView !== layout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            layout.setRenderEffect(null)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = if (clearAll) null else buildRenderEffect(c, isHdrContent)
            targetView.setRenderEffect(effect)
            if (targetView.layerType != View.LAYER_TYPE_NONE) {
                targetView.setLayerType(View.LAYER_TYPE_NONE, null)
            }
        } else {
            if (clearAll) {
                targetView.setLayerType(View.LAYER_TYPE_NONE, null)
            } else {
                legacyPaint.colorFilter = ColorMatrixColorFilter(ColorMatrix(VideoPictureEffects.buildCombinedColorMatrix(c)))
                targetView.setLayerType(View.LAYER_TYPE_HARDWARE, legacyPaint)
            }
        }
    }
}
