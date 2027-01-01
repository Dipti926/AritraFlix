package com.aritraflix.app.engine.player

import com.aritraflix.app.domain.model.VideoPicturePreset
import java.util.Locale

/**
 * Generates native `mpv` / `libplacebo` user hook shaders (`//!HOOK MAIN` + `//!BIND HOOKED`).
 *
 * Hooks execute on `MAIN` (before subtitles / `MAINPRESUB`), so effects such as sharpening,
 * filmic contrast, vibrance, color-blind assist, and horizontal mirror never distort or tint
 * subtitles or player UI overlays.
 */
object MpvShaderGenerator {

    const val AI_PROMPT_TEMPLATE = """Write a custom mpv/libplacebo GLSL video effect function for AritraFlix using this exact signature:

vec3 customEffect(vec2 uv) {
    // Return final RGB color in range [0.0, 1.0]
}

Available values (automatically injected by AritraFlix into the mpv //!HOOK MAIN shader):
- uResolution (vec2): video texture width & height in pixels (HOOKED_size)
- uTexelSize (vec2): 1.0 / uResolution (HOOKED_pt)
- uTime (float): elapsed frame time in seconds
- uIntensity (float): effect strength from 0.0 to 1.0
- uIsHdr (float): 1.0 when HDR content is detected, 0.0 otherwise

Available helper functions:
- vec3 pick(vec2 uv) — samples the mpv HOOKED video frame clamped to [0.0, 1.0]
- float luma(vec3 c) — BT.709 perceptual luminance
- vec2 centered(vec2 uv) — maps [0,1] to [-1,1]
- vec2 uncentered(vec2 p) — maps [-1,1] to [0,1]
- vec2 rotate(vec2 p, float a) — rotates 2D coordinates by radians
- vec3 applyVibrance(vec3 c, float amount) — skin-tone-safe vibrance with HDR guard
- vec3 applyFilmicContrast(vec3 c, float contrast, float blackToe) — smooth S-curve with OLED toe
- vec3 applyCAS(vec2 uv, float sharpness) — 5-tap FidelityFX-style contrast adaptive sharpening

Output ONLY the `vec3 customEffect(vec2 uv) { ... }` function without #version, //!HOOK, or main()."""

    const val DEFAULT_CUSTOM_EFFECT_BODY = """vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.25);
    c = applyVibrance(c, 0.18);
    return applyFilmicContrast(c, 1.08, 0.008);
}"""

    private const val FULL_INTENSITY = 0.9999f

    private const val HELPER_BLOCK = """
#define uResolution HOOKED_size
#define uTexelSize HOOKED_pt
#define uTime (float(frame) / 24.0)

vec3 pick(vec2 uv) {
    return HOOKED_tex(clamp(uv, vec2(0.0), vec2(1.0))).rgb;
}

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec2 centered(vec2 uv) {
    return uv * 2.0 - 1.0;
}

vec2 uncentered(vec2 p) {
    return p * 0.5 + 0.5;
}

vec2 rotate(vec2 p, float a) {
    float s = sin(a);
    float c = cos(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}

float hdrGuardScale() {
    return (uIsHdr > 0.5) ? 0.78 : 1.0;
}

vec3 applyVibrance(vec3 c, float amount) {
    float eff = amount * hdrGuardScale();
    float mx = max(c.r, max(c.g, c.b));
    float mn = min(c.r, min(c.g, c.b));
    float sat = mx - mn;
    float skinMask = smoothstep(0.02, 0.18, c.r - c.g) * smoothstep(0.02, 0.20, c.g - c.b);
    float amt = eff * (1.0 - clamp(sat, 0.0, 1.0)) * (1.0 - 0.45 * skinMask);
    float y = luma(c);
    return clamp(mix(vec3(y), c, 1.0 + amt), 0.0, 1.0);
}

vec3 applyFilmicContrast(vec3 c, float contrast, float blackToe) {
    float toe = max(blackToe, 0.0);
    vec3 x = clamp((c - toe) / max(1.0 - toe, 0.001), 0.0, 1.0);
    float effContrast = 1.0 + (contrast - 1.0) * hdrGuardScale();
    vec3 sCurve = x * x * (3.0 - 2.0 * x);
    vec3 curved = mix(x, sCurve, clamp((effContrast - 1.0) * 1.45, 0.0, 0.90));
    vec3 lin = clamp((curved - 0.5) * effContrast + 0.5, 0.0, 1.0);
    return clamp(lin, 0.0, 1.0);
}

vec3 applyCAS(vec2 uv, float sharpness) {
    float s = clamp(sharpness, 0.0, 1.0);
    vec3 c = pick(uv);
    if (s <= 0.001) return c;
    vec3 n = pick(uv + vec2(0.0, -uTexelSize.y));
    vec3 so = pick(uv + vec2(0.0, uTexelSize.y));
    vec3 e = pick(uv + vec2(uTexelSize.x, 0.0));
    vec3 w = pick(uv + vec2(-uTexelSize.x, 0.0));

    float mn = min(luma(c), min(min(luma(n), luma(so)), min(luma(e), luma(w))));
    float mx = max(luma(c), max(max(luma(n), luma(so)), max(luma(e), luma(w))));
    float amp = clamp(min(mn, 1.0 - mx) / max(mx, 0.001), 0.0, 1.0);
    float weight = -sqrt(amp) * mix(0.14, 0.36, s);

    vec3 outCol = (c + (n + so + e + w) * weight) / max(1.0 + 4.0 * weight, 0.001);
    return clamp(outCol, 0.0, 1.0);
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
"""

