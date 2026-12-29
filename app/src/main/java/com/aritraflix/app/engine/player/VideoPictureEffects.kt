package com.aritraflix.app.engine.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset

/**
 * Pure-Kotlin GPU ColorMatrix math & Morphe YouTube v2.9.0-dev.6 inspired display presets.
 *
 * Battery-friendly architecture:
 * - Zero overhead (`null` RenderEffect) when `OFF` + neutral sliders.
 * - Fixed-function hardware `ColorMatrixColorFilter` for linear presets (`OFF` + sliders,
 *   `WARM_COLORS`, `BLACK_AND_WHITE`, and Machado 2009 `COLOR_BLIND_*`).
 * - Single-pass fused AGSL `RuntimeShader` (cached per template, zero `uTime` animation loops)
 *   for spatial/non-linear Morphe presets (`ENHANCE_*`, `VIVID_COLORS`, `MORE_CONTRAST`,
 *   `SHARPEN`, `BRIGHTEN_DARK_SCENES`), with safe fallback to `ColorMatrixColorFilter`.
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
        VideoPicturePreset.HORIZONTAL_MIRROR,
        VideoPicturePreset.OLD_FILM,
        VideoPicturePreset.VHS_TAPE,
        VideoPicturePreset.CRT_TV,
        VideoPicturePreset.NIGHT_VISION,
        VideoPicturePreset.THERMAL_CAMERA,
        VideoPicturePreset.CUSTOM -> true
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

    /**
     * Machado, Oliveira & Fernandes (2009) error-compensation matrix from Morphe's
     * `VideoEffectPresets.java`: `out = c + E * (c - M * c) = (I + E * (I - M)) * c`.
     */
    private fun buildDaltonizationMatrix(sim: FloatArray, isTritanopia: Boolean): FloatArray {
        // E maps simulation error vector e = (I - M) * c into visible channels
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
     * for AGSL presets in case a GPU driver rejects shader compilation.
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
        // Graceful linear approximations if RuntimeShader is unavailable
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
        val presetMat = buildPresetMatrix4x5(c.preset)
        val effSat = if (c.preset == VideoPicturePreset.BLACK_AND_WHITE) 1.0f else c.saturation
        val tuneMat = VlcOptionsBuilder.buildVideoColorMatrix(c.brightness, c.contrast, effSat)
        return composeMatrices4x5(tuneMat, presetMat)
    }

    // Shared fused AGSL fine-tuning helper (Rec.709 saturation -> contrast -> brightness)
    private const val AGSL_COMMON = """
        uniform shader content;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;

        half luma(half3 c) {
            return dot(c, half3(0.2126, 0.7152, 0.0722));
        }

        half3 adjustSat(half3 c, half amount) {
            return clamp(mix(half3(luma(c)), c, amount), half3(0.0), half3(1.0));
        }

        half3 vivid(half3 c) {
            half sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
            return adjustSat(c, half(1.15) + half(0.5) * (half(1.0) - smoothstep(half(0.0), half(0.5), sat)));
        }

        half3 sCurve(half3 c, half amount) {
            return mix(c, c * c * (half(3.0) - half(2.0) * c), amount);
        }

        half4 finish(half3 rgb, half a) {
            half3 c = adjustSat(rgb, half(uSaturation));
            c = clamp((c - half3(0.5)) * half(uContrast) + half3(0.5), half3(0.0), half3(1.0));
            c = clamp(c * half(uBrightness), half3(0.0), half3(1.0));
            return half4(c, a);
        }
    """

    internal const val ENHANCE_AGSL = """
        $AGSL_COMMON
        uniform float uStrength;
        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            half3 c = src.rgb;
            half3 blur = (
                content.eval(coord + float2(1.0, 0.0)).rgb +
                content.eval(coord - float2(1.0, 0.0)).rgb +
                content.eval(coord + float2(0.0, 1.0)).rgb +
                content.eval(coord - float2(0.0, 1.0)).rgb
            ) * half(0.25);
            half s = half(uStrength);
            c = clamp(c + (c - blur) * half(0.4) * s, half3(0.0), half3(1.0));
            c = mix(c, vivid(c), s);
            c = sCurve(c, half(0.25) * s);
            return finish(c, src.a);
        }
    """

    internal const val VIVID_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            return finish(vivid(src.rgb), src.a);
        }
    """

    internal const val MORE_CONTRAST_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            return finish(sCurve(src.rgb, half(0.55)), src.a);
        }
    """

    internal const val SHARPEN_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            half3 c = src.rgb;
            half3 blur = (
                content.eval(coord + float2(1.0, 0.0)).rgb +
                content.eval(coord - float2(1.0, 0.0)).rgb +
                content.eval(coord + float2(0.0, 1.0)).rgb +
                content.eval(coord - float2(0.0, 1.0)).rgb
            ) * half(0.25);
            c = clamp(c + (c - blur) * half(0.7), half3(0.0), half3(1.0));
            return finish(c, src.a);
        }
    """

    internal const val BRIGHTEN_DARK_AGSL = """
        $AGSL_COMMON
        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            half3 c = max(src.rgb, half3(0.0));
            float l = max(float(luma(c)), 0.001);
            float brightened = mix(pow(l, 0.6), l, smoothstep(0.2, 0.7, l));
            float brightest = max(float(c.r), max(float(c.g), float(c.b)));
            float gain = min(min(brightened / l, 1.0 / max(brightest, 0.001)), 4.0);
            c = clamp(c * half(gain), half3(0.0), half3(1.0));
            return finish(c, src.a);
        }
    """
}

/**
 * Caches compiled AGSL [RuntimeShader] objects across slider drags and preset switches
 * so tuning remains buttery smooth at 60fps with zero shader recompilation spikes.
 */
class VideoPictureRenderEffectCache {
    private val shaderCache = HashMap<String, RuntimeShader>()
    private val failedTemplates = HashSet<String>()

    fun buildRenderEffect(config: VideoPictureConfig): RenderEffect? {
        val c = config.clamped()
        if (c.isNeutral) return null

        if (VideoPictureEffects.usesRuntimeShader(c.preset) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val (key, source, strength) = when (c.preset) {
                VideoPicturePreset.ENHANCE_LOW -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 0.33f)
                VideoPicturePreset.ENHANCE_MEDIUM -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 0.67f)
                VideoPicturePreset.ENHANCE_HIGH -> Triple("enhance", VideoPictureEffects.ENHANCE_AGSL, 1.0f)
                VideoPicturePreset.VIVID_COLORS -> Triple("vivid", VideoPictureEffects.VIVID_AGSL, null)
                VideoPicturePreset.MORE_CONTRAST -> Triple("contrast", VideoPictureEffects.MORE_CONTRAST_AGSL, null)
                VideoPicturePreset.SHARPEN -> Triple("sharpen", VideoPictureEffects.SHARPEN_AGSL, null)
                VideoPicturePreset.BRIGHTEN_DARK_SCENES -> Triple("brighten_dark", VideoPictureEffects.BRIGHTEN_DARK_AGSL, null)
                else -> Triple("", "", null)
            }
            if (key.isNotEmpty() && key !in failedTemplates) {
                val effect = runCatching {
                    val shader = shaderCache.getOrPut(key) { RuntimeShader(source) }
                    shader.setFloatUniform("uBrightness", c.brightness)
                    shader.setFloatUniform("uContrast", c.contrast)
                    shader.setFloatUniform("uSaturation", c.saturation)
                    if (strength != null) {
                        shader.setFloatUniform("uStrength", strength)
                    }
                    RenderEffect.createRuntimeShaderEffect(shader, "content")
                }.getOrNull()
                if (effect != null) return effect
                failedTemplates += key
            }
        }

        // Fixed-function ColorMatrix fallback / fast path for linear presets
        val mat = ColorMatrix(VideoPictureEffects.buildCombinedColorMatrix(c))
        return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(mat))
    }
}
