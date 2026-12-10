package com.tsuki.wallflow.wallpaper

import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.data.WallpaperEntity
import com.tsuki.wallflow.data.WallpaperType

/**
 * Built-in procedural wallpapers rendered with OpenGL ES fragment shaders.
 * They are original, generated at runtime, so there are no bundled assets and
 * nothing fake in the catalog: each one really renders.
 */
data class ShaderPreset(
    val id: String,
    val title: String,
    val category: String,
    val tags: List<String>,
    val type: WallpaperType,
    val fragment: String
)

object ShaderCatalog {

    private const val COMMON_HEADER = """
precision highp float;
uniform vec2 uResolution;
uniform float uTime;
uniform vec2 uTouch;
uniform vec2 uGyro;
uniform vec3 uPaletteA;
uniform vec3 uPaletteB;
uniform vec3 uBg;
uniform float uDensity;
uniform float uIntensity;
uniform float uGlow;
uniform float uParticles;
"""

    private const val PLASMA = """
void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * uResolution) / uResolution.y;
    uv += (uTouch - 0.5) * 0.12 + uGyro * 0.06;
    float t = uTime * 0.35;
    float v = sin(uv.x * 3.0 + t) + sin(uv.y * 4.0 - t * 1.3)
            + sin((uv.x + uv.y) * 5.0 + t * 0.7)
            + sin(length(uv * 2.5) * 6.0 - t * 1.7);
    v = v * 0.25 * uIntensity;
    float m = 0.5 + 0.5 * sin(v * 6.2831 + t);
    vec3 col = mix(uPaletteA, uPaletteB, m);
    col += uGlow * 0.25 * pow(max(0.0, 1.0 - length(uv) * 0.9), 3.0) * uPaletteB;
    col = mix(uBg, col, clamp(0.25 + m * 0.9, 0.0, 1.0));
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val STARFIELD = """
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.y;
    uv += (uTouch - 0.5) * 0.05 + uGyro * 0.03;
    vec3 col = uBg;
    float t = uTime * 0.08 * uIntensity;
    for (int i = 0; i < 3; i++) {
        float scale = 3.0 + float(i) * 4.0;
        vec2 p = uv * scale + vec2(t * (1.0 + float(i) * 0.4), 0.0);
        vec2 id = floor(p);
        vec2 gv = fract(p) - 0.5;
        float h = hash(id + float(i) * 17.0);
        if (h > 0.90) {
            float d = length(gv);
            float star = smoothstep(0.18, 0.0, d) * (0.5 + 0.5 * sin(uTime * 2.0 + h * 30.0));
            col += mix(uPaletteA, uPaletteB, h) * star * (1.2 - float(i) * 0.25) * uGlow;
        }
    }
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val AURORA = """
void main() {
    vec2 uv = gl_FragCoord.xy / uResolution;
    vec2 p = uv - 0.5;
    p += (uTouch - 0.5) * 0.08 + uGyro * 0.05;
    float t = uTime * 0.2 * uIntensity;
    float band = 0.0;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float y = 0.55 + 0.12 * sin(p.x * (2.0 + fi) + t + fi * 1.7);
        band += smoothstep(0.16, 0.0, abs(p.y - y)) * (0.6 - fi * 0.15);
    }
    vec3 col = uBg + band * mix(uPaletteA, uPaletteB, uv.y) * uGlow;
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val NEBULA = """
float hash(vec2 p) { return fract(sin(dot(p, vec2(41.3, 289.1))) * 24634.6345); }
float noise(vec2 p) {
    vec2 i = floor(p); vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}
void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.y;
    uv += (uTouch - 0.5) * 0.1 + uGyro * 0.05;
    float t = uTime * 0.05 * uIntensity;
    float n = 0.0, amp = 0.5, freq = 2.0;
    for (int i = 0; i < 5; i++) {
        n += amp * noise(uv * freq + vec2(t * freq, -t * freq * 0.6));
        amp *= 0.5; freq *= 2.0;
    }
    n = pow(n, 1.4) * uDensity;
    vec3 col = mix(uBg, mix(uPaletteA, uPaletteB, n), clamp(n * 1.6, 0.0, 1.0));
    col += uGlow * 0.2 * pow(n, 3.0);
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val WAVES = """
void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.y;
    uv += (uTouch - 0.5) * 0.06 + uGyro * 0.04;
    float t = uTime * 0.4 * uIntensity;
    float acc = 0.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i) + 1.0;
        acc += sin(uv.x * fi * 2.2 + t * fi * 0.6) * 0.5 + 0.5;
        acc += sin(uv.y * fi * 1.7 - t * fi * 0.4) * 0.5 + 0.5;
    }
    acc /= 10.0;
    vec3 col = mix(uBg, mix(uPaletteA, uPaletteB, acc), acc * 1.4);
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val AMOLED_PARTICLES = """
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.y;
    uv += (uTouch - 0.5) * 0.09 + uGyro * 0.06;
    vec3 col = uBg;
    float count = floor(18.0 * uDensity * max(uParticles, 0.0));
    for (float i = 0.0; i < 60.0; i++) {
        if (i >= count) break;
        float seed = hash(vec2(i, 7.0));
        vec2 pos = vec2(hash(vec2(i, 1.0)), fract(hash(vec2(i, 3.0)) - uTime * 0.03 * (0.4 + seed)));
        pos.y = fract(pos.y + 0.0001);
        float d = length((uv - pos) * vec2(1.0, 1.4));
        float glow = smoothstep(0.035, 0.0, d) * (0.5 + 0.5 * sin(uTime * 1.5 + seed * 20.0));
        col += mix(uPaletteA, uPaletteB, seed) * glow * uGlow;
    }
    gl_FragColor = vec4(col, 1.0);
}
"""

    private const val GRID_GLOW = """