    fun buildPresetBody(preset: VideoPicturePreset): String = when (preset) {
        VideoPicturePreset.OFF -> """
vec3 customEffect(vec2 uv) {
    return pick(uv);
}"""
        VideoPicturePreset.CINEMA_HDR_PUNCH -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.42);
    c = applyVibrance(c, 0.36);
    float y = luma(c);
    c = mix(vec3(y), c, 1.0 + 0.16 * hdrGuardScale());
    return applyFilmicContrast(c, 1.24, 0.022);
}"""
        VideoPicturePreset.ENHANCE_LOW -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.32);
    c = applyVibrance(c, 0.24);
    return applyFilmicContrast(c, 1.12, 0.010);
}"""
        VideoPicturePreset.ENHANCE_MEDIUM -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.56);
    c = applyVibrance(c, 0.38);
    float y = luma(c);
    c = mix(vec3(y), c, 1.0 + 0.12 * hdrGuardScale());
    return applyFilmicContrast(c, 1.22, 0.018);
}"""
        VideoPicturePreset.ENHANCE_HIGH -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.82);
    c = applyVibrance(c, 0.52);
    float y = luma(c);
    c = mix(vec3(y), c, 1.0 + 0.20 * hdrGuardScale());
    return applyFilmicContrast(c, 1.32, 0.028);
}"""
        VideoPicturePreset.VIVID_COLORS -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    c = applyVibrance(c, 0.65);
    float y = luma(c);
    float satBoost = 1.0 + 0.30 * hdrGuardScale();
    c = mix(vec3(y), c, satBoost);
    return applyFilmicContrast(c, 1.14, 0.014);
}"""
        VideoPicturePreset.MORE_CONTRAST -> """
vec3 customEffect(vec2 uv) {
    return applyFilmicContrast(pick(uv), 1.40, 0.045);
}"""
        VideoPicturePreset.SHARPEN -> """
vec3 customEffect(vec2 uv) {
    return applyCAS(uv, 0.90);
}"""
        VideoPicturePreset.BRIGHTEN_DARK_SCENES -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    float y = luma(c);
    float shadowMask = pow(clamp(1.0 - y, 0.0, 1.0), 1.35);
    vec3 lifted = pow(max(c, vec3(0.0001)), vec3(0.55));
    return clamp(mix(c, lifted, shadowMask * 0.90), 0.0, 1.0);
}"""
        VideoPicturePreset.WARM_COLORS -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    return clamp(c * vec3(1.05, 0.86, 0.60), 0.0, 1.0);
}"""
        VideoPicturePreset.BLACK_AND_WHITE -> """
vec3 customEffect(vec2 uv) {
    float y = luma(pick(uv));
    return applyFilmicContrast(vec3(y), 1.24, 0.020);
}"""
        VideoPicturePreset.HORIZONTAL_MIRROR -> """
