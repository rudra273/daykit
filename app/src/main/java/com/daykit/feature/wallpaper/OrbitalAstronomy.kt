package com.daykit.feature.wallpaper

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Astronomical twilight & daylight phase derived from true topocentric solar altitude.
 */
enum class SolarPhase(val label: String, val isNight: Boolean) {
    DAYLIGHT("Daylight", false),
    GOLDEN_HOUR("Golden Hour", false),
    CIVIL_TWILIGHT("Civil Twilight", false),
    NAUTICAL_TWILIGHT("Nautical Twilight", true),
    ASTRO_TWILIGHT("Astro Twilight", true),
    NIGHT("Night", true),
    MIDNIGHT_SUN("Midnight Sun", false),
    POLAR_NIGHT("Polar Night", true),
}

/**
 * Snapshot of real astronomical state at a specific UTC instant for a target location on Earth.
 *
 * Coordinate convention (Right-handed ECEF):
 *  - +Y = Geographic North Pole (lat +90°)
 *  - +Z = Prime Meridian Equator (lat 0°, lon 0°)
 *  - +X = 90°E Equator (lat 0°, lon +90°E)
 */
data class OrbitalAstroState(
    val utcMillis: Long,
    /** Julian Day (UTC/TT approximation accurate to < 0.001° for solar position). */
    val julianDay: Double,
    /** Subsolar latitude = Solar Declination in degrees (-23.44°..+23.44°). */
    val solarDeclinationDeg: Double,
    /** Subsolar geographic longitude in degrees (-180°..+180°). */
    val subsolarLonDeg: Double,
    /** Greenwich Mean Sidereal Time in radians (0..2π), rotating ECEF -> J2000 ECI. */
    val gmstRad: Double,
    /** Equation of Time in minutes (-16..+17). */
    val equationOfTimeMin: Double,
    /** Unit vector toward the Sun in ECEF coordinates. */
    val sunDirEcef: FloatArray,
    /** Unit vector toward the Moon in ECEF coordinates (real lunar ephemeris). */
    val moonDirEcef: FloatArray,
    /** Illuminated fraction of the lunar disc (0.0 = New, 1.0 = Full). */
    val moonIllumination: Double,
    /** Topocentric solar altitude at target location in degrees (-90°..+90°). */
    val solarAltitudeDeg: Double,
    /** Topocentric solar azimuth clockwise from North in degrees (0°..360°). */
    val solarAzimuthDeg: Double,
    /** True astronomical daylight/twilight phase at target location. */
    val solarPhase: SolarPhase,
)

/**
 * Full 24-hour astronomical day profile for a location & date, driving the
 * 24-hour time slot scroller's sky gradient and sunrise/sunset markers.
 */
data class DaySkyProfile(
    /** Minute of day [0..1440] of sunrise in local timezone, or null during polar day/night. */
    val sunriseMinute: Float?,
    /** Minute of day [0..1440] of sunset in local timezone, or null during polar day/night. */
    val sunsetMinute: Float?,
    /** Minute of day [0..1440] of local solar noon. */
    val solarNoonMinute: Float,
    /** 48 sampled solar altitudes (every 30 minutes across 00:00..23:30) in degrees. */
    val halfHourAltitudesDeg: FloatArray,
    val isPolarDay: Boolean,
    val isPolarNight: Boolean,
)

/**
 * Pure-Kotlin real astrophysics ephemeris engine implementing:
 *  - Jean Meeus / NOAA Astronomical Almanac solar coordinates (declination, true ecliptic longitude,
 *    mean obliquity of the ecliptic, Equation of Center, Equation of Time, GMST, subsolar ECEF vector)
 *  - Low-precision Jean Meeus lunar ephemeris (geocentric ecliptic longitude/latitude, ECEF direction, phase)
 *  - Spherical topocentric solar altitude & azimuth with atmospheric refraction at the horizon (-0.833°)
 *  - Real 24-hour twilight profile (daylight, golden hour, civil/nautical/astronomical twilight, polar regimes)
 *  - Real 51.6° inclined Low Earth Orbit ground-track generator for Free Orbit mode
 */