void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * uResolution) / uResolution.y;
    uv += (uTouch - 0.5) * 0.1 + uGyro * 0.05;
    float t = uTime * 0.25 * uIntensity;
    vec2 g = abs(fract(uv * (6.0 + uDensity * 6.0) + vec2(t, -t * 0.5)) - 0.5);
    float line = smoothstep(0.48, 0.5, max(g.x, g.y));
    vec3 col = uBg + line * mix(uPaletteA, uPaletteB, 0.5 + 0.5 * sin(t)) * uGlow;
    col += uGlow * 0.12 * pow(max(0.0, 1.0 - length(uv)), 4.0);
    gl_FragColor = vec4(col, 1.0);
}
"""

    val presets: List<ShaderPreset> = listOf(
        ShaderPreset("plasma", "Plasma Flow", "Abstract", listOf("abstract", "colorful", "smooth"), WallpaperType.SHADER, COMMON_HEADER + PLASMA),
        ShaderPreset("starfield", "Deep Starfield", "Space", listOf("space", "stars", "night"), WallpaperType.SHADER, COMMON_HEADER + STARFIELD),
        ShaderPreset("aurora", "Aurora Veil", "Nature", listOf("nature", "aurora", "night"), WallpaperType.SHADER, COMMON_HEADER + AURORA),
        ShaderPreset("nebula", "Nebula Drift", "Space", listOf("space", "nebula", "clouds"), WallpaperType.SHADER, COMMON_HEADER + NEBULA),
        ShaderPreset("waves", "Silk Waves", "Minimalist", listOf("minimal", "waves", "calm"), WallpaperType.SHADER, COMMON_HEADER + WAVES),
        ShaderPreset("amoled", "AMOLED Dust", "AMOLED", listOf("amoled", "particles", "dark"), WallpaperType.INTERACTIVE, COMMON_HEADER + AMOLED_PARTICLES),
        ShaderPreset("grid", "Neon Grid", "Gaming", listOf("gaming", "neon", "retro"), WallpaperType.INTERACTIVE, COMMON_HEADER + GRID_GLOW)
    )

    fun byId(id: String?): ShaderPreset? = presets.firstOrNull { it.id == id }

    fun seedEntities(): List<WallpaperEntity> = presets.map { p ->
        WallpaperEntity(
            title = p.title,
            type = p.type.name,
            filePath = null,
            shaderId = p.id,
            mime = "application/x-wallflow-shader",
            width = 0, height = 0, durationMs = 0L, frameRate = 0f,
            codec = null, sizeBytes = 0L, category = p.category,
            tags = p.tags.joinToString(","), builtIn = true,
            configJson = WallpaperConfig(
                palette = presets.indexOf(p),
                background = if (p.category == "AMOLED") 0xFF000000.toInt() else 0xFF05060A.toInt()
            ).toJson()
        )
    }
}
