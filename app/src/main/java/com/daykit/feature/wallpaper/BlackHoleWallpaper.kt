package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Curated accretion-disk color palettes for the live Black Hole wallpaper.
 * Each palette defines a physically inspired 3-stop temperature ramp:
 * incandescent inner/Doppler-boosted core -> primary luminous ring -> cooler outer dust lanes.
 */
enum class BlackHolePalette(
    val id: String,
    val label: String,
    val swatchColor: Int,
    val coreRgb: FloatArray,
    val midRgb: FloatArray,
    val outerRgb: FloatArray,
) {
    GARGANTUA(
        id = "gargantua",
        label = "NASA Gold",
        swatchColor = 0xFFFFAE42.toInt(),
        coreRgb = floatArrayOf(1.00f, 0.96f, 0.85f),
        midRgb = floatArrayOf(1.00f, 0.56f, 0.14f),
        outerRgb = floatArrayOf(0.55f, 0.12f, 0.02f),
    ),
    EVENT_HORIZON(
        id = "event_horizon",
        label = "Horizon",
        swatchColor = 0xFFFF6422.toInt(),
        coreRgb = floatArrayOf(1.00f, 0.88f, 0.64f),
        midRgb = floatArrayOf(1.00f, 0.34f, 0.06f),
        outerRgb = floatArrayOf(0.45f, 0.05f, 0.01f),
    ),
    QUASAR_BLUE(
        id = "quasar_blue",
        label = "Quasar",
        swatchColor = 0xFF4CC9FF.toInt(),
        coreRgb = floatArrayOf(0.94f, 0.98f, 1.00f),
        midRgb = floatArrayOf(0.22f, 0.72f, 1.00f),
        outerRgb = floatArrayOf(0.05f, 0.18f, 0.62f),
    ),
    ULTRAVIOLET(
        id = "ultraviolet",
        label = "Nebula",
        swatchColor = 0xFFB06CFF.toInt(),
        coreRgb = floatArrayOf(0.98f, 0.93f, 1.00f),
        midRgb = floatArrayOf(0.66f, 0.32f, 1.00f),
        outerRgb = floatArrayOf(0.24f, 0.06f, 0.52f),
    ),
    EMERALD_NOVA(
        id = "emerald_nova",
        label = "Emerald",
        swatchColor = 0xFF34E8A8.toInt(),
        coreRgb = floatArrayOf(0.92f, 1.00f, 0.96f),
        midRgb = floatArrayOf(0.14f, 0.86f, 0.58f),
        outerRgb = floatArrayOf(0.03f, 0.30f, 0.24f),
    ),
    CRIMSON_VOID(
        id = "crimson_void",
        label = "Crimson",
        swatchColor = 0xFFFF3860.toInt(),
        coreRgb = floatArrayOf(1.00f, 0.90f, 0.92f),
        midRgb = floatArrayOf(0.96f, 0.18f, 0.30f),
        outerRgb = floatArrayOf(0.38f, 0.03f, 0.10f),
    );

    companion object {
        fun fromId(id: String?): BlackHolePalette =
            entries.firstOrNull { it.id == id } ?: GARGANTUA
    }
}

/**
 * User-configurable parameters for the live Black Hole wallpaper.
 */
