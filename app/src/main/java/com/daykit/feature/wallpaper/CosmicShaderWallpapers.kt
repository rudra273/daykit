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
 * GPU AGSL RuntimeShaders + Canvas fallbacks for the 2 studio cosmic procedural wallpapers:
 *  - Nebula Forge (Cinema-Grade 3D Volumetric JWST Cosmic Cliffs & Pillars)
 *  - Pulsar (Rotating Neutron Star & Dipole Magnetic Field)
 */
internal object CosmicShaderWallpapers {

    // =========================================================================
    // 1. NEBULA FORGE — Cinema-Grade 3D Volumetric JWST Deep-Space Nebula
    //    3D gyroid curl-filament raymarcher with directional Beer-Lambert
    //    self-shadowing, backlit Carina dust cliffs, ionized [O III] / [H-alpha]
    //    plasma ribbons, deep-field star clusters, and 6-point JWST star spikes.
    // =========================================================================

    const val NEBULA_FORGE_AGSL = """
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

// Interleaved Gradient Noise (Jimenez) -> silky spatial volumetric jitter with zero temporal fizz
float ign(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
}

// Fast 3D gyroid minimal-surface field -> produces silky, curling cosmic plasma tendrils
float gyroid(float3 p) {
    return dot(sin(p), cos(p.yzx));
}

float gyroidFbm(float3 p, float tDrift) {
    float v = 0.0;
    float a = 0.54;
    for (int i = 0; i < 4; i++) {
        p += 0.26 * sin(p.yzx * 0.92 + float3(tDrift, -tDrift * 0.7, tDrift * 0.5));
        v += a * gyroid(p);
        p = float3(
            p.x * 1.46 - p.z * 1.32,
            p.y * 1.94 + 1.37,
            p.x * 1.32 + p.z * 1.46
        ) + float3(2.17, -1.63, 3.41);
        a *= 0.49;
    }
    return v;
}

// Evaluate sculptural Cosmic Cliffs & ionized cavern field at 3D point p (+Y is up)
float4 evaluateNebula(float3 p, float tDrift, float densityAmt) {
    float g = gyroidFbm(p * 1.05, tDrift);
    float fine = gyroid(p * 3.15 + float3(g * 1.4, -g * 1.1, tDrift * 0.6));
    float gMix = g + fine * 0.22;

    // Sweeping diagonal S-curve ridge separating backlit Cosmic Cliffs (lower)
    // from the luminous open ionized cavity (upper)
    float ridgeCurve = -0.18
        + 0.36 * sin(p.x * 0.92 + 0.78)
        - 0.18 * cos(p.z * 0.56 - 0.35)
        + g * 0.44;

    // Sculpted towering molecular dust pillars rising off the cliff ridge
    float pillarWave = sin(p.x * 2.35 + g * 1.95) * 0.25 + cos(p.x * 4.1 - p.z * 1.25) * 0.12;
    float cliffLine = ridgeCurve + pillarWave;

    // 1. Sculpted molecular dust cliffs with carved translucent amber crevices & dark Bok cores
    float cliffZone = smoothstep(cliffLine + 0.28, cliffLine - 0.52, p.y);
    float dustCarve = smoothstep(-0.18, 0.85, gMix);
    float globules = smoothstep(0.42, 0.98, gMix);
    float dust = clamp((cliffZone * (0.24 + 0.86 * dustCarve) + globules * 0.24) * densityAmt, 0.0, 1.55);

    // 2. Blazing photo-ionization front hugging the exact sunlit Cosmic Cliff crest
    float edgeDist = (p.y - cliffLine) / 0.22;
    float cliffRim = exp(-(edgeDist * edgeDist)) * smoothstep(-0.55, 0.72, gMix + 0.38);

    // 3. Gossamer zero-isosurface plasma curtains & shock tendrils swirling in 3D space
    float sheet = exp(-abs(gMix) * 3.4);
    float fineWisps = exp(-abs(fine) * 4.2) * 0.55;
    float upperVeil = smoothstep(cliffLine - 0.28, cliffLine + 0.95, p.y) * (0.30 + 0.70 * sheet);
    float filaments = (sheet * 0.78 + fineWisps * 0.45 + cliffRim * 1.45 + upperVeil * 0.44)
        * smoothstep(2.65, 0.25, abs(p.y - ridgeCurve * 0.45));

    // Returns: x = emission filaments, y = absorbing dust, z = cliff ionization front, w = cliff zone mask
    return float4(filaments, dust, cliffRim, cliffZone);
}

// Crisp photographic sub-pixel deep-field star grid (zero blocky blobs)
float3 deepFieldStars(float2 uv, float scale, float density, float t, float seed) {
    if (density <= 0.01) return float3(0.0);
    float2 g = uv * scale;
    float2 id = floor(g);
    float2 f = fract(g) - 0.5;
    float r = hash21(id + seed);
    float th = mix(0.996, 0.935, density);
    if (r <= th) return float3(0.0);

    float2 jit = (float2(hash21(id + seed + 17.3), hash21(id + seed + 53.7)) - 0.5) * 0.66;
    float d = length(f - jit);
    float mag = fract(r * 137.3);
    float radius = mix(0.045, 0.145, mag * mag);
    float core = smoothstep(radius, 0.008, d);
    float halo = exp(-d * mix(26.0, 11.0, mag)) * 0.32 * mag;
    float tw = 0.84 + 0.16 * sin(t * (1.2 + mag * 1.6) + r * 120.0);

    // Realistic Planck star temperature ramp: blue-white O/B -> crisp white -> warm amber K/M
    float3 starTint = mix(float3(0.68, 0.84, 1.0), float3(1.0, 0.96, 0.90), smoothstep(0.15, 0.58, mag));
    starTint = mix(starTint, float3(1.0, 0.80, 0.56), smoothstep(0.62, 0.96, mag));
    return starTint * (core * core * 1.35 + halo) * tw;
}

// Authentic 6-point hexagonal JWST primary-mirror diffraction star flare
float3 jwstHeroStar(float2 uv, float2 pos, float size, float3 tint, float t, float phase) {
    float2 d = uv - pos;
    float dist = length(d);
    if (dist > size * 6.5) return float3(0.0);

    float tw = 0.88 + 0.12 * sin(t * 1.3 + phase);
    float core = exp(-dist / max(size * 0.18, 0.001)) * 2.4 + exp(-dist / max(size * 0.72, 0.002)) * 0.42;

    // 3 diffraction spike axes rotated at 12 deg, 72 deg, 132 deg (true 6-point JWST signature)
    float2 d1 = rot2(d, 0.21);
    float2 d2 = rot2(d, 1.257);
    float2 d3 = rot2(d, 2.304);

    float w = max(size * 0.055, 0.0008);
    float l = max(size * 2.65, 0.02);
    float s1 = exp(-abs(d1.y) / w) * exp(-abs(d1.x) / l);
    float s2 = exp(-abs(d2.y) / w) * exp(-abs(d2.x) / l);
    float s3 = exp(-abs(d3.y) / w) * exp(-abs(d3.x) / l);

    // Subtle secondary horizontal strut spike (smaller)
    float2 d4 = rot2(d, 1.78);
    float s4 = exp(-abs(d4.y) / (w * 1.2)) * exp(-abs(d4.x) / (l * 0.42)) * 0.35;

    float spikes = (s1 + s2 + s3) * 0.85 + s4;
    float3 spikeTint = mix(float3(1.0, 0.99, 0.96), tint, clamp(dist / max(size * 2.2, 0.01), 0.0, 1.0));
    return (float3(1.0, 0.99, 0.97) * core + spikeTint * spikes) * tw;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.42;
    uv.y -= offsetY * (uResolution.y / minDim);

    float densityAmt = mix(0.48, 1.50, uP1);
    float driftSpeed = uP2 * 0.65;
    float starAmt = uP3;
    float zoom = mix(1.42, 0.72, uP4);
    float glowAmt = mix(0.55, 1.55, uP5);
    float parallax = (uPageOffset - 0.5) * 0.48;

    float tDrift = uTime * 0.16 * driftSpeed;

    // 3D perspective camera gently drifting forward through the nebula canyon
    float3 ro = float3(
        parallax * 0.55 + sin(tDrift * 0.55) * 0.16,
        0.04 + cos(tDrift * 0.42) * 0.08,
        tDrift * 0.48
    );
    float2 camUv = uv * zoom;
    float3 rd = normalize(float3(camUv.x, -camUv.y, -1.32));
    // Gentle camera yaw on home-screen swipe for authentic 3D volumetric parallax
    rd.xz = rot2(rd.xz, -parallax * 0.16);

    // Central hidden O-type stellar nursery light source nestled in the upper-center cavity
    float3 lightPos = ro + float3(-0.18 - parallax * 0.25, 0.62, -2.55);

    // 16-step 3D volumetric raymarch with Interleaved Gradient Noise jitter (silky, zero banding)
    float tStart = 1.05;
    float tEnd = 4.45;
    float stepLen = (tEnd - tStart) / 16.0;
    float jitter = ign(fragCoord) * stepLen;
    float dist = tStart + jitter;

    float3 accum = float3(0.0);
    float transmittance = 1.0;

    for (int i = 0; i < 16; i++) {
        if (transmittance < 0.025) break;
        float fi = float(i) / 15.0;
        float3 pos = ro + rd * dist;

        float4 neb = evaluateNebula(pos, tDrift, densityAmt);
        float emit = neb.x;
        float dust = neb.y;
        float cliffRim = neb.z;
        float cliffZone = neb.w;

        // Directional self-shadowing toward the central stellar nursery core
        float3 toLight = lightPos - pos;
        float lightDist2 = dot(toLight, toLight);
        float3 lightDir = toLight * inversesqrt(max(lightDist2, 0.01));
        float coreAtten = 1.0 / (1.0 + 0.32 * lightDist2);

        // Single-tap directional density contrast -> blazing silver-gold backlighting on dust edges!
        float litSample = gyroid((pos + lightDir * 0.28) * 1.05);
        float backLight = smoothstep(-0.65, 0.85, cliffRim * 1.35 - litSample * 0.42);

        // Astrophysical narrowband 3-color stratification:
        //  - Upper ionized cavity & deep background -> [O III] cosmic blue/teal (uColorC)
        //  - Dense swirling cliff faces & warm shock fronts -> [H-alpha / S II] gold/magenta (uColorB)
        //  - Intense backlit photo-ionization rims -> incandescent starlight (uColorA)
        float cavityMix = smoothstep(-0.32, 0.62, pos.y - ro.y + 0.16 * (1.0 - fi));
        float3 gasCol = mix(uColorB, uColorC, clamp(cavityMix * 0.82 + fi * 0.22 - cliffZone * 0.42, 0.0, 1.0));
        gasCol = mix(gasCol, uColorB * 1.22, clamp(cliffRim * 0.88 + cliffZone * 0.28, 0.0, 1.0));
        gasCol = mix(gasCol, uColorA, clamp(cliffRim * backLight * 0.82 + coreAtten * 0.40, 0.0, 0.94));

        // Henyey-Greenstein forward scattering glow when looking toward the stellar nursery
        float cosAng = max(dot(rd, lightDir), 0.0);
        float forwardScatter = 0.28 + 0.98 * pow(max(cosAng, 0.0001), 3.0) * coreAtten;

        // Warm subsurface scatter inside sculpted cliff walls + deep dark silhouettes in dense dust cores
        float selfShadow = exp(-dust * 0.92);
        float cliffBounce = cliffZone * dust * exp(-dust * 1.35) * (0.48 + 0.52 * backLight);
        float3 stepEmission = gasCol * (emit * (0.48 + 0.96 * forwardScatter) * selfShadow
            + cliffRim * backLight * (0.98 * coreAtten + 0.38))
            + uColorB * cliffBounce * (0.62 * coreAtten + 0.22);

        accum += transmittance * stepEmission * (stepLen * 0.98 * glowAmt);

        // Beer-Lambert optical extinction through dense dust cliffs
        float extinction = (dust * 0.96 + emit * 0.20) * stepLen;
        transmittance *= exp(-extinction);

        dist += stepLen;
    }

    // 1. Deep OLED space background + multi-depth sub-pixel stars (occluded by dark dust pillars!)
    float3 bgCol = uBgColor + float3(0.0) * uIsLight;
    float2 bgStarUv = uv * (0.95 + zoom * 0.15) + float2(parallax * 0.08, 0.0);
    float3 farStars = deepFieldStars(bgStarUv, 52.0, starAmt, uTime, 7.1)
        + deepFieldStars(bgStarUv, 108.0, starAmt * 0.85, uTime, 31.4) * 0.55;
    float3 midStars = deepFieldStars(uv + float2(parallax * 0.22, 0.0), 30.0, starAmt * 0.72, uTime, 67.9) * 1.10;

    // Subtle glowing stellar nursery core mist peeking through the upper-center cavity
    float2 coreScreenPos = float2(-0.14 - parallax * 0.16, -0.34);
    float coreD = length(uv - coreScreenPos);
    float3 nurseryGlow = mix(uColorC, uColorA, 0.58) * exp(-coreD * 3.1) * (0.28 * glowAmt * (0.35 + 0.65 * transmittance));

    float3 col = bgCol + farStars * transmittance + accum + nurseryGlow
        + midStars * (0.32 + 0.68 * transmittance);

    // 2. Hero Foreground JWST 6-Point Diffraction Stars (float in front of clouds with parallax!)
    if (starAmt > 0.05) {
        float heroAmt = smoothstep(0.05, 0.85, starAmt) * (0.72 + 0.28 * glowAmt);
        float2 pShift = float2(parallax * 0.34, 0.0);
        col += jwstHeroStar(uv, float2(-0.24, -0.44) - pShift, 0.044, uColorA, uTime, 1.2) * heroAmt;
        col += jwstHeroStar(uv, float2(0.28, -0.26) - pShift * 0.85, 0.034, uColorC, uTime, 3.7) * heroAmt;
        col += jwstHeroStar(uv, float2(-0.30, 0.32) - pShift * 1.15, 0.028, uColorB, uTime, 5.4) * heroAmt;
        col += jwstHeroStar(uv, float2(0.22, 0.52) - pShift * 0.72, 0.024, uColorA, uTime, 8.1) * heroAmt;
        // Smaller companion bright stars inside the upper nursery cluster
        col += jwstHeroStar(uv, float2(-0.08, -0.36) - pShift * 0.60, 0.019, uColorC, uTime, 2.5) * heroAmt * 0.85;
        col += jwstHeroStar(uv, float2(0.06, -0.48) - pShift * 0.55, 0.017, uColorB, uTime, 6.2) * heroAmt * 0.80;
    }

    // Subtle cinema vignette anchors top/bottom OLED edges for crisp icon & widget legibility
    float vig = 1.0 - smoothstep(0.55, 1.38, length(uv * float2(0.95, 0.78))) * 0.24;
    col *= vig;

    // ACES filmic HDR tone mapping + subtle contrast S-curve + 8-bit dither
    float3 mapped = acesToneMap(col * 1.08);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.94));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawNebulaForgeFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        @Suppress("UNUSED_PARAMETER") t: Float,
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
        val yShift = (config.p6 - 0.5f) * h * 0.28f

        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Upper ionized [O III] cosmic cavern glow
        val skyR = (minDim * 0.98f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            w * 0.38f, h * 0.26f + yShift, skyR,
            intArrayOf(
                shaderWithAlpha(colA, 95),
                shaderWithAlpha(colC, 165),
                shaderWithAlpha(colC, 35),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.30f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(w * 0.38f, h * 0.26f + yShift, skyR, paint)

        // Sweeping golden ionization glow behind the Cosmic Cliff ridge
        val ridgeGlowR = (minDim * 0.88f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            w * 0.62f, h * 0.52f + yShift, ridgeGlowR,
            intArrayOf(
                shaderWithAlpha(colA, 155),
                shaderWithAlpha(colB, 185),
                shaderWithAlpha(colB, 42),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.26f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(w * 0.62f, h * 0.52f + yShift, ridgeGlowR, paint)

        // Backlit Cosmic Cliff dark molecular dust ridge (diagonal S-curve)
        val ridgePath = Path().apply {
            moveTo(0f, h * 0.58f + yShift)
            cubicTo(w * 0.26f, h * 0.44f + yShift, w * 0.44f, h * 0.66f + yShift, w * 0.68f, h * 0.46f + yShift)
            cubicTo(w * 0.82f, h * 0.36f + yShift, w * 0.92f, h * 0.48f + yShift, w, h * 0.42f + yShift)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        paint.shader = LinearGradient(
            0f, h * 0.40f + yShift, 0f, h,
            intArrayOf(
                shaderWithAlpha(colB, 190),
                0xE60B0910.toInt(),
                0xFA030408.toInt(),
            ),
            floatArrayOf(0f, 0.24f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ridgePath, paint)

        // Razor-bright backlit golden-white ionization rim along cliff silhouette
        val rimCurve = Path().apply {
            moveTo(0f, h * 0.58f + yShift)
            cubicTo(w * 0.26f, h * 0.44f + yShift, w * 0.44f, h * 0.66f + yShift, w * 0.68f, h * 0.46f + yShift)
            cubicTo(w * 0.82f, h * 0.36f + yShift, w * 0.92f, h * 0.48f + yShift, w, h * 0.42f + yShift)
        }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.012f).coerceIn(2f, 7f)
            color = shaderWithAlpha(colA, 225)
        }
        canvas.drawPath(rimCurve, rimPaint)

        // Deep-field stars + 2 hero 6-point JWST diffraction stars
        drawFallbackStarfield(canvas, w, h, 0.40f + config.p3 * 0.60f, seed = 23.4f)
        drawFallbackJwstStar(canvas, w * 0.28f, h * 0.24f + yShift * 0.5f, minDim * 0.085f, colA)
        drawFallbackJwstStar(canvas, w * 0.74f, h * 0.34f + yShift * 0.5f, minDim * 0.062f, colC)
    }

    private fun drawFallbackJwstStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, tint: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            cx, cy, radius.coerceAtLeast(1f),
            intArrayOf(Color.WHITE, shaderWithAlpha(tint, 170), Color.TRANSPARENT),
            floatArrayOf(0f, 0.22f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = (radius * 0.08f).coerceIn(1f, 2.5f)
        p.color = shaderWithAlpha(Color.WHITE, 215)
        for (k in 0..2) {
            val ang = 0.21f + k * (PI.toFloat() / 3f)
            val dx = cos(ang) * radius * 1.15f
            val dy = sin(ang) * radius * 1.15f
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, p)
        }
    }

    // =========================================================================
    // 2. PULSAR — Rotating Neutron Star & Dipole Magnetic Field
    // =========================================================================

    const val PULSAR_AGSL = """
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

float noise2(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
        mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x),
        u.y
    );
}

