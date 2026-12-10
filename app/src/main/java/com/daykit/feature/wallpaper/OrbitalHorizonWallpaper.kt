package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * User configuration for DayKit's flagship featured **Orbital Horizon** live wallpaper.
 * Combines authentic NASA Blue Marble (Day), NASA Black Marble 2016 (Night), and NASA
 * Global Clouds satellite imagery with real NOAA/Meeus solar & lunar ephemeris, country-targeted
 * orbital framing, 24-hour time scrubbing or live real-time sync, and smooth Rayleigh/Mie optics.
 */
data class OrbitalHorizonConfig(
    /** Selected country ID from [OrbitalCountries] ("auto", "free_orbit", "in", "us", "jp", ...). */
    val countryId: String = OrbitalCountries.AUTO_ID,
    /** When true, Sun, terminator, Moon, and celestial sphere sync continuously to real clock time. */
    val syncWithTime: Boolean = true,
    /** Local time of day in minutes [0f..1439f] when [syncWithTime] is false (24-hour slot scroller). */
    val manualMinutes: Float = DEFAULT_MANUAL_MINUTES,
    /** Rayleigh + Mie + Ozone atmospheric limb scattering intensity (0.0..1.0). */
    val atmosphere: Float = DEFAULT_ATMOSPHERE,
    /** NASA satellite global cloud deck coverage (0.0..1.0). */
    val clouds: Float = DEFAULT_CLOUDS,
    /** Orbital altitude (0.0 = low-orbit close-up .. 1.0 = panoramic hemisphere). */
    val altitude: Float = DEFAULT_ALTITUDE,
    /** J2000 celestial starfield & Milky Way visibility (0.0..1.0). */
    val stars: Float = DEFAULT_STARS,
    /** 557.7nm atomic oxygen nightglow & polar geomagnetic aurora strength (0.0..1.0). */
    val aurora: Float = DEFAULT_AURORA,
    /** Vertical horizon pitch framing (0.0 = lower .. 1.0 = higher). */
    val horizon: Float = DEFAULT_HORIZON,
) {
    fun clamped(): OrbitalHorizonConfig = copy(
        countryId = OrbitalCountries.findById(countryId).id,
        manualMinutes = manualMinutes.coerceIn(0f, 1439.9f),
        atmosphere = atmosphere.coerceIn(0f, 1f),
        clouds = clouds.coerceIn(0f, 1f),
        altitude = altitude.coerceIn(0f, 1f),
        stars = stars.coerceIn(0f, 1f),
        aurora = aurora.coerceIn(0f, 1f),
        horizon = horizon.coerceIn(0f, 1f),
    )

    companion object {
        const val DEFAULT_MANUAL_MINUTES = 540f // 09:00 crisp morning daylight if manual
        const val DEFAULT_ATMOSPHERE = 0.62f
        const val DEFAULT_CLOUDS = 0.42f
        const val DEFAULT_ALTITUDE = 0.44f
        const val DEFAULT_STARS = 0.72f
        const val DEFAULT_AURORA = 0.58f
        const val DEFAULT_HORIZON = 0.52f
    }
}

/**
 * Persists [OrbitalHorizonConfig] in [WeatherPrefs.prefs] under `oh_*` keys so
 * [WeatherGlassWallpaperService] updates live immediately via its shared preference listener.
 */
object OrbitalHorizonPrefs {
    private const val KEY_COUNTRY_ID = "oh_country_id"
    private const val KEY_SYNC_TIME = "oh_sync_time"
    private const val KEY_MANUAL_MINUTES = "oh_manual_minutes"
    private const val KEY_ATMOSPHERE = "oh_atmosphere"
    private const val KEY_CLOUDS = "oh_clouds"
    private const val KEY_ALTITUDE = "oh_altitude"
    private const val KEY_STARS = "oh_stars"
    private const val KEY_AURORA = "oh_aurora"
    private const val KEY_HORIZON = "oh_horizon"

    fun load(context: Context): OrbitalHorizonConfig {
        val p = WeatherPrefs.prefs(context)
        return OrbitalHorizonConfig(
            countryId = p.getString(KEY_COUNTRY_ID, OrbitalCountries.AUTO_ID) ?: OrbitalCountries.AUTO_ID,
            syncWithTime = p.getBoolean(KEY_SYNC_TIME, true),
            manualMinutes = p.getFloat(KEY_MANUAL_MINUTES, OrbitalHorizonConfig.DEFAULT_MANUAL_MINUTES),
            atmosphere = p.getFloat(KEY_ATMOSPHERE, OrbitalHorizonConfig.DEFAULT_ATMOSPHERE),
            clouds = p.getFloat(KEY_CLOUDS, OrbitalHorizonConfig.DEFAULT_CLOUDS),
            altitude = p.getFloat(KEY_ALTITUDE, OrbitalHorizonConfig.DEFAULT_ALTITUDE),
            stars = p.getFloat(KEY_STARS, OrbitalHorizonConfig.DEFAULT_STARS),
            aurora = p.getFloat(KEY_AURORA, OrbitalHorizonConfig.DEFAULT_AURORA),
            horizon = p.getFloat(KEY_HORIZON, OrbitalHorizonConfig.DEFAULT_HORIZON),
        ).clamped()
    }

    fun save(context: Context, config: OrbitalHorizonConfig) {
        val c = config.clamped()
        WeatherPrefs.prefs(context).edit()
            .putString(KEY_COUNTRY_ID, c.countryId)
            .putBoolean(KEY_SYNC_TIME, c.syncWithTime)
            .putFloat(KEY_MANUAL_MINUTES, c.manualMinutes)
            .putFloat(KEY_ATMOSPHERE, c.atmosphere)
            .putFloat(KEY_CLOUDS, c.clouds)
            .putFloat(KEY_ALTITUDE, c.altitude)
            .putFloat(KEY_STARS, c.stars)
            .putFloat(KEY_AURORA, c.aurora)
            .putFloat(KEY_HORIZON, c.horizon)
            .apply()
    }