vec3 customEffect(vec2 uv) {
    return pick(vec2(1.0 - uv.x, uv.y));
}"""
        VideoPicturePreset.COLOR_BLIND_DEUTERANOPIA -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    mat3 sim = mat3(
        0.367322, 0.280085, -0.011820,
        0.860646, 0.672501,  0.042940,
       -0.227968, 0.047413,  0.968881
    );
    vec3 err = c - (sim * c);
    vec3 fix = vec3(0.0, err.r * 0.7 + err.g, err.r * 0.7 + err.b);
    return clamp(c + fix, 0.0, 1.0);
}"""
        VideoPicturePreset.COLOR_BLIND_PROTANOPIA -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    mat3 sim = mat3(
        0.152286, 0.114503, -0.003882,
        1.052583, 0.786281, -0.048116,
       -0.204868, 0.099216,  1.051998
    );
    vec3 err = c - (sim * c);
    vec3 fix = vec3(0.0, err.r * 0.7 + err.g, err.r * 0.7 + err.b);
    return clamp(c + fix, 0.0, 1.0);
}"""
        VideoPicturePreset.COLOR_BLIND_TRITANOPIA -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    mat3 sim = mat3(
        1.255528, -0.078411, 0.004733,
       -0.076749,  0.930809, 0.691367,
       -0.178779,  0.147602, 0.303900
    );
    vec3 err = c - (sim * c);
    vec3 fix = vec3(err.r + err.b * 0.7, err.g + err.b * 0.7, 0.0);
    return clamp(c + fix, 0.0, 1.0);
}"""
        VideoPicturePreset.OLD_FILM -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    float y = luma(c);
    vec3 sepia = vec3(y * 1.12, y * 0.94, y * 0.70);
    float grain = (hash21(uv * uResolution + fract(uTime * 17.3)) - 0.5) * 0.09;
    float flicker = 0.95 + 0.05 * sin(uTime * 23.0 + sin(uTime * 9.0));
    float vig = 1.0 - smoothstep(0.55, 1.25, length(centered(uv)));
    return clamp((sepia + grain) * flicker * mix(0.55, 1.0, vig), 0.0, 1.0);
}"""
        VideoPicturePreset.VHS_TAPE -> """
vec3 customEffect(vec2 uv) {
    float wave = sin(uv.y * 180.0 + uTime * 10.0) * 0.0008;
    float jitter = (hash21(vec2(floor(uv.y * 240.0), floor(uTime * 24.0))) - 0.5) * 0.003;
    vec2 p = vec2(uv.x + wave + jitter, uv.y);
    float r = pick(p + vec2(uTexelSize.x * 2.5, 0.0)).r;
    float g = pick(p).g;
    float b = pick(p - vec2(uTexelSize.x * 2.5, 0.0)).b;
    float scan = 0.94 + 0.06 * sin(uv.y * uResolution.y * 1.5);
    return clamp(vec3(r, g, b) * scan, 0.0, 1.0);
}"""
        VideoPicturePreset.CRT_TV -> """
