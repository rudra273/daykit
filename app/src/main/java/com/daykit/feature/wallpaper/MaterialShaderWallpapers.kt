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
import kotlin.math.sqrt

/**
 * GPU AGSL RuntimeShaders + Canvas fallbacks for the 5 tactile/organic/architectural wallpapers:
 *  6. Ferrofluid (Magnetic Liquid Metal Orb)
 *  7. Chroma Torus (Refractive Liquid-Glass Ring)
 *  8. Abyssal Glow (Bioluminescent Deep-Sea Jellyfish)
 *  9. Silk Ink (Curl-Noise Fluid Smoke)
 * 10. Topo Pulse (Living Elevation Contours)
 */
internal object MaterialShaderWallpapers {

    // =========================================================================
    // 6. FERROFLUID — Magnetic Liquid Metal Orb
    // =========================================================================

    const val FERROFLUID_AGSL = """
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

float mapFerro(float3 p, float spikeAmp, float tFlow, float tiltAngle) {
    // Rotate orb gently in 3D space
    float3 q = p;
    q.xz = rot2(q.xz, tFlow * 0.34 + tiltAngle);
    q.yz = rot2(q.yz, sin(tFlow * 0.27) * 0.42);

    float r = length(q);
    float3 d = q / max(r, 0.0005);

    // Sculpted Rosensweig magnetic spike crowns via interference of 4 spherical harmonics
    float s1 = sin(d.x * 6.8 + tFlow * 1.15) * cos(d.y * 6.8 - tFlow * 0.85) * sin(d.z * 6.8 + tFlow * 0.65);
    float s2 = sin((d.x + d.y) * 5.2 - tFlow * 0.92) * cos((d.y - d.z) * 5.2 + tFlow * 1.08);
    float s3 = cos((d.z + d.x) * 8.4 + tFlow * 0.72) * sin(d.y * 7.6 - tFlow * 1.22);

    // Sharp pointed liquid-metal crowns (high crests, smooth concave valleys)
    float ridge1 = pow(max(0.5 + 0.5 * s1, 0.0001), 2.1);
    float ridge2 = pow(max(0.5 + 0.5 * s2, 0.0001), 2.4);
    float ridge3 = pow(max(0.5 + 0.5 * s3, 0.0001), 2.8);

    float breathing = 0.035 * sin(tFlow * 1.3 + d.y * 3.0);
    float disp = (ridge1 * 0.50 + ridge2 * 0.32 + ridge3 * 0.24) * spikeAmp + breathing;

    // Conservative Lipschitz factor (0.58) guarantees zero over-stepping artifacts on tall spikes
    return (r - (0.86 + disp)) * 0.58;
}

float3 calcFerroNormal(float3 p, float spikeAmp, float tFlow, float tiltAngle) {
    float e = 0.0028;
    float2 k = float2(1.0, -1.0);
    float3 g = k.xyy * mapFerro(p + k.xyy * e, spikeAmp, tFlow, tiltAngle) +
        k.yyx * mapFerro(p + k.yyx * e, spikeAmp, tFlow, tiltAngle) +
        k.yxy * mapFerro(p + k.yxy * e, spikeAmp, tFlow, tiltAngle) +
        k.xxx * mapFerro(p + k.xxx * e, spikeAmp, tFlow, tiltAngle);
    float gLen = length(g);
    return gLen > 0.00001 ? (g / gLen) : float3(0.0, 0.0, 1.0);
}

float3 sampleStudioEnv(float3 dir, float3 cA, float3 cB, float3 cC, float isLight, float lightYaw) {
    float3 rDir = dir;
    rDir.xz = rot2(rDir.xz, lightYaw);

    // Dual studio softbox reflection bands (gives unmistakable Apple/chrome liquid-metal look)
    float band1 = smoothstep(0.52, 0.96, rDir.y * 0.72 + rDir.x * 0.68);
    float band2 = smoothstep(0.60, 0.98, -rDir.x * 0.80 + rDir.y * 0.45);
    float horizon = exp(-abs(rDir.y + 0.12) * 5.2);
    float microStrip = smoothstep(0.86, 0.99, sin(rDir.y * 12.0 + rDir.x * 5.0));

    float3 env = mix(cC * 0.22, cB * 0.75, horizon);
    env += cA * band1 * 1.35;
    env += mix(cB, cA, 0.45) * band2 * 0.95;
    env += cA * microStrip * 0.55;
    if (isLight > 0.5) {
        env = mix(env, float3(0.96, 0.97, 0.99), 0.22) + cC * (1.0 - band1) * 0.20;
    }
    return env;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.42;
    uv.y -= offsetY * (uResolution.y / minDim);

    float sizeScale = mix(0.62, 1.42, uP1);
    float spikeAmp = mix(0.06, 0.44, uP2);
    float tFlow = uTime * (0.25 + uP3 * 1.45);
    float lightYaw = uP4 * 6.283185 + (uPageOffset - 0.5) * 1.35;
    float sheen = mix(0.45, 1.45, uP5);
    float tiltAngle = (uPageOffset - 0.5) * 0.85;

    float3 ro = float3(0.0, 0.0, 3.65 / sizeScale);
    float3 rd = normalize(float3(uv.x, -uv.y, -1.65));

    // Ambient studio backdrop with subtle soft radial halo behind the orb
    float bgDist = length(uv);
    float3 bg = uBgColor;
    if (uIsLight > 0.5) {
        float softShadow = exp(-bgDist * 3.2) * 0.12;
        bg = uBgColor - float3(softShadow * 0.95, softShadow * 0.92, softShadow * 0.84);
    } else {
        float halo = exp(-bgDist * 2.55) * (0.16 * sheen);
        bg = uBgColor + mix(uColorC, uColorB, 0.45) * halo;
    }

    // Analytic bounding sphere skip (zero raymarch cost outside orb silhouette)
    float rBound = 1.48;
    float bProj = dot(ro, rd);
    float cProj = dot(ro, ro) - rBound * rBound;
    float disc = bProj * bProj - cProj;

    float3 col = bg;
    if (disc > 0.0) {
        float t = max(0.0, -bProj - sqrt(max(disc, 0.0)));
        float tMax = -bProj + sqrt(max(disc, 0.0));
        bool hit = false;

        for (int i = 0; i < 44; i++) {
            float3 pos = ro + rd * t;
            float d = mapFerro(pos, spikeAmp, tFlow, tiltAngle);
            if (d < 0.0022) {
                hit = true;
                break;
            }
            t += d;
            if (t > tMax) break;
        }

        if (hit) {
            float3 pos = ro + rd * t;
            float3 n = calcFerroNormal(pos, spikeAmp, tFlow, tiltAngle);
            float3 v = -rd;
            float ndotv = max(dot(n, v), 0.0);
            float fresnel = pow(max(1.0 - ndotv, 0.0001), 3.4);

            // Key & rim lights orbiting with user Light Angle slider + page swipe
            float3 lKey = normalize(float3(cos(lightYaw) * 0.85, 0.72, sin(lightYaw) * 0.65 + 0.55));
            float3 lRim = normalize(float3(-cos(lightYaw) * 0.85, -0.45, -0.55));

            float3 refl = reflect(rd, n);
            float3 env = sampleStudioEnv(refl, uColorA, uColorB, uColorC, uIsLight, lightYaw);

            // Base metallic albedo (dark glossy ferrofluid or bright studio titanium)
            float3 baseMetal = mix(uColorC * 0.14, uColorC * 0.55, uIsLight);
            float diff = max(dot(n, lKey), 0.0);
            float3 hKey = normalize(lKey + v);
            float specKey = pow(max(dot(n, hKey), 0.0001), 64.0);
            float3 hRim = normalize(lRim + v);
            float specRim = pow(max(dot(n, hRim), 0.0001), 24.0);

            // Spike-tip accent luminance (peaks catch brighter reflections than deep valleys)
            float peakMask = smoothstep(0.86, 1.24, length(pos));

            // Thin-film metallic iridescence shimmer along grazing Fresnel angles
            float3 irid = 0.5 + 0.5 * cos(6.28318 * (ndotv * 1.15 + peakMask * 0.35 + float3(0.0, 0.33, 0.67)));
            float3 rimTint = mix(mix(uColorB, uColorA, 0.55), irid * uColorA, 0.30);

            float3 surface = baseMetal * (0.35 + 0.65 * diff)
                + env * (0.42 + 0.62 * fresnel + 0.25 * peakMask) * sheen
                + uColorA * specKey * (1.85 * sheen)
                + uColorB * specRim * (0.85 * sheen)
                + rimTint * fresnel * (0.95 * sheen);

            // Soft silhouette antialiasing blend at grazing edge
            float edgeAA = smoothstep(0.0, 0.14, ndotv);
            col = mix(bg, surface, clamp(edgeAA + 0.35, 0.0, 1.0));
        }
    }

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawFerrofluidFallback(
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
        val scale = 0.62f + config.p1 * 0.80f
        val baseR = minDim * 0.23f * scale
        val spike = baseR * (0.12f + config.p2 * 0.30f)

        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val bg = shaderRgbToColor(palette.bgColor)
        canvas.drawColor(bg)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Ambient studio glow/shadow
        val haloR = (baseR * 2.2f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, haloR,
            if (palette.isLight) {
                intArrayOf(0x28182438, Color.TRANSPARENT)
            } else {
                intArrayOf(shaderWithAlpha(colB, 85), Color.TRANSPARENT)
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, paint)

        // Spiky ferrofluid silhouette path
        val path = Path()
        val steps = 96
        val phase = t * (0.5f + config.p3 * 1.4f)
        for (i in 0..steps) {
            val ang = (i.toFloat() / steps) * (2.0 * PI).toFloat()
            val crown = 0.5f + 0.5f * sin(ang * 9f + phase) * cos(ang * 4f - phase * 0.7f)
            val rr = baseR + spike * crown * crown
            val px = cx + cos(ang) * rr
            val py = cy + sin(ang) * rr
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()

        paint.shader = RadialGradient(
            cx - baseR * 0.32f, cy - baseR * 0.35f, (baseR * 1.65f).coerceAtLeast(1f),
            intArrayOf(colA, colB, colC, if (palette.isLight) 0xFF3A4458.toInt() else 0xFF060912.toInt()),
            floatArrayOf(0f, 0.32f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, paint)

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.006f).coerceIn(1.5f, 4.5f)
            color = shaderWithAlpha(colA, 210)
        }
        canvas.drawPath(path, rimPaint)
    }

    // =========================================================================
    // 7. CHROMA TORUS — Refractive Liquid-Glass Ring
    // =========================================================================

    const val CHROMA_TORUS_AGSL = """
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

float mapTorus(float3 p, float tubeR, float tSpin, float pageTilt) {
    float3 q = p;
    q.xz = rot2(q.xz, tSpin * 0.55 + pageTilt);
    q.yz = rot2(q.yz, 0.58 + sin(tSpin * 0.42) * 0.38);
    q.xy = rot2(q.xy, tSpin * 0.24);

    float majorR = 0.84;
    float xzLen = length(q.xz);
    float2 tVec = float2(xzLen - majorR, q.y);
    float majorAng = xzLen > 0.0005 ? atan(q.z, q.x) : 0.0;
    float minorAng = length(tVec) > 0.0005 ? atan(tVec.y, tVec.x) : 0.0;

    // Subtle helical optical glass fluting along the torus creates crisp liquid-glass highlights
    float flute = sin(majorAng * 4.0 + minorAng * 3.0 - tSpin * 0.8) * (tubeR * 0.055);
    return (length(tVec) - (tubeR + flute)) * 0.82;
}

float3 calcTorusNormal(float3 p, float tubeR, float tSpin, float pageTilt) {
    float e = 0.0024;
    float2 k = float2(1.0, -1.0);
    float3 g = k.xyy * mapTorus(p + k.xyy * e, tubeR, tSpin, pageTilt) +
        k.yyx * mapTorus(p + k.yyx * e, tubeR, tSpin, pageTilt) +
        k.yxy * mapTorus(p + k.yxy * e, tubeR, tSpin, pageTilt) +
        k.xxx * mapTorus(p + k.xxx * e, tubeR, tSpin, pageTilt);
    float gLen = length(g);
    return gLen > 0.00001 ? (g / gLen) : float3(0.0, 0.0, 1.0);
}

float3 thinFilm(float phase) {
    return 0.5 + 0.5 * cos(6.283185 * (phase + float3(0.0, 0.33, 0.67)));
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.42;
    uv.y -= offsetY * (uResolution.y / minDim);

    float sizeScale = mix(0.62, 1.42, uP1);
    float tubeR = mix(0.17, 0.40, uP2);
    float tSpin = uTime * (0.20 + uP3 * 1.25);
    float dispersion = uP4;
    float sheen = mix(0.48, 1.48, uP5);
    float pageTilt = (uPageOffset - 0.5) * 1.10;

    float3 ro = float3(0.0, 0.0, 3.70 / sizeScale);
    float3 rd = normalize(float3(uv.x, -uv.y, -1.68));

    // Luminous backdrop (subtle caustic pools for both Dark OLED and Light Frost Pearl)
    float rBg = length(uv);
    float3 bg = uBgColor;
    if (uIsLight > 0.5) {
        float tintWave = 0.5 + 0.5 * sin(uv.x * 2.4 - uv.y * 2.8 + tSpin * 0.35);
        bg = mix(uBgColor, mix(uColorB, uColorC, tintWave) * 0.24 + uBgColor * 0.78, exp(-rBg * 1.35) * 0.55);
    } else {
        float pool = exp(-rBg * 2.15) * (0.20 * sheen);
        bg = uBgColor + mix(uColorC, uColorB, 0.5 + 0.5 * sin(uv.x * 3.0 + tSpin * 0.2)) * pool;
    }

    float rBound = 1.38;
    float bProj = dot(ro, rd);
    float cProj = dot(ro, ro) - rBound * rBound;
    float disc = bProj * bProj - cProj;

    float3 col = bg;
    if (disc > 0.0) {
        float t = max(0.0, -bProj - sqrt(max(disc, 0.0)));
        float tMax = -bProj + sqrt(max(disc, 0.0));
        bool hit = false;

        for (int i = 0; i < 42; i++) {
            float3 pos = ro + rd * t;
            float d = mapTorus(pos, tubeR, tSpin, pageTilt);
            if (d < 0.0020) {
                hit = true;
                break;
            }
            t += d;
            if (t > tMax) break;
        }

        if (hit) {
            float3 pos = ro + rd * t;
            float3 n = calcTorusNormal(pos, tubeR, tSpin, pageTilt);
            float3 v = -rd;
            float ndotv = max(dot(n, v), 0.0);
            float fresnel = pow(max(1.0 - ndotv, 0.0001), 2.8);

            // Thin-film soap-bubble iridescence modulated by viewing angle & surface orientation
            float filmPhase = ndotv * 1.55 + n.y * 0.35 + n.x * 0.25 + tSpin * 0.08;
            float3 rainbow = thinFilm(filmPhase);
            float3 paletteGrad = mix(uColorC, uColorB, 0.5 + 0.5 * n.y);
            float3 chroma = mix(paletteGrad, rainbow, dispersion * 0.78);

            // Simulated refractive glass interior transmission + caustics
            float3 refr = refract(rd, n, 0.72);
            float caustic = pow(max(0.5 + 0.5 * sin(refr.x * 9.0 + refr.y * 7.0 + tSpin * 0.7), 0.0001), 4.0);
            float3 innerGlass = mix(bg, chroma * (0.48 + 0.52 * caustic), 0.48 + 0.32 * (1.0 - ndotv));

            // Dual crisp studio specular reflections
            float3 l1 = normalize(float3(0.62, 0.78, 0.68));
            float3 l2 = normalize(float3(-0.75, -0.32, 0.55));
            float spec1 = pow(max(dot(n, normalize(l1 + v)), 0.0001), 72.0);
            float spec2 = pow(max(dot(n, normalize(l2 + v)), 0.0001), 28.0);

            // Secondary internal dispersion glint slightly offset in RGB
            float dispSpecR = pow(max(dot(n, normalize(l1 + v + float3(0.04, 0.0, 0.0))), 0.0001), 36.0);
            float dispSpecB = pow(max(dot(n, normalize(l1 + v - float3(0.04, 0.0, 0.0))), 0.0001), 36.0);
            float3 prismGlint = float3(dispSpecR, spec1 * 0.85, dispSpecB) * dispersion * 0.85;

            float3 glassCol = innerGlass
                + chroma * fresnel * (1.30 * sheen)
                + uColorA * (spec1 * 1.85 + spec2 * 0.55) * sheen
                + prismGlint * sheen;

            if (uIsLight > 0.5) {
                // Keep frosted light glass airy, crisp, and high-key
                glassCol = mix(glassCol, uColorA, fresnel * 0.25);
            }

            float edgeAA = smoothstep(0.0, 0.12, ndotv);
            col = mix(bg, glassCol, clamp(edgeAA + 0.45, 0.0, 1.0));
        }
    }

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawChromaTorusFallback(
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
        val scale = 0.62f + config.p1 * 0.80f
        val rx = minDim * 0.27f * scale
        val ry = rx * 0.72f
        val tubeW = minDim * (0.065f + config.p2 * 0.085f) * scale

        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val bg = shaderRgbToColor(palette.bgColor)

        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Ambient caustic pool
        val poolR = (rx * 1.9f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, poolR,
            intArrayOf(shaderWithAlpha(colB, if (palette.isLight) 75 else 105), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, poolR, paint)

        canvas.save()
        canvas.rotate(-22f + sin(t * 0.5f) * 8f, cx, cy)
        val oval = RectF(cx - rx, cy - ry, cx + rx, cy + ry)

        // Translucent iridescent glass tube stroke
        val tubePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = tubeW
            shader = LinearGradient(
                cx - rx, cy - ry, cx + rx, cy + ry,
                intArrayOf(
                    shaderWithAlpha(colB, 225),
                    shaderWithAlpha(colA, 240),
                    shaderWithAlpha(colC, 225),
                    shaderWithAlpha(colB, 210),
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawOval(oval, tubePaint)

        // Inner specular glass highlight rim
        val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (tubeW * 0.24f).coerceIn(2f, 8f)
            shader = LinearGradient(
                cx - rx, cy - ry, cx + rx, cy + ry,
                intArrayOf(Color.WHITE, shaderWithAlpha(colA, 140), Color.TRANSPARENT, shaderWithAlpha(colA, 200)),
                floatArrayOf(0f, 0.30f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawOval(oval, specPaint)
        canvas.restore()
    }

    // =========================================================================
    // 8. ABYSSAL GLOW — Bioluminescent Deep-Sea Jellyfish
    // =========================================================================

    const val ABYSSAL_GLOW_AGSL = """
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

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.44;
    uv.y -= offsetY * (uResolution.y / minDim);

    float sizeScale = mix(0.62, 1.42, uP1);
    float pulseSpeed = 0.45 + uP2 * 1.45;
    float filamentLen = mix(0.38, 1.15, uP3);
    float planktonAmt = uP4;
    float glowAmt = mix(0.50, 1.50, uP5);
    float parallax = (uPageOffset - 0.5) * 0.30;

    // Gentle living propulsion cycle (contraction pushes upward, relaxation glides)
    float phase = uTime * pulseSpeed;
    float contract = sin(phase);
    float bobY = sin(phase - 1.15) * 0.032;
    float bank = sin(phase * 0.38) * 0.08 + parallax * 0.28;
    float cb = cos(bank);
    float sb = sin(bank);

    // Local jellyfish coordinates: origin at bell center, negative y = top of dome, positive y = tentacles
    float2 p = (uv - float2(parallax * 0.06, bobY)) / sizeScale;
    p = float2(p.x * cb - p.y * sb, p.x * sb + p.y * cb);

    // Deep abyssal vertical water gradient + faint top-down bioluminescent shimmer
    float3 col = uBgColor + uColorC * exp(-max(uv.y + 0.85, 0.0) * 2.2) * 0.06 + float3(0.0) * uIsLight;

    // 1. Translucent domed bell (breathes wider/narrower during propulsion pulse)
    float bellW = 0.255 * (1.0 - 0.11 * contract);
    float bellH = 0.195 * (1.0 + 0.09 * contract);
    float2 bellBase = float2(0.0, -0.10);
    float2 bp = p - bellBase;

    // Smooth dome curve: parabolic/elliptical crown with gently flared undulating margin skirt
    float nx = bp.x / max(bellW, 0.01);
    float domeTopY = -bellH * sqrt(max(1.0 - clamp(nx * nx, 0.0, 1.0), 0.0));
    float marginWave = 0.014 * sin(nx * 12.0 + phase * 1.2) * (1.0 - nx * nx * 0.5);
    float bellBottomY = 0.025 + marginWave + 0.016 * contract * (nx * nx);

    // Distance to bell boundary & interior fill
    float insideX = smoothstep(1.06, 0.96, abs(nx));
    float belowTop = smoothstep(domeTopY - 0.014, domeTopY + 0.014, bp.y);
    float aboveBot = smoothstep(bellBottomY + 0.016, bellBottomY - 0.014, bp.y);
    float inBell = insideX * belowTop * aboveBot;

    // Curved dome outer rim glow (strongest near grazing silhouette edges)
    float domeDist = abs(bp.y - domeTopY);
    float domeRim = exp(-domeDist * 48.0) * smoothstep(1.08, 0.94, abs(nx));
    float sideEdge = pow(max(abs(nx), 0.0001), 2.4) * inBell;
    float marginRim = exp(-abs(bp.y - bellBottomY) * 52.0) * smoothstep(1.05, 0.90, abs(nx));

    // 8 luminous internal radial canals curving down the translucent bell
    float canalWave = pow(max(0.5 + 0.5 * cos(nx * 25.13), 0.0001), 5.0);
    float radialCanals = canalWave * inBell * smoothstep(domeTopY - 0.01, bellBottomY, bp.y);

    // Warm/incandescent bioluminescent central organ (manubrium / horseshoe gonads)
    float2 organP = bp - float2(0.0, -bellH * 0.34);
    float organD = length(float2(organP.x * 1.45, organP.y * 1.85));
    float organGlow = exp(-organD * 14.0) * inBell;

    // Compose luminous translucent bell
    float3 bellCol = uColorC * inBell * 0.42
        + uColorB * (sideEdge * 0.95 + radialCanals * 0.65 + domeRim * 1.15)
        + uColorA * (domeRim * 0.95 + marginRim * 1.25 + organGlow * 1.40);
    // Soft ambient bioluminescent aura around the bell
    float bellAura = exp(-length(bp * float2(1.0, 1.35)) * 4.2);
    col += (bellCol + mix(uColorC, uColorB, 0.55) * bellAura * 0.34) * glowAmt;

    // 2. Trailing luminous oral arms & gossamer tentacles (7 independent undulating strands)
    float tentacleStart = bellBase.y + 0.01;
    if (p.y > tentacleStart - 0.04 && p.y < tentacleStart + filamentLen + 0.16) {
        float ty = max(p.y - tentacleStart, 0.0);
        float lenNorm = clamp(ty / max(filamentLen, 0.05), 0.0, 1.0);
        float envY = smoothstep(0.0, 0.05, ty) * pow(max(1.0 - lenNorm, 0.0001), 1.35);

        for (int k = 0; k < 7; k++) {
            float fk = (float(k) - 3.0) / 3.0; // -1..+1 across bell margin
            float anchorX = fk * bellW * 0.78;
            float isOralArm = smoothstep(0.65, 0.0, abs(fk));
            float freq = 5.5 + abs(fk) * 3.8;
            float sway = sin(ty * freq - phase * 1.45 + fk * 2.4) * (0.025 + ty * 0.095)
                + cos(ty * (freq * 0.55) - phase * 0.85 + fk * 4.1) * (0.015 + ty * 0.045);
            // Slight inward graceful convergence as tentacles trail down
            float strandX = anchorX * (1.0 - lenNorm * 0.28) + sway;
            float dx = abs(p.x - strandX);

            // Oral arms are ruffled luminous ribbons; outer tentacles are ultra-fine glowing threads
            float width = mix(0.0055, 0.017, isOralArm) * (1.0 - lenNorm * 0.55);
            float strandDx = dx / max(width, 0.002);
            float coreStrand = exp(-(strandDx * strandDx));
            float haloStrand = exp(-dx / max(width * 3.8, 0.008)) * 0.38;

            // Bioluminescent wave pulses traveling down each filament
            float bioWave = 0.55 + 0.45 * sin(ty * 14.0 - phase * 2.4 + fk * 3.1);
            float3 strandCol = mix(uColorB, uColorA, coreStrand * 0.72 * bioWave);
            strandCol = mix(uColorC, strandCol, 0.35 + 0.65 * (1.0 - lenNorm * 0.65));

            col += strandCol * (coreStrand * 0.78 + haloStrand) * envY * (0.55 + 0.45 * isOralArm) * glowAmt;
        }
    }

    // 3. Drifting bioluminescent deep-sea plankton micro-sparks
    if (planktonAmt > 0.01) {
        float2 pUv = uv + float2(parallax * 0.16, uTime * 0.032 * pulseSpeed);
        float2 g1 = pUv * 18.0;
        float2 id1 = floor(g1);
        float2 f1 = fract(g1) - 0.5;
        float r1 = hash21(id1 + 9.3);
        if (r1 > mix(0.985, 0.86, planktonAmt)) {
            float2 drift = float2(
                sin(uTime * 0.65 + r1 * 40.0),
                cos(uTime * 0.52 + r1 * 72.0)
            ) * 0.24;
            float d = length(f1 - drift);
            float spark = exp(-d * 10.5) * (0.55 + 0.45 * sin(uTime * 2.2 + r1 * 80.0));
            col += mix(uColorB, uColorA, fract(r1 * 37.3)) * spark * 0.95 * glowAmt;
        }

        float2 pUv2 = uv + float2(parallax * 0.28, uTime * 0.055 * pulseSpeed);
        float2 g2 = pUv2 * 34.0;
        float2 id2 = floor(g2);
        float2 f2 = fract(g2) - 0.5;
        float r2 = hash21(id2 + 61.7);
        if (r2 > mix(0.990, 0.90, planktonAmt)) {
            float d2 = length(f2);
            float spark2 = smoothstep(0.22, 0.02, d2) * (0.5 + 0.5 * sin(uTime * 1.9 + r2 * 95.0));
            col += uColorB * spark2 * spark2 * 0.65 * glowAmt;
        }
    }

    float3 mapped = acesToneMap(col);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.94));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawAbyssalGlowFallback(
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
        val cy = h * (0.42f + (config.p6 - 0.5f) * 0.36f)
        val scale = 0.62f + config.p1 * 0.80f
        val bellRx = minDim * 0.23f * scale
        val bellRy = minDim * 0.17f * scale

        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        canvas.drawColor(shaderRgbToColor(palette.bgColor))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Bioluminescent aura
        val auraR = (bellRx * 2.3f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, auraR,
            intArrayOf(shaderWithAlpha(colB, 115), shaderWithAlpha(colC, 45), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, auraR, paint)

        // Trailing filaments
        val tentacleLen = minDim * (0.34f + config.p3 * 0.42f) * scale
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path()
        for (k in -3..3) {
            val fk = k / 3f
            val sx = cx + fk * bellRx * 0.72f
            val sy = cy + bellRy * 0.10f
            path.reset()
            path.moveTo(sx, sy)
            val steps = 20
            for (s in 1..steps) {
                val u = s.toFloat() / steps
                val px = sx * (1f - u * 0.18f) + cx * (u * 0.18f) +
                    sin(u * 7.5f - t * 1.4f + fk * 2.5f) * bellRx * (0.10f + u * 0.18f)
                val py = sy + u * tentacleLen
                path.lineTo(px, py)
            }
            strokePaint.strokeWidth = (minDim * (0.010f - kotlin.math.abs(fk) * 0.005f)).coerceAtLeast(1.4f)
            strokePaint.shader = LinearGradient(
                sx, sy, sx, sy + tentacleLen,
                intArrayOf(shaderWithAlpha(colA, 220), shaderWithAlpha(colB, 155), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(path, strokePaint)
        }

        // Translucent bell dome
        val bellPath = Path().apply {
            moveTo(cx - bellRx, cy + bellRy * 0.12f)
            cubicTo(cx - bellRx * 0.95f, cy - bellRy * 1.18f, cx + bellRx * 0.95f, cy - bellRy * 1.18f, cx + bellRx, cy + bellRy * 0.12f)
            quadTo(cx, cy + bellRy * 0.28f, cx - bellRx, cy + bellRy * 0.12f)
            close()
        }
        paint.shader = RadialGradient(
            cx, cy - bellRy * 0.35f, (bellRx * 1.15f).coerceAtLeast(1f),
            intArrayOf(shaderWithAlpha(colA, 220), shaderWithAlpha(colB, 165), shaderWithAlpha(colC, 125)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(bellPath, paint)

        strokePaint.shader = null
        strokePaint.strokeWidth = (minDim * 0.006f).coerceIn(1.5f, 4.5f)
        strokePaint.color = shaderWithAlpha(colA, 235)
        canvas.drawPath(bellPath, strokePaint)

        drawFallbackStarfield(canvas, w, h, config.p4 * 0.7f, seed = 41.3f)
    }

    // =========================================================================
    // 9. SILK INK — Curl-Noise Fluid Smoke
    // =========================================================================

    const val SILK_INK_AGSL = """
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

float fbmSilk(float2 p) {
    float v = 0.0;
    float a = 0.54;
    for (int i = 0; i < 3; i++) {
        v += a * noise2(p);
        p = float2(p.x * 1.62 - p.y * 1.20, p.x * 1.20 + p.y * 1.62) + float2(11.7, 23.3);
        a *= 0.49;
    }
    return v;
}

float silkHeight(float2 p, float curlAmt, float tFlow) {
    float2 q = float2(
        fbmSilk(p + float2(0.0, tFlow * 0.22)),
        fbmSilk(p + float2(5.2, 1.3 - tFlow * 0.18))
    );
    float2 r = float2(
        fbmSilk(p + curlAmt * q + float2(1.7 + tFlow * 0.16, 9.2)),
        fbmSilk(p + curlAmt * q + float2(8.3, 2.8 - tFlow * 0.14))
    );
    return fbmSilk(p + (curlAmt * 1.15) * r);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    float scale = mix(3.2, 1.25, uP1);
    float curlAmt = mix(0.85, 2.35, uP2);
    float tFlow = uTime * (0.12 + uP3 * 0.72);
    float sheenAmt = mix(0.25, 1.45, uP4);
    float contrast = mix(0.55, 1.55, uP5);
    float driftAng = uP6 * 6.283185 + (uPageOffset - 0.5) * 0.65;

    float ca = cos(driftAng);
    float sa = sin(driftAng);
    float2 rotUv = float2(uv.x * ca - uv.y * sa, uv.x * sa + uv.y * ca);
    float2 p = rotUv * scale + float2((uPageOffset - 0.5) * 0.45, 0.0);

    // Sample warped silk height + finite-difference surface normal for macro 3D fabric folds
    float eps = 0.018;
    float h0 = silkHeight(p, curlAmt, tFlow);
    float hx = silkHeight(p + float2(eps, 0.0), curlAmt, tFlow);
    float hy = silkHeight(p + float2(0.0, eps), curlAmt, tFlow);

    float3 n = normalize(float3((h0 - hx) * (16.0 * contrast), (h0 - hy) * (16.0 * contrast), 1.0));
    float3 lightDir = normalize(float3(0.45, 0.65, 0.62));
    float3 viewDir = float3(0.0, 0.0, 1.0);
    float3 halfV = normalize(lightDir + viewDir);

    float diff = clamp(dot(n, lightDir) * 0.5 + 0.5, 0.0, 1.0);
    float spec = pow(max(dot(n, halfV), 0.0001), 26.0);
    float rimFold = pow(max(1.0 - n.z, 0.0001), 1.65);

    // Sculpted silky tonal ramp across fold elevation & surface curvature
    float foldVal = clamp((h0 - 0.18) * (1.35 * contrast), 0.0, 1.0);
    float3 col;
    if (uIsLight > 0.5) {
        // Creamy high-key translucent liquid silk folds
        col = mix(uBgColor, uColorC, smoothstep(0.10, 0.62, foldVal) * 0.42);
        col = mix(col, uColorB, smoothstep(0.32, 0.85, foldVal * diff) * 0.62);
        col = mix(col, uColorA, clamp(spec * 0.95 * sheenAmt + rimFold * 0.45, 0.0, 0.92));
    } else {
        // Deep OLED velvety obsidian with glowing metallic fold crests
        col = mix(uBgColor, uColorC, smoothstep(0.08, 0.56, foldVal));
        col = mix(col, uColorB, smoothstep(0.38, 0.84, foldVal) * (0.45 + 0.55 * diff));
        col += mix(uColorB, uColorA, 0.72) * rimFold * (0.58 * sheenAmt) * smoothstep(0.22, 0.78, foldVal);
        col += uColorA * spec * (0.95 * sheenAmt);
    }

    float3 mapped = uIsLight > 0.5 ? clamp(col, 0.0, 1.0) : acesToneMap(col);
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawSilkInkFallback(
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

        canvas.drawColor(bg)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Layered sweeping silk ink ribbons
        val path = Path()
        val crest = Path()
        val phase = t * (0.4f + config.p3 * 0.9f)
        for (layer in 0..3) {
            val baseY = h * (0.20f + layer * 0.21f)
            val amp = h * (0.07f + config.p2 * 0.06f)
            val thick = h * 0.24f
            path.reset()
            crest.reset()
            val steps = 36
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = u * w
                val y = baseY + sin(u * 5.2f + phase + layer * 1.4f) * amp +
                    cos(u * 8.4f - phase * 0.6f + layer) * amp * 0.35f
                if (i == 0) {
                    path.moveTo(x, y)
                    crest.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                    crest.lineTo(x, y)
                }
            }
            for (i in steps downTo 0) {
                val u = i.toFloat() / steps
                val x = u * w
                val y = baseY + thick + sin(u * 4.8f + phase + layer * 1.4f + 0.7f) * amp * 0.8f
                path.lineTo(x, y)
            }
            path.close()

            fillPaint.shader = LinearGradient(
                0f, baseY - amp, 0f, baseY + thick + amp,
                intArrayOf(
                    shaderWithAlpha(if (layer % 2 == 0) colB else colC, if (palette.isLight) 115 else 155),
                    shaderWithAlpha(colC, if (palette.isLight) 55 else 75),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(path, fillPaint)

            strokePaint.strokeWidth = (minDim * 0.005f).coerceIn(1.5f, 4.5f)
            strokePaint.color = shaderWithAlpha(colA, (125 + config.p4 * 105).toInt().coerceIn(80, 235))
            canvas.drawPath(crest, strokePaint)
        }
    }

    // =========================================================================
    // 10. TOPO PULSE — Living Elevation Contours (Zero fwidth, Exact Gradient AA)
    // =========================================================================

    const val TOPO_PULSE_AGSL = """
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
    // Quintic Hermite interpolation -> C2-continuous smooth topographic contours (zero grid kinks!)
    float2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(
        mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
        mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x),
        u.y
    );
}

float terrainHeight(float2 p, float relief, float tWave) {
    float h = 0.0;
    float a = 0.56;
    float2 q = p;
    for (int i = 0; i < 3; i++) {
        float drift = tWave * (0.22 + float(i) * 0.08);
        h += a * noise2(q + float2(drift, -drift * 0.65));
        q = float2(q.x * 1.56 - q.y * 1.14, q.x * 1.14 + q.y * 1.56) + float2(14.3, 8.7);
        a *= mix(0.36, 0.56, relief);
    }
    // Gentle rolling topographic breathing wave
    h += 0.045 * sin(p.x * 1.1 + p.y * 0.9 - tWave * 0.9);
    return h;
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    float levels = mix(9.0, 26.0, uP1);
    float relief = uP2;
    float tWave = uTime * (0.08 + uP3 * 0.58);
    float lineWeight = mix(0.85, 2.35, uP4);
    float pulseAmt = uP5;
    float zoom = mix(2.75, 1.15, uP6);

    float2 p = uv * zoom + float2((uPageOffset - 0.5) * 0.55, 0.0);

    // Analytic finite-difference gradient in exact pixel units (zero fwidth needed!)
    float eps = zoom / max(minDim, 1.0);
    float h = terrainHeight(p, relief, tWave);
    float hx = terrainHeight(p + float2(eps, 0.0), relief, tWave);
    float hy = terrainHeight(p + float2(0.0, eps), relief, tWave);
    float gradPerPx = max(length(float2(hx - h, hy - h)), 0.00008);

    // Minor contour isoline distance in exact screen pixels
    float scaled = h * levels;
    float distMinorPx = abs(fract(scaled + 0.5) - 0.5) / max(gradPerPx * levels, 0.0005);
    float minorLine = 1.0 - smoothstep(lineWeight * 0.45, lineWeight * 0.45 + 1.25, distMinorPx);

    // Major index contour every 5th elevation band (crisp bold architectural anchor)
    float majorLevels = levels * 0.20;
    float distMajorPx = abs(fract(h * majorLevels + 0.5) - 0.5) / max(gradPerPx * majorLevels, 0.0005);
    float majorLine = 1.0 - smoothstep(lineWeight * 0.82, lineWeight * 0.82 + 1.35, distMajorPx);

    // Travelling lidar elevation wave sweeping smoothly from valleys up to mountain peaks
    float wavePhase = fract(tWave * 0.36);
    float dWave = abs(fract(h * 1.15 - wavePhase + 0.5) - 0.5) / 0.075;
    float lidarPulse = exp(-(dWave * dWave)) * pulseAmt;

    // Subtle elevation fill tint (gentle architectural topographic shading)
    float elevNorm = clamp((h - 0.15) * 1.25, 0.0, 1.0);
    float3 col;
    if (uIsLight > 0.5) {
        // Tactile drafting paper with crisp architectural ink contours + coral lidar highlight
        float3 paperShade = mix(uBgColor * 0.96, uBgColor, elevNorm);
        float3 minorCol = uColorC;
        float3 majorCol = mix(uColorB, uColorA, lidarPulse * 0.85);
        col = mix(paperShade, minorCol, minorLine * 0.44);
        col = mix(col, majorCol, majorLine * 0.88);
        col = mix(col, uColorA, minorLine * lidarPulse * 0.55);
    } else {
        // OLED tactical radar topography with glowing index contours & sweeping elevation pulse
        float3 baseFill = uBgColor + uColorC * elevNorm * 0.24;
        float3 minorCol = mix(uColorC, uColorB, 0.42 + 0.58 * elevNorm);
        float3 majorCol = mix(uColorB, uColorA, 0.45 + 0.55 * lidarPulse);
        col = baseFill
            + minorCol * minorLine * (0.46 + 0.58 * lidarPulse)
            + majorCol * majorLine * (0.95 + 0.65 * lidarPulse)
            + uColorB * lidarPulse * 0.085;
    }

    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(col + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawTopoPulseFallback(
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

        canvas.drawColor(bg)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val path = Path()

        // Two offset topographic peaks with nested smooth elevation rings
        val peaks = arrayOf(
            floatArrayOf(w * 0.34f, h * 0.36f),
            floatArrayOf(w * 0.68f, h * 0.68f),
        )
        val ringCount = (6 + (config.p1 * 6f).toInt()).coerceIn(6, 12)
        val phase = t * (0.2f + config.p3 * 0.7f)
        val baseStroke = (minDim * (0.0025f + config.p4 * 0.003f)).coerceIn(1f, 3.8f)

        for (peakIdx in peaks.indices) {
            val px0 = peaks[peakIdx][0]
            val py0 = peaks[peakIdx][1]
            for (rIdx in 1..ringCount) {
                val baseR = minDim * (0.055f + rIdx * 0.052f)
                val isMajor = rIdx % 3 == 0
                path.reset()
                val segs = 48
                for (s in 0..segs) {
                    val ang = (s.toFloat() / segs) * (2.0 * PI).toFloat()
                    val warp = 1f + 0.16f * sin(ang * 2f + peakIdx * 1.8f + phase * 0.6f) +
                        0.09f * cos(ang * 3f - rIdx * 0.25f)
                    val rx = px0 + cos(ang) * baseR * warp
                    val ry = py0 + sin(ang) * baseR * warp * 0.82f
                    if (s == 0) path.moveTo(rx, ry) else path.lineTo(rx, ry)
                }
                path.close()
                strokePaint.strokeWidth = if (isMajor) baseStroke * 1.65f else baseStroke
                strokePaint.color = when {
                    isMajor && rIdx == 6 -> shaderWithAlpha(colA, if (palette.isLight) 215 else 235)
                    isMajor -> shaderWithAlpha(colB, if (palette.isLight) 195 else 210)
                    else -> shaderWithAlpha(colC, if (palette.isLight) 115 else 155)
                }
                canvas.drawPath(path, strokePaint)
            }
        }
    }
}