object OrbitalAstronomy {

    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI
    private const val J2000_JD = 2451545.0
    private const val UNIX_EPOCH_JD = 2440587.5
    private const val MS_PER_DAY = 86_400_000.0
    private const val ISS_INCLINATION_DEG = 51.64
    private const val ISS_PERIOD_SECONDS = 5560.0 // ~92.67 minutes real ISS orbital period

    fun julianDay(utcMillis: Long): Double = (utcMillis / MS_PER_DAY) + UNIX_EPOCH_JD

    /**
     * Converts geographic latitude/longitude (degrees) into right-handed ECEF unit vector:
     * +Y North Pole, +Z Prime Meridian, +X 90°E.
     */
    fun latLonToEcef(latDeg: Double, lonDeg: Double): FloatArray {
        val phi = latDeg * DEG_TO_RAD
        val lam = lonDeg * DEG_TO_RAD
        val cosPhi = cos(phi)
        return floatArrayOf(
            (cosPhi * sin(lam)).toFloat(),
            sin(phi).toFloat(),
            (cosPhi * cos(lam)).toFloat(),
        )
    }

    /**
     * Computes exact solar & lunar ephemeris and topocentric solar coordinates for [targetLatDeg], [targetLonDeg]
     * at instant [utcMillis].
     */
    fun computeState(
        utcMillis: Long,
        targetLatDeg: Double,
        targetLonDeg: Double,
    ): OrbitalAstroState {
        val jd = julianDay(utcMillis)
        val n = jd - J2000_JD
        val t = n / 36525.0 // Julian centuries since J2000.0

        // 1. Solar Ephemeris (NOAA / Jean Meeus Ch. 25)
        val meanLonDeg = wrap360(280.46646 + t * (36000.76983 + 0.0003032 * t))
        val meanAnomDeg = wrap360(357.52911 + t * (35999.05029 - 0.0001537 * t))
        val meanAnomRad = meanAnomDeg * DEG_TO_RAD
        val ecc = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        // Equation of center
        val eqCenterDeg = (1.914602 - t * (0.004817 + 0.000014 * t)) * sin(meanAnomRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * meanAnomRad) +
            0.000289 * sin(3.0 * meanAnomRad)

        val trueLonDeg = meanLonDeg + eqCenterDeg
        // Apparent ecliptic longitude (nutation & aberration correction)
        val omegaNodeDeg = 125.04 - 1934.136 * t
        val apparentLonDeg = trueLonDeg - 0.00569 - 0.00478 * sin(omegaNodeDeg * DEG_TO_RAD)
        val apparentLonRad = apparentLonDeg * DEG_TO_RAD

        // Obliquity of the ecliptic (Earth's axial tilt ~23.439°)
        val meanObliqDeg = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        val obliqDeg = meanObliqDeg + 0.00256 * cos(omegaNodeDeg * DEG_TO_RAD)
        val obliqRad = obliqDeg * DEG_TO_RAD

        // Solar Right Ascension & Declination
        val sinDec = sin(obliqRad) * sin(apparentLonRad)
        val decRad = asin(sinDec.coerceIn(-1.0, 1.0))
        val raRad = atan2(cos(obliqRad) * sin(apparentLonRad), cos(apparentLonRad))
        val raDeg = wrap360(raRad * RAD_TO_DEG)

        // Greenwich Mean Sidereal Time (IAU 1982)
        val gmstDeg = wrap360(280.46061837 + 360.98564736629 * n + 0.000387933 * t * t)
        val gmstRad = gmstDeg * DEG_TO_RAD

        // Subsolar geographic longitude in ECEF: lon = RA - GMST
        val subsolarLonDeg = wrap180(raDeg - gmstDeg)
        val solarDeclinationDeg = decRad * RAD_TO_DEG

        // Equation of Time in minutes
        val y = kotlin.math.tan(obliqRad / 2.0).let { it * it }
        val l0Rad = meanLonDeg * DEG_TO_RAD
        val eotRad = y * sin(2.0 * l0Rad) -
            2.0 * ecc * sin(meanAnomRad) +
            4.0 * ecc * y * sin(meanAnomRad) * cos(2.0 * l0Rad) -
            0.5 * y * y * sin(4.0 * l0Rad) -
            1.25 * ecc * ecc * sin(2.0 * meanAnomRad)
        val equationOfTimeMin = 4.0 * eotRad * RAD_TO_DEG

        val sunDirEcef = latLonToEcef(solarDeclinationDeg, subsolarLonDeg)

        // 2. Lunar Ephemeris (Jean Meeus abridged low-precision geocentric coordinates, ~0.3° accuracy)
        val moonL = wrap360(218.316 + 13.176396 * n) // Mean longitude
        val moonM = wrap360(134.963 + 13.064993 * n) // Mean anomaly
        val moonF = wrap360(93.272 + 13.229350 * n)  // Mean distance from ascending node
        val moonEclLonDeg = moonL + 6.289 * sin(moonM * DEG_TO_RAD)
        val moonEclLatDeg = 5.128 * sin(moonF * DEG_TO_RAD)
        val mlRad = moonEclLonDeg * DEG_TO_RAD
        val mbRad = moonEclLatDeg * DEG_TO_RAD
        val moonRaRad = atan2(
            sin(mlRad) * cos(obliqRad) - kotlin.math.tan(mbRad) * sin(obliqRad),
            cos(mlRad),
        )
        val moonDecRad = asin(
            (sin(mbRad) * cos(obliqRad) + cos(mbRad) * sin(obliqRad) * sin(mlRad)).coerceIn(-1.0, 1.0),
        )
        val moonLonEcefDeg = wrap180(wrap360(moonRaRad * RAD_TO_DEG) - gmstDeg)
        val moonDirEcef = latLonToEcef(moonDecRad * RAD_TO_DEG, moonLonEcefDeg)

        // Lunar phase illumination fraction from Sun-Earth-Moon elongation
        val cosElong = (
            sunDirEcef[0] * moonDirEcef[0] +
                sunDirEcef[1] * moonDirEcef[1] +
                sunDirEcef[2] * moonDirEcef[2]
            ).toDouble().coerceIn(-1.0, 1.0)
        val moonIllumination = 0.5 * (1.0 - cosElong)

        // 3. Topocentric Solar Altitude & Azimuth at target (lat, lon)
        val (altDeg, azDeg) = computeSolarHorizontal(
            latDeg = targetLatDeg,
            lonDeg = targetLonDeg,
            declinationRad = decRad,
            subsolarLonDeg = subsolarLonDeg,
        )

        val phase = classifySolarPhase(
            altitudeDeg = altDeg,
            targetLatDeg = targetLatDeg,
            declinationDeg = solarDeclinationDeg,
        )

        return OrbitalAstroState(
            utcMillis = utcMillis,
            julianDay = jd,
            solarDeclinationDeg = solarDeclinationDeg,
            subsolarLonDeg = subsolarLonDeg,
            gmstRad = gmstRad,
            equationOfTimeMin = equationOfTimeMin,
            sunDirEcef = sunDirEcef,
            moonDirEcef = moonDirEcef,
            moonIllumination = moonIllumination,
            solarAltitudeDeg = altDeg,
            solarAzimuthDeg = azDeg,
            solarPhase = phase,
        )
    }

