package com.daykit.feature.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * GPU AGSL RuntimeShaders + Canvas fallbacks for 3 optical, kinetic & atmospheric wallpapers:
 *  - Fluted Prism (Lenticular Reeded Glass & Prismatic Dispersion)
 *  - Chladni Plate (Acoustic Standing-Wave Nodal Geometry)
 *  - Rain Glass (Atmospheric Raindrop Windowpane & Live Weather Bokeh)
 */
internal object OpticalArchitecturalWallpapers {

    // =========================================================================
    // 1. FLUTED PRISM — Lenticular Reeded Architectural Glass & Dispersion
    // =========================================================================

    const val FLUTED_PRISM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uPageOffset;
uniform float uP1;
uniform float uP2;
uniform float uP3;
uniform float uP4;
uniform float uP5;
uniform float uP6;
uniform float3 uColorA;
uniform float3 uColorB;
uniform float3 uColorC;
uniform float3 uBgColor;
uniform float uIsLight;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float2 rot2(float2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return float2(p.x * c - p.y * s, p.x * s + p.y * c);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

// Luminous studio light field situated behind the fluted glass pane
float3 evalPrismBackdrop(float2 p, float t, float frost, float3 cA, float3 cB, float3 cC, float3 bg, float isLight) {
    // Sweeping diagonal light ribbon
    float2 rp = rot2(p, 0.42 + 0.08 * sin(t * 0.25));
    float ribbonWave = sin(rp.x * 2.4 + t * 0.45) * 0.18 + cos(rp.x * 1.3 - t * 0.32) * 0.12;
    float ribbonDist = abs(rp.y - ribbonWave);
    float ribbonWidth = mix(0.11, 0.30, frost);
    float ribbon = exp(-((ribbonDist * ribbonDist) / max(ribbonWidth * ribbonWidth, 0.004)));

    // Secondary counter-sweeping ribbon
    float2 rp2 = rot2(p, -0.58 + 0.06 * cos(t * 0.21));
    float wave2 = cos(rp2.x * 2.1 - t * 0.38) * 0.22;
    float dist2 = abs(rp2.y + 0.12 - wave2);
    float w2 = mix(0.14, 0.36, frost);
    float ribbon2 = exp(-((dist2 * dist2) / max(w2 * w2, 0.004)));

    // Three slowly orbiting studio light orbs
    float2 o1 = float2(0.28 * cos(t * 0.34), -0.26 + 0.22 * sin(t * 0.41));
    float2 o2 = float2(-0.30 * sin(t * 0.29 + 1.4), 0.24 + 0.20 * cos(t * 0.33));
    float2 o3 = float2(0.18 * sin(t * 0.47 + 2.7), 0.02 + 0.32 * cos(t * 0.26));

    float orbSpread = mix(0.20, 0.44, frost);
    float invOrb = 1.0 / max(orbSpread * orbSpread, 0.01);
    float g1 = exp(-dot(p - o1, p - o1) * invOrb * 0.9);
    float g2 = exp(-dot(p - o2, p - o2) * invOrb * 0.72);
    float g3 = exp(-dot(p - o3, p - o3) * invOrb * 1.25);

    if (isLight > 0.5) {
        float3 col = bg;
        col = mix(col, mix(bg, cC, 0.52), clamp(ribbon2 * 0.72 + g2 * 0.55, 0.0, 1.0));
        col = mix(col, mix(bg, cB, 0.68), clamp(ribbon * 0.78 + g1 * 0.65, 0.0, 1.0));
        col += cA * (g3 * 0.38 + ribbon * 0.22);
        return col;
    } else {
        float3 col = bg + cC * (0.20 + ribbon2 * 0.68 + g2 * 0.65);
        col += cB * (ribbon * 0.92 + g1 * 0.88);
        col += cA * (g3 * 0.95 + ribbon * ribbon * 0.65);
        return col;
    }
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    float ribCount = mix(14.0, 42.0, uP1);
    float refractDepth = mix(0.18, 1.05, uP2);
    float dispersion = uP3;
    float t = uTime * (0.14 + uP4 * 0.95);
    float frost = uP5;
    float glowAmt = mix(0.40, 1.45, uP6);

    // Home screen swipe tilts lenticular viewing angle + subtle glass slide
    float pageDelta = (uPageOffset - 0.5);
    float viewTilt = pageDelta * 0.58;

    // Cylindrical architectural reed flute coordinate (-1..1 across each vertical rib)
    float fluteCoord = uv.x * ribCount + pageDelta * 2.4;
    float local = fract(fluteCoord) * 2.0 - 1.0;

    // Cylindrical lens normal (convex vertical reed)
    float nx = sin(local * 1.44);
    float nz = sqrt(max(1.0 - nx * nx, 0.06));

    // Snell-like horizontal refraction + subtle vertical caustic curvature
    float bend = (nx / max(nz, 0.28)) * 0.052 * refractDepth;
    float vertWarp = (1.0 - nz) * 0.018 * refractDepth;
    float2 baseSample = float2(uv.x + viewTilt * 0.16, uv.y + vertWarp);

    // Chromatic dispersion: separate refractive indices for R, G, B through glass ribs
    float dispSpread = dispersion * 0.028 * refractDepth;
    float2 uvR = baseSample + float2(bend * 1.0 - dispSpread * nx, 0.0);
    float2 uvG = baseSample + float2(bend * 1.0, 0.0);
    float2 uvB = baseSample + float2(bend * 1.0 + dispSpread * nx, 0.0);

    float3 sR = evalPrismBackdrop(uvR, t, frost, uColorA, uColorB, uColorC, uBgColor, uIsLight);
    float3 sG = evalPrismBackdrop(uvG, t, frost, uColorA, uColorB, uColorC, uBgColor, uIsLight);
    float3 sB = evalPrismBackdrop(uvB, t, frost, uColorA, uColorB, uColorC, uBgColor, uIsLight);

    // Subtle frosted micro-diffusion blur inside the glass
    float3 refracted = float3(sR.r, sG.g, sB.b);
    if (frost > 0.05) {
        float2 blurOff = float2(0.014 * frost, 0.022 * frost);
        float3 b1 = evalPrismBackdrop(uvG + blurOff, t, frost, uColorA, uColorB, uColorC, uBgColor, uIsLight);
        float3 b2 = evalPrismBackdrop(uvG - blurOff, t, frost, uColorA, uColorB, uColorC, uBgColor, uIsLight);
        refracted = mix(refracted, (b1 + b2) * 0.5, frost * 0.42);
    }

    // Reed surface specular highlight, glass Fresnel & groove contact shadow
    float3 n = normalize(float3(nx, 0.0, nz));
    float3 v = normalize(float3(viewTilt * 0.45, 0.0, 1.0));
    float3 lDir = normalize(float3(-0.52 + viewTilt * 0.4, -0.35, 0.78));
    float3 hVec = normalize(lDir + v);
    float spec = pow(max(dot(n, hVec), 0.0001), mix(26.0, 8.0, frost));
    float fresnel = pow(max(1.0 - max(dot(n, v), 0.0), 0.0001), 3.0);

    // Crisp recessed flute groove shadow where adjacent reeds meet
    float seam = smoothstep(0.82, 1.0, abs(local));
    float edgeHighlight = exp(-pow(max(abs(local + 0.42 - viewTilt * 0.25), 0.0001), 2.0) * 28.0);

    float3 col = refracted;
    if (uIsLight > 0.5) {
        col = mix(col, col * 0.86, seam * 0.45);
        col += float3(1.0, 1.0, 1.0) * (spec * 0.32 + edgeHighlight * 0.16) * glowAmt;
        col = mix(col, mix(uColorA, float3(1.0, 1.0, 1.0), 0.55), fresnel * 0.18);
    } else {
        col *= (1.0 - seam * 0.36);
        col += mix(uColorA, float3(1.0, 1.0, 1.0), 0.45) * (spec * 0.42 + edgeHighlight * 0.22) * glowAmt;
        col += mix(uColorB, uColorA, 0.5) * fresnel * 0.24 * glowAmt;
    }

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawFlutedPrismFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        pageOffset: Float,
        @Suppress("UNUSED_PARAMETER") solarProgress: Float,
    ) {
        val minDim = min(w, h)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val bg = shaderRgbToColor(palette.bgColor)

        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Luminous blooms behind the flutes
        val phase = t * (0.25f + config.p4 * 0.8f) + (pageOffset - 0.5f) * 1.4f
        val r1 = (minDim * 0.72f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            w * (0.34f + 0.14f * cos(phase)),
            h * (0.36f + 0.10f * sin(phase * 0.8f)),
            r1,
            intArrayOf(shaderWithAlpha(colB, if (palette.isLight) 175 else 210), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        val r2 = (minDim * 0.64f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            w * (0.68f - 0.12f * sin(phase * 0.9f)),
            h * (0.64f + 0.08f * cos(phase * 0.7f)),
            r2,
            intArrayOf(shaderWithAlpha(colA, if (palette.isLight) 160 else 200), shaderWithAlpha(colC, 90), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        // Vertical fluted glass ribs with cylindrical highlight + groove seam
        val ribs = (12 + (config.p1 * 18f).toInt()).coerceIn(12, 30)
        val ribW = w / ribs
        val hiAlpha = (42 + config.p6 * 56f).toInt().coerceIn(30, 110)
        val seamAlpha = if (palette.isLight) 42 else 95
        for (i in 0 until ribs) {
            val x0 = i * ribW
            val x1 = x0 + ribW
            paint.shader = LinearGradient(
                x0, 0f, x1, 0f,
                intArrayOf(
                    Color.argb(seamAlpha, 0, 0, 0),
                    shaderWithAlpha(colA, hiAlpha),
                    Color.argb(if (palette.isLight) 20 else 36, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(seamAlpha, 0, 0, 0),
                ),
                floatArrayOf(0f, 0.22f, 0.42f, 0.82f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(x0, 0f, x1, h, paint)
        }
    }

    // =========================================================================
    // 2. CHLADNI RESONANCE — Acoustic Standing-Wave Sand Plate Geometry
    // =========================================================================

    const val CHLADNI_RESONANCE_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uPageOffset;
uniform float uP1;
uniform float uP2;
uniform float uP3;
uniform float uP4;
uniform float uP5;
uniform float uP6;
uniform float3 uColorA;
uniform float3 uColorB;
uniform float3 uColorC;
uniform float3 uBgColor;
uniform float uIsLight;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

// Chladni standing-wave eigenfunction for harmonic integers (m, n)
float chladniMode(float2 p, float m, float n) {
    float pi = 3.14159265;
    return cos(n * pi * p.x) * cos(m * pi * p.y) - cos(m * pi * p.x) * cos(n * pi * p.y);
}

// Smoothly interpolates through 5 iconic acoustic Chladni harmonic mode pairs
float evalChladni(float2 p, float modeParam, float tMorph) {
    float phase = fract(modeParam + tMorph * 0.045) * 5.0;
    float idx = floor(phase);
    float f = fract(phase);
    // Smooth cosine easing so harmonic patterns pause gracefully at pure resonances
    float blend = f * f * (3.0 - 2.0 * f);

    float m0 = 2.0; float n0 = 3.0;
    float m1 = 3.0; float n1 = 5.0;
    if (idx < 0.5) {
        m0 = 2.0; n0 = 3.0; m1 = 3.0; n1 = 5.0;
    } else if (idx < 1.5) {
        m0 = 3.0; n0 = 5.0; m1 = 4.0; n1 = 7.0;
    } else if (idx < 2.5) {
        m0 = 4.0; n0 = 7.0; m1 = 3.0; n1 = 7.0;
    } else if (idx < 3.5) {
        m0 = 3.0; n0 = 7.0; m1 = 5.0; n1 = 8.0;
    } else {
        m0 = 5.0; n0 = 8.0; m1 = 2.0; n1 = 3.0;
    }

    float v0 = chladniMode(p, m0, n0);
    float v1 = chladniMode(p, m1, n1);
    float primary = mix(v0, v1, blend);
    // Subtle breathing overtone
    float overtone = chladniMode(p, m0 + 1.0, n1) * (0.09 * sin(tMorph * 0.75));
    return primary + overtone;
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    float offsetY = (uP6 - 0.5) * 0.42;
    uv.y -= offsetY * (uResolution.y / minDim);

    float modeParam = uP1 + (uPageOffset - 0.5) * 0.22;
    float freqScale = mix(0.75, 1.65, uP2);
    float tMorph = uTime * (0.08 + uP3 * 0.65);
    float crispness = mix(0.55, 1.55, uP4);
    float glowAmt = mix(0.30, 1.35, uP5);

    float2 p = uv * freqScale;
    float eps = freqScale / max(minDim, 1.0);

    float v = evalChladni(p, modeParam, tMorph);
    float vx = evalChladni(p + float2(eps, 0.0), modeParam, tMorph);
    float vy = evalChladni(p + float2(0.0, eps), modeParam, tMorph);
    float gradPerPx = max(length(float2(vx - v, vy - v)), 0.0002);

    // Exact screen-pixel distance to nodal curve (|v| == 0)
    float distPx = abs(v) / gradPerPx;

    // Fine metallic sand grain shimmer concentrated tightly along quiet nodal lines
    float grain1 = hash21(floor(fragCoord * 0.65));
    float grain2 = hash21(floor(fragCoord * 0.38) + float2(17.3, 41.9));
    float sandSpread = mix(9.5, 4.2, clamp((crispness - 0.55) / 1.0, 0.0, 1.0));
    float nodalCore = exp(-pow(max(distPx / max(1.8 / crispness, 0.7), 0.0001), 1.65));
    float sandBand = exp(-distPx / sandSpread);
    float sandGrains = smoothstep(0.32, 0.94, grain1) * sandBand * 0.85
        + smoothstep(0.66, 0.98, grain2) * exp(-distPx / (sandSpread * 2.1)) * 0.55;

    // Subtle secondary acoustic harmonic ripples radiating away from nodal curves
    float rippleEcho = pow(max(0.5 + 0.5 * cos(abs(v) * 14.0 - tMorph * 1.1), 0.0001), 6.0)
        * exp(-abs(v) * 1.35) * 0.28;

    // Circular acoustic plate boundary fade (softly frames the resonator)
    float radial = length(uv);
    float plateAura = exp(-radial * 1.65);
    float plateRing = exp(-pow(max(abs(radial - 0.44) * 42.0, 0.0001), 2.0)) * 0.16;

    float3 col;
    if (uIsLight > 0.5) {
        // Ivory acoustic paper with fine dark ink / metallic sand nodal geometry
        float3 base = mix(uBgColor * 0.95, uBgColor, plateAura);
        float inkStrength = clamp(nodalCore * 0.88 + sandGrains * 0.65 + rippleEcho * 0.35 + plateRing * 0.4, 0.0, 1.0);
        float3 inkCol = mix(uColorC, uColorB, clamp(nodalCore * 0.75 + 0.25, 0.0, 1.0));
        inkCol = mix(inkCol, uColorA, clamp(nodalCore * glowAmt * 0.45, 0.0, 1.0));
        col = mix(base, inkCol, inkStrength);
    } else {
        // Pure OLED resonance plate with luminous brass/phosphor nodal filaments & shimmering grains
        float3 base = uBgColor + uColorC * plateAura * 0.18;
        float3 coreCol = mix(uColorB, uColorA, clamp(nodalCore * 0.85, 0.0, 1.0));
        float bloom = exp(-distPx / 14.0) * 0.36 * glowAmt;
        col = base
            + uColorC * (rippleEcho * 0.9 + plateRing) * glowAmt
            + uColorB * bloom
            + coreCol * (nodalCore * 1.15 + sandGrains * 0.95) * (0.75 + 0.35 * glowAmt);
    }

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawChladniResonanceFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        @Suppress("UNUSED_PARAMETER") pageOffset: Float,
        @Suppress("UNUSED_PARAMETER") solarProgress: Float,
    ) {
        val minDim = min(w, h)
        val cx = w * 0.5f
        val cy = h * (0.5f + (config.p6 - 0.5f) * 0.42f)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val bg = shaderRgbToColor(palette.bgColor)

        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Subtle resonant plate halo
        val haloR = (minDim * 0.65f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(shaderWithAlpha(colC, if (palette.isLight) 45 else 85), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, paint)

        // Symmetric Chladni rose/mandala standing-wave contours
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val path = Path()
        val lobes = 4 + (config.p1 * 4f).toInt().coerceIn(0, 4)
        val phase = t * (0.15f + config.p3 * 0.5f)
        val scale = minDim * (0.28f + config.p2 * 0.16f)

        for (layer in 0 until 4) {
            val rBase = scale * (0.38f + layer * 0.24f)
            val amp = rBase * (0.28f + 0.06f * sin(phase + layer))
            path.reset()
            val segs = 120
            for (i in 0..segs) {
                val ang = (i.toFloat() / segs) * (2.0 * PI).toFloat()
                val r = rBase + amp * cos(ang * lobes + layer * 0.785f) * cos(ang * 2f - phase * 0.4f)
                val x = cx + cos(ang) * r
                val y = cy + sin(ang) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            stroke.strokeWidth = (minDim * (0.0045f + (3 - layer) * 0.0012f)).coerceIn(1.2f, 4.2f)
            stroke.color = shaderWithAlpha(
                if (layer % 2 == 0) colA else colB,
                if (palette.isLight) 195 else 225,
            )
            canvas.drawPath(path, stroke)
        }

        // Cross nodal axes
        stroke.strokeWidth = (minDim * 0.003f).coerceIn(1f, 2.5f)
        stroke.color = shaderWithAlpha(colB, if (palette.isLight) 120 else 145)
        canvas.drawLine(cx - scale, cy - scale, cx + scale, cy + scale, stroke)
        canvas.drawLine(cx - scale, cy + scale, cx + scale, cy - scale, stroke)
    }

    // =========================================================================
    // 3. RAIN GLASS — Atmospheric Raindrop Windowpane & Live Weather Bokeh
    // =========================================================================

    const val RAIN_GLASS_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uPageOffset;
uniform float uP1;
uniform float uP2;
uniform float uP3;
uniform float uP4;
uniform float uP5;
uniform float uP6;
uniform float3 uColorA;
uniform float3 uColorB;
uniform float3 uColorC;
uniform float3 uBgColor;
uniform float uIsLight;
uniform float uWeatherIntensity;
uniform float uWeatherWind;
uniform float uIsNight;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float2 rot2(float2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return float2(p.x * c - p.y * s, p.x * s + p.y * c);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

// One animated layer of gravity-sliding raindrops + wiped wet condensation trails
// Returns: xy = refraction normal offset, z = wet trail mask (clears glass mist)
float3 rainLayer(float2 uv, float t, float scale, float density) {
    float2 aspect = float2(2.0, 1.0);
    float2 st = uv * scale * aspect;
    // Steady vertical fall
    st.y -= t * 0.24;
    float2 gv = fract(st) - 0.5;
    float2 id = floor(st);

    float n = hash21(id);
    if (n > density) {
        return float3(0.0, 0.0, 0.0);
    }

    float tDrop = t + n * 6.28318;
    // Natural horizontal wiggle as the drop runs down imperfect glass
    float w = uv.y * 8.5 + n * 6.28318;
    float x = (n - 0.5) * 0.72;
    x += (0.36 - abs(x)) * sin(3.0 * w) * pow(max(sin(w), 0.0001), 4.0) * 0.42;

    // Realistic stick-slip gravity slide (pause then quick run)
    float y = -sin(tDrop + sin(tDrop + sin(tDrop) * 0.5)) * 0.42;
    y -= (gv.x - x) * (gv.x - x);

    float2 dropPos = (gv - float2(x, y)) / aspect;
    float drop = 1.0 - smoothstep(0.024, 0.056, length(dropPos));

    // Stationary tapering micro-beads clinging to the wiped trail above the sliding raindrop
    float2 trailPos = float2((gv.x - x) / aspect.x, (fract(uv.y * scale * 8.0) - 0.5) / 8.0);
    float trail = 1.0 - smoothstep(0.008, 0.026, length(trailPos));
    float aboveDrop = smoothstep(-0.02, 0.04, y - gv.y);
    float fadeTop = smoothstep(-0.5, max(y, -0.45), gv.y);
    float fogTrail = aboveDrop * fadeTop * (1.0 - smoothstep(0.015, 0.055, abs(gv.x - x)));
    trail *= aboveDrop * fadeTop;

    float2 offs = drop * dropPos + trail * trailPos * 0.55;
    float clearMask = clamp(drop + fogTrail * 0.72 + trail * 0.6, 0.0, 1.0);
    return float3(offs, clearMask);
}

// Fine clinging static condensation droplets across the misty glass pane
float3 staticDrops(float2 uv, float t, float scale, float density) {
    float2 st = uv * scale;
    float2 id = floor(st);
    float2 gv = fract(st) - 0.5;
    float n = hash21(id + float2(31.4, 17.8));
    if (n > density) {
        return float3(0.0, 0.0, 0.0);
    }
    float2 jitter = float2(hash21(id + 3.1) - 0.5, hash21(id + 9.7) - 0.5) * 0.62;
    float2 dPos = gv - jitter;
    float life = fract(t * 0.04 + n);
    float pulse = smoothstep(0.0, 0.25, life) * (1.0 - smoothstep(0.78, 1.0, life));
    float rad = mix(0.06, 0.14, fract(n * 19.3)) * (0.65 + 0.35 * pulse);
    float d = 1.0 - smoothstep(rad * 0.25, rad, length(dPos));
    return float3(d * dPos * 0.45, d * 0.65);
}

// Moody out-of-focus twilight / city bokeh scene viewed through the rainy window
float3 evalBokehBackdrop(float2 p, float t, float blurAmt, float bokehGain, float3 cA, float3 cB, float3 cC, float3 bg, float isLight, float isNight) {
    // Vertical twilight gradient
    float gradT = clamp(p.y + 0.55, 0.0, 1.0);
    float3 skyTop = isLight > 0.5 ? mix(bg, cC, 0.28) : mix(bg, cC * 0.38, 1.0 - isNight * 0.35);
    float3 skyBot = isLight > 0.5 ? mix(bg, cB, 0.22) : mix(bg, cC * 0.18 + cB * 0.12, 0.75);
    float3 col = mix(skyTop, skyBot, gradT);

    // 7 soft glowing out-of-focus bokeh orbs (sharpens cleanly inside raindrops!)
    float spread = mix(0.075, 0.22, blurAmt);
    float invS = 1.0 / max(spread * spread, 0.003);

    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        float rx = hash21(float2(fi * 13.7, 4.2)) - 0.5;
        float ry = hash21(float2(fi * 29.1, 9.8)) - 0.5;
        float2 center = float2(
            rx * 1.15 + 0.06 * sin(t * 0.18 + fi * 1.9),
            ry * 1.45 + 0.05 * cos(t * 0.14 + fi * 2.3)
        );
        float d2 = dot(p - center, p - center);
        float rOrb = mix(0.06, 0.15, hash21(float2(fi * 7.3, 1.1)));
        // Crisp circular bokeh disc when sharp, soft Gaussian glow when mist-blurred
        float sharpDisc = 1.0 - smoothstep(rOrb * 0.55, rOrb + 0.025, sqrt(max(d2, 0.0001)));
        float softBloom = exp(-d2 * invS);
        float bokeh = mix(sharpDisc * 0.92 + softBloom * 0.35, softBloom, blurAmt);

        float3 orbCol = (i == 0 || i == 3 || i == 6) ? cA : ((i == 1 || i == 4) ? cB : cC);
        float intensity = (isLight > 0.5 ? 0.32 : 0.72) * bokehGain;
        col += orbCol * bokeh * intensity;
    }

    // Subtle distant horizon streetlight band
    float horizonGlow = exp(-pow(max((p.y - 0.22) / mix(0.14, 0.34, blurAmt), 0.0001), 2.0));
    col += mix(cB, cA, 0.45) * horizonGlow * (isLight > 0.5 ? 0.18 : 0.30) * bokehGain;

    return col;
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    // uP1 <= 0.04 syncs live to DayKit Weather intensity (with a subtle atmospheric mist floor)
    float liveMode = uP1 <= 0.04 ? 1.0 : 0.0;
    float rainAmt = liveMode > 0.5 ? clamp(0.24 + uWeatherIntensity * 0.76, 0.24, 1.0) : clamp(0.10 + uP1 * 0.90, 0.10, 1.0);
    float mistAmt = mix(0.16, 0.92, uP2);
    float speed = 0.28 + uP3 * 1.45;
    float windTilt = liveMode > 0.5
        ? (uWeatherWind * 0.26)
        : ((uP4 - 0.5) * 0.42);
    float bokehGain = mix(0.22, 1.38, uP5);
    float refractAmt = mix(0.35, 1.35, uP6);

    float t = uTime * speed;
    float2 tiltedUv = rot2(uv, windTilt);

    // Three layered raindrop planes: foreground big drops, mid trails, static condensation beads
    float3 layer1 = rainLayer(tiltedUv + float2(0.17, 0.0), t * 0.95, 2.35, clamp(0.35 + rainAmt * 0.65, 0.0, 1.0));
    float3 layer2 = rainLayer(tiltedUv * 1.35 + float2(4.2, 1.8), t * 0.72, 3.15, clamp(0.25 + rainAmt * 0.75, 0.0, 1.0));
    float3 micro = staticDrops(tiltedUv, t, 14.5, clamp(0.22 + rainAmt * 0.52, 0.0, 0.85));

    float2 dropOffset = (layer1.xy * 1.15 + layer2.xy * 0.75 + micro.xy * 0.45) * refractAmt;
    float clearMask = clamp(max(max(layer1.z, layer2.z), micro.z), 0.0, 1.0);

    // Droplets invert/refract the background bokeh and wipe clean through window condensation!
    float localBlur = clamp(mistAmt * (1.0 - clearMask * 0.88), 0.04, 0.95);
    float2 sampleUv = uv + float2((uPageOffset - 0.5) * 0.28, 0.0) - dropOffset * 2.8;

    float3 col = evalBokehBackdrop(sampleUv, uTime, localBlur, bokehGain, uColorA, uColorB, uColorC, uBgColor, uIsLight, uIsNight);

    // Subtle frosted condensation veil on unwiped glass
    float fogVeil = mistAmt * (1.0 - clearMask * 0.86) * (uIsLight > 0.5 ? 0.26 : 0.14);
    float3 fogCol = uIsLight > 0.5 ? mix(uBgColor, float3(1.0, 1.0, 1.0), 0.45) : mix(uColorC, uColorA, 0.30);
    col = mix(col, fogCol, fogVeil);

    // Crisp water meniscus rim specular + bottom caustic catchlight on each raindrop
    float dropMag = length(dropOffset);
    float glint = smoothstep(0.012, 0.055, dropMag);
    float topHighlight = smoothstep(0.008, 0.036, -dropOffset.y - dropOffset.x * 0.5);
    float botCaustic = smoothstep(0.010, 0.042, dropOffset.y);

    col += mix(uColorA, float3(1.0, 1.0, 1.0), 0.72) * topHighlight * (0.58 * refractAmt);
    col += mix(uColorB, uColorA, 0.55) * botCaustic * (0.34 * refractAmt);
    col += float3(1.0, 1.0, 1.0) * glint * (uIsLight > 0.5 ? 0.14 : 0.20) * refractAmt;

    // Gentle windowpane edge vignette
    float vig = 1.0 - 0.22 * dot(uv, uv);
    col *= clamp(vig, 0.68, 1.0);

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawRainGlassFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        @Suppress("UNUSED_PARAMETER") pageOffset: Float,
        @Suppress("UNUSED_PARAMETER") solarProgress: Float,
    ) {
        val minDim = min(w, h)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val bg = shaderRgbToColor(palette.bgColor)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                if (palette.isLight) bg else shaderLerpRgb(palette.bgColor, palette.colorC, 0.24f),
                bg,
                shaderLerpRgb(palette.bgColor, palette.colorB, if (palette.isLight) 0.18f else 0.14f),
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        // Glowing out-of-focus city bokeh orbs behind glass
        val bokehCenters = arrayOf(
            floatArrayOf(0.24f, 0.30f, 0.26f),
            floatArrayOf(0.72f, 0.24f, 0.22f),
            floatArrayOf(0.56f, 0.58f, 0.30f),
            floatArrayOf(0.22f, 0.72f, 0.20f),
            floatArrayOf(0.80f, 0.76f, 0.24f),
        )
        for (i in bokehCenters.indices) {
            val bx = bokehCenters[i][0] * w
            val by = bokehCenters[i][1] * h
            val br = (bokehCenters[i][2] * minDim).coerceAtLeast(1f)
            val orbCol = when (i % 3) {
                0 -> colA
                1 -> colB
                else -> colC
            }
            paint.shader = RadialGradient(
                bx, by, br,
                intArrayOf(shaderWithAlpha(orbCol, if (palette.isLight) 125 else 155), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(bx, by, br, paint)
        }

        // Sliding raindrop streaks & specular droplets
        val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val count = (14 + (config.p1 * 18f).toInt()).coerceIn(10, 32)
        val speed = 0.08f + config.p3 * 0.22f

        for (i in 0 until count) {
            val hx = shaderFract(sin(i * 127.1f + 4.3f) * 43758.5453f)
            val hy = shaderFract(sin(i * 269.5f + 9.1f) * 43758.5453f + t * speed * (0.6f + (i % 4) * 0.2f))
            val dx = hx * w
            val dy = hy * h
            val r = (minDim * (0.010f + (i % 3) * 0.005f)).coerceIn(2.2f, 8.5f)
            val trailLen = r * (6f + (i % 4) * 3f)

            // Wet cleared trail above drop
            trailPaint.strokeWidth = r * 0.65f
            trailPaint.shader = LinearGradient(
                dx, dy - trailLen, dx, dy,
                intArrayOf(Color.TRANSPARENT, Color.argb(if (palette.isLight) 65 else 90, 255, 255, 255)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawLine(dx, dy - trailLen, dx, dy, trailPaint)

            // Raindrop meniscus lens
            dropPaint.shader = RadialGradient(
                dx - r * 0.3f, dy - r * 0.3f, r * 1.4f,
                intArrayOf(
                    Color.argb(if (palette.isLight) 215 else 230, 255, 255, 255),
                    shaderWithAlpha(colA, 120),
                    Color.argb(40, 0, 0, 0),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawOval(RectF(dx - r * 0.78f, dy - r * 1.05f, dx + r * 0.78f, dy + r * 1.05f), dropPaint)
        }
    }
}