    fun reset(context: Context): OrbitalHorizonConfig {
        val def = OrbitalHorizonConfig()
        save(context, def)
        return def
    }
}

/**
 * Resolved frame inputs combining config, target geography, and real astronomical ephemeris.
 */
data class ResolvedOrbitalFrame(
    val target: ResolvedOrbitalTarget,
    val targetLatDeg: Double,
    val targetLonDeg: Double,
    val effectiveUtcMillis: Long,
    val displayLocalMinutes: Float,
    val astro: OrbitalAstroState,
    val camera: OrbitalCameraFrame,
)

/**
 * Flagship real-time astrophysics Orbital Horizon renderer powered by authentic NASA satellite imagery:
 *  - NASA Blue Marble (daytime surface & ocean bathymetry)
 *  - NASA Black Marble 2016 VIIRS (real nighttime city lights)
 *  - NASA Blue Marble Global Clouds (real satellite cloud cover)
 *
 * Uses sub-pixel antialiased horizon silhouette blending and continuous multi-stratum Rayleigh,
 * Mie, and Chappuis Ozone scattering (zero banding or step noise along the horizon limb).
 */
object OrbitalHorizonRenderer {
    private const val TAG = "OrbitalHorizonRenderer"

    @Volatile
    private var shaderInitFailed = false

    private val shaderPaintLocal = object : ThreadLocal<Paint>() {
        override fun initialValue(): Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    }

    /**
     * Resolves the exact astronomical state and camera frame for the current configuration and timestamp.
     * Shared by both the renderer and the Wallpaper Studio telemetry UI for 1:1 parity.
     */
    fun resolveFrame(
        config: OrbitalHorizonConfig,
        nowUtcMillis: Long = System.currentTimeMillis(),
        timeSeconds: Float = 0f,
        pageOffset: Float = 0.5f,
        weatherLat: Double? = null,
        weatherLon: Double? = null,
        weatherCity: String? = null,
    ): ResolvedOrbitalFrame {
        val safe = config.clamped()
        val target = OrbitalCountries.resolveTarget(
            countryId = safe.countryId,
            weatherLat = weatherLat,
            weatherLon = weatherLon,
            weatherCity = weatherCity,
        )
        val effectiveUtcMillis = if (safe.syncWithTime) {
            nowUtcMillis
        } else {
            OrbitalAstronomy.localMinuteToUtcMillis(nowUtcMillis, target.zoneId, safe.manualMinutes)
        }
        val displayLocalMinutes = if (safe.syncWithTime) {
            OrbitalAstronomy.utcMillisToLocalMinute(effectiveUtcMillis, target.zoneId)
        } else {
            safe.manualMinutes
        }

        val (lat, lon) = if (target.isFreeOrbit) {
            OrbitalAstronomy.computeFreeOrbitLatLon(effectiveUtcMillis, timeSeconds)
        } else {
            target.latDeg to target.lonDeg
        }

        val astro = OrbitalAstronomy.computeState(effectiveUtcMillis, lat, lon)
        val camera = OrbitalAstronomy.computeOrbitalCamera(
            targetLatDeg = lat,
            targetLonDeg = lon,
            altitudeParam = safe.altitude,
            horizonParam = safe.horizon,
            pageOffset = pageOffset,
        )
        return ResolvedOrbitalFrame(
            target = target,
            targetLatDeg = lat,
            targetLonDeg = lon,
            effectiveUtcMillis = effectiveUtcMillis,
            displayLocalMinutes = displayLocalMinutes,
            astro = astro,
            camera = camera,
        )
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSeconds: Float,
        config: OrbitalHorizonConfig = OrbitalHorizonConfig(),
        pageOffset: Float = 0.5f,
        nowUtcMillis: Long = System.currentTimeMillis(),
        weatherLat: Double? = null,
        weatherLon: Double? = null,
        weatherCity: String? = null,
        context: Context? = null,
    ) {
        if (width <= 1f || height <= 1f) return
        val safe = config.clamped()
        val frame = resolveFrame(
            config = safe,
            nowUtcMillis = nowUtcMillis,
            timeSeconds = timeSeconds,
            pageOffset = pageOffset,
            weatherLat = weatherLat,
            weatherLon = weatherLon,
            weatherCity = weatherCity,
        )
        val earthTex = EarthMapGenerator.getOrCreate(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated &&
            !shaderInitFailed
        ) {
            if (OrbitalApi33Shader.draw(
                    canvas = canvas,
                    width = width,
                    height = height,
                    timeSeconds = timeSeconds,
                    config = safe,
                    frame = frame,
                    earthTex = earthTex,
                    paintLocal = shaderPaintLocal,
                )
            ) {
                return
            }
            shaderInitFailed = true
        }
        drawSoftwareFallback(canvas, width, height, safe, frame, earthTex)
    }

