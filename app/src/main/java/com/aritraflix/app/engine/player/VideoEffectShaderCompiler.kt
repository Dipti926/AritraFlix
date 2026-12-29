package com.aritraflix.app.engine.player

import android.opengl.GLES30
import com.aritraflix.app.domain.model.VideoPicturePreset

/**
 * Modular GLSL ES 3.0 shader compiler for AritraFlix's live video effect engine.
 *
 * Exposes Morphe-compatible uniforms and helper functions so built-in presets and user-defined
 * `vec3 customEffect(vec2 uv)` shaders run natively on `samplerExternalOES` video frames without
 * touching subtitles or reloading LibVLC.
 */
object VideoEffectShaderCompiler {

    const val AI_PROMPT_TEMPLATE = """Write a custom GLSL ES 3.0 video effect function for AritraFlix using this exact signature:

vec3 customEffect(vec2 uv) {
    // Return final RGB color in range [0.0, 1.0]
}

Available uniforms:
- uTex (samplerExternalOES): raw video frame texture
- uResolution (vec2): viewport width & height in pixels
- uTexelSize (vec2): 1.0 / uResolution
- uTime (float): elapsed playback effect time in seconds
- uIntensity (float): effect strength from 0.0 to 1.0
- uIsHdr (float): 1.0 when HDR content is detected, 0.0 otherwise

Available helper functions:
- vec3 pick(vec2 uv) — samples uTex clamped to [0.0, 1.0]
- float luma(vec3 c) — BT.709 perceptual luminance
- vec2 centered(vec2 uv) — maps [0,1] to [-1,1]
- vec2 uncentered(vec2 p) — maps [-1,1] to [0,1]
- vec2 rotate(vec2 p, float a) — rotates 2D coordinates by radians
- vec3 applyVibrance(vec3 c, float amount) — skin-tone-safe vibrance with HDR guard
- vec3 applyFilmicContrast(vec3 c, float contrast, float blackToe) — smooth S-curve with OLED toe
- vec3 applyCAS(vec2 uv, float sharpness) — 5-tap FidelityFX-style contrast adaptive sharpening

Output ONLY the `vec3 customEffect(vec2 uv) { ... }` function without #version or main()."""

    const val DEFAULT_CUSTOM_EFFECT_BODY = """vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.25);
    c = applyVibrance(c, 0.18);
    return applyFilmicContrast(c, 1.08, 0.008);
}"""

    const val VERTEX_SHADER_ES3 = """#version 300 es
precision highp float;
layout(location = 0) in vec4 aPosition;
layout(location = 1) in vec4 aTexCoord;

uniform mat4 uStMatrix;
uniform float uScaleX;
uniform float uScaleY;

out vec2 vTexCoord;

void main() {
    gl_Position = vec4(aPosition.x * uScaleX, aPosition.y * uScaleY, 0.0, 1.0);
    vTexCoord = (uStMatrix * aTexCoord).xy;
}
"""

    private const val FRAGMENT_HEADER_ES3 = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;

in vec2 vTexCoord;
out vec4 fragColor;

uniform samplerExternalOES uTex;
uniform vec2 uResolution;
uniform vec2 uTexelSize;
uniform float uTime;
uniform float uIntensity;
uniform float uIsHdr;
uniform float uApplyToneMap;
uniform float uBypass;
uniform float uBrightness;
uniform float uContrast;
uniform float uSaturation;

vec3 pick(vec2 uv) {
    return texture(uTex, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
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
    return (uIsHdr > 0.5) ? 0.60 : 1.0;
}

vec3 applyVibrance(vec3 c, float amount) {
    float eff = amount * hdrGuardScale();
    float mx = max(c.r, max(c.g, c.b));
    float mn = min(c.r, min(c.g, c.b));
    float sat = mx - mn;
    // Skin-tone protection: soften boost around warm orange/red hues
    float skinMask = smoothstep(0.02, 0.18, c.r - c.g) * smoothstep(0.02, 0.20, c.g - c.b);
    float amt = eff * (1.0 - clamp(sat, 0.0, 1.0)) * (1.0 - 0.55 * skinMask);
    float y = luma(c);
    return clamp(mix(vec3(y), c, 1.0 + amt), 0.0, 1.0);
}

vec3 applyFilmicContrast(vec3 c, float contrast, float blackToe) {
    float toe = max(blackToe, 0.0);
    vec3 x = clamp((c - toe) / max(1.0 - toe, 0.001), 0.0, 1.0);
    float effContrast = 1.0 + (contrast - 1.0) * hdrGuardScale();
    vec3 sCurve = x * x * (3.0 - 2.0 * x);
    vec3 curved = mix(x, sCurve, clamp((effContrast - 1.0) * 1.4, 0.0, 0.85));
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
    float weight = -sqrt(amp) * mix(0.08, 0.24, s);

    vec3 outCol = (c + (n + so + e + w) * weight) / max(1.0 + 4.0 * weight, 0.001);
    return clamp(outCol, 0.0, 1.0);
}

vec3 applyAcesToneMap(vec3 c) {
    // Approximate sRGB/PQ input into linear light, ACES filmic curve with 0.008 OLED toe
    vec3 x = max(c - vec3(0.008), vec3(0.0)) / 0.992;
    vec3 lin = pow(x, vec3(2.2));
    const float a = 2.51;
    const float b = 0.03;
    const float d = 2.43;
    const float e = 0.59;
    const float f = 0.14;
    vec3 mapped = clamp((lin * (a * lin + b)) / (lin * (d * lin + e) + f), 0.0, 1.0);
    return clamp(pow(mapped, vec3(1.0 / 2.2)), 0.0, 1.0);
}

vec3 applyPictureSliders(vec3 c) {
    float y = luma(c);
    vec3 sat = mix(vec3(y), c, uSaturation);
    vec3 con = (sat - 0.5) * uContrast + 0.5;
    return clamp(con * uBrightness, 0.0, 1.0);
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
"""

    private const val FRAGMENT_MAIN_ES3 = """
void main() {
    vec2 uv = vTexCoord;
    vec3 base = pick(uv);
    if (uBypass > 0.5) {
        fragColor = vec4(base, 1.0);
        return;
    }

    vec3 working = base;
    if (uApplyToneMap > 0.5) {
        working = applyAcesToneMap(working);
    }

    vec3 effected = customEffect(uv);
    if (uApplyToneMap > 0.5) {
        effected = mix(working, applyAcesToneMap(effected), 0.85);
    }

    vec3 mixed = mix(working, effected, clamp(uIntensity, 0.0, 1.0));
    mixed = applyPictureSliders(mixed);
    fragColor = vec4(clamp(mixed, 0.0, 1.0), 1.0);
}
"""

    fun buildPresetBody(preset: VideoPicturePreset): String = when (preset) {
        VideoPicturePreset.OFF -> """
vec3 customEffect(vec2 uv) {
    return pick(uv);
}"""
        VideoPicturePreset.CINEMA_HDR_PUNCH -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.20);
    c = applyVibrance(c, 0.12);
    return applyFilmicContrast(c, 1.12, 0.008);
}"""
        VideoPicturePreset.ENHANCE_LOW -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.22);
    c = applyVibrance(c, 0.10);
    return applyFilmicContrast(c, 1.06, 0.004);
}"""
        VideoPicturePreset.ENHANCE_MEDIUM -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.40);
    c = applyVibrance(c, 0.18);
    return applyFilmicContrast(c, 1.12, 0.008);
}"""
        VideoPicturePreset.ENHANCE_HIGH -> """
vec3 customEffect(vec2 uv) {
    vec3 c = applyCAS(uv, 0.60);
    c = applyVibrance(c, 0.25);
    return applyFilmicContrast(c, 1.18, 0.014);
}"""
        VideoPicturePreset.VIVID_COLORS -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    c = applyVibrance(c, 0.38);
    float y = luma(c);
    float satBoost = 1.0 + 0.12 * hdrGuardScale();
    c = mix(vec3(y), c, satBoost);
    return applyFilmicContrast(c, 1.08, 0.008);
}"""
        VideoPicturePreset.MORE_CONTRAST -> """
