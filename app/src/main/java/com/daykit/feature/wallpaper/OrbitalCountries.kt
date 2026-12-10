package com.daykit.feature.wallpaper

import java.time.ZoneId
import java.util.TimeZone

/**
 * Geographic country / orbital framing preset for Orbital Horizon.
 */
data class OrbitalCountry(
    val id: String,
    val name: String,
    val region: String,
    val latDeg: Double,
    val lonDeg: Double,
    /** IANA timezone ID (e.g. "Asia/Kolkata"). Empty string means device default timezone. */
    val zoneId: String,
    /** True for the quick-select pills shown directly in the studio strip. */
    val quickPick: Boolean = false,
) {
    fun resolveZoneId(): ZoneId = if (zoneId.isBlank()) {
        ZoneId.systemDefault()
    } else {
        runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() }
    }
}

/**
 * Global catalog of 65+ countries plus Auto (device timezone/location) and Free Orbit (ISS 51.6° track).
 */
object OrbitalCountries {

    const val AUTO_ID = "auto"
    const val FREE_ORBIT_ID = "free_orbit"

    val AUTO = OrbitalCountry(
        id = AUTO_ID,
        name = "Auto (Local)",
        region = "Adaptive",
        latDeg = 21.5,
        lonDeg = 79.0,
        zoneId = "",
        quickPick = true,
    )

    val FREE_ORBIT = OrbitalCountry(
        id = FREE_ORBIT_ID,
        name = "Free Orbit",
        region = "ISS 51.6°",
        latDeg = 0.0,
        lonDeg = 0.0,
        zoneId = "",
        quickPick = true,
    )