data class BlackHoleConfig(
    /** Visual scale of the singularity & accretion disk (0.55..1.55). */
    val size: Float = DEFAULT_SIZE,
    /** Ring & accretion disk temperature palette. */
    val palette: BlackHolePalette = BlackHolePalette.GARGANTUA,
    /** Orbital Keplerian swirl speed multiplier (0.0..2.0). */
    val spinSpeed: Float = DEFAULT_SPIN,
    /** Camera elevation / disk inclination angle in normalized range (0.05..0.48). */
    val tilt: Float = DEFAULT_TILT,
    /** Accretion disk & photon ring luminance multiplier (0.55..1.55). */
    val glowIntensity: Float = DEFAULT_GLOW,
    /** Gravitationally lensed deep-space starfield density (0.0..1.0). */
    val starDensity: Float = DEFAULT_STARS,
    /** Vertical placement offset on screen (-0.22..0.22; negative moves higher). */
    val offsetY: Float = DEFAULT_OFFSET_Y,
) {
    fun clamped(): BlackHoleConfig = copy(
        size = size.coerceIn(MIN_SIZE, MAX_SIZE),
        spinSpeed = spinSpeed.coerceIn(MIN_SPIN, MAX_SPIN),
        tilt = tilt.coerceIn(MIN_TILT, MAX_TILT),
        glowIntensity = glowIntensity.coerceIn(MIN_GLOW, MAX_GLOW),
        starDensity = starDensity.coerceIn(0f, 1f),
        offsetY = offsetY.coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y),
    )

    companion object {
        const val MIN_SIZE = 0.55f
        const val MAX_SIZE = 1.55f
        const val DEFAULT_SIZE = 1.00f

        const val MIN_SPIN = 0.0f
        const val MAX_SPIN = 2.0f
        const val DEFAULT_SPIN = 1.00f

        const val MIN_TILT = 0.05f
        const val MAX_TILT = 0.48f
        const val DEFAULT_TILT = 0.13f

        const val MIN_GLOW = 0.55f
        const val MAX_GLOW = 1.55f
        const val DEFAULT_GLOW = 1.00f

        const val DEFAULT_STARS = 0.35f

        const val MIN_OFFSET_Y = -0.22f
        const val MAX_OFFSET_Y = 0.22f
        const val DEFAULT_OFFSET_Y = 0.0f
    }
}

/**
 * Persists [BlackHoleConfig] inside [WeatherPrefs.prefs] so [WeatherGlassWallpaperService]
 * picks up live slider & color edits immediately via its shared preference listener.
 */
object BlackHolePrefs {
    private const val KEY_SIZE = "bh_size"
    private const val KEY_PALETTE = "bh_palette"
    private const val KEY_SPIN = "bh_spin"
    private const val KEY_TILT = "bh_tilt"
    private const val KEY_GLOW = "bh_glow"
    private const val KEY_STARS = "bh_stars"
    private const val KEY_OFFSET_Y = "bh_offset_y"

    fun load(context: Context): BlackHoleConfig {
        val p = WeatherPrefs.prefs(context)
        return BlackHoleConfig(
            size = p.getFloat(KEY_SIZE, BlackHoleConfig.DEFAULT_SIZE),
            palette = BlackHolePalette.fromId(p.getString(KEY_PALETTE, null)),
            spinSpeed = p.getFloat(KEY_SPIN, BlackHoleConfig.DEFAULT_SPIN),
            tilt = p.getFloat(KEY_TILT, BlackHoleConfig.DEFAULT_TILT),
            glowIntensity = p.getFloat(KEY_GLOW, BlackHoleConfig.DEFAULT_GLOW),
            starDensity = p.getFloat(KEY_STARS, BlackHoleConfig.DEFAULT_STARS),
            offsetY = p.getFloat(KEY_OFFSET_Y, BlackHoleConfig.DEFAULT_OFFSET_Y),
        ).clamped()
    }

    fun save(context: Context, config: BlackHoleConfig) {
        val c = config.clamped()
        WeatherPrefs.prefs(context).edit()
            .putFloat(KEY_SIZE, c.size)
            .putString(KEY_PALETTE, c.palette.id)
            .putFloat(KEY_SPIN, c.spinSpeed)
            .putFloat(KEY_TILT, c.tilt)
            .putFloat(KEY_GLOW, c.glowIntensity)
            .putFloat(KEY_STARS, c.starDensity)
            .putFloat(KEY_OFFSET_Y, c.offsetY)
            .apply()
    }

    fun reset(context: Context): BlackHoleConfig {
        val defaults = BlackHoleConfig()
        save(context, defaults)
        return defaults
    }
}

/**
 * Real-time relativistic Schwarzschild Black Hole renderer inspired by NASA Goddard's
 * SVS 13326 accretion disk visualization.
 *
 * - On Android 13+ (API 33+) hardware-accelerated canvases, executes a GPU AGSL [RuntimeShader]
 *   solving the exact Schwarzschild null-geodesic Binet equation (`a = -1.5 * h^2 / r^5 * p`)
 *   using Velocity Verlet integration with analytic bounding-sphere skip, exact equatorial
 *   disk plane intersection (primary front/back lensed arches + secondary photon ring),
 *   seamless 3D sheared filament noise, relativistic Doppler beaming (`g^3.2`), and ACES filmic tone mapping.
 * - On software bitmaps (swatch thumbnails) and API 31–32, renders a matching Canvas fallback.
 */