    /**
     * Computes topocentric solar altitude and azimuth (degrees) at [latDeg], [lonDeg].
     */
    fun computeSolarHorizontal(
        latDeg: Double,
        lonDeg: Double,
        declinationRad: Double,
        subsolarLonDeg: Double,
    ): Pair<Double, Double> {
        val phi = latDeg * DEG_TO_RAD
        // Local hour angle H = lon - subsolarLon (negative in morning/East, positive in afternoon/West)
        val hRad = wrap180(lonDeg - subsolarLonDeg) * DEG_TO_RAD
        val sinAlt = (sin(phi) * sin(declinationRad) + cos(phi) * cos(declinationRad) * cos(hRad))
            .coerceIn(-1.0, 1.0)
        val altRad = asin(sinAlt)
        val cosAlt = cos(altRad).coerceAtLeast(1e-6)
        val cosAz = ((sin(declinationRad) - sin(phi) * sinAlt) / (cos(phi).coerceAtLeast(1e-6) * cosAlt))
            .coerceIn(-1.0, 1.0)
        var azDeg = acos(cosAz) * RAD_TO_DEG
        if (sin(hRad) > 0.0) {
            azDeg = 360.0 - azDeg
        }
        return (altRad * RAD_TO_DEG) to wrap360(azDeg)
    }

