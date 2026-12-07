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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GPU AGSL RuntimeShaders + Canvas fallbacks for the 5 cosmic procedural wallpapers:
 *  1. Totality (Solar Eclipse & Living Corona)
 *  2. Orbital Horizon (Planetary Limb from Low Orbit, Solar-Synced)
 *  3. Wormhole (Einstein–Rosen Spacetime Throat)
 *  4. Pulsar (Rotating Neutron Star & Dipole Magnetic Field)
 *  5. Nebula Forge (Volumetric Deep-Space Pillars)
 */
internal object CosmicShaderWallpapers {

    // =========================================================================
    // 1. TOTALITY — Solar Eclipse & Living Corona
    // =========================================================================

    const val SOLAR_ECLIPSE_AGSL = """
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

float hash31(float3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(float3 p) {
    float3 i = floor(p);
    float3 f = fract(p);
    float3 u = f * f * (3.0 - 2.0 * f);

    float n000 = hash31(i + float3(0.0, 0.0, 0.0));
    float n100 = hash31(i + float3(1.0, 0.0, 0.0));
    float n010 = hash31(i + float3(0.0, 1.0, 0.0));
    float n110 = hash31(i + float3(1.0, 1.0, 0.0));
    float n001 = hash31(i + float3(0.0, 0.0, 1.0));
    float n101 = hash31(i + float3(1.0, 0.0, 1.0));
    float n011 = hash31(i + float3(0.0, 1.0, 1.0));
    float n111 = hash31(i + float3(1.0, 1.0, 1.0));

    float nx00 = mix(n000, n100, u.x);
    float nx10 = mix(n010, n110, u.x);
    float nx01 = mix(n001, n101, u.x);
    float nx11 = mix(n011, n111, u.x);
    return mix(mix(nx00, nx10, u.y), mix(nx01, nx11, u.y), u.z);
}

float fbm3(float3 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * noise3(p);
        p = p * 2.03 + float3(13.7, 29.3, 7.1);
        a *= 0.49;
    }
    return v;
}

float3 starfield2D(float2 uv, float density, float t) {
    if (density <= 0.01) return float3(0.0);
    float3 col = float3(0.0);
    float2 g1 = uv * 42.0;
    float2 id1 = floor(g1);
    float2 f1 = fract(g1) - 0.5;
    float r1 = hash21(id1);
    float th1 = mix(0.996, 0.962, density);
    if (r1 > th1) {
        float2 jit = (float2(hash21(id1 + 11.7), hash21(id1 + 47.3)) - 0.5) * 0.62;
        float d = length(f1 - jit);
        float b = smoothstep(0.16, 0.015, d);
        float tw = 0.82 + 0.18 * sin(t * 1.6 + r1 * 110.0);
        float3 tint = mix(float3(0.76, 0.88, 1.0), float3(1.0, 0.90, 0.78), fract(r1 * 43.1));
        col += tint * b * b * tw * 1.05;
    }
    float2 g2 = uv * 86.0;
    float2 id2 = floor(g2);
    float2 f2 = fract(g2) - 0.5;
    float r2 = hash21(id2 + 83.1);
    float th2 = mix(0.995, 0.955, density);
    if (r2 > th2) {
        float b2 = smoothstep(0.18, 0.02, length(f2));
        col += float3(0.84, 0.90, 1.0) * b2 * b2 * 0.44;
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

    float sizeScale = mix(0.60, 1.45, uP1);
    float phase = uP2;
    float coronaAmt = mix(0.35, 1.45, uP3);
    float speed = uP4 * 1.45;
    float starAmt = uP5;
    float parallax = (uPageOffset - 0.5) * 0.28;

    float2 p = uv / sizeScale;
    float r = length(p);
    float2 dir = r > 0.0005 ? (p / r) : float2(1.0, 0.0);

    float sunR = 0.215;
    float moonR = 0.212;

    // Moon offset shifts smoothly from partial crescent (phase=0) to centered totality (phase=1)
    float sep = (1.0 - smoothstep(0.0, 0.96, phase)) * 0.21;
    float beadAngle = 2.38 + parallax;
    float2 beadDir = float2(cos(beadAngle), sin(beadAngle));
    float2 moonCenter = -beadDir * sep;
    float moonDist = length(p - moonCenter);

    // Seamless polar streamer coordinates on unit circle (zero atan branch seam)
    float radialLog = log(max(r / sunR, 0.25));
    float tFlow = uTime * 0.28 * speed;
    float3 q1 = float3(dir.x * 2.8, dir.y * 2.8, radialLog * 1.55 - tFlow);
    float n1 = fbm3(q1);
    float3 q2 = float3(dir.x * 6.2 + n1 * 0.9, dir.y * 6.2 - n1 * 0.9, radialLog * 2.9 - tFlow * 1.45);
    float n2 = fbm3(q2);

    // Sculpted equatorial coronal helmet streamers (stretched slightly along tilted magnetic equator)
    float tiltA = -0.34 + parallax * 0.35;
    float ca = cos(tiltA);
    float sa = sin(tiltA);
    float2 rotDir = float2(dir.x * ca - dir.y * sa, dir.x * sa + dir.y * ca);
    float eqStretch = 0.55 + 0.65 * pow(max(1.0 - abs(rotDir.y), 0.0001), 1.6);
    float polarPlume = 0.45 + 0.55 * sin(atan(rotDir.y, rotDir.x) * 14.0 + n1 * 3.5);

    float distOut = max(r - sunR, 0.0);
    float rays = mix(0.35, 1.35, smoothstep(0.20, 0.85, n1 * 0.62 + n2 * 0.38));
    float innerCorona = exp(-distOut * 9.5) * (0.65 + 0.55 * n2);
    float midCorona = exp(-distOut * (3.1 / eqStretch)) * rays * (0.65 + 0.35 * polarPlume);
    float outerVeil = exp(-distOut * 1.65) * (0.28 + 0.45 * n1) * eqStretch;

    // Delicate arcing magnetic solar prominences hugging the chromosphere
    float promDx = (r - (sunR + 0.012)) / 0.022;
    float promBand = exp(-(promDx * promDx));
    float promLoops = smoothstep(0.56, 0.84, fbm3(float3(dir.x * 9.5, dir.y * 9.5, tFlow * 0.7 + 4.2)));
    float prominence = promBand * promLoops;

    // Photosphere edge (visible crescent when phase < totality)
    float sunDisc = smoothstep(sunR + 0.004, sunR - 0.004, r);
    float moonMask = smoothstep(moonR - 0.0035, moonR + 0.0035, moonDist);

    // Razor chromosphere rim right outside the lunar shadow
    float rimDist = abs(moonDist - moonR) / 0.0085;
    float chromoRim = exp(-(rimDist * rimDist)) * smoothstep(sunR + 0.06, sunR - 0.02, r);

    // Diamond-ring Baily's bead flare peaking near totality (phase ~0.55..0.95)
    float2 beadPos = beadDir * sunR;
    float beadD = length(p - beadPos);
    float beadStrength = smoothstep(0.25, 0.72, phase) * (1.0 - smoothstep(0.90, 1.0, phase) * 0.75);
    float beadCore = exp(-beadD * 22.0) * 1.85 + exp(-beadD * 6.5) * 0.42;
    // Subtle 4-point diffraction cross on the diamond flare
    float2 bp = p - beadPos;
    float2 bpRot = float2(bp.x * 0.707 - bp.y * 0.707, bp.x * 0.707 + bp.y * 0.707);
    float spikeA = exp(-abs(bpRot.y) * 95.0) * exp(-abs(bpRot.x) * 4.2);
    float spikeB = exp(-abs(bpRot.x) * 95.0) * exp(-abs(bpRot.y) * 4.2);
    float diamondFlare = (beadCore + (spikeA + spikeB) * 0.95) * beadStrength;

    float3 col = uBgColor + float3(0.0) * uIsLight;

    // Starfield behind outer space (dimmed inside bright corona)
    float starMask = smoothstep(sunR * 1.15, sunR * 2.5, r) * moonMask;
    col += starfield2D(uv + float2(parallax * 0.12, 0.0), starAmt, uTime) * starMask;

    // Compose corona (masked cleanly by the lunar silhouette)
    float3 coronaCol = uColorC * outerVeil * 0.65
        + mix(uColorC, uColorB, 0.68) * midCorona * 0.95
        + mix(uColorB, uColorA, 0.78) * innerCorona * 1.35;
    col += coronaCol * coronaAmt * moonMask;

    // Chromospheric prominences & razor rim
    col += mix(uColorC, uColorB, 0.45) * prominence * 1.45 * coronaAmt * moonMask;
    col += mix(uColorB, uColorA, 0.85) * chromoRim * 1.15 * coronaAmt;

    // Exposed solar photosphere crescent
    col += uColorA * sunDisc * moonMask * 2.2;

    // Subtle earthshine / lunar limb texture on the dark moon face (ultra-dark OLED)
    float moonFace = 1.0 - moonMask;
    float maria = fbm3(float3((p - moonCenter) * 14.0, 1.5));
    float limbShade = smoothstep(0.0, moonR, moonDist);
    col += uColorB * moonFace * (0.010 + 0.012 * maria) * limbShade * coronaAmt;

    // Blazing diamond-ring flare sits optically in front
    col += mix(uColorB, uColorA, 0.82) * diamondFlare * (0.85 + 0.35 * coronaAmt);

    float3 mapped = acesToneMap(col);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.94));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawSolarEclipseFallback(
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
        val cx = w * 0.5f
        val cy = h * (0.5f + (config.p6 - 0.5f) * 0.44f)
        val scale = 0.60f + config.p1 * 0.85f
        val corona = 0.35f + config.p3 * 1.10f
        val r = minDim * 0.21f * scale
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)

        canvas.drawColor(Color.BLACK)
        drawFallbackStarfield(canvas, w, h, config.p5, seed = 3.1f, excludeCx = cx, excludeCy = cy, excludeRadius = r * 1.45f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Outer coronal veil
        val haloR = (r * 3.1f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(
                shaderWithAlpha(colB, (165 * corona).toInt().coerceIn(40, 230)),
                shaderWithAlpha(colC, (85 * corona).toInt().coerceIn(20, 150)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.28f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, paint)

        // Equatorial coronal streamer wings
        canvas.save()
        canvas.rotate(-19f + (pageOffset - 0.5f) * 14f, cx, cy)
        val wingRect = RectF(cx - r * 2.65f, cy - r * 1.28f, cx + r * 2.65f, cy + r * 1.28f)
        paint.shader = RadialGradient(
            cx, cy, (r * 2.65f).coerceAtLeast(1f),
            intArrayOf(
                shaderWithAlpha(colA, (130 * corona).toInt().coerceIn(40, 210)),
                shaderWithAlpha(colB, (70 * corona).toInt().coerceIn(20, 130)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.28f, 0.60f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(wingRect, paint)
        canvas.restore()

        // Inner incandescent rim
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (r * 0.08f).coerceIn(2f, 9f)
            color = shaderWithAlpha(colA, 235)
        }
        canvas.drawCircle(cx, cy, r * 1.02f, rimPaint)

        // Pure OLED lunar silhouette
        paint.shader = null
        paint.color = Color.BLACK
        val sep = (1f - config.p2) * r * 0.72f
        val beadAngle = 2.38f + (pageOffset - 0.5f) * 0.25f
        val mx = cx - cos(beadAngle) * sep
        val my = cy - sin(beadAngle) * sep
        canvas.drawCircle(mx, my, r * 0.99f, paint)

        // Diamond-ring flare on upper-left limb
        val bx = cx + cos(beadAngle) * r
        val by = cy + sin(beadAngle) * r
        val flareR = (r * 0.95f * (0.55f + 0.45f * sin(t * 0.8f) * 0.08f)).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            bx, by, flareR,
            intArrayOf(Color.WHITE, shaderWithAlpha(colA, 210), shaderWithAlpha(colB, 90), Color.TRANSPARENT),
            floatArrayOf(0f, 0.18f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(bx, by, flareR, paint)
    }

    // =========================================================================
    // 2. ORBITAL HORIZON — Planetary Limb from Low Orbit (Solar-Synced)
    // =========================================================================

    const val ORBITAL_HORIZON_AGSL = """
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

float hash31(float3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(float3 p) {
    float3 i = floor(p);
    float3 f = fract(p);
    float3 u = f * f * (3.0 - 2.0 * f);

    float n000 = hash31(i + float3(0.0, 0.0, 0.0));
    float n100 = hash31(i + float3(1.0, 0.0, 0.0));
    float n010 = hash31(i + float3(0.0, 1.0, 0.0));
    float n110 = hash31(i + float3(1.0, 1.0, 0.0));
    float n001 = hash31(i + float3(0.0, 0.0, 1.0));
    float n101 = hash31(i + float3(1.0, 0.0, 1.0));
    float n011 = hash31(i + float3(0.0, 1.0, 1.0));
    float n111 = hash31(i + float3(1.0, 1.0, 1.0));

    float nx00 = mix(n000, n100, u.x);
    float nx10 = mix(n010, n110, u.x);
    float nx01 = mix(n001, n101, u.x);
    float nx11 = mix(n011, n111, u.x);
    return mix(mix(nx00, nx10, u.y), mix(nx01, nx11, u.y), u.z);
}

float fbm3(float3 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * noise3(p);
        p = p * 2.05 + float3(11.3, 23.1, 17.9);
        a *= 0.49;
    }
    return v;
}

float3 orbitalStars(float2 uv, float density, float t) {
    if (density <= 0.01) return float3(0.0);
    float3 col = float3(0.0);
    float2 g1 = uv * 46.0;
    float2 id1 = floor(g1);
    float2 f1 = fract(g1) - 0.5;
    float r1 = hash21(id1);
    float th1 = mix(0.996, 0.958, density);
    if (r1 > th1) {
        float2 jit = (float2(hash21(id1 + 19.3), hash21(id1 + 61.7)) - 0.5) * 0.64;
        float b = smoothstep(0.15, 0.015, length(f1 - jit));
        float tw = 0.84 + 0.16 * sin(t * 1.4 + r1 * 90.0);
        float3 tint = mix(float3(0.75, 0.87, 1.0), float3(1.0, 0.92, 0.80), fract(r1 * 53.7));
        col += tint * b * b * tw * 1.15;
    }
    float2 g2 = uv * 98.0;
    float2 id2 = floor(g2);
    float2 f2 = fract(g2) - 0.5;
    float r2 = hash21(id2 + 71.9);
    float th2 = mix(0.995, 0.952, density);
    if (r2 > th2) {
        float b2 = smoothstep(0.17, 0.02, length(f2));
        col += float3(0.86, 0.92, 1.0) * b2 * b2 * 0.48;
    }
    return col;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    float sunCycle = uP1; // 0.25 sunrise, 0.50 noon, 0.75 sunset, 0/1 midnight
    float atmoStrength = mix(0.45, 1.55, uP2);
    float cloudAmt = uP3;
    float drift = uP4 * 0.95;
    float starAmt = uP5;
    float horizonShift = (uP6 - 0.5) * 0.42;
    float parallax = (uPageOffset - 0.5) * 0.42;

    // Gentle orbital camera tilt for classic ISS horizon framing
    float roll = -0.11 + parallax * 0.12;
    float cr = cos(roll);
    float sr = sin(roll);
    float2 ruv = float2(uv.x * cr - uv.y * sr, uv.x * sr + uv.y * cr);

    // Ray-sphere setup: large planet nestled below center
    float3 ro = float3(0.0, 0.0, 3.6);
    float3 rd = normalize(float3(ruv.x, -ruv.y, -1.55));
    float planetR = 2.42;
    float3 center = float3(parallax * 0.35, -2.55 - horizonShift * 1.45, -1.15);

    // Sun direction orbits across the horizon according to solar progress
    float sunAngle = (sunCycle - 0.25) * 6.283185;
    float3 sunDir = normalize(float3(
        -cos(sunAngle) * 0.85,
        sin(sunAngle) * 0.62 + 0.08,
        -0.38 + 0.32 * sin(sunAngle)
    ));

    float3 oc = ro - center;
    float b = dot(oc, rd);
    float c = dot(oc, oc) - planetR * planetR;
    float disc = b * b - c;

    // Closest approach of the ray to planet center for analytic Rayleigh atmosphere limb
    float tClosest = max(-b, 0.0);
    float3 closestP = ro + rd * tClosest;
    float limbAlt = length(closestP - center) - planetR;

    float3 col = uBgColor + float3(0.0) * uIsLight;

    if (disc > 0.0) {
        float tHit = -b - sqrt(max(disc, 0.0));
        float3 hitP = ro + rd * tHit;
        float3 n = normalize(hitP - center);

        // Rotate surface slowly in orbit
        float spin = uTime * 0.045 * drift + parallax * 0.30;
        float cs = cos(spin);
        float ss = sin(spin);
        float3 sn = float3(n.x * cs - n.z * ss, n.y, n.x * ss + n.z * cs);

        // Procedural continents + ocean depth
        float landN = fbm3(sn * 3.4 + float3(2.1, -1.3, 4.7));
        float landMask = smoothstep(0.50, 0.56, landN);
        float3 oceanCol = mix(uColorB * 0.16, uColorB * 0.42, smoothstep(0.25, 0.52, landN));
        float3 landCol = mix(uColorC * 0.26, uColorB * 0.28 + uColorC * 0.22, smoothstep(0.52, 0.78, landN));
        float3 surfaceAlbedo = mix(oceanCol, landCol, landMask);

        // Swirling cloud deck
        float3 cn = float3(sn.x * 1.04, sn.y * 1.18, sn.z * 1.04) * 5.2 + float3(uTime * 0.032 * drift, 0.0, 0.0);
        float warp = fbm3(cn * 0.65);
        float clouds = smoothstep(0.42, 0.76, fbm3(cn + float3(warp * 1.2, -warp * 0.8, warp * 0.6)));
        clouds *= cloudAmt;

        float ndotl = dot(n, sunDir);
        float dayFactor = smoothstep(-0.14, 0.24, ndotl);
        // Warm golden-orange scattering right along the day/night terminator
        float termX = (ndotl + 0.01) / 0.13;
        float terminator = exp(-(termX * termX));
        float3 dayLight = mix(uColorA, uColorC, terminator * 0.65);

        float3 litSurface = mix(surfaceAlbedo, uColorA * 0.92, clouds * 0.86) * dayLight * (0.04 + 1.05 * dayFactor);

        // Ocean sun-glint specular
        float3 hvRaw = sunDir - rd;
        float3 hVec = length(hvRaw) > 0.0005 ? normalize(hvRaw) : n;
        float spec = pow(max(dot(n, hVec), 0.0001), 42.0) * (1.0 - landMask) * (1.0 - clouds * 0.85) * dayFactor;
        litSurface += uColorA * spec * 0.65;

        // Golden orbital city-light constellations on the night hemisphere
        float nightFactor = smoothstep(0.06, -0.22, ndotl);
        float cityClusters = smoothstep(0.62, 0.82, fbm3(sn * 16.5 + float3(7.2, 3.1, -5.4)));
        float citySpark = smoothstep(0.56, 0.88, noise3(sn * 58.0));
        float cities = landMask * cityClusters * (0.35 + 0.85 * citySpark) * (1.0 - clouds * 0.55) * nightFactor;
        litSurface += uColorC * cities * 1.25;

        // Fresnel atmospheric rim scattering across the visible surface edge
        float fresnel = pow(max(1.0 - max(dot(n, -rd), 0.0), 0.0001), 3.2);
        float rimLit = 0.22 + 0.95 * smoothstep(-0.32, 0.35, ndotl);
        float3 atmoRim = mix(uColorB, uColorA, fresnel * 0.68) * fresnel * rimLit * (1.15 * atmoStrength);
        atmoRim += uColorC * terminator * fresnel * 0.72 * atmoStrength;

        col = litSurface + atmoRim;
    } else {
        // Deep-space starfield behind the horizon
        float starFade = smoothstep(0.02, 0.28, limbAlt);
        col += orbitalStars(ruv + float2(parallax * 0.14, 0.0), starAmt, uTime) * starFade;

        // Razor-crisp Rayleigh atmospheric halo curving above the limb
        if (limbAlt >= 0.0 && limbAlt < 0.75) {
            float3 limbN = normalize(closestP - center);
            float sunLimb = dot(limbN, sunDir);
            float limbDay = 0.18 + 1.05 * smoothstep(-0.42, 0.35, sunLimb);
            float limbSunX = (sunLimb + 0.04) / 0.26;
            float limbSunset = exp(-(limbSunX * limbSunX));

            float innerLine = exp(-limbAlt * 42.0);
            float midHalo = exp(-limbAlt * 11.5);
            float outerAirglow = exp(-limbAlt * 4.2);

            float3 haloCol = uColorA * innerLine * 1.45
                + mix(uColorB, uColorA, 0.35) * midHalo * 0.92
                + mix(uColorB, uColorC, limbSunset * 0.55) * outerAirglow * 0.32;
            col += haloCol * limbDay * atmoStrength;

            // Creeping orbital sunrise flare right above the sunlit limb
            float sunAlign = max(dot(rd, sunDir), 0.0);
            float flare = pow(max(sunAlign, 0.0001), 36.0) * exp(-limbAlt * 3.2);
            float wideFlare = pow(max(sunAlign, 0.0001), 7.0) * exp(-limbAlt * 5.0);
            col += uColorA * flare * 2.2 * atmoStrength + mix(uColorC, uColorA, 0.45) * wideFlare * 0.55 * atmoStrength;
        }
    }

    float3 mapped = acesToneMap(col);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.94));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawOrbitalHorizonFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        @Suppress("UNUSED_PARAMETER") t: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        pageOffset: Float,
        @Suppress("UNUSED_PARAMETER") solarProgress: Float,
    ) {
        val minDim = min(w, h)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)
        val atmo = 0.45f + config.p2 * 1.10f

        canvas.drawColor(Color.BLACK)
        drawFallbackStarfield(canvas, w, h * 0.72f, config.p5, seed = 7.4f)

        val planetR = minDim * 1.38f
        val cx = w * (0.5f + (pageOffset - 0.5f) * 0.12f)
        val cy = h * (0.68f + (config.p6 - 0.5f) * 0.24f) + planetR * 0.84f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Outer Rayleigh atmospheric halo
        val haloR = (planetR * 1.14f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(
                Color.BLACK,
                shaderWithAlpha(colA, (220 * atmo).toInt().coerceIn(80, 255)),
                shaderWithAlpha(colB, (150 * atmo).toInt().coerceIn(40, 210)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.84f, 0.89f, 0.94f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, paint)

        // Planet silhouette body with subtle ocean-to-night gradient
        paint.shader = RadialGradient(
            cx - planetR * 0.18f, cy - planetR * 0.78f, (planetR * 1.25f).coerceAtLeast(1f),
            intArrayOf(
                shaderWithAlpha(colB, 115),
                shaderWithAlpha(colB, 34),
                0xFF02040A.toInt(),
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, planetR, paint)

        // Crisp electric atmospheric limb arc
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.012f).coerceIn(2f, 8f)
            color = shaderWithAlpha(colA, 225)
        }
        canvas.drawCircle(cx, cy, planetR, rimPaint)

        // Creeping sunrise flare along limb
        val sunAngle = -PI.toFloat() * (0.34f + config.p1 * 0.32f)
        val fx = cx + cos(sunAngle) * planetR
        val fy = cy + sin(sunAngle) * planetR
        val flareR = (minDim * 0.34f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            fx, fy, flareR,
            intArrayOf(Color.WHITE, shaderWithAlpha(colC, 190), shaderWithAlpha(colB, 70), Color.TRANSPARENT),
            floatArrayOf(0f, 0.22f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(fx, fy, flareR, paint)
    }

    // =========================================================================
    // 3. WORMHOLE — Einstein–Rosen Spacetime Throat
    // =========================================================================

    const val WORMHOLE_AGSL = """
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
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2(float2 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * noise2(p);
        p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + float2(13.1, 7.7);
        a *= 0.50;
    }
    return v;
}

float3 starLayer(float2 uv, float scale, float density, float seed) {
    if (density <= 0.01) return float3(0.0);
    float2 g = uv * scale;
    float2 id = floor(g);
    float2 f = fract(g) - 0.5;
    float r = hash21(id + seed);
    float th = mix(0.996, 0.955, density);
    if (r <= th) return float3(0.0);
    float2 jit = (float2(hash21(id + seed + 17.3), hash21(id + seed + 53.1)) - 0.5) * 0.60;
    float b = smoothstep(0.18, 0.015, length(f - jit));
    float3 tint = mix(float3(0.75, 0.88, 1.0), float3(1.0, 0.90, 0.78), fract(r * 61.3));
    return tint * b * b * 1.15;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.44;
    uv.y -= offsetY * (uResolution.y / minDim);

    float portalR = mix(0.17, 0.34, uP1);
    float warpDepth = mix(0.45, 1.55, uP2);
    float drift = uP3 * 1.65;
    float rimGlow = mix(0.45, 1.55, uP4);
    float latticeAmt = uP5;
    float parallax = (uPageOffset - 0.5) * 0.32;

    float2 p = uv + float2(parallax * 0.08, 0.0);
    float r = length(p);
    float2 dir = r > 0.0005 ? (p / r) : float2(1.0, 0.0);
    float angle = r > 0.0005 ? atan(p.y, p.x) : 0.0;

    float3 col = uBgColor + float3(0.0) * uIsLight;

    // Gravitational deflection bends exterior space around the portal throat
    float deflect = (portalR * portalR * 0.95 * warpDepth) / max(r * r, portalR * portalR * 0.25);
    float2 lensedUv = p * (1.0 + deflect * 0.55) + float2(parallax * 0.18, 0.0);

    float insideMask = smoothstep(portalR + 0.006, portalR - 0.006, r);
    float outsideMask = 1.0 - insideMask;

    // 1. Exterior universe: gravitationally lensed starfield + subtle curved spacetime lattice
    if (outsideMask > 0.001) {
        float3 ext = starLayer(lensedUv, 42.0, 0.35 + latticeAmt * 0.55, 3.1);
        ext += starLayer(lensedUv, 84.0, 0.25 + latticeAmt * 0.45, 19.7) * 0.55;

        // Curved Einsteinian coordinate grid bending gracefully around the throat
        float2 gridCoord = lensedUv * 9.0;
        float2 gFrac = abs(fract(gridCoord - 0.5) - 0.5);
        float gridLine = smoothstep(0.055, 0.012, min(gFrac.x, gFrac.y));
        float gridEnvelope = exp(-max(r - portalR, 0.0) * 3.4) * smoothstep(portalR, portalR + 0.04, r);
        ext += mix(uColorB, uColorA, 0.35) * gridLine * gridEnvelope * (0.28 * latticeAmt);

        // Soft outer lensing halo
        float halo = exp(-max(r - portalR, 0.0) * 5.2);
        ext += uColorB * halo * (0.30 * rimGlow);

        col += ext * outsideMask;
    }

    // 2. Interior universe: twisting hyperbolic spacetime tunnel opening into a distant galaxy
    if (insideMask > 0.001) {
        float normR = clamp(r / max(portalR, 0.001), 0.001, 1.0);
        // Hyperbolic throat depth grows steeply toward the rim, opens into far galaxy at center
        float depth = (1.15 * warpDepth) / max(1.04 - normR * normR, 0.08);
        float twist = angle + depth * 0.55 - uTime * 0.32 * drift + parallax * 1.4;
        float flow = depth * 0.72 - uTime * 0.75 * drift;

        // Seamless cylindrical tunnel nebula coordinates (cos/sin avoids atan seam)
        float2 tunnelP = float2(cos(twist) * 1.35 + sin(flow * 0.45) * 0.4, sin(twist) * 1.35 + flow * 0.55);
        float n1 = fbm2(tunnelP * 1.25);
        float n2 = fbm2(tunnelP * 2.45 + float2(n1 * 1.4, -flow * 0.4));

        // Swirling energy stream lines spiraling down the throat
        float streaks = 0.5 + 0.5 * sin(twist * 8.0 + n1 * 5.0 - flow * 1.8);
        float rings = 0.5 + 0.5 * sin(depth * 5.2 - uTime * 2.1 * drift + n2 * 2.5);
        float wallGlow = smoothstep(0.16, 0.96, normR);

        // Far-universe core visible straight through the center of the wormhole
        float2 farUv = p * (2.6 + warpDepth * 0.8) + float2(uTime * 0.025 * drift + parallax * 0.45, 0.0);
        float farNeb = fbm2(farUv * 2.4 + float2(4.2, -2.7));
        float3 farGalaxy = uColorC * smoothstep(0.28, 0.85, farNeb) * 0.78
            + uColorA * exp(-normR * 3.6) * (0.35 + 0.55 * farNeb);
        farGalaxy += starLayer(farUv, 34.0, 0.40 + latticeAmt * 0.55, 41.9) * mix(uColorC, uColorA, 0.65);

        float3 throatWall = mix(uColorC, uColorB, 0.45 + 0.55 * n1) * (0.40 + 0.85 * streaks * n2);
        throatWall += uColorA * pow(max(rings * streaks, 0.0001), 2.2) * 0.55 * wallGlow;

        float3 insideCol = mix(farGalaxy, throatWall * (0.85 * rimGlow), wallGlow * 0.78);
        // Subtle inward lattice rings inside throat
        float innerRings = smoothstep(0.92, 0.99, sin(depth * 9.0 - uTime * 2.4 * drift));
        insideCol += uColorA * innerRings * wallGlow * (0.28 * latticeAmt);

        col += insideCol * insideMask;
    }

    // 3. Chromatically dispersed Einstein ring right at the throat boundary (r == portalR)
    float dr = r - portalR;
    float shift = 0.0055 * warpDepth;
    float dxR = (dr - shift) / 0.011;
    float dxG = dr / 0.0095;
    float dxB = (dr + shift) / 0.011;
    float dxC = (dr + shift * 1.6) / 0.018;
    float rimR = exp(-(dxR * dxR));
    float rimG = exp(-(dxG * dxG));
    float rimB = exp(-(dxB * dxB));
    float shimmer = 0.78 + 0.22 * sin(angle * 6.0 - uTime * 1.4 * drift + fbm2(dir * 3.0) * 4.0);
    float3 chromaRing = float3(rimR, rimG, rimB) * mix(uColorB, uColorA, 0.65)
        + uColorC * exp(-(dxC * dxC)) * 0.48;
    col += chromaRing * shimmer * (1.15 * rimGlow);

    float3 mapped = acesToneMap(col);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.94));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    fun drawWormholeFallback(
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
        val cy = h * (0.5f + (config.p6 - 0.5f) * 0.44f)
        val portalR = minDim * (0.17f + config.p1 * 0.17f)
        val colA = shaderRgbToColor(palette.colorA)
        val colB = shaderRgbToColor(palette.colorB)
        val colC = shaderRgbToColor(palette.colorC)

        canvas.drawColor(Color.BLACK)
        drawFallbackStarfield(canvas, w, h, 0.35f + config.p5 * 0.55f, seed = 11.2f, excludeCx = cx, excludeCy = cy, excludeRadius = portalR * 1.05f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Outer spacetime halo
        val outerR = (portalR * 2.1f).coerceAtLeast(1f)
        paint.shader = RadialGradient(
            cx, cy, outerR,
            intArrayOf(shaderWithAlpha(colB, 145), shaderWithAlpha(colC, 55), Color.TRANSPARENT),
            floatArrayOf(0.45f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, outerR, paint)

        // Interior far-universe portal gradient
        paint.shader = RadialGradient(
            cx, cy, portalR.coerceAtLeast(1f),
            intArrayOf(
                shaderWithAlpha(colA, 180),
                shaderWithAlpha(colC, 210),
                shaderWithAlpha(colB, 225),
                Color.BLACK,
            ),
            floatArrayOf(0f, 0.42f, 0.86f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, portalR, paint)

        // Swirling concentric tunnel rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.004f).coerceIn(1.2f, 3.2f)
        }
        for (i in 1..4) {
            val frac = 0.28f + i * 0.17f
            ringPaint.color = shaderWithAlpha(if (i % 2 == 0) colA else colB, (75 + i * 28).coerceIn(60, 200))
            canvas.drawCircle(cx + cos(t + i) * 1.5f, cy + sin(t + i) * 1.5f, portalR * frac, ringPaint)
        }

        // Chromatic Einstein ring rim
        ringPaint.strokeWidth = (minDim * 0.011f).coerceIn(2.2f, 7f)
        ringPaint.color = shaderWithAlpha(colB, 215)
        canvas.drawCircle(cx, cy, portalR * 1.015f, ringPaint)
        ringPaint.strokeWidth = (minDim * 0.0055f).coerceIn(1.4f, 4f)
        ringPaint.color = shaderWithAlpha(colA, 245)
        canvas.drawCircle(cx, cy, portalR, ringPaint)
    }

    // =========================================================================
    // 4. PULSAR — Rotating Neutron Star & Dipole Magnetic Field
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
    // sin(theta) = |lp.x| / r -> L = r^3 / (lp.x^2)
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

    // =========================================================================
    // 5. NEBULA FORGE — Volumetric Deep-Space Pillars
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

float fbm3Oct(float2 p) {
    float v = 0.0;
    float a = 0.54;
    for (int i = 0; i < 3; i++) {
        v += a * noise2(p);
        p = float2(p.x * 1.64 - p.y * 1.18, p.x * 1.18 + p.y * 1.64) + float2(17.3, 9.1);
        a *= 0.49;
    }
    return v;
}

float3 starCluster(float2 uv, float scale, float density, float t, float seed) {
    if (density <= 0.01) return float3(0.0);
    float2 g = uv * scale;
    float2 id = floor(g);
    float2 f = fract(g) - 0.5;
    float r = hash21(id + seed);
    float th = mix(0.996, 0.945, density);
    if (r <= th) return float3(0.0);
    float2 jit = (float2(hash21(id + seed + 13.7), hash21(id + seed + 51.9)) - 0.5) * 0.58;
    float2 df = f - jit;
    float d = length(df);
    float core = smoothstep(0.16, 0.012, d);
    float tw = 0.82 + 0.18 * sin(t * 1.5 + r * 95.0);
    // Subtle 4-point JWST diffraction spike on the brightest nursery stars
    float spike = 0.0;
    if (r > mix(0.9992, 0.991, density)) {
        spike = (exp(-abs(df.y) * 54.0) * exp(-abs(df.x) * 7.0)
            + exp(-abs(df.x) * 54.0) * exp(-abs(df.y) * 7.0)) * 0.65;
    }
    float3 tint = mix(float3(0.76, 0.88, 1.0), float3(1.0, 0.92, 0.78), fract(r * 57.1));
    return tint * (core * core + spike) * tw * 1.25;
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    float offsetY = (uP6 - 0.5) * 0.42;
    uv.y -= offsetY * (uResolution.y / minDim);

    float densityAmt = mix(0.45, 1.45, uP1);
    float drift = uP2 * 0.55;
    float starAmt = uP3;
    float zoom = mix(1.45, 0.68, uP4);
    float parallaxAmt = mix(0.08, 0.48, uP5);
    float pageShift = (uPageOffset - 0.5) * parallaxAmt;

    float3 col = uBgColor + float3(0.0) * uIsLight;
    float transmittance = 1.0;

    // 7 volumetric depth slices with parallax, ionized rim illumination & dark dust silhouettes
    for (int i = 0; i < 7; i++) {
        float fi = float(i) / 6.0;
        float depthScale = mix(0.85, 1.55, fi) * zoom;
        float2 layerShift = float2(
            pageShift * (0.45 + fi * 1.15) + uTime * 0.018 * drift * (0.6 + fi),
            -uTime * 0.012 * drift * (0.5 + fi * 0.6)
        );
        float2 p = uv * depthScale + layerShift + float2(fi * 2.3, -fi * 1.7);

        // Domain-warped cosmic gas & towering dust pillar silhouette
        float w1 = fbm3Oct(p * 1.15);
        float w2 = fbm3Oct(p * 1.85 + float2(w1 * 1.45, -w1 * 1.15) + float2(0.0, uTime * 0.02 * drift));

        // Sculpted pillar vertical ridge bias (denser toward lower-center, wispy at top)
        float pillarBias = smoothstep(0.65, -0.55, uv.y + (w1 - 0.5) * 0.72);
        float cloud = smoothstep(0.32, 0.82, w2 * 0.78 + pillarBias * 0.34);

        // Bright ionized rim right where ultraviolet starlight carves the pillar edge
        float rimEdge = smoothstep(0.28, 0.48, w2) * (1.0 - smoothstep(0.50, 0.72, w2));

        // Color transitions from deep cosmic teal/secondary in background to warm gold/primary on lit edges
        float3 sliceCol = mix(uColorC, uColorB, smoothstep(0.18, 0.82, fi * 0.65 + w1 * 0.45));
        sliceCol = mix(sliceCol, uColorA, rimEdge * (0.72 + 0.28 * fi));

        float alpha = cloud * (0.20 + 0.14 * fi) * densityAmt;
        float emission = (0.34 + 0.92 * rimEdge) * (0.55 + 0.55 * (1.0 - fi * 0.35));

        // Dark dust absorption inside thick foreground pillars creates unmistakable JWST depth
        float dustAbsorb = smoothstep(0.58, 0.88, cloud) * fi * 0.48 * densityAmt;
        col += transmittance * sliceCol * alpha * emission * (1.0 - dustAbsorb * 0.65);
        transmittance *= clamp(1.0 - alpha * 0.55 - dustAbsorb * 0.32, 0.08, 1.0);
    }

    // Embedded multi-depth parallax star clusters
    float3 farStars = starCluster(uv + float2(pageShift * 0.22, 0.0), 38.0, starAmt, uTime, 5.3);
    float3 midStars = starCluster(uv + float2(pageShift * 0.62, 0.0), 64.0, starAmt * 0.85, uTime, 27.9) * 0.72;
    float3 nearStars = starCluster(uv + float2(pageShift * 1.15, 0.0), 22.0, starAmt * 0.55, uTime, 63.1) * 1.15;

    col += farStars * (0.28 + 0.72 * transmittance) + midStars * (0.45 + 0.55 * transmittance) + nearStars;

    // Gentle glowing stellar nursery core bloom behind the central pillars
    float2 nurseryPos = float2(-0.12 - pageShift * 0.35, -0.18);
    float nurseryD = length(uv - nurseryPos);
    col += mix(uColorB, uColorA, 0.55) * exp(-nurseryD * 2.8) * (0.24 * starAmt * densityAmt);

    float3 mapped = acesToneMap(col);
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

        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Layered cosmic cloud blooms
        val blooms = arrayOf(
            floatArrayOf(0.24f, 0.30f, 0.82f),
            floatArrayOf(0.76f, 0.44f, 0.86f),
            floatArrayOf(0.46f, 0.68f, 0.90f),
            floatArrayOf(0.32f, 0.54f, 0.55f),
        )
        val colors = intArrayOf(colC, colB, colB, colA)
        for (i in blooms.indices) {
            val b = blooms[i]
            val r = (minDim * b[2]).coerceAtLeast(1f)
            val cx = w * b[0]
            val cy = h * (b[1] + (config.p6 - 0.5f) * 0.25f)
            paint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(
                    shaderWithAlpha(colors[i], (125 * (0.45f + config.p1 * 0.7f)).toInt().coerceIn(40, 210)),
                    shaderWithAlpha(colors[i], 38),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, paint)
        }

        // Dark dust pillar silhouette rising from lower right
        paint.shader = LinearGradient(
            w * 0.35f, h * 0.36f, w * 0.70f, h,
            intArrayOf(shaderWithAlpha(colA, 120), 0xCC060812.toInt(), 0xEE04050C.toInt()),
            floatArrayOf(0f, 0.28f, 1f),
            Shader.TileMode.CLAMP,
        )
        val pillar = Path().apply {
            moveTo(w * 0.25f, h)
            cubicTo(w * 0.30f, h * 0.72f, w * 0.38f, h * 0.46f, w * 0.50f, h * 0.42f)
            cubicTo(w * 0.62f, h * 0.38f, w * 0.68f, h * 0.62f, w * 0.78f, h)
            close()
        }
        canvas.drawPath(pillar, paint)

        drawFallbackStarfield(canvas, w, h, 0.35f + config.p3 * 0.65f, seed = 23.4f)
    }
}