object BlackHoleRenderer {
    private const val TAG = "BlackHoleRenderer"

    @Volatile
    private var shaderInitFailed = false

    private val shaderPaintLocal = object : ThreadLocal<Paint>() {
        override fun initialValue(): Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSeconds: Float,
        config: BlackHoleConfig = BlackHoleConfig(),
    ) {
        if (width <= 1f || height <= 1f) return
        val safe = config.clamped()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated &&
            !shaderInitFailed
        ) {
            if (BlackHoleApi33Shader.draw(canvas, width, height, timeSeconds, safe, BLACK_HOLE_AGSL, shaderPaintLocal)) {
                return
            }
            shaderInitFailed = true
        }
        drawCanvasFallback(canvas, width, height, timeSeconds, safe)
    }

    /** Outlined into its own API 33 class so ART on API 31–32 never rejects BlackHoleRenderer verification. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object BlackHoleApi33Shader {
        private val runtimeShaderLocal = object : ThreadLocal<RuntimeShader?>() {
            override fun initialValue(): RuntimeShader? = null
        }

        fun draw(
            canvas: Canvas,
            width: Float,
            height: Float,
            timeSeconds: Float,
            config: BlackHoleConfig,
            agslSource: String,
            paintLocal: ThreadLocal<Paint>,
        ): Boolean {
            return try {
                var shader = runtimeShaderLocal.get()
                if (shader == null) {
                    shader = RuntimeShader(agslSource)
                    runtimeShaderLocal.set(shader)
                }
                val pal = config.palette
                shader.setFloatUniform("uResolution", width, height)
                shader.setFloatUniform("uTime", timeSeconds % 3600f)
                shader.setFloatUniform("uSize", config.size)
                shader.setFloatUniform("uTilt", config.tilt)
                shader.setFloatUniform("uSpin", config.spinSpeed)
                shader.setFloatUniform("uGlow", config.glowIntensity)
                shader.setFloatUniform("uStars", config.starDensity)
                shader.setFloatUniform("uOffsetY", config.offsetY)
                shader.setFloatUniform("uCoreColor", pal.coreRgb[0], pal.coreRgb[1], pal.coreRgb[2])
                shader.setFloatUniform("uMidColor", pal.midRgb[0], pal.midRgb[1], pal.midRgb[2])
                shader.setFloatUniform("uOuterColor", pal.outerRgb[0], pal.outerRgb[1], pal.outerRgb[2])

                val paint = paintLocal.get()!!
                paint.shader = shader
                canvas.drawRect(0f, 0f, width, height, paint)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "AGSL RuntimeShader unavailable, falling back to Canvas renderer", t)
                false
            }
        }
    }

    // =========================================================================
    // GPU AGSL Exact Schwarzschild Raytracer (NASA SVS 13326 Physics & Optics)
    // =========================================================================

    private const val BLACK_HOLE_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSize;
uniform float uTilt;
uniform float uSpin;
uniform float uGlow;
uniform float uStars;
uniform float uOffsetY;
uniform float3 uCoreColor;
uniform float3 uMidColor;
uniform float3 uOuterColor;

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
        p = p * 2.04 + float3(17.3, 31.7, 11.9);
        a *= 0.49;
    }
    return v;
}

float3 sampleStarfield(float3 dir, float density) {
    if (density <= 0.01) return float3(0.0);
    float3 col = float3(0.0);

    float3 p1 = dir * 145.0;
    float3 id1 = floor(p1);
    float3 f1 = fract(p1) - 0.5;
    float r1 = hash31(id1);
    float thresh1 = mix(0.9985, 0.974, density);
    if (r1 > thresh1) {
        float3 jitter = float3(
            hash31(id1 + 11.3) - 0.5,
            hash31(id1 + 27.1) - 0.5,
            hash31(id1 + 43.7) - 0.5
        ) * 0.42;
        float d = length(f1 - jitter);
        float bright = smoothstep(0.16, 0.015, d);
        float twinkle = 0.85 + 0.15 * sin(uTime * 1.4 + r1 * 120.0);
        float3 starTint = mix(float3(0.76, 0.86, 1.0), float3(1.0, 0.90, 0.76), fract(r1 * 57.3));
        col += starTint * bright * bright * twinkle * 1.20;
    }

    float3 p2 = dir * 260.0;
    float3 id2 = floor(p2);
    float3 f2 = fract(p2) - 0.5;
    float r2 = hash31(id2 + 91.7);
    float thresh2 = mix(0.9975, 0.964, density);
    if (r2 > thresh2) {
        float b2 = smoothstep(0.18, 0.025, length(f2));
        col += float3(0.84, 0.90, 1.0) * b2 * b2 * 0.48;
    }
    return col;
}

float4 sampleAccretionDisk(float3 hitP, float3 rayDirNorm, float boost) {
    float r = length(hitP.xz);
    float rIn = 2.30;
    float rOut = 11.0;
    if (r < rIn || r > rOut) return float4(0.0);

    float radialT = clamp((r - rIn) / (rOut - rIn), 0.0, 1.0);
    float innerEdge = smoothstep(rIn, rIn + 0.36, r);
    float outerEdge = pow(max(1.0 - smoothstep(0.03, 1.0, radialT), 0.0001), 1.75);
    float envelope = innerEdge * outerEdge;

    // Differential Keplerian shear: inner gas races far faster than outer disk
    float angle = atan(hitP.z, hitP.x);
    float omega = uSpin * (4.4 / pow(max(r, 1.0), 1.38));
    float spiral = angle + uTime * 0.46 * omega + 6.4 * log(max(r, 1.0));

    // Seamless 3D turbulent sheared plasma (zero atan seam!)
    float3 nCoord1 = float3(cos(spiral) * 1.25, sin(spiral) * 1.25, r * 1.35);
    float f1 = fbm3(nCoord1);

    // Domain-warped finer magnetized gas knots & wispy dark lanes
    float spiral2 = angle * 2.0 + uTime * 0.62 * omega + 10.2 * log(max(r, 1.0)) + f1 * 1.35;
    float3 nCoord2 = float3(cos(spiral2) * 1.75, sin(spiral2) * 1.75, r * 2.55 + f1 * 2.2);
    float f2 = fbm3(nCoord2);

    // Balance organic turbulent clouds with sheared concentric plasma streams
    float ringLanes = 0.5 + 0.5 * sin(r * 5.2 + f1 * 7.8 - 1.8 * sin(spiral));
    float fineWisps = 0.5 + 0.5 * sin(r * 11.5 + f2 * 8.4);
    float turbulence = smoothstep(0.14, 0.90, f1 * 0.56 + f2 * 0.44);
    float filament = mix(0.28, 1.42, pow(max(ringLanes, 0.0001), 1.15) * mix(0.62, 1.18, fineWisps));

    // Hot luminous inner rim right outside ISCO
    float innerFlare = exp(-(r - rIn) * 1.35) * innerEdge;
    float density = envelope * (0.38 + 0.92 * turbulence) * filament + innerFlare * (0.48 + 0.52 * f2);

    // Relativistic Doppler beaming (left wing approaching -> blazing incandescent; right receding -> molten ember)
    float3 orbitalDir = normalize(float3(-hitP.z, 0.0, hitP.x));
    float beta = clamp(sqrt(0.5 / max(r - 1.0, 0.35)), 0.0, 0.54);
    float gamma = inversesqrt(max(1.0 - beta * beta, 0.25));
    float cosTheta = dot(orbitalDir, -rayDirNorm);
    float gravRedshift = sqrt(max(1.0 - 1.0 / r, 0.14));
    float dopplerG = gravRedshift / max(gamma * (1.0 - beta * cosTheta), 0.30);
    float beaming = pow(clamp(dopplerG, 0.48, 1.85), 2.90);

    float temp = clamp(
        (1.0 - pow(max(radialT, 0.0001), 0.54)) * 0.72 +
        (dopplerG - 0.84) * 0.62 +
        innerFlare * 0.34 +
        (f2 - 0.44) * 0.34,
        0.0,
        1.28
    );
    float3 col = mix(uOuterColor, uMidColor, smoothstep(0.04, 0.50, temp));
    col = mix(col, uCoreColor, smoothstep(0.48, 0.94, temp));
    col = mix(col, float3(1.0, 0.99, 0.96), smoothstep(0.94, 1.26, temp) * 0.72);

    float3 emission = col * density * beaming * boost * (1.32 * uGlow);
    // Optically rich disk so the front equatorial sheet cleanly eclipses the lower lensed arch
    float alpha = clamp(density * 1.18, 0.0, 0.985);
    return float4(emission, alpha);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;
    uv.y -= uOffsetY * (uResolution.y / minDim);

    // Subtle cinematic roll (-4.5 deg)
    float roll = -0.078;
    float cr = cos(roll);
    float sr = sin(roll);
    uv = float2(uv.x * cr - uv.y * sr, uv.x * sr + uv.y * cr);

    float camDist = 28.0 / clamp(uSize, 0.50, 1.65);
    float elev = clamp(uTilt, 0.04, 0.50) * 1.28;
    float3 ro = float3(0.0, sin(elev) * camDist, -cos(elev) * camDist);
    float3 forward = normalize(-ro);
    float3 right = normalize(cross(float3(0.0, 1.0, 0.0), forward));
    float3 up = cross(forward, right);
    float3 rd = normalize(forward * 1.48 + right * uv.x - up * uv.y);

    // Analytic entry onto R_bound = 14.5 (pixels outside skip geodesic loop completely)
    float rBound = 14.5;
    float bProj = dot(ro, rd);
    float cProj = dot(ro, ro) - rBound * rBound;
    float disc = bProj * bProj - cProj;

    if (disc <= 0.0) {
        float3 bg = sampleStarfield(rd, uStars);
        float dither = (hash21(fragCoord) - 0.5) / 255.0;
        return half4(half3(clamp(acesToneMap(bg) + dither, 0.0, 1.0)), 1.0);
    }

    float tEntry = max(0.0, -bProj - sqrt(disc));
    float3 pos = ro + rd * tEntry;
    // Non-normalized velocity preserves exact Schwarzschild Binet angular momentum h = |p x v|
    float3 vel = rd;
    float3 hVec = cross(pos, vel);
    float h2 = dot(hVec, hVec);

    bool captured = false;
    float minR = 100.0;

    // Record up to 2 disk plane crossings inside the ultra-light geodesic loop;
    // shade them AFTER the loop so SkSL static instruction count stays tiny!
    float3 hit1 = float3(0.0);
    float3 dir1 = float3(0.0, 0.0, 1.0);
    int hitCount = 0;
    float3 hit2 = float3(0.0);
    float3 dir2 = float3(0.0, 0.0, 1.0);

    float r = length(pos);
    float r2 = r * r;
    float3 accel = -1.5 * h2 * pos / max(r2 * r2 * r, 0.0001);

    for (int i = 0; i < 104; i++) {
        if (r < 1.02) {
            captured = true;
            break;
        }
        if (r > rBound + 0.6 && dot(pos, vel) > 0.0) {
            break;
        }
        minR = min(minR, r);

        float speed = max(length(vel), 0.5);
        float ds = clamp(r * 0.092, 0.036, 0.54);
        float dL = ds / speed;

        float3 prevPos = pos;
        pos = prevPos + vel * dL + accel * (0.5 * dL * dL);
        float nextR = length(pos);
        float nextR2 = nextR * nextR;
        float3 nextAccel = -1.5 * h2 * pos / max(nextR2 * nextR2 * nextR, 0.0001);
        vel = vel + (accel + nextAccel) * (0.5 * dL);
        accel = nextAccel;
        r = nextR;

        if ((prevPos.y > 0.0 && pos.y <= 0.0) || (prevPos.y < 0.0 && pos.y >= 0.0)) {
            float frac = abs(prevPos.y) / max(abs(prevPos.y - pos.y), 0.00001);
            float3 hp = mix(prevPos, pos, frac);
            float hr = length(hp.xz);
            if (hr >= 2.30 && hr <= 11.0) {
                if (hitCount == 0) {
                    hit1 = hp;
                    dir1 = normalize(vel);
                    hitCount = 1;
                } else if (hitCount == 1) {
                    hit2 = hp;
                    dir2 = normalize(vel);
                    hitCount = 2;
                }
            }
        }
    }

    float3 accum = float3(0.0);
    float transmittance = 1.0;

    if (hitCount >= 1) {
        float4 d1 = sampleAccretionDisk(hit1, dir1, 1.0);
        accum += transmittance * d1.rgb;
        transmittance *= (1.0 - d1.a * 0.94);
    }
    if (hitCount >= 2 && transmittance > 0.02) {
        float4 d2 = sampleAccretionDisk(hit2, dir2, 1.32);
        accum += transmittance * d2.rgb;
        transmittance *= (1.0 - d2.a * 0.92);
    }

    // Smooth, antialiased NASA photon ring right on the critical shadow boundary (b_crit = 2.598)
    // Computed cleanly from exact analytic impact parameter `b = sqrt(h2)` -> zero step stippling!
    float b = sqrt(max(h2, 0.0));
    float bCrit = 2.598076;
    float dRing = b - bCrit;
    if (dRing > -0.04 && dRing < 1.8) {
        float leftBoost = clamp(1.05 - uv.x * 2.1, 0.42, 1.65);
        // Razor-crisp bright photon sphere ring just outside the shadow edge
        // Avoid pow(negative, 2.0) which produces NaN on Adreno/Mali GPUs.
        float ringX = (dRing - 0.028) / 0.048;
        float sharpRing = exp(-(ringX * ringX));
        // Soft photographic optical glow around the shadow rim & approaching disk shoulder
        float softHalo = exp(-max(dRing, 0.0) * 2.6) * smoothstep(-0.04, 0.04, dRing);
        float3 ringCol = mix(uMidColor, uCoreColor, 0.80);
        accum += transmittance * ringCol * sharpRing * leftBoost * (0.95 * uGlow);
        accum += transmittance * mix(uOuterColor, uMidColor, 0.60) * softHalo * leftBoost * (0.20 * uGlow);
    }

    // Soft photographic lens bloom around the glowing accretion core (gives cinematic HDR depth)
    float bloomMask = exp(-b * 0.34) * smoothstep(bCrit - 0.15, bCrit + 1.2, b);
    float bloomLeft = clamp(1.1 - uv.x * 1.8, 0.35, 1.5);
    accum += transmittance * mix(uOuterColor, uMidColor, 0.55) * bloomMask * bloomLeft * (0.14 * uGlow);

    if (!captured) {
        accum += transmittance * sampleStarfield(normalize(vel), uStars);
    }

    float3 col = acesToneMap(accum);
    col = pow(max(col, float3(0.0001)), float3(0.92));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    return half4(half3(col), 1.0);
}
"""

    // =========================================================================
    // Procedural Multi-Layer Canvas Fallback (API 31–32 & Software Thumbnails)
    // =========================================================================

    private fun drawCanvasFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: Float,
        config: BlackHoleConfig,
    ) {
        val minDim = min(w, h)
        val cx = w * 0.5f
        val cy = h * (0.5f + config.offsetY)
        val pal = config.palette
        val coreColor = rgbToColor(pal.coreRgb)
        val midColor = rgbToColor(pal.midRgb)
        val outerColor = rgbToColor(pal.outerRgb)

        // Pure OLED deep-space background
        canvas.drawColor(Color.BLACK)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val horizonR = minDim * 0.145f * config.size

        // Subtle warm gravitational ambient halo
        val haloR = horizonR * 3.4f
        paint.shader = RadialGradient(
            cx - horizonR * 0.35f, cy, haloR.coerceAtLeast(1f),
            intArrayOf(
                withAlpha(outerColor, (54 * config.glowIntensity).toInt().coerceIn(0, 110)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx - horizonR * 0.35f, cy, haloR, paint)
        paint.shader = null

        if (config.starDensity > 0.02f) {
            val starCount = (48 * config.starDensity).toInt().coerceIn(8, 60)
            for (i in 0 until starCount) {
                val hx = fract(sin(i * 127.1f + 1.9f) * 43758.5453f)
                val hy = fract(sin(i * 269.5f + 7.3f) * 43758.5453f)
                val sx = hx * w
                val sy = hy * h
                val dx = sx - cx
                val dy = sy - cy
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < horizonR * 1.3f) continue
                val push = (horizonR * horizonR) / (dist * dist + 1f) * 0.35f
                val r = (minDim * (0.0012f + (i % 3) * 0.0005f)).coerceIn(0.7f, 2.2f)
                paint.color = Color.argb((95 + (i * 37) % 130).coerceIn(60, 225), 228, 238, 255)
                canvas.drawCircle(sx + dx * push, sy + dy * push, r, paint)
            }
        }

        canvas.save()
        canvas.rotate(-4.5f, cx, cy)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        // Upper & lower gravitationally lensed arches (NASA double-halo wrap)
        val archRx = horizonR * 1.62f
        val archRy = horizonR * 1.46f
        val archRect = RectF(cx - archRx, cy - archRy, cx + archRx, cy + archRy)
        strokePaint.strokeWidth = horizonR * 0.36f
        strokePaint.shader = LinearGradient(
            cx - archRx, cy, cx + archRx, cy,
            intArrayOf(
                withAlpha(coreColor, (205 * config.glowIntensity).toInt().coerceIn(0, 245)),
                withAlpha(midColor, (150 * config.glowIntensity).toInt().coerceIn(0, 210)),
                withAlpha(outerColor, (72 * config.glowIntensity).toInt().coerceIn(0, 140)),
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(archRect, strokePaint)

        // Pitch-black shadow
        paint.shader = null
        paint.color = Color.BLACK
        canvas.drawCircle(cx, cy, horizonR, paint)

        // Razor-thin NASA photon ring hugging the shadow (brighter on left)
        strokePaint.shader = LinearGradient(
            cx - horizonR, cy, cx + horizonR, cy,
            intArrayOf(
                withAlpha(coreColor, 250),
                withAlpha(midColor, 180),
                withAlpha(outerColor, 105),
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
        strokePaint.strokeWidth = (horizonR * 0.042f).coerceIn(1.2f, 3.8f)
        canvas.drawCircle(cx, cy, horizonR * 1.03f, strokePaint)

        // Front horizontal accretion disk with strong left-side Doppler beaming
        val diskRx = horizonR * 3.15f
        val diskRy = horizonR * (0.20f + config.tilt * 0.85f)
        val frontDiskRect = RectF(cx - diskRx, cy - diskRy, cx + diskRx, cy + diskRy)
        strokePaint.strokeWidth = horizonR * 0.30f
        strokePaint.shader = LinearGradient(
            cx - diskRx, cy, cx + diskRx, cy,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(coreColor, (245 * config.glowIntensity).toInt().coerceIn(0, 255)),
                withAlpha(midColor, (200 * config.glowIntensity).toInt().coerceIn(0, 240)),
                withAlpha(outerColor, (125 * config.glowIntensity).toInt().coerceIn(0, 190)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.25f, 0.48f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawArc(frontDiskRect, -6f, 192f, false, strokePaint)

        // Sheared concentric filament threads
        val swirlPath = Path()
        val phase = t * config.spinSpeed * 1.2f
        for (band in 0..3) {
            val scale = 0.70f + band * 0.11f
            val rx = diskRx * scale
            val ry = diskRy * scale
            swirlPath.reset()
            for (s in 0..32) {
                val u = s / 32f
                val ang = Math.toRadians((10.0 + u * 160.0)).toFloat()
                val wobble = sin(u * 10f + phase + band * 2.0f) * horizonR * 0.02f
                val px = cx + cos(ang) * rx
                val py = cy + sin(ang) * ry + wobble
                if (s == 0) swirlPath.moveTo(px, py) else swirlPath.lineTo(px, py)
            }
            strokePaint.strokeWidth = (horizonR * (0.055f - band * 0.009f)).coerceAtLeast(1.2f)
            strokePaint.shader = LinearGradient(
                cx - rx, cy, cx + rx, cy,
                intArrayOf(
                    Color.TRANSPARENT,
                    withAlpha(coreColor, 245),
                    withAlpha(midColor, 175),
                    withAlpha(outerColor, 95),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.24f, 0.52f, 0.80f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(swirlPath, strokePaint)
        }

        canvas.restore()
    }

    private fun rgbToColor(rgb: FloatArray): Int = Color.rgb(
        (rgb[0].coerceIn(0f, 1f) * 255f).toInt(),
        (rgb[1].coerceIn(0f, 1f) * 255f).toInt(),
        (rgb[2].coerceIn(0f, 1f) * 255f).toInt(),
    )

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun fract(x: Float): Float = x - kotlin.math.floor(x)
}