    val countries: List<OrbitalCountry> = listOf(
        // Asia
        OrbitalCountry("in", "India", "Asia", 21.5, 79.0, "Asia/Kolkata", quickPick = true),
        OrbitalCountry("jp", "Japan", "Asia", 36.2, 138.2, "Asia/Tokyo", quickPick = true),
        OrbitalCountry("cn", "China", "Asia", 34.5, 108.9, "Asia/Shanghai", quickPick = false),
        OrbitalCountry("kr", "South Korea", "Asia", 36.5, 127.8, "Asia/Seoul", quickPick = false),
        OrbitalCountry("id", "Indonesia", "Asia", -7.3, 110.4, "Asia/Jakarta", quickPick = false),
        OrbitalCountry("th", "Thailand", "Asia", 15.5, 101.0, "Asia/Bangkok", quickPick = false),
        OrbitalCountry("vn", "Vietnam", "Asia", 16.0, 106.5, "Asia/Ho_Chi_Minh", quickPick = false),
        OrbitalCountry("sg", "Singapore", "Asia", 1.35, 103.82, "Asia/Singapore", quickPick = false),
        OrbitalCountry("my", "Malaysia", "Asia", 4.2, 102.0, "Asia/Kuala_Lumpur", quickPick = false),
        OrbitalCountry("ph", "Philippines", "Asia", 14.6, 121.0, "Asia/Manila", quickPick = false),
        OrbitalCountry("pk", "Pakistan", "Asia", 30.4, 69.3, "Asia/Karachi", quickPick = false),
        OrbitalCountry("bd", "Bangladesh", "Asia", 23.7, 90.4, "Asia/Dhaka", quickPick = false),
        OrbitalCountry("np", "Nepal", "Asia", 28.2, 84.1, "Asia/Kathmandu", quickPick = false),
        OrbitalCountry("lk", "Sri Lanka", "Asia", 7.8, 80.7, "Asia/Colombo", quickPick = false),
        OrbitalCountry("tw", "Taiwan", "Asia", 23.7, 121.0, "Asia/Taipei", quickPick = false),
        OrbitalCountry("kz", "Kazakhstan", "Asia", 48.0, 67.0, "Asia/Almaty", quickPick = false),
        OrbitalCountry("mn", "Mongolia", "Asia", 46.8, 103.8, "Asia/Ulaanbaatar", quickPick = false),

        // Europe
        OrbitalCountry("gb", "United Kingdom", "Europe", 53.5, -2.0, "Europe/London", quickPick = true),
        OrbitalCountry("fr", "France", "Europe", 46.6, 2.4, "Europe/Paris", quickPick = false),
        OrbitalCountry("de", "Germany", "Europe", 51.2, 10.4, "Europe/Berlin", quickPick = false),
        OrbitalCountry("it", "Italy", "Europe", 42.8, 12.6, "Europe/Rome", quickPick = true),
        OrbitalCountry("es", "Spain", "Europe", 40.4, -3.7, "Europe/Madrid", quickPick = false),
        OrbitalCountry("pt", "Portugal", "Europe", 39.5, -8.0, "Europe/Lisbon", quickPick = false),
        OrbitalCountry("ch", "Switzerland", "Europe", 46.8, 8.2, "Europe/Zurich", quickPick = false),
        OrbitalCountry("nl", "Netherlands", "Europe", 52.2, 5.3, "Europe/Amsterdam", quickPick = false),
        OrbitalCountry("be", "Belgium", "Europe", 50.8, 4.4, "Europe/Brussels", quickPick = false),
        OrbitalCountry("at", "Austria", "Europe", 47.5, 14.5, "Europe/Vienna", quickPick = false),
        OrbitalCountry("pl", "Poland", "Europe", 52.0, 19.4, "Europe/Warsaw", quickPick = false),
        OrbitalCountry("gr", "Greece", "Europe", 39.0, 22.0, "Europe/Athens", quickPick = false),
        OrbitalCountry("no", "Norway", "Europe", 63.5, 10.8, "Europe/Oslo", quickPick = true),
        OrbitalCountry("se", "Sweden", "Europe", 61.5, 15.5, "Europe/Stockholm", quickPick = false),
        OrbitalCountry("fi", "Finland", "Europe", 63.0, 26.0, "Europe/Helsinki", quickPick = false),
        OrbitalCountry("is", "Iceland", "Europe", 64.9, -18.6, "Atlantic/Reykjavik", quickPick = false),
        OrbitalCountry("ie", "Ireland", "Europe", 53.3, -8.0, "Europe/Dublin", quickPick = false),
        OrbitalCountry("dk", "Denmark", "Europe", 56.0, 9.5, "Europe/Copenhagen", quickPick = false),
        OrbitalCountry("cz", "Czechia", "Europe", 49.8, 15.5, "Europe/Prague", quickPick = false),
        OrbitalCountry("ua", "Ukraine", "Europe", 49.0, 31.4, "Europe/Kyiv", quickPick = false),
        OrbitalCountry("ru", "Russia", "Europe", 58.0, 62.0, "Europe/Moscow", quickPick = false),

        // Americas
        OrbitalCountry("us", "United States", "Americas", 39.0, -98.5, "America/New_York", quickPick = true),
        OrbitalCountry("us_west", "USA (West Coast)", "Americas", 37.5, -119.5, "America/Los_Angeles", quickPick = false),
        OrbitalCountry("ca", "Canada", "Americas", 56.0, -96.0, "America/Toronto", quickPick = false),
        OrbitalCountry("mx", "Mexico", "Americas", 22.5, -102.0, "America/Mexico_City", quickPick = false),
        OrbitalCountry("br", "Brazil", "Americas", -14.2, -51.9, "America/Sao_Paulo", quickPick = true),
        OrbitalCountry("ar", "Argentina", "Americas", -34.6, -63.6, "America/Argentina/Buenos_Aires", quickPick = false),
        OrbitalCountry("cl", "Chile", "Americas", -33.4, -70.6, "America/Santiago", quickPick = false),
        OrbitalCountry("co", "Colombia", "Americas", 4.6, -74.1, "America/Bogota", quickPick = false),
        OrbitalCountry("pe", "Peru", "Americas", -10.0, -75.0, "America/Lima", quickPick = false),
        OrbitalCountry("ve", "Venezuela", "Americas", 7.5, -66.0, "America/Caracas", quickPick = false),
        OrbitalCountry("cu", "Cuba", "Americas", 21.5, -79.0, "America/Havana", quickPick = false),
        OrbitalCountry("gl", "Greenland", "Arctic", 72.0, -40.0, "America/Nuuk", quickPick = false),

        // Middle East
        OrbitalCountry("ae", "UAE", "Middle East", 24.4, 54.4, "Asia/Dubai", quickPick = true),
        OrbitalCountry("sa", "Saudi Arabia", "Middle East", 24.0, 45.0, "Asia/Riyadh", quickPick = false),
        OrbitalCountry("tr", "Turkey", "Middle East", 39.0, 35.2, "Europe/Istanbul", quickPick = false),
        OrbitalCountry("il", "Israel", "Middle East", 31.5, 34.8, "Asia/Jerusalem", quickPick = false),
        OrbitalCountry("qa", "Qatar", "Middle East", 25.3, 51.2, "Asia/Qatar", quickPick = false),
        OrbitalCountry("om", "Oman", "Middle East", 21.5, 57.0, "Asia/Muscat", quickPick = false),
        OrbitalCountry("ir", "Iran", "Middle East", 32.4, 53.7, "Asia/Tehran", quickPick = false),

        // Africa
        OrbitalCountry("eg", "Egypt", "Africa", 26.8, 30.8, "Africa/Cairo", quickPick = true),
        OrbitalCountry("za", "South Africa", "Africa", -28.5, 24.7, "Africa/Johannesburg", quickPick = false),
        OrbitalCountry("ma", "Morocco", "Africa", 31.8, -7.1, "Africa/Casablanca", quickPick = false),
        OrbitalCountry("ng", "Nigeria", "Africa", 9.1, 8.7, "Africa/Lagos", quickPick = false),
        OrbitalCountry("ke", "Kenya", "Africa", -0.5, 37.9, "Africa/Nairobi", quickPick = false),
        OrbitalCountry("et", "Ethiopia", "Africa", 9.1, 40.5, "Africa/Addis_Ababa", quickPick = false),
        OrbitalCountry("tz", "Tanzania", "Africa", -6.3, 35.0, "Africa/Dar_es_Salaam", quickPick = false),
        OrbitalCountry("dz", "Algeria", "Africa", 28.0, 2.6, "Africa/Algiers", quickPick = false),

        // Oceania
        OrbitalCountry("au", "Australia", "Oceania", -25.3, 134.5, "Australia/Sydney", quickPick = true),
        OrbitalCountry("nz", "New Zealand", "Oceania", -42.5, 172.5, "Pacific/Auckland", quickPick = false),
    )