float3 starfield(float2 uv, float t) {
    float3 col = float3(0.0);
    float2 g = uv * 48.0;
    float2 id = floor(g);
    float2 f = fract(g) - 0.5;
    float r = hash21(id + 29.1);
    if (r > 0.976) {
        float2 jit = (float2(hash21(id + 13.7), hash21(id + 71.3)) - 0.5) * 0.62;
        float b = smoothstep(0.15, 0.015, length(f - jit));
        float tw = 0.80 + 0.20 * sin(t * 1.8 + r * 100.0);
        col += mix(float3(0.76, 0.88, 1.0), float3(1.0, 0.92, 0.82), fract(r * 41.3)) * b * b * tw * 0.85;
    }
    return col;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.44;
    uv.y -= offsetY * (uResolution.y / minDim);

    float scale = mix(0.62, 1.45, uP1);
    float baseTilt = mix(-1.12, 1.12, uP2);
    float spinRate = uP3 * 2.2;
    float fieldAmt = mix(0.25, 1.45, uP4);
    float glowAmt = mix(0.50, 1.55, uP5);
    float parallax = (uPageOffset - 0.5) * 0.35;

    // Gentle magnetic precession wobble around the user's chosen jet axis
    float precess = sin(uTime * 1.4 * spinRate) * 0.065;
    float axisAngle = baseTilt + precess + parallax * 0.28;
    float ca = cos(axisAngle);
    float sa = sin(axisAngle);

    // Local magnetic frame: y = polar jet axis, x = equatorial plane
    float2 p = uv / scale;
    float2 lp = float2(p.x * ca - p.y * sa, p.x * sa + p.y * ca);
    float r = length(lp);
    float safeR = max(r, 0.0005);

    float3 col = uBgColor + float3(0.0) * uIsLight;
    col += starfield(uv + float2(parallax * 0.10, 0.0), uTime) * smoothstep(0.06, 0.24, r);

    // 1. Twin opposing relativistic lighthouse plasma jets along +/- lp.y
    float axial = abs(lp.y);
    float perp = abs(lp.x);
    float jetSpread = 0.011 + axial * 0.095;
    float bCoreX = perp / max(jetSpread * 0.36, 0.003);
    float bSheathX = perp / max(jetSpread * 1.25, 0.008);
    float beamCore = exp(-(bCoreX * bCoreX));
    float beamSheath = exp(-(bSheathX * bSheathX));

    // Racing relativistic plasma knots + helical filament wave
    float jetWave = 0.65 + 0.35 * sin(axial * 24.0 - uTime * (4.2 * spinRate) + noise2(float2(lp.x * 16.0, axial * 6.0 - uTime * spinRate)) * 2.8);
    float pulseBeacon = 0.78 + 0.22 * cos(uTime * (2.6 * spinRate));
    float jetAtten = exp(-axial * 1.18) * smoothstep(0.008, 0.045, axial);

    float3 jetCol = uColorA * beamCore * (1.65 * jetWave)
        + mix(uColorB, uColorC, clamp(axial * 0.85, 0.0, 1.0)) * beamSheath * (1.10 * jetWave);
    col += jetCol * jetAtten * pulseBeacon * glowAmt;

    // 2. Exact mathematical magnetic dipole field lines: L = r / sin^2(theta)
    float sinTheta = abs(lp.x) / safeR;
    float sin2 = sinTheta * sinTheta;
    if (sin2 > 0.002 && r > 0.025 && r < 0.85) {
        float L = r / max(sin2, 0.002);
        // Log-spaced concentric magnetic shells
        float logL = log(max(L, 0.05)) * 4.2;
        float shellPhase = abs(fract(logL) - 0.5);
        float shellLine = smoothstep(0.095, 0.014, shellPhase);

        // Traveling Alfvén energy pulses gliding from pole to pole along field lines
        float poleAngle = atan(lp.y, abs(lp.x) + 0.0001);
        float travel = 0.45 + 0.55 * sin(poleAngle * 6.0 - uTime * (3.2 * spinRate) + floor(logL) * 1.7);
        float fieldFade = exp(-r * 2.75) * smoothstep(0.03, 0.09, r) * smoothstep(2.4, 0.25, L);

        float3 fieldCol = mix(uColorC, uColorB, smoothstep(0.15, 0.85, travel));
        fieldCol = mix(fieldCol, uColorA, pow(max(travel, 0.0001), 3.0) * 0.45);
        col += fieldCol * shellLine * (0.55 + 0.75 * travel) * fieldFade * (1.25 * fieldAmt * glowAmt);

        // Soft glowing equatorial magnetosphere mist
        float eqMist = exp(-abs(lp.y) * 8.5) * exp(-r * 3.4);
        col += mix(uColorC, uColorB, 0.55) * eqMist * (0.28 * fieldAmt * glowAmt);
    }

    // 3. Blazing hyper-dense neutron star core + optical cross-flare
    float core = exp(-r * 34.0) * 2.8 + exp(-r * 11.0) * 0.85 + exp(-r * 3.8) * 0.22;
    float flareH = exp(-abs(lp.y) * 48.0) * exp(-abs(lp.x) * 6.0);
    float flareV = exp(-abs(lp.x) * 48.0) * exp(-abs(lp.y) * 6.0);
    col += uColorA * (core + (flareH + flareV) * 0.65) * pulseBeacon * glowAmt;
    col += uColorB * exp(-r * 6.5) * 0.55 * glowAmt;

    float3 mapped = acesToneMap(col);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.93));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawPulsarFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        @Suppress("UNUSED_PARAMETER") t: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        @Suppress("UNUSED_PARAMETER") pageOffset: Float,
        @Suppress("UNUSED_PARAMETER") solarProgress: Float,
    ) {
        val minDim = min(w, h)
        val cx = w * 0.5f
        val cy = h * (0.5f + (config.p6 - 0.5f) * 0.44f)
        val scale = 0.62f + config.p1 * 0.83f
        val angleDeg = (-65f + config.p2 * 130f)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)

        canvas.drawColor(Color.BLACK)
        drawFallbackStarfield(canvas, w, h, 0.42f, seed = 17.8f)

        canvas.save()
        canvas.rotate(angleDeg, cx, cy)

        // Magnetic dipole field loops (left & right lobes)
        val fieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0045f).coerceIn(1.2f, 3.2f)
        }
        for (i in 1..4) {
            val rx = minDim * (0.09f + i * 0.068f) * scale
            val ry = rx * 0.72f
            val alpha = ((185 - i * 32) * (0.35f + config.p4 * 0.75f)).toInt().coerceIn(30, 210)
            fieldPaint.color = shaderWithAlpha(if (i <= 2) colB else colC, alpha)
            canvas.drawOval(RectF(cx, cy - ry, cx + rx * 1.9f, cy + ry), fieldPaint)
            canvas.drawOval(RectF(cx - rx * 1.9f, cy - ry, cx, cy + ry), fieldPaint)
        }

        // Twin relativistic polar jets
        val jetLen = minDim * 0.92f * scale
        val jetPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        jetPaint.shader = LinearGradient(
            cx, cy - jetLen, cx, cy + jetLen,
            intArrayOf(
                Color.TRANSPARENT,
                shaderWithAlpha(colB, 175),
                colA,
                shaderWithAlpha(colB, 175),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.34f, 0.50f, 0.66f, 1f),
            Shader.TileMode.CLAMP,
        )
        val topCone = Path().apply {
            moveTo(cx, cy)
            lineTo(cx - minDim * 0.075f * scale, cy - jetLen)
            lineTo(cx + minDim * 0.075f * scale, cy - jetLen)
            close()
        }
        val botCone = Path().apply {
            moveTo(cx, cy)
            lineTo(cx - minDim * 0.075f * scale, cy + jetLen)
            lineTo(cx + minDim * 0.075f * scale, cy + jetLen)
            close()
        }
        canvas.drawPath(topCone, jetPaint)
        canvas.drawPath(botCone, jetPaint)

        // Blazing neutron core
        val coreR = (minDim * 0.16f * scale).coerceAtLeast(1f)
        jetPaint.shader = RadialGradient(
            cx, cy, coreR,
            intArrayOf(Color.WHITE, colA, shaderWithAlpha(colB, 110), Color.TRANSPARENT),
            floatArrayOf(0f, 0.22f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR, jetPaint)
        canvas.restore()
    }
}