    /** Outlined into an API 33 class so ART on API 31–32 never rejects OrbitalHorizonRenderer verification. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object OrbitalApi33Shader {
        private val runtimeShaderLocal = object : ThreadLocal<RuntimeShader?>() {
            override fun initialValue(): RuntimeShader? = null
        }

        fun draw(
            canvas: Canvas,
            width: Float,
            height: Float,
            timeSeconds: Float,
            config: OrbitalHorizonConfig,
            frame: ResolvedOrbitalFrame,
            earthTex: EarthTextureSet,
            paintLocal: ThreadLocal<Paint>,
        ): Boolean {
            return try {
                var shader = runtimeShaderLocal.get()
                if (shader == null) {
                    shader = RuntimeShader(ORBITAL_HORIZON_AGSL)
                    runtimeShaderLocal.set(shader)
                }
                val cam = frame.camera
                val astro = frame.astro

                shader.setInputShader("uEarthDay", earthTex.dayShader)
                shader.setInputShader("uEarthNight", earthTex.nightShader)
                shader.setInputShader("uEarthClouds", earthTex.cloudsShader)
                shader.setFloatUniform("uResolution", width, height)
                shader.setFloatUniform("uTexSize", earthTex.width.toFloat(), earthTex.height.toFloat())
                shader.setFloatUniform("uCloudSize", earthTex.cloudWidth.toFloat(), earthTex.cloudHeight.toFloat())
                shader.setFloatUniform("uTime", timeSeconds % 3600f)
                shader.setFloatUniform("uCamPos", cam.camPos[0], cam.camPos[1], cam.camPos[2])
                shader.setFloatUniform("uCamFwd", cam.camFwd[0], cam.camFwd[1], cam.camFwd[2])
                shader.setFloatUniform("uCamRight", cam.camRight[0], cam.camRight[1], cam.camRight[2])
                shader.setFloatUniform("uCamUp", cam.camUp[0], cam.camUp[1], cam.camUp[2])
                shader.setFloatUniform("uSunDir", astro.sunDirEcef[0], astro.sunDirEcef[1], astro.sunDirEcef[2])
                shader.setFloatUniform("uMoonDir", astro.moonDirEcef[0], astro.moonDirEcef[1], astro.moonDirEcef[2])
                shader.setFloatUniform("uGmst", astro.gmstRad.toFloat())
                shader.setFloatUniform("uAtmosphere", config.atmosphere)
                shader.setFloatUniform("uClouds", config.clouds)
                shader.setFloatUniform("uStars", config.stars)
                shader.setFloatUniform("uAurora", config.aurora)

                val paint = paintLocal.get()!!
                paint.shader = shader
                canvas.drawRect(0f, 0f, width, height, paint)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "Orbital Horizon AGSL failed, falling back to software renderer", t)
                false
            }
        }
    }

    // =========================================================================
    // GPU AGSL NASA Blue Marble + Black Marble + Smooth Orbital Horizon Optics
    // =========================================================================

    internal const val ORBITAL_HORIZON_AGSL = """
uniform shader uEarthDay;
uniform shader uEarthNight;
uniform shader uEarthClouds;
uniform float2 uResolution;
uniform float2 uTexSize;
uniform float2 uCloudSize;
uniform float uTime;
uniform float3 uCamPos;
uniform float3 uCamFwd;
uniform float3 uCamRight;
uniform float3 uCamUp;
uniform float3 uSunDir;
uniform float3 uMoonDir;
uniform float uGmst;
uniform float uAtmosphere;
uniform float uClouds;
uniform float uStars;
uniform float uAurora;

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
        p = p * 2.06 + float3(13.7, 29.3, 17.1);
        a *= 0.49;
    }
    return v;
}

// Rotate ECEF direction into J2000 Equatorial Celestial Frame (ECI) via +GMST around +Y
float3 ecefToEci(float3 v, float gmst) {
    float c = cos(gmst);
    float s = sin(gmst);
    return float3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
}

// Convert right-handed ECEF unit normal into equirectangular UV in [0..1]
float2 ecefToUv(float3 n) {
    float lon = atan(n.x, n.z);
    float lat = asin(clamp(n.y, -1.0, 1.0));
    return float2(lon / 6.2831853 + 0.5, clamp(0.5 - lat / 3.14159265, 0.001, 0.999));
}

// Sample real NASA satellite global clouds with gentle living atmospheric drift
float sampleNasaClouds(float3 n, float t, float cloudAmt) {
    if (cloudAmt <= 0.01) return 0.0;
    float2 uv = ecefToUv(n);
    // Gentle zonal atmospheric drift (~360 deg over ~100 minutes so motion feels natural & calm)
    float drift1 = t * 0.00055;
    float2 c1 = float2((uv.x - drift1) * uCloudSize.x, uv.y * uCloudSize.y);
    float raw1 = float(uEarthClouds.eval(c1).r);

    // Subtle secondary higher-altitude cirrus wisp layer for gentle living depth
    float drift2 = t * 0.00095;
    float2 c2 = float2((uv.x + drift2 * 0.65 + 0.37) * uCloudSize.x, clamp(uv.y * 0.96 + 0.02, 0.002, 0.998) * uCloudSize.y);
    float raw2 = float(uEarthClouds.eval(c2).r);

    float combined = clamp(raw1 * 0.88 + raw2 * 0.20, 0.0, 1.0);
    // Allow user Clouds slider to smoothly sculpt from clear skies to lush storm coverage
    float threshold = mix(0.72, 0.04, cloudAmt);
    float density = smoothstep(threshold, min(threshold + 0.62, 1.0), combined);
    return density * smoothstep(0.0, 0.14, cloudAmt);
}

// Physically aligned J2000 Celestial Sphere: multi-depth stars + true Galactic Plane Milky Way
float3 sampleCelestialSphere(float3 rdEcef, float gmst, float starDensity, float t) {
    if (starDensity <= 0.01) return float3(0.0);
    float3 eci = normalize(ecefToEci(rdEcef, gmst));
    float3 col = float3(0.0);

    // 1. Real Milky Way Galactic Plane (GNP: RA 192.86°, Dec +27.13°; GC: RA 266.41°, Dec -28.94°)
    float3 gPole = float3(-0.1980, 0.4560, -0.8677);
    float3 gCenter = float3(-0.8734, -0.4838, -0.0549);
    float3 gSide = cross(gPole, gCenter);
    float galLat = dot(eci, gPole);
    float galLon = atan(dot(eci, gSide), dot(eci, gCenter));

    float band = exp(-pow(max(abs(galLat) / 0.22, 0.0001), 1.65));
    if (band > 0.015) {
        float coreBoost = 0.50 + 0.70 * exp(-pow(max(galLon / 1.15, 0.0001), 2.0));
        float mwCloud = fbm3(eci * 7.5 + float3(3.1, -2.4, 5.7));
        float riftNoise = fbm3(eci * 15.0 + float3(-1.8, 4.2, 2.9));
        float rift = 1.0 - 0.74 * exp(-pow(max((galLat + (riftNoise - 0.5) * 0.09) / 0.042, 0.0001), 2.0));
        float3 mwTint = mix(float3(0.30, 0.42, 0.68), float3(0.84, 0.68, 0.52), coreBoost * 0.56);
        col += mwTint * band * coreBoost * (0.25 + 0.75 * mwCloud) * rift * (0.13 * starDensity);
    }

    // 2. Crisp 3D spherical star layers (Planck star temperature ramp)
    float3 p1 = eci * 145.0;
    float3 id1 = floor(p1);
    float3 f1 = fract(p1) - 0.5;
    float r1 = hash31(id1);
    float th1 = mix(0.9984, 0.969, starDensity);
    if (r1 > th1) {
        float3 jit = (float3(hash31(id1 + 11.3), hash31(id1 + 27.1), hash31(id1 + 43.7)) - 0.5) * 0.48;
        float d = length(f1 - jit);
        float mag = fract(r1 * 113.7);
        float b = smoothstep(mix(0.075, 0.155, mag), 0.012, d);
        float tw = 0.90 + 0.10 * sin(t * (1.1 + mag * 1.3) + r1 * 140.0);
        float3 starTint = mix(float3(0.68, 0.84, 1.0), float3(1.0, 0.96, 0.90), smoothstep(0.15, 0.55, mag));
        starTint = mix(starTint, float3(1.0, 0.78, 0.54), smoothstep(0.60, 0.96, mag));
        col += starTint * (b * b * 1.40 + exp(-d * 18.0) * 0.15 * mag) * tw;
    }

    float3 p2 = eci * 285.0;
    float3 id2 = floor(p2);
    float3 f2 = fract(p2) - 0.5;
    float r2 = hash31(id2 + 83.4);
    float th2 = mix(0.9965, 0.948 - band * 0.030, starDensity);
    if (r2 > th2) {
        float b2 = smoothstep(0.155, 0.02, length(f2));
        float3 tint2 = mix(float3(0.76, 0.86, 1.0), float3(1.0, 0.92, 0.82), fract(r2 * 47.9));
        col += tint2 * b2 * b2 * (0.42 + band * 0.34);
    }

    return col;
}

// Geomagnetic Polar Aurora Oval (North Geomagnetic Pole: 80.7°N, 72.7°W in ECEF)
float3 samplePolarAurora(float3 n, float nightMask, float t, float auroraAmt) {
    if (auroraAmt <= 0.01 || nightMask <= 0.01) return float3(0.0);
    float3 magPole = float3(-0.1544, 0.9869, 0.0481);
    float absMagSin = clamp(abs(dot(n, magPole)), 0.0, 1.0);
    float magLat = asin(absMagSin);

    float ripple = fbm3(n * 8.5 + float3(t * 0.07, -t * 0.04, t * 0.05)) - 0.5;
    float ovalDist = (magLat - (1.17 + ripple * 0.08)) / 0.078;
    float oval = exp(-(ovalDist * ovalDist));
    if (oval < 0.01) return float3(0.0);

    float curtains = smoothstep(0.36, 0.84, fbm3(n * 22.0 + float3(t * 0.14, t * 0.08, -t * 0.12)));
    float shimmer = 0.68 + 0.32 * sin(t * 0.85 + n.x * 16.0 + n.z * 13.0 + ripple * 7.0);
    float3 colGreen = float3(0.10, 0.92, 0.50);
    float3 colViolet = float3(0.54, 0.18, 0.90);
    float3 aurCol = mix(colGreen, colViolet, smoothstep(0.48, 0.92, curtains) * 0.42);
    return aurCol * oval * curtains * shimmer * nightMask * (0.78 * auroraAmt);
}

float3 acesToneMap(float3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float minDim = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / minDim;

    // Perspective orbital camera ray in right-handed ECEF
    float3 rd = normalize(uCamFwd * 1.56 + uCamRight * uv.x - uCamUp * uv.y);

    float atmoGain = mix(0.38, 1.38, uAtmosphere);

    // Exact ray-sphere closest approach for silky, sub-pixel antialiased horizon geometry
    float b = dot(uCamPos, rd);
    float cEarth = dot(uCamPos, uCamPos) - 1.0;
    float disc = b * b - cEarth;

    float tClosest = max(-b, 0.0);
    float3 closestP = uCamPos + rd * tClosest;
    float closestLen = length(closestP);
    float limbAlt = closestLen - 1.0;
    float3 limbN = closestP / max(closestLen, 0.0001);

    // Sub-pixel AA width at the tangent horizon -> eliminates all stair-stepping and harsh horizon seams
    float pxWorld = max(tClosest / (1.56 * minDim), 0.00035);
    float earthMask = smoothstep(pxWorld * 0.95, -pxWorld * 0.95, limbAlt);

    // Unified Beer-Lambert solar atmospheric scattering along the curved horizon limb
    float sunDotLimb = dot(limbN, uSunDir);
    float sunAirmassLimb = exp(-sunDotLimb * 5.2) * 0.44;
    float3 limbSunTint = exp(-float3(0.20, 0.56, 1.48) * sunAirmassLimb);
    float limbDay = smoothstep(-0.26, 0.22, sunDotLimb);
    float limbTwil = exp(-pow(max((sunDotLimb + 0.04) / 0.16, 0.0001), 2.0));

    // Three physically-ordered atmospheric color bands (troposphere -> Rayleigh blue -> ozone cobalt)
    float3 tropoCol = mix(float3(0.76, 0.91, 1.00), float3(1.00, 0.62, 0.28), limbTwil * 0.78) * limbSunTint;
    float3 stratCol = mix(float3(0.14, 0.52, 1.00), float3(0.88, 0.36, 0.22), limbTwil * 0.40) * mix(limbSunTint, float3(1.0), 0.36);
    float3 mesoCol = mix(float3(0.05, 0.20, 0.68), float3(0.22, 0.16, 0.52), limbTwil * 0.62);

    // -------------------------------------------------------------------------
    // 1. Space + Smooth Continuous Outer Atmospheric Limb (evaluated whenever earthMask < 1)
    // -------------------------------------------------------------------------
    float3 spaceCol = float3(0.0);
    if (earthMask < 0.999) {
        float alt = max(limbAlt, 0.0);
        float tropo = exp(-alt / 0.0046);
        float strat = exp(-alt / 0.0155);
        float meso = exp(-alt / 0.038);

        float3 outerHalo = (tropoCol * tropo * 0.92 + stratCol * strat * 0.80 + mesoCol * meso * 0.28) * limbDay * atmoGain;

        // Creeping Mie forward-scattering solar glow when Sun grazes the horizon
        float cosSun = max(dot(rd, uSunDir), 0.0);
        float mieLimb = (pow(max(cosSun, 0.0001), 52.0) * 1.65 + pow(max(cosSun, 0.0001), 9.0) * 0.28) * exp(-alt / 0.028);
        outerHalo += float3(1.00, 0.86, 0.66) * mieLimb * limbDay * atmoGain;

        // Delicate real 557.7 nm atomic oxygen nightglow & polar aurora above dark limb
        float limbNight = smoothstep(0.06, -0.22, sunDotLimb);
        if (alt < 0.065 && uAurora > 0.01 && limbNight > 0.005) {
            float airglow = exp(-pow(max((alt - 0.014) / 0.0038, 0.0001), 2.0));
            outerHalo += float3(0.14, 0.78, 0.54) * airglow * limbNight * (0.14 * uAurora * atmoGain);
            outerHalo += samplePolarAurora(limbN, limbNight, uTime, uAurora) * exp(-alt / 0.020) * 0.65;
        }

        // Deep-space starfield & Milky Way (naturally dimmed right inside bright daytime limb glare)
        float haloLuma = dot(outerHalo, float3(0.299, 0.587, 0.114));
        float starExposure = 1.0 / (1.0 + haloLuma * 2.6);
        float starLimbFade = smoothstep(0.001, 0.018, alt);
        float3 bgSpace = sampleCelestialSphere(rd, uGmst, uStars, uTime) * starExposure * starLimbFade;

        // Real Sun disc + corona at exact astronomical direction uSunDir
        float sunCos = dot(rd, uSunDir);
        if (sunCos > 0.90) {
            float sunDisc = smoothstep(0.99935, 0.99982, sunCos);
            float innerCorona = pow(max(sunCos, 0.0001), 520.0) * 2.4;
            float outerCorona = pow(max(sunCos, 0.0001), 48.0) * 0.40;
            bgSpace += float3(1.0, 0.98, 0.93) * (sunDisc * 9.0 + innerCorona)
                + float3(1.0, 0.84, 0.62) * outerCorona;
        }

        // Real Moon disc shaded by exact Sun-Earth-Moon lunar phase
        float moonCos = dot(rd, uMoonDir);
        if (moonCos > 0.9992) {
            float moonAng = acos(clamp(moonCos, -1.0, 1.0));
            float moonRad = 0.011;
            if (moonAng < moonRad) {
                float3 mRight = normalize(cross(float3(0.0, 1.0, 0.0), uMoonDir));
                float3 mUp = cross(uMoonDir, mRight);
                float mx = dot(rd, mRight) / moonRad;
                float my = dot(rd, mUp) / moonRad;
                float mz = sqrt(max(1.0 - mx * mx - my * my, 0.0));
                float3 mNorm = normalize(mRight * mx + mUp * my - uMoonDir * mz);
                float mLight = max(dot(mNorm, uSunDir), 0.0);
                float maria = 0.72 + 0.28 * fbm3(mNorm * 5.2 + float3(2.1, -1.3, 3.7));
                float edgeAA = smoothstep(moonRad, moonRad * 0.84, moonAng);
                float3 moonCol = float3(0.92, 0.91, 0.88) * maria * (0.04 + 1.35 * mLight);
                bgSpace = mix(bgSpace, moonCol, edgeAA);
            }
        }

        // Atmospheric extinction of stars/Sun grazing directly behind the horizon
        float3 limbSpaceTrans = exp(-float3(0.08, 0.18, 0.42) * exp(-alt / 0.012) * atmoGain);
        spaceCol = bgSpace * limbSpaceTrans + outerHalo;
    }

    // -------------------------------------------------------------------------
    // 2. NASA Earth Surface (Blue Marble Day + Black Marble 2016 Night + NASA Clouds)
    // -------------------------------------------------------------------------
    float3 earthCol = float3(0.0);
    if (earthMask > 0.001) {
        float tHit = disc > 0.0 ? (-b - sqrt(max(disc, 0.0))) : tClosest;
        float3 hitP = uCamPos + rd * tHit;
        float3 n = normalize(hitP);

        float2 eUv = ecefToUv(n);
        float2 tc = float2(eUv.x * uTexSize.x, eUv.y * uTexSize.y);

        // Authentic NASA Blue Marble (Day) & NASA Black Marble 2016 (Night)
        float3 dayTex = float3(uEarthDay.eval(tc).rgb);
        float3 nightTex = float3(uEarthNight.eval(tc).rgb);

        // Pixel-accurate Ocean Water Mask derived directly from NASA Blue Marble bathymetry
        float bOverR = dayTex.b / max(dayTex.r, 0.008);
        float deepSea = smoothstep(0.14, 0.06, dayTex.r) * smoothstep(0.22, 0.11, dayTex.g)
            * smoothstep(0.12, 0.22, dayTex.b) * smoothstep(1.55, 2.25, bOverR);
        float shallowSea = smoothstep(0.17, 0.08, dayTex.r) * smoothstep(0.16, 0.28, dayTex.g)
            * smoothstep(0.22, 0.34, dayTex.b) * smoothstep(1.45, 2.05, bOverR);
        float waterMask = clamp(max(deepSea, shallowSea), 0.0, 1.0);
        float landMask = 1.0 - waterMask;

        // Subtle physical solar illumination & grazing atmospheric reddening across the terminator
        float ndotl = dot(n, uSunDir);
        float airmass = 1.0 / (max(ndotl, 0.0) + 0.12);
        float3 sunTint = exp(-float3(0.08, 0.19, 0.45) * max(airmass - 1.0, 0.0) * 0.42);
        float dayWrap = smoothstep(-0.11, 0.10, ndotl);

        // Crisp photographic Blue Marble daylight albedo (slightly richer linear contrast for OLED)
        float3 dayAlbedo = pow(max(dayTex, float3(0.0001)), float3(1.08)) * 1.18;
        float diffuse = max(ndotl, 0.0) * 1.12 + max(ndotl + 0.08, 0.0) * 0.10;
        float3 litDay = dayAlbedo * sunTint * (diffuse * dayWrap);

        // Realistic Fresnel Ocean Sun-Glint Specular (strictly on NASA oceans & lakes)
        float3 hvRaw = uSunDir - rd;
        float3 hVec = length(hvRaw) > 0.0005 ? normalize(hvRaw) : n;
        float ndoth = max(dot(n, hVec), 0.0001);
        float glintTight = pow(max(ndoth, 0.0001), 76.0) * 0.88;
        float glintBroad = pow(max(ndoth, 0.0001), 14.0) * 0.18;
        float3 oceanSpec = sunTint * (glintTight + glintBroad) * waterMask * smoothstep(-0.02, 0.16, ndotl);

        // Real NASA Global Satellite Clouds + Subtle Cloud Drop Shadows on Earth
        float cloudVal = sampleNasaClouds(n, uTime, uClouds);
        float cloudShadowVal = sampleNasaClouds(normalize(n + uSunDir * 0.008), uTime, uClouds);
        float cloudShadow = 1.0 - cloudShadowVal * 0.46 * smoothstep(0.0, 0.22, ndotl);

        float3 daySurface = (litDay + oceanSpec) * cloudShadow;

        // High-altitude NASA clouds catch warm golden-coral light along the sunrise/sunset terminator
        float cloudDay = smoothstep(-0.15, 0.15, ndotl);
        float cloudTerm = exp(-pow(max((ndotl + 0.02) / 0.12, 0.0001), 2.0));
        float3 cloudSunCol = mix(sunTint, float3(1.00, 0.56, 0.30), cloudTerm * 0.55);
        float3 cloudLit = float3(0.96, 0.98, 1.00) * cloudSunCol * (0.015 + 1.08 * max(ndotl + 0.08, 0.0) * cloudDay);
        // Subtle moonlight on nightside clouds
        float moonLit = max(dot(n, uMoonDir), 0.0);
        cloudLit += float3(0.32, 0.42, 0.62) * (0.012 + 0.032 * moonLit);

        // ---------------------------------------------------------------------
        // Authentic NASA Black Marble 2016 Night Hemisphere
        // ---------------------------------------------------------------------
        float nightMask = smoothstep(0.07, -0.15, ndotl);

        // Subtle velvety moonlit/starlit night land silhouette (oceans stay pure OLED black)
        float3 nightTerrain = nightTex * float3(0.45, 0.52, 0.78) * (0.14 + 0.16 * moonLit) * landMask;

        // Extract pure warm golden-white NASA VIIRS city lights (isolating them from cool moonlit terrain!)
        float warmCity = max((nightTex.r * 0.62 + nightTex.g * 0.38) - nightTex.b * 0.72, 0.0);
        float brightCity = max(min(nightTex.r, nightTex.g) - 0.34, 0.0) * 1.75;
        float citySignal = warmCity * 2.45 + brightCity;
        float cityEnergy = smoothstep(0.030, 0.62, citySignal);

        // Realistic tungsten-amber highways/towns -> incandescent warm-white megacity cores
        float3 cityColor = mix(float3(1.00, 0.55, 0.16), float3(1.00, 0.80, 0.44), smoothstep(0.05, 0.48, cityEnergy));
        cityColor = mix(cityColor, float3(1.00, 0.96, 0.84), smoothstep(0.55, 0.95, cityEnergy));

        // Clouds naturally soften direct city light & pick up a delicate warm urban underglow
        float3 nasaCities = cityColor * (cityEnergy * (1.0 - cloudVal * 0.68) + cityEnergy * cloudVal * 0.22) * nightMask * 1.65;

        // Combine Day surface + Clouds + Night terrain + NASA Black Marble city lights
        float3 surfaceCol = mix(daySurface + nightTerrain * nightMask, cloudLit, cloudVal * 0.88);
        surfaceCol += nasaCities;

        // Subtle geomagnetic polar aurora shimmering over high-latitude night hemisphere
        surfaceCol += samplePolarAurora(n, nightMask, uTime, uAurora) * (0.55 + 0.45 * (1.0 - cloudVal * 0.4));

        // Seamless Rayleigh aerial perspective + inner horizon rim matched 1:1 to outerHalo!
        float mu = max(dot(n, -rd), 0.0);
        float viewOD = 1.0 / (mu + 0.16) - 0.86;
        float3 surfTrans = exp(-float3(0.030, 0.075, 0.185) * viewOD * atmoGain);

        float innerTropo = exp(-mu * 13.5);
        float innerStrat = exp(-mu * 4.6);
        float innerVeil = exp(-mu * 1.75) * 0.13;
        float3 innerAtmo = (tropoCol * innerTropo * 0.92 + stratCol * (innerStrat * 0.80 + innerVeil)) * limbDay * atmoGain;

        // Subtle warm Mie forward scatter along the inside of a sunrise/sunset horizon
        float cosSunIn = max(dot(rd, uSunDir), 0.0);
        float innerMie = pow(max(cosSunIn, 0.0001), 16.0) * innerStrat * 0.45 * limbDay * atmoGain;
        innerAtmo += float3(1.00, 0.82, 0.58) * innerMie;

        earthCol = surfaceCol * surfTrans + innerAtmo;
    }

    // Sub-pixel smooth horizon transition between NASA Earth and Outer Atmosphere/Space
    float3 col = mix(spaceCol, earthCol, earthMask);

    // Filmic ACES HDR tone mapping + clean OLED black anchor + 8-bit dither
    float3 mapped = acesToneMap(col * 1.10);
    mapped = pow(max(mapped, float3(0.0001)), float3(0.95));
    float dither = (hash21(fragCoord) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + dither, 0.0, 1.0)), 1.0);
}
"""

    // =========================================================================
    // Matching Software Raycast Fallback (Swatch Thumbnails & API 31–32 Devices)
    // =========================================================================

    private class FallbackScratch {
        var bmp: Bitmap? = null
        var pixels: IntArray = IntArray(0)
        val blitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val srcRect = Rect()
        val dstRect = RectF()
    }

    private val fallbackLocal = object : ThreadLocal<FallbackScratch>() {
        override fun initialValue(): FallbackScratch = FallbackScratch()
    }

    private fun drawSoftwareFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        config: OrbitalHorizonConfig,
        frame: ResolvedOrbitalFrame,
        earthTex: EarthTextureSet,
    ) {
        val aspect = h / w.coerceAtLeast(1f)
        val bufW = w.toInt().coerceIn(64, 240)
        val bufH = (bufW * aspect).toInt().coerceIn(64, 520)

        val scratch = fallbackLocal.get()!!
        var bmp = scratch.bmp
        if (bmp == null || bmp.isRecycled || bmp.width != bufW || bmp.height != bufH) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(bufW, bufH, Bitmap.Config.ARGB_8888)
            scratch.bmp = bmp
        }
        val total = bufW * bufH
        if (scratch.pixels.size != total) {
            scratch.pixels = IntArray(total)
        }
        val out = scratch.pixels

        val cam = frame.camera
        val roX = cam.camPos[0]
        val roY = cam.camPos[1]
        val roZ = cam.camPos[2]
        val fwdX = cam.camFwd[0]
        val fwdY = cam.camFwd[1]
        val fwdZ = cam.camFwd[2]
        val rgtX = cam.camRight[0]
        val rgtY = cam.camRight[1]
        val rgtZ = cam.camRight[2]
        val upX = cam.camUp[0]
        val upY = cam.camUp[1]
        val upZ = cam.camUp[2]

        val sunX = frame.astro.sunDirEcef[0]
        val sunY = frame.astro.sunDirEcef[1]
        val sunZ = frame.astro.sunDirEcef[2]

        val texW = earthTex.fallbackW
        val texH = earthTex.fallbackH
        val dayPx = earthTex.dayFallbackPixels
        val nightPx = earthTex.nightFallbackPixels
        val cloudPx = earthTex.cloudsFallbackPixels

        val minDim = min(bufW, bufH).toFloat()
        val halfW = bufW * 0.5f
        val halfH = bufH * 0.5f
        val atmoGain = 0.38f + config.atmosphere * 1.00f
        val roDotRo = roX * roX + roY * roY + roZ * roZ
        val cEarth = roDotRo - 1.0f
        val invTwoPi = (1.0 / (2.0 * PI)).toFloat()
        val invPi = (1.0 / PI).toFloat()

        for (py in 0 until bufH) {
            val vScreen = (py + 0.5f - halfH) / minDim
            val rowIdx = py * bufW
            for (px in 0 until bufW) {
                val uScreen = (px + 0.5f - halfW) / minDim
                val dx0 = fwdX * 1.56f + rgtX * uScreen - upX * vScreen
                val dy0 = fwdY * 1.56f + rgtY * uScreen - upY * vScreen
                val dz0 = fwdZ * 1.56f + rgtZ * uScreen - upZ * vScreen
                val invLen = 1f / sqrt(dx0 * dx0 + dy0 * dy0 + dz0 * dz0).coerceAtLeast(1e-6f)
                val rdX = dx0 * invLen
                val rdY = dy0 * invLen
                val rdZ = dz0 * invLen

                val b = roX * rdX + roY * rdY + roZ * rdZ
                val disc = b * b - cEarth
                val tClosest = max(-b, 0f)
                val cx = roX + rdX * tClosest
                val cy = roY + rdY * tClosest
                val cz = roZ + rdZ * tClosest
                val cLen = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-5f)
                val limbAlt = cLen - 1.0f
                val lSun = (cx * sunX + cy * sunY + cz * sunZ) / cLen
                val lDay = ((lSun + 0.26f) / 0.48f).coerceIn(0f, 1f)
                val lTwilX = (lSun + 0.04f) / 0.16f
                val lTwil = exp(-(lTwilX * lTwilX))

                var cr: Float
                var cg: Float
                var cb: Float

                if (disc > 0f && -b - sqrt(disc) > 0f) {
                    val tHit = -b - sqrt(disc)
                    val nx = roX + rdX * tHit
                    val ny = roY + rdY * tHit
                    val nz = roZ + rdZ * tHit

                    val lon = atan2(nx, nz)
                    val lat = asin(ny.coerceIn(-1f, 1f))
                    val tu = (((lon * invTwoPi + 0.5f) * texW).toInt() % texW + texW) % texW
                    val tv = ((0.5f - lat * invPi) * texH).toInt().coerceIn(0, texH - 1)
                    val tIdx = tv * texW + tu
                    val dCol = dayPx[tIdx]
                    val nCol = nightPx[tIdx]
                    val cValRaw = (cloudPx[tIdx] and 0xFF) / 255f

                    val dr = ((dCol shr 16) and 0xFF) / 255f
                    val dg = ((dCol shr 8) and 0xFF) / 255f
                    val db = (dCol and 0xFF) / 255f
                    val nr = ((nCol shr 16) and 0xFF) / 255f
                    val ng = ((nCol shr 8) and 0xFF) / 255f
                    val nb = (nCol and 0xFF) / 255f

                    val ndotl = nx * sunX + ny * sunY + nz * sunZ
                    val day = ((ndotl + 0.11f) / 0.21f).coerceIn(0f, 1f)
                    val diff = (max(ndotl, 0f) * 1.15f + max(ndotl + 0.08f, 0f) * 0.10f) * day
                    val termX = (ndotl + 0.01f) / 0.14f
                    val term = exp(-(termX * termX))

                    val sunR = 1.0f
                    val sunG = 1.0f - term * 0.30f
                    val sunB = 1.0f - term * 0.62f

                    val cloudAlpha = ((cValRaw - (0.70f - config.clouds * 0.66f)) / 0.55f).coerceIn(0f, 1f) * config.clouds
                    val litCloud = (0.015f + 1.05f * max(ndotl + 0.06f, 0f) * day)

                    cr = dr * 1.15f * sunR * diff * (1f - cloudAlpha * 0.85f) + sunR * litCloud * cloudAlpha * 0.85f
                    cg = dg * 1.15f * sunG * diff * (1f - cloudAlpha * 0.85f) + sunG * litCloud * cloudAlpha * 0.85f
                    cb = db * 1.15f * sunB * diff * (1f - cloudAlpha * 0.85f) + sunB * litCloud * cloudAlpha * 0.85f

                    // NASA Black Marble city lights on nightside
                    val night = ((0.06f - ndotl) / 0.20f).coerceIn(0f, 1f)
                    if (night > 0.01f) {
                        val warm = max((nr * 0.62f + ng * 0.38f) - nb * 0.72f, 0f)
                        val core = max(min(nr, ng) - 0.34f, 0f) * 1.7f
                        val city = ((warm * 2.4f + core - 0.03f) / 0.58f).coerceIn(0f, 1f) * night * (1f - cloudAlpha * 0.60f)
                        cr += nr * 0.10f * night + city * 1.55f
                        cg += ng * 0.12f * night + city * 1.18f
                        cb += nb * 0.18f * night + city * 0.62f
                    }

                    // Matched inner Rayleigh horizon haze
                    val mu = max(-(nx * rdX + ny * rdY + nz * rdZ), 0f)
                    val inner = (exp(-mu * 13f) * 0.85f + exp(-mu * 4.5f) * 0.75f) * lDay * atmoGain
                    cr += (0.24f + lTwil * 0.65f) * inner
                    cg += (0.62f + lTwil * 0.12f) * inner
                    cb += (1.0f - lTwil * 0.35f) * inner
                } else {
                    val alt = max(limbAlt, 0f)
                    cr = 0.003f
                    cg = 0.005f
                    cb = 0.012f

                    if (config.stars > 0.05f && alt > 0.016f) {
                        val sh = ((px * 374761393 + py * 668265263) xor 0x5bf03635)
                        val sr = ((sh * 1274126177) and 0x7FFFFFFF) / 2147483647f
                        if (sr > 0.992f - config.stars * 0.012f) {
                            val sb = ((sr - 0.975f) * 35f).coerceIn(0.2f, 1.0f) * config.stars
                            cr += sb * 0.88f
                            cg += sb * 0.93f
                            cb += sb * 1.0f
                        }
                    }

                    if (alt < 0.14f) {
                        val tropo = exp(-alt / 0.005f)
                        val strat = exp(-alt / 0.016f)
                        val meso = exp(-alt / 0.038f)
                        val halo = (tropo * 0.90f + strat * 0.78f + meso * 0.25f) * lDay * atmoGain
                        cr += (0.24f + lTwil * 0.65f) * halo
                        cg += (0.62f + lTwil * 0.12f) * halo
                        cb += (1.0f - lTwil * 0.35f) * halo
                    }
                }

                val mr = (cr / (cr + 0.65f) * 1.24f).coerceIn(0f, 1f)
                val mg = (cg / (cg + 0.65f) * 1.24f).coerceIn(0f, 1f)
                val mb = (cb / (cb + 0.65f) * 1.24f).coerceIn(0f, 1f)
                out[rowIdx + px] = Color.rgb((mr * 255f).toInt(), (mg * 255f).toInt(), (mb * 255f).toInt())
            }
        }

        bmp.setPixels(out, 0, bufW, 0, 0, bufW, bufH)
        scratch.srcRect.set(0, 0, bufW, bufH)
        scratch.dstRect.set(0f, 0f, w, h)
        canvas.drawBitmap(bmp, scratch.srcRect, scratch.dstRect, scratch.blitPaint)
    }
}