    val allOptions: List<OrbitalCountry> = listOf(AUTO, FREE_ORBIT) + countries

    val quickPicks: List<OrbitalCountry> = allOptions.filter { it.quickPick }

    private val byId: Map<String, OrbitalCountry> = allOptions.associateBy { it.id }

    fun findById(id: String?): OrbitalCountry = byId[id] ?: AUTO

    /**
     * Resolves the effective target `(latDeg, lonDeg, zoneId, displayName)` for any selection.
     * For [AUTO], matches the device's IANA timezone to the corresponding country (or uses
     * saved weather coordinates if available and live-synced).
     */
    fun resolveTarget(
        countryId: String?,
        weatherLat: Double? = null,
        weatherLon: Double? = null,
        weatherCity: String? = null,
        deviceTimeZoneId: String = TimeZone.getDefault().id,
    ): ResolvedOrbitalTarget {
        val entry = findById(countryId)
        if (entry.id == FREE_ORBIT_ID) {
            return ResolvedOrbitalTarget(
                country = entry,
                latDeg = 0.0,
                lonDeg = 0.0,
                zoneId = ZoneId.systemDefault(),
                displayLabel = "Free Orbit",
                isFreeOrbit = true,
            )
        }
        if (entry.id != AUTO_ID) {
            return ResolvedOrbitalTarget(
                country = entry,
                latDeg = entry.latDeg,
                lonDeg = entry.lonDeg,
                zoneId = entry.resolveZoneId(),
                displayLabel = entry.name,
                isFreeOrbit = false,
            )
        }

        // Auto mode: prefer explicit weather city lat/lon if valid and non-zero, otherwise match device timezone
        if (weatherLat != null && weatherLon != null &&
            (kotlin.math.abs(weatherLat) > 0.01 || kotlin.math.abs(weatherLon) > 0.01) &&
            !weatherCity.isNullOrBlank()
        ) {
            return ResolvedOrbitalTarget(
                country = AUTO,
                latDeg = weatherLat.coerceIn(-80.0, 80.0),
                lonDeg = weatherLon.coerceIn(-180.0, 180.0),
                zoneId = ZoneId.systemDefault(),
                displayLabel = weatherCity,
                isFreeOrbit = false,
            )
        }

        val tzMatch = matchCountryForTimeZone(deviceTimeZoneId)
        return ResolvedOrbitalTarget(
            country = AUTO,
            latDeg = tzMatch.latDeg,
            lonDeg = tzMatch.lonDeg,
            zoneId = ZoneId.systemDefault(),
            displayLabel = tzMatch.name,
            isFreeOrbit = false,
        )
    }