    private fun classifySolarPhase(
        altitudeDeg: Double,
        targetLatDeg: Double,
        declinationDeg: Double,
    ): SolarPhase {
        val maxAlt = 90.0 - abs(targetLatDeg - declinationDeg)
        val minAlt = abs(targetLatDeg + declinationDeg) - 90.0
        if (minAlt > -0.833 && altitudeDeg < 10.0) return SolarPhase.MIDNIGHT_SUN
        if (maxAlt < -0.833 && altitudeDeg < -0.833) return SolarPhase.POLAR_NIGHT
        return when {
            altitudeDeg >= 6.0 -> SolarPhase.DAYLIGHT
            altitudeDeg >= -0.833 -> SolarPhase.GOLDEN_HOUR
            altitudeDeg >= -6.0 -> SolarPhase.CIVIL_TWILIGHT
            altitudeDeg >= -12.0 -> SolarPhase.NAUTICAL_TWILIGHT
            altitudeDeg >= -18.0 -> SolarPhase.ASTRO_TWILIGHT
            else -> SolarPhase.NIGHT
        }
    }

    /**
     * Computes the full 24-hour astronomical profile for a local date & timezone,
     * including sunrise/sunset times and 48 half-hourly solar altitudes.
     */
    fun computeDaySkyProfile(
        date: LocalDate,
        zoneId: ZoneId,
        targetLatDeg: Double,
        targetLonDeg: Double,
    ): DaySkyProfile {
        val altitudes = FloatArray(48)
        var maxAlt = -90.0
        var minAlt = 90.0
        var noonMinute = 720f

        for (i in 0 until 48) {
            val mins = i * 30
            val zdt = date.atTime(mins / 60, mins % 60).atZone(zoneId)
            val st = computeState(zdt.toInstant().toEpochMilli(), targetLatDeg, targetLonDeg)
            altitudes[i] = st.solarAltitudeDeg.toFloat()
            if (st.solarAltitudeDeg > maxAlt) {
                maxAlt = st.solarAltitudeDeg
                noonMinute = mins.toFloat()
            }
            if (st.solarAltitudeDeg < minAlt) {
                minAlt = st.solarAltitudeDeg
            }
        }

        // Standard geometric + refraction sunrise/sunset altitude = -0.833°
        val horizonThreshold = -0.833f
        var sunriseMin: Float? = null
        var sunsetMin: Float? = null

        for (i in 0 until 48) {
            val nextIdx = (i + 1) % 48
            val a0 = altitudes[i]
            val a1 = altitudes[nextIdx]
            if (sunriseMin == null && a0 < horizonThreshold && a1 >= horizonThreshold) {
                val frac = ((horizonThreshold - a0) / (a1 - a0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                sunriseMin = (i * 30f + frac * 30f) % 1440f
            }
            if (sunsetMin == null && a0 >= horizonThreshold && a1 < horizonThreshold) {
                val frac = ((a0 - horizonThreshold) / (a0 - a1).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                sunsetMin = (i * 30f + frac * 30f) % 1440f
            }
        }

        return DaySkyProfile(
            sunriseMinute = sunriseMin,
            sunsetMinute = sunsetMin,
            solarNoonMinute = noonMinute,
            halfHourAltitudesDeg = altitudes,
            isPolarDay = minAlt >= horizonThreshold,
            isPolarNight = maxAlt < horizonThreshold,
        )
    }

    /**
     * Converts a local [minuteOfDay] (0f..1440f) on the same local date as [referenceUtcMillis]
     * in [zoneId] back into an exact UTC timestamp.
     */
    fun localMinuteToUtcMillis(
        referenceUtcMillis: Long,
        zoneId: ZoneId,
        minuteOfDay: Float,
    ): Long {
        val safeMin = minuteOfDay.coerceIn(0f, 1439.9f)
        val totalSeconds = (safeMin * 60f).toInt().coerceIn(0, 86_399)
        val hour = totalSeconds / 3600
        val minute = (totalSeconds % 3600) / 60
        val second = totalSeconds % 60
        val date = Instant.ofEpochMilli(referenceUtcMillis).atZone(zoneId).toLocalDate()
        return date.atTime(hour, minute, second).atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Returns the current fractional minute of day [0f, 1440f) at [utcMillis] in [zoneId].
     */
    fun utcMillisToLocalMinute(utcMillis: Long, zoneId: ZoneId): Float {
        val zdt = Instant.ofEpochMilli(utcMillis).atZone(zoneId)
        return zdt.hour * 60f + zdt.minute + zdt.second / 60f
    }

    /**
     * Computes a realistic 51.64° inclined orbital ground-track position for Free Orbit (ISS) mode.
     * Accelerated gently by [orbitTimeSeconds] so the live wallpaper glides smoothly across continents.
     */
    fun computeFreeOrbitLatLon(utcMillis: Long, orbitTimeSeconds: Float): Pair<Double, Double> {
        val secondsSinceEpoch = (utcMillis / 1000.0) + orbitTimeSeconds * 8.5
        val phase = (secondsSinceEpoch / ISS_PERIOD_SECONDS) * 2.0 * PI
        val latRad = asin(sin(ISS_INCLINATION_DEG * DEG_TO_RAD) * sin(phase))
        val ascLon = atan2(cos(ISS_INCLINATION_DEG * DEG_TO_RAD) * sin(phase), cos(phase))
        // Account for Earth rotation under the orbital plane (westward nodal precession ~23°/orbit)
        val earthRot = (secondsSinceEpoch / 86164.0905) * 2.0 * PI
        val lonDeg = wrap180((ascLon - earthRot) * RAD_TO_DEG)
        return (latRad * RAD_TO_DEG) to lonDeg
    }

    /**
     * Computes exact spherical-trigonometry camera placement and basis vectors in ECEF
     * so that the target country ([targetLatDeg], [targetLonDeg]) sits cleanly in the hero
     * Earth viewing sweet spot while the curved horizon stays anchored at the chosen [horizonParam].
     */
    fun computeOrbitalCamera(
        targetLatDeg: Double,
        targetLonDeg: Double,
        altitudeParam: Float,
        horizonParam: Float,
        pageOffset: Float,
    ): OrbitalCameraFrame {
        // Camera distance D in Earth radii (1.0 = surface): 1.52 (close LEO ~3,300km) .. 2.75 (high orbit ~11,100km)
        val dist = 1.52 + (2.75 - 1.52) * altitudeParam.coerceIn(0f, 1f).toDouble()
        val earthAngularRadius = asin((1.0 / dist).coerceIn(-0.99, 0.99))

        // Desired horizon angular elevation on screen (-0.12 rad lower .. +0.24 rad higher; default +0.06 rad)
        val horizonElev = -0.10 + 0.34 * horizonParam.coerceIn(0f, 1f).toDouble()
        // Pitch camera UP from Earth center by alpha so top limb sits at +horizonElev
        val pitchRad = (earthAngularRadius - horizonElev).coerceIn(0.06, earthAngularRadius + 0.16)

        // Solve exact Law of Sines so target country appears ~14° below the horizon limb
        val heroDropRad = 0.245 // ~14° below horizon limb -> prime hero center of visible Earth
        val gammaHero = (earthAngularRadius - heroDropRad).coerceIn(0.02, earthAngularRadius - 0.04)
        val sinTotal = (dist * sin(gammaHero)).coerceIn(-0.97, 0.97)
        val latShiftDeg = ((asin(sinTotal) - gammaHero) * RAD_TO_DEG).coerceIn(5.0, 22.0)

        val camLatDeg = (targetLatDeg - latShiftDeg).coerceIn(-78.0, 78.0)
        // Subtle parallax shift across home-screen pages
        val parallaxLonDeg = (pageOffset.coerceIn(0f, 1f) - 0.5f) * 14.0
        val camLonDeg = wrap180(targetLonDeg + parallaxLonDeg)

        val subCam = latLonToEcef(camLatDeg, camLonDeg)
        val camPos = floatArrayOf(
            (subCam[0] * dist).toFloat(),
            (subCam[1] * dist).toFloat(),
            (subCam[2] * dist).toFloat(),
        )

        // Local tangent basis at sub-camera point:
        // forward0 = -subCam, east = normalize(north x subCam), localNorth = subCam x east
        val east = normalize3(
            subCam[2], // (0,1,0) x (x,y,z) = (z, 0, -x)
            0f,
            -subCam[0],
        )
        val localNorth = normalize3(
            subCam[1] * east[2] - subCam[2] * east[1],
            subCam[2] * east[0] - subCam[0] * east[2],
            subCam[0] * east[1] - subCam[1] * east[0],
        )

        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()
        val fwd = normalize3(
            -subCam[0] * cosP + localNorth[0] * sinP,
            -subCam[1] * cosP + localNorth[1] * sinP,
            -subCam[2] * cosP + localNorth[2] * sinP,
        )
        val up0 = normalize3(
            subCam[0] * sinP + localNorth[0] * cosP,
            subCam[1] * sinP + localNorth[1] * cosP,
            subCam[2] * sinP + localNorth[2] * cosP,
        )

        // Subtle cinematic ISS horizon roll (-3.5° + tiny parallax sway)
        val rollRad = (-0.062 + (pageOffset - 0.5) * 0.055)
        val cr = cos(rollRad).toFloat()
        val sr = sin(rollRad).toFloat()
        val right = normalize3(
            east[0] * cr + up0[0] * sr,
            east[1] * cr + up0[1] * sr,
            east[2] * cr + up0[2] * sr,
        )
        val up = normalize3(
            -east[0] * sr + up0[0] * cr,
            -east[1] * sr + up0[1] * cr,
            -east[2] * sr + up0[2] * cr,
        )

        return OrbitalCameraFrame(
            camPos = camPos,
            camFwd = fwd,
            camRight = right,
            camUp = up,
            distanceEarthRadii = dist.toFloat(),
            subCamLatDeg = camLatDeg,
            subCamLonDeg = camLonDeg,
        )
    }

    private fun normalize3(x: Float, y: Float, z: Float): FloatArray {
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
        return floatArrayOf(x / len, y / len, z / len)
    }

    internal fun wrap360(deg: Double): Double {
        val m = deg - floor(deg / 360.0) * 360.0
        return if (m < 0.0) m + 360.0 else m
    }

    internal fun wrap180(deg: Double): Double {
        var m = wrap360(deg)
        if (m > 180.0) m -= 360.0
        return m
    }
}

data class OrbitalCameraFrame(
    val camPos: FloatArray,
    val camFwd: FloatArray,
    val camRight: FloatArray,
    val camUp: FloatArray,
    val distanceEarthRadii: Float,
    val subCamLatDeg: Double,
    val subCamLonDeg: Double,
)