vec3 customEffect(vec2 uv) {
    vec2 p = centered(uv);
    p *= 1.0 + 0.04 * dot(p, p);
    vec2 cuv = uncentered(p);
    if (cuv.x < 0.0 || cuv.x > 1.0 || cuv.y < 0.0 || cuv.y > 1.0) return vec3(0.0);
    vec3 c = pick(cuv);
    float scan = 0.88 + 0.12 * sin(cuv.y * uResolution.y * 2.1);
    float vig = 1.0 - smoothstep(0.75, 1.4, length(p));
    return clamp(c * scan * mix(0.6, 1.0, vig), 0.0, 1.0);
}"""
        VideoPicturePreset.NIGHT_VISION -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    float y = clamp(pow(max(luma(c), 0.0001), 0.72) * 1.35, 0.0, 1.0);
    float grain = (hash21(uv * uResolution + uTime * 31.0) - 0.5) * 0.12;
    float vig = 1.0 - smoothstep(0.65, 1.35, length(centered(uv)));
    return clamp(vec3(y * 0.22, y * 1.0, y * 0.30) * (1.0 + grain) * mix(0.45, 1.0, vig), 0.0, 1.0);
}"""
        VideoPicturePreset.THERMAL_CAMERA -> """
vec3 customEffect(vec2 uv) {
    float t = clamp(luma(pick(uv)), 0.0, 1.0);
    vec3 cold = vec3(0.05, 0.02, 0.35);
    vec3 mid1 = vec3(0.55, 0.05, 0.55);
    vec3 mid2 = vec3(0.95, 0.25, 0.05);
    vec3 hot = vec3(1.0, 0.96, 0.45);
    if (t < 0.33) return mix(cold, mid1, t / 0.33);
    if (t < 0.66) return mix(mid1, mid2, (t - 0.33) / 0.33);
    return mix(mid2, hot, (t - 0.66) / 0.34);
}"""
        VideoPicturePreset.CUSTOM -> DEFAULT_CUSTOM_EFFECT_BODY
    }

    /**
     * Returns an mpv/libplacebo user shader script (`//!HOOK MAIN`), or `null` when the effect
     * is `OFF` (or a blank custom shader) so `glsl-shaders` can be cleared for zero GPU cost.
     */
    fun buildMpvHookShader(
        preset: VideoPicturePreset,
        intensity: Float = 1.0f,
        isHdr: Boolean = false,
        customBody: String? = null
    ): String? {
        if (preset == VideoPicturePreset.OFF) return null
        val body = if (preset == VideoPicturePreset.CUSTOM) {
            customBody?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        } else {
            buildPresetBody(preset)
        }
        val clampedIntensity = String.format(Locale.US, "%.4f", intensity.coerceIn(0f, 1f))
        val hdrFlag = if (isHdr) "1.0" else "0.0"

        return buildString {
            appendLine("//!HOOK MAIN")
            appendLine("//!BIND HOOKED")
            appendLine("//!DESC AritraFlix ${preset.label}")
            appendLine()
            appendLine("const float uIntensity = $clampedIntensity;")
            appendLine("const float uIsHdr = $hdrFlag;")
            appendLine(HELPER_BLOCK.trimIndent())
            appendLine()
            appendLine(body.trim())
            appendLine()
            appendLine("vec4 hook() {")
            appendLine("    vec2 uv = HOOKED_pos;")
            appendLine("    vec3 eff = customEffect(uv);")
            if (intensity >= FULL_INTENSITY) {
                // Full strength never shows the original pixel, so skip its extra texture fetch.
                appendLine("    return vec4(clamp(eff, 0.0, 1.0), 1.0);")
            } else {
                appendLine("    return vec4(clamp(mix(pick(uv), eff, uIntensity), 0.0, 1.0), 1.0);")
            }
            appendLine("}")
        }
    }

    /**
     * Lightweight JVM-testable validator for custom user shaders before saving or activating.
     */
    fun validateCustomShaderSyntax(glslBody: String): Result<Unit> {
        val trimmed = glslBody.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Shader body cannot be empty."))
        }
        if (trimmed.contains("#version")) {
            return Result.failure(IllegalArgumentException("Omit #version; AritraFlix wraps the shader in //!HOOK MAIN automatically."))
        }
        if (trimmed.contains("//!HOOK")) {
            return Result.failure(IllegalArgumentException("Omit //!HOOK directives; define only vec3 customEffect(vec2 uv)."))
        }
        if (Regex("""\bvoid\s+main\s*\(""").containsMatchIn(trimmed)) {
            return Result.failure(IllegalArgumentException("Omit void main(); define only vec3 customEffect(vec2 uv)."))
        }
        if (!Regex("""\bvec3\s+customEffect\s*\(\s*vec2\s+\w+\s*\)""").containsMatchIn(trimmed)) {
            return Result.failure(IllegalArgumentException("Shader must define: vec3 customEffect(vec2 uv) { ... }"))
        }
        var braceDepth = 0
        var parenDepth = 0
        for (ch in trimmed) {
            when (ch) {
                '{' -> braceDepth++
                '}' -> {
                    braceDepth--
                    if (braceDepth < 0) return Result.failure(IllegalArgumentException("Unmatched closing brace '}'."))
                }
                '(' -> parenDepth++
                ')' -> {
                    parenDepth--
                    if (parenDepth < 0) return Result.failure(IllegalArgumentException("Unmatched closing parenthesis ')'."))
                }
            }
        }
        if (braceDepth != 0) return Result.failure(IllegalArgumentException("Unbalanced curly braces '{' / '}'."))
        if (parenDepth != 0) return Result.failure(IllegalArgumentException("Unbalanced parentheses '(' / ')'."))
        if (!trimmed.contains("return")) {
            return Result.failure(IllegalArgumentException("customEffect must return a vec3 RGB color."))
        }
        return Result.success(Unit)
    }

    fun detectsTimeUsage(glslBody: String): Boolean =
        Regex("""\buTime\b""").containsMatchIn(glslBody)
}