    /** Matches an IANA timezone ID (e.g. "Asia/Kolkata", "America/Chicago") to its nearest country. */
    fun matchCountryForTimeZone(tzId: String): OrbitalCountry {
        countries.firstOrNull { it.zoneId.equals(tzId, ignoreCase = true) }?.let { return it }
        val lower = tzId.lowercase()
        return when {
            lower.contains("kolkata") || lower.contains("calcutta") -> findById("in")
            lower.contains("los_angeles") || lower.contains("vancouver") || lower.contains("phoenix") -> findById("us_west")
            lower.startsWith("america/new_york") || lower.startsWith("america/chicago") ||
                lower.startsWith("america/denver") || lower.startsWith("us/") -> findById("us")
            lower.contains("toronto") || lower.contains("montreal") || lower.contains("edmonton") -> findById("ca")
            lower.contains("london") -> findById("gb")
            lower.contains("tokyo") -> findById("jp")
            lower.contains("shanghai") || lower.contains("chongqing") || lower.contains("hong_kong") -> findById("cn")
            lower.contains("seoul") -> findById("kr")
            lower.contains("sydney") || lower.contains("melbourne") || lower.contains("perth") ||
                lower.contains("brisbane") || lower.startsWith("australia/") -> findById("au")
            lower.contains("auckland") -> findById("nz")
            lower.contains("sao_paulo") || lower.contains("recife") || lower.contains("manaus") -> findById("br")
            lower.contains("dubai") -> findById("ae")
            lower.contains("singapore") -> findById("sg")
            lower.contains("paris") -> findById("fr")
            lower.contains("berlin") -> findById("de")
            lower.contains("rome") -> findById("it")
            lower.contains("madrid") -> findById("es")
            lower.contains("cairo") -> findById("eg")
            lower.contains("oslo") -> findById("no")
            lower.contains("moscow") -> findById("ru")
            else -> {
                // Fallback by UTC offset longitude (~15° per hour)
                val offsetHours = runCatching {
                    TimeZone.getTimeZone(tzId).rawOffset / 3_600_000.0
                }.getOrDefault(0.0)
                val estLon = (offsetHours * 15.0).coerceIn(-180.0, 180.0)
                countries.minByOrNull { kotlin.math.abs(it.lonDeg - estLon) } ?: findById("in")
            }
        }
    }

    fun search(query: String): List<OrbitalCountry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allOptions
        return allOptions.filter {
            it.name.lowercase().contains(q) ||
                it.region.lowercase().contains(q) ||
                it.id.lowercase() == q
        }
    }
}

data class ResolvedOrbitalTarget(
    val country: OrbitalCountry,
    val latDeg: Double,
    val lonDeg: Double,
    val zoneId: ZoneId,
    val displayLabel: String,
    val isFreeOrbit: Boolean,
)