vec3 customEffect(vec2 uv) {
    return applyFilmicContrast(pick(uv), 1.24, 0.03);
}"""
        VideoPicturePreset.SHARPEN -> """
vec3 customEffect(vec2 uv) {
    return applyCAS(uv, 0.65);
}"""
        VideoPicturePreset.BRIGHTEN_DARK_SCENES -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    float y = luma(c);
    float shadowMask = pow(clamp(1.0 - y, 0.0, 1.0), 1.6);
    vec3 lifted = pow(max(c, vec3(0.0)), vec3(0.68));
    return clamp(mix(c, lifted, shadowMask * 0.72), 0.0, 1.0);
}"""
        VideoPicturePreset.WARM_COLORS -> """
vec3 customEffect(vec2 uv) {
    vec3 c = pick(uv);
    return clamp(c * vec3(1.0, 0.87, 0.68), 0.0, 1.0);
}"""
        VideoPicturePreset.BLACK_AND_WHITE -> """
vec3 customEffect(vec2 uv) {
    float y = luma(pick(uv));
    return applyFilmicContrast(vec3(y), 1.14, 0.012);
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
    float y = clamp(pow(luma(c), 0.72) * 1.35, 0.0, 1.0);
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

    fun buildFragmentShader(preset: VideoPicturePreset, customBody: String? = null): String {
        val body = if (preset == VideoPicturePreset.CUSTOM && !customBody.isNullOrBlank()) {
            customBody.trim()
        } else {
            buildPresetBody(preset)
        }
        return "$FRAGMENT_HEADER_ES3\n$body\n$FRAGMENT_MAIN_ES3"
    }

    /**
     * Lightweight JVM-testable validator for custom user shaders before saving or compiling.
     */
    fun validateCustomShaderSyntax(glslBody: String): Result<Unit> {
        val trimmed = glslBody.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Shader body cannot be empty."))
        }
        if (trimmed.contains("#version")) {
            return Result.failure(IllegalArgumentException("Omit #version; AritraFlix adds the ES 3.0 header automatically."))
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

    /**
     * Compiles and links an ES 3.0 GL program on the active EGL thread.
     * Never throws; returns exact `glGetShaderInfoLog` / `glGetProgramInfoLog` on failure.
     */
    fun compileProgram(fragmentSource: String): Result<Int> {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER_ES3)
            .getOrElse { return Result.failure(it) }
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
            .getOrElse {
                GLES30.glDeleteShader(vs)
                return Result.failure(it)
            }
        val program = GLES30.glCreateProgram()
        if (program == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            return Result.failure(IllegalStateException("glCreateProgram returned 0"))
        }
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program).orEmpty().trim()
            GLES30.glDeleteProgram(program)
            return Result.failure(IllegalStateException("Program link failed: $log"))
        }
        return Result.success(program)
    }

    private fun compileShader(type: Int, source: String): Result<Int> {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            return Result.failure(IllegalStateException("glCreateShader failed for type $type"))
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader).orEmpty().trim()
            GLES30.glDeleteShader(shader)
            val label = if (type == GLES30.GL_VERTEX_SHADER) "Vertex" else "Fragment"
            return Result.failure(IllegalStateException("$label shader compile error: $log"))
        }
        return Result.success(shader)
    }
}
