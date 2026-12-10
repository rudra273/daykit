package com.daykit.feature.wallpaper

/**
 * Compact, high-precision real-world geographic dataset used by [EarthMapGenerator] to synthesize
 * photorealistic NASA Blue Marble & Black Marble equirectangular Earth textures 100% locally offline.
 *
 * All polygon arrays are flattened `[lat0, lon0, lat1, lon1, ...]` in WGS84 degrees:
 *  - latitude: -90° (South Pole) .. +90° (North Pole)
 *  - longitude: -180° (West) .. +180° (East)
 */
internal object EarthGeographyData {

    /** Elliptical / ridge geographic region (biome, mountain range, or desert). */
    data class GeoRegion(
        val lat: Float,
        val lon: Float,
        val radiusLat: Float,
        val radiusLon: Float,
        val strength: Float,
        val angleDeg: Float = 0f,
    )

    /** Real-world major metropolitan area for nightside city lights. */
    data class CityLight(
        val lat: Float,
        val lon: Float,
        val intensity: Float,
        val radiusDeg: Float,
    )

    /**
     * Major continental and island landmass polygons in WGS84 degrees `[lat, lon, ...]`.
     * Carefully traced around iconic peninsulas, gulfs, straits, and island chains.
     */
    val landPolygons: List<FloatArray> = listOf(
        // 1. Eurasia + Arabia + India + Southeast Asia (contiguous mainland)
        floatArrayOf(
            // Iberia & Western Europe
            36.0f, -5.6f, 37.0f, -9.0f, 38.8f, -9.5f, 41.2f, -8.8f, 43.4f, -9.2f,
            43.5f, -5.5f, 43.4f, -1.8f, 44.8f, -1.2f, 46.2f, -1.5f, 47.7f, -4.3f,
            48.5f, -4.8f, 48.9f, -1.8f, 49.7f, -1.9f, 49.5f, 0.2f, 51.0f, 2.0f,
            52.0f, 4.2f, 53.5f, 6.5f, 53.9f, 8.8f,
            // Jutland (Denmark) & Baltic Sea
            55.5f, 8.1f, 57.7f, 10.6f, 56.0f, 10.6f, 54.6f, 10.0f, 54.0f, 11.5f,
            54.4f, 14.5f, 54.8f, 18.4f, 55.8f, 21.0f, 57.7f, 22.0f, 57.5f, 24.4f,
            59.4f, 24.7f, 60.0f, 29.8f,
            // Finland, Sweden & Norway (Scandinavia)
            60.5f, 26.5f, 60.2f, 21.4f, 63.0f, 21.0f, 65.8f, 24.2f, 65.5f, 22.0f,
            62.5f, 17.8f, 59.3f, 18.8f, 56.0f, 15.8f, 55.4f, 13.0f, 57.7f, 11.8f,
            59.1f, 10.6f, 58.0f, 7.2f, 59.2f, 5.2f, 61.5f, 4.9f, 63.5f, 8.5f,
            66.0f, 12.2f, 68.8f, 15.5f, 70.5f, 22.0f, 71.1f, 25.8f, 70.2f, 30.8f,
            // Northern Russia & Siberia Arctic Coast
            69.0f, 36.5f, 67.2f, 41.0f, 66.0f, 39.5f, 64.5f, 40.5f, 66.5f, 44.0f,
            68.5f, 44.0f, 68.4f, 54.0f, 69.5f, 60.5f, 71.5f, 67.5f, 72.5f, 72.0f,
            71.0f, 78.0f, 73.5f, 84.0f, 76.5f, 97.0f, 77.4f, 104.5f, 74.5f, 112.0f,
            73.2f, 125.0f, 71.5f, 136.0f, 70.5f, 150.0f, 69.5f, 162.0f, 69.8f, 173.0f,
            66.2f, 179.5f,
            // Russian Far East & Kamchatka
            64.5f, 178.0f, 62.5f, 177.0f, 60.5f, 170.0f, 57.0f, 162.5f, 51.0f, 156.8f,
            54.5f, 155.5f, 58.5f, 158.0f, 61.5f, 162.0f, 60.0f, 152.0f, 59.0f, 142.0f,
            54.5f, 136.0f, 53.0f, 141.0f, 46.5f, 138.2f, 42.8f, 133.0f, 42.4f, 130.7f,
            // Korean Peninsula
            39.0f, 127.8f, 37.5f, 129.2f, 35.1f, 129.1f, 34.8f, 126.4f, 36.8f, 126.2f,
            37.6f, 126.5f, 39.8f, 124.4f,
            // China Coast (Bohai, Shandong, Yangtze, Pearl River)
            40.8f, 121.0f, 39.0f, 118.0f, 37.6f, 122.2f, 35.5f, 119.5f, 33.2f, 120.8f,
            31.2f, 121.9f, 29.0f, 121.9f, 25.5f, 119.8f, 23.2f, 116.8f, 22.3f, 114.2f,
            21.2f, 110.5f, 21.5f, 108.0f,
            // Vietnam, Gulf of Thailand, Malay Peninsula (down to Singapore)
            20.6f, 106.8f, 18.0f, 106.5f, 16.0f, 108.3f, 12.2f, 109.3f, 10.3f, 107.1f,
            8.6f, 104.8f, 10.4f, 104.3f, 12.6f, 101.5f, 13.5f, 100.5f, 11.2f, 99.6f,
            8.4f, 100.2f, 5.8f, 102.6f, 2.5f, 103.9f, 1.3f, 104.2f, 1.3f, 103.5f,
            3.0f, 101.3f, 6.4f, 100.1f, 9.8f, 98.5f, 14.0f, 98.0f, 16.4f, 97.6f,
            // Myanmar, Bay of Bengal, Bangladesh, India East Coast
            15.8f, 94.3f, 18.5f, 94.2f, 21.5f, 92.0f, 22.2f, 90.4f, 21.6f, 88.2f,
            20.7f, 87.0f, 19.6f, 85.6f, 17.7f, 83.3f, 15.8f, 80.9f, 13.1f, 80.3f,
            10.3f, 79.9f, 9.2f, 79.3f, 8.1f, 77.5f,
            // India West Coast, Gujarat, Pakistan, Iran
            9.5f, 76.3f, 12.8f, 74.8f, 15.4f, 73.8f, 19.0f, 72.8f, 21.1f, 72.6f,
            22.2f, 72.4f, 20.7f, 70.9f, 22.5f, 69.0f, 23.4f, 68.5f, 24.8f, 67.0f,
            25.2f, 62.0f, 25.4f, 58.0f, 27.1f, 56.3f,
            // Persian Gulf, Arabian Peninsula, Red Sea
            28.8f, 50.8f, 30.0f, 48.5f, 29.2f, 48.1f, 26.5f, 50.2f, 25.4f, 51.5f,
            24.2f, 52.5f, 25.3f, 55.4f, 26.2f, 56.4f, 23.6f, 58.6f, 22.5f, 59.8f,
            17.0f, 54.2f, 14.5f, 49.0f, 12.7f, 44.8f, 12.6f, 43.4f, 16.5f, 42.5f,
            21.5f, 39.1f, 26.5f, 36.2f, 29.5f, 34.9f, 27.9f, 34.4f, 29.9f, 32.6f,
            // Levant, Turkey (Anatolia), Black Sea South, Greece, Italy, Southern Europe
            31.2f, 34.2f, 33.9f, 35.5f, 36.8f, 36.0f, 36.5f, 32.0f, 36.8f, 27.4f,
            39.8f, 26.2f, 41.2f, 29.0f, 41.5f, 34.0f, 41.0f, 40.5f, 42.8f, 41.1f,
            44.8f, 37.5f, 45.2f, 36.5f, 44.5f, 33.8f, 46.5f, 31.0f, 45.2f, 29.6f,
            42.5f, 27.6f, 41.2f, 28.8f, 40.6f, 26.0f, 40.7f, 23.0f, 38.0f, 24.0f,
            36.4f, 22.5f, 38.2f, 21.3f, 40.4f, 19.4f, 43.2f, 17.0f, 45.6f, 13.8f,
            // Italy Boot!
            45.4f, 12.3f, 43.6f, 13.5f, 41.8f, 16.2f, 40.0f, 18.5f, 40.4f, 17.2f,
            39.8f, 16.6f, 37.9f, 16.0f, 38.2f, 15.6f, 40.7f, 14.2f, 41.8f, 12.2f,
            44.4f, 8.9f, 43.5f, 7.0f, 43.3f, 4.8f, 42.4f, 3.2f, 41.3f, 2.0f,
            39.4f, -0.3f, 37.6f, -1.0f, 36.7f, -4.4f,
        ),

        // 2. Africa (contiguous mainland, Sinai linked near Suez)
        floatArrayOf(
            35.8f, -5.6f, 35.2f, -2.0f, 36.8f, 3.0f, 37.2f, 10.2f, 33.8f, 10.8f,
            32.8f, 13.2f, 31.2f, 16.5f, 32.8f, 21.5f, 31.5f, 25.2f, 31.3f, 30.0f,
            31.2f, 32.4f, 29.9f, 32.5f, 27.0f, 33.8f, 22.0f, 36.8f, 18.0f, 38.5f,
            15.0f, 40.5f, 12.6f, 43.3f, 11.5f, 43.2f, 11.4f, 49.0f, 11.9f, 51.3f,
            8.0f, 49.8f, 2.0f, 45.3f, -2.0f, 41.2f, -6.5f, 39.3f, -10.5f, 40.5f,
            -15.2f, 40.7f, -20.0f, 34.8f, -25.8f, 32.7f, -30.0f, 31.0f, -34.0f, 25.5f,
            -34.8f, 20.0f, -34.0f, 18.3f, -28.6f, 16.4f, -22.5f, 14.4f, -17.2f, 11.8f,
            -12.5f, 13.3f, -6.0f, 12.3f, -1.0f, 9.2f, 3.8f, 9.2f, 4.5f, 6.0f,
            6.3f, 3.2f, 5.0f, -3.0f, 4.4f, -7.6f, 7.5f, -12.8f, 11.0f, -15.5f,
            14.7f, -17.5f, 16.5f, -16.2f, 21.0f, -17.0f, 26.0f, -14.5f, 30.5f, -9.8f,
            33.6f, -7.6f,
        ),

        // 3. North & Central America
        floatArrayOf(
            // Panama up Pacific coast to Alaska
            8.2f, -77.5f, 8.8f, -80.0f, 8.5f, -83.2f, 11.2f, -85.8f, 13.8f, -90.5f,
            16.2f, -95.2f, 16.9f, -100.0f, 20.4f, -105.6f, 23.2f, -106.5f, 27.8f, -110.8f,
            31.5f, -114.4f, 28.0f, -112.8f, 23.0f, -109.7f, 24.5f, -112.0f, 28.2f, -114.2f,
            32.5f, -117.2f, 34.4f, -120.5f, 37.8f, -122.6f, 40.4f, -124.4f, 46.2f, -124.1f,
            48.4f, -124.7f, 50.8f, -127.8f, 54.5f, -130.6f, 58.2f, -136.5f, 60.4f, -146.5f,
            59.5f, -151.5f, 56.5f, -158.0f, 55.0f, -162.5f, 58.5f, -161.5f, 60.5f, -165.5f,
            63.0f, -164.5f, 65.6f, -168.0f, 67.8f, -164.5f, 70.8f, -159.5f, 71.3f, -156.5f,
            70.1f, -143.5f, 69.5f, -133.5f,
            // Canadian Arctic & Hudson Bay
            70.2f, -123.0f, 68.5f, -110.0f, 68.8f, -96.0f, 69.5f, -85.0f, 66.0f, -83.0f,
            63.5f, -90.5f, 58.8f, -94.2f, 55.2f, -85.0f, 51.5f, -80.5f, 55.5f, -77.5f,
            61.5f, -77.8f, 62.5f, -72.0f, 59.0f, -68.5f, 60.4f, -64.5f,
            // Labrador, Maritime, US East Coast, Florida, Gulf of Mexico, Yucatan, Central America Caribbean
            55.0f, -58.5f, 52.0f, -55.6f, 49.5f, -66.0f, 47.0f, -70.5f, 48.8f, -64.2f,
            45.5f, -61.0f, 43.5f, -65.5f, 45.0f, -67.0f, 43.0f, -70.7f, 41.5f, -70.0f,
            40.6f, -74.0f, 38.8f, -75.0f, 35.2f, -75.5f, 32.0f, -80.9f, 30.3f, -81.4f,
            25.2f, -80.2f, 25.2f, -81.2f, 28.0f, -82.8f, 30.0f, -84.0f, 30.3f, -88.0f,
            29.1f, -89.2f, 29.6f, -93.8f, 27.6f, -97.2f, 25.8f, -97.2f, 21.5f, -97.3f,
            18.5f, -94.5f, 18.7f, -91.5f, 21.4f, -90.2f, 21.5f, -87.0f, 18.5f, -87.5f,
            15.8f, -88.4f, 15.8f, -84.5f, 14.8f, -83.2f, 10.8f, -83.6f, 9.2f, -82.0f,
            9.5f, -79.2f,
        ),

        // 4. South America
        floatArrayOf(
            9.2f, -77.6f, 11.0f, -74.8f, 12.2f, -71.5f, 10.5f, -67.0f, 10.2f, -62.0f,
            7.5f, -58.5f, 5.2f, -52.5f, 1.5f, -49.8f, -1.0f, -46.0f, -3.5f, -39.0f,
            -5.8f, -35.2f, -9.5f, -35.6f, -13.0f, -38.5f, -18.5f, -39.6f, -22.9f, -42.0f,
            -23.8f, -46.0f, -28.5f, -48.8f, -34.5f, -53.8f, -35.0f, -57.5f, -38.5f, -57.8f,
            -40.8f, -62.5f, -43.0f, -65.0f, -46.5f, -67.2f, -52.2f, -68.4f, -55.0f, -66.5f,
            -55.8f, -67.5f, -54.5f, -71.5f, -51.0f, -75.0f, -46.0f, -75.2f, -41.5f, -73.8f,
            -36.5f, -73.2f, -33.0f, -71.7f, -27.0f, -71.0f, -20.0f, -70.2f, -18.0f, -70.8f,
            -14.0f, -76.3f, -8.0f, -79.2f, -4.6f, -81.3f, -1.0f, -80.9f, 3.8f, -77.5f,
            7.5f, -77.9f,
        ),

        // 5. Australia
        floatArrayOf(
            -10.7f, 142.5f, -14.5f, 144.8f, -19.2f, 147.2f, -23.5f, 151.0f, -27.5f, 153.5f,
            -31.5f, 152.9f, -34.0f, 151.3f, -37.5f, 150.0f, -38.8f, 146.4f, -38.4f, 144.8f,
            -38.4f, 141.0f, -35.5f, 138.5f, -34.9f, 135.6f, -32.0f, 132.5f, -32.2f, 126.5f,
            -34.0f, 122.0f, -35.0f, 117.8f, -34.3f, 115.0f, -31.8f, 115.7f, -26.5f, 113.5f,
            -21.8f, 114.1f, -20.0f, 119.0f, -17.5f, 122.2f, -14.0f, 126.2f, -14.8f, 129.0f,
            -12.2f, 130.8f, -11.5f, 132.5f, -12.3f, 136.8f, -15.5f, 136.0f, -17.4f, 140.8f,
            -12.5f, 141.8f,
        ),

        // 6. Greenland
        floatArrayOf(
            60.0f, -44.0f, 62.5f, -50.5f, 66.5f, -53.8f, 70.5f, -54.5f, 74.5f, -57.5f,
            77.5f, -70.5f, 80.5f, -66.0f, 82.8f, -45.0f, 83.2f, -30.0f, 81.2f, -16.0f,
            76.5f, -18.5f, 71.5f, -21.5f, 68.2f, -28.0f, 65.5f, -37.5f, 62.0f, -42.0f,
        ),

        // 7. Antarctica
        floatArrayOf(
            -63.2f, -57.0f, -66.5f, -61.5f, -72.0f, -60.5f, -75.5f, -55.0f, -77.5f, -38.0f,
            -74.0f, -22.0f, -70.5f, -6.0f, -69.5f, 15.0f, -68.5f, 40.0f, -67.5f, 65.0f,
            -66.5f, 92.0f, -66.0f, 115.0f, -66.8f, 140.0f, -71.0f, 170.0f, -77.5f, 168.0f,
            -79.5f, 180.0f, -89.9f, 180.0f, -89.9f, -180.0f, -79.5f, -180.0f, -77.5f, -158.0f,
            -74.5f, -135.0f, -73.0f, -105.0f, -71.5f, -75.0f, -67.5f, -67.5f, -64.0f, -61.0f,
        ),

        // 8. Great Britain
        floatArrayOf(
            50.1f, -5.7f, 51.4f, -5.2f, 53.3f, -4.6f, 54.8f, -3.5f, 55.6f, -5.6f,
            58.6f, -5.0f, 58.6f, -3.0f, 57.7f, -1.8f, 56.0f, -2.5f, 54.5f, -0.8f,
            52.8f, 1.7f, 51.4f, 1.4f, 50.8f, -0.5f, 50.2f, -3.6f,
        ),

        // 9. Ireland
        floatArrayOf(
            51.5f, -9.8f, 52.8f, -10.3f, 54.3f, -10.0f, 55.3f, -7.5f, 54.6f, -5.6f,
            53.3f, -6.1f, 52.2f, -6.4f, 51.8f, -8.2f,
        ),

        // 10. Iceland
        floatArrayOf(
            64.0f, -22.7f, 65.5f, -24.5f, 66.5f, -22.0f, 66.3f, -16.0f, 65.2f, -13.6f,
            63.8f, -16.5f, 63.4f, -19.2f,
        ),

        // 11. Madagascar
        floatArrayOf(
            -12.0f, 49.3f, -15.5f, 50.4f, -20.5f, 48.5f, -25.1f, 47.0f, -25.5f, 45.2f,
            -22.5f, 43.4f, -17.5f, 44.0f, -14.2f, 47.8f,
        ),

        // 12. Sri Lanka
        floatArrayOf(
            9.8f, 80.1f, 8.6f, 81.2f, 6.2f, 81.3f, 5.9f, 80.5f, 6.9f, 79.8f, 8.6f, 79.8f,
        ),

        // 13. Japan — Honshu (curved signature arc)
        floatArrayOf(
            34.0f, 130.9f, 35.5f, 132.5f, 37.3f, 136.8f, 38.5f, 139.2f, 41.4f, 140.3f,
            41.3f, 141.4f, 38.5f, 141.5f, 36.2f, 140.7f, 35.2f, 140.3f, 34.8f, 138.8f,
            34.6f, 136.8f, 33.5f, 135.7f, 34.4f, 135.2f, 34.0f, 132.5f,
        ),

        // 14. Japan — Hokkaido
        floatArrayOf(
            41.5f, 140.0f, 43.2f, 140.4f, 45.4f, 141.9f, 44.0f, 145.2f, 42.9f, 145.4f,
            42.0f, 143.2f, 42.2f, 141.0f,
        ),

        // 15. Japan — Kyushu & Shikoku
        floatArrayOf(
            33.9f, 130.9f, 33.0f, 131.9f, 31.0f, 130.8f, 31.3f, 130.1f, 32.8f, 129.8f,
        ),
        floatArrayOf(
            34.2f, 132.8f, 34.3f, 134.7f, 33.2f, 134.2f, 32.8f, 132.8f,
        ),

        // 16. Taiwan
        floatArrayOf(
            25.3f, 121.5f, 23.8f, 121.6f, 21.9f, 120.8f, 22.8f, 120.2f, 24.4f, 120.5f,
        ),

        // 17. Philippines — Luzon & Mindanao
        floatArrayOf(
            18.5f, 120.8f, 18.2f, 122.3f, 15.0f, 121.8f, 13.0f, 124.0f, 12.6f, 123.3f,
            14.2f, 120.6f, 16.3f, 119.9f,
        ),
        floatArrayOf(
            9.8f, 125.5f, 7.2f, 126.5f, 5.6f, 125.3f, 6.8f, 122.0f, 8.6f, 123.4f,
        ),

        // 18. Indonesia — Sumatra
        floatArrayOf(
            5.5f, 95.3f, 4.2f, 98.2f, 1.5f, 102.0f, -1.5f, 104.5f, -5.8f, 105.8f,
            -5.5f, 104.0f, -2.0f, 100.8f, 1.8f, 98.2f,
        ),

        // 19. Indonesia — Java
        floatArrayOf(
            -6.0f, 105.8f, -6.2f, 108.5f, -7.0f, 112.8f, -7.8f, 114.5f, -8.6f, 114.2f,
            -8.2f, 111.0f, -7.6f, 107.0f, -6.8f, 105.4f,
        ),

        // 20. Indonesia — Borneo
        floatArrayOf(
            7.0f, 117.2f, 5.2f, 119.2f, 1.0f, 118.8f, -3.8f, 116.2f, -3.4f, 111.5f,
            -2.0f, 109.8f, 1.5f, 109.0f, 2.5f, 111.5f, 5.2f, 115.2f,
        ),

        // 21. Indonesia — Sulawesi
        floatArrayOf(
            1.6f, 125.1f, 0.4f, 120.8f, -1.5f, 123.5f, -4.8f, 122.8f, -5.5f, 119.5f,
            -2.5f, 118.9f, 0.8f, 120.2f,
        ),

        // 22. New Guinea
        floatArrayOf(
            -0.8f, 131.0f, -2.0f, 134.5f, -2.5f, 140.5f, -5.5f, 146.5f, -10.4f, 150.5f,
            -9.5f, 147.0f, -8.5f, 141.0f, -5.2f, 137.0f, -3.5f, 132.5f,
        ),

        // 23. Tasmania
        floatArrayOf(
            -40.8f, 144.8f, -40.8f, 148.2f, -43.5f, 147.8f, -43.4f, 145.8f,
        ),

        // 24. New Zealand — North Island & South Island
        floatArrayOf(
            -34.5f, 172.8f, -37.7f, 178.5f, -39.6f, 177.2f, -41.5f, 175.3f, -41.2f, 174.7f,
            -39.2f, 173.8f, -37.0f, 174.5f,
        ),
        floatArrayOf(
            -40.6f, 172.8f, -41.8f, 174.2f, -44.2f, 171.6f, -46.6f, 168.5f, -46.2f, 166.5f,
            -43.5f, 169.5f, -41.6f, 171.5f,
        ),

        // 25. Cuba, Hispaniola & Puerto Rico
        floatArrayOf(
            22.0f, -84.9f, 23.2f, -81.5f, 22.0f, -77.5f, 20.1f, -74.2f, 19.9f, -77.5f,
            21.8f, -81.2f,
        ),
        floatArrayOf(
            19.9f, -73.4f, 19.6f, -69.5f, 18.4f, -68.4f, 17.8f, -71.5f, 18.3f, -74.3f,
        ),

        // 26. Mediterranean Islands (Sicily, Sardinia, Corsica, Crete, Cyprus)
        floatArrayOf(38.2f, 15.6f, 36.7f, 15.1f, 37.6f, 12.5f, 38.2f, 13.4f),
        floatArrayOf(41.2f, 9.4f, 39.0f, 9.6f, 38.9f, 8.4f, 40.9f, 8.2f),
        floatArrayOf(42.9f, 9.4f, 41.4f, 9.2f, 41.6f, 8.7f, 42.6f, 8.7f),
        floatArrayOf(35.6f, 23.6f, 35.3f, 26.3f, 34.9f, 25.0f, 35.2f, 23.5f),
        floatArrayOf(35.6f, 34.5f, 34.6f, 33.0f, 35.1f, 32.3f, 35.4f, 33.5f),

        // 27. Canadian Arctic Islands (Baffin, Victoria, Ellesmere, Newfoundland) + Novaya Zemlya + Sakhalin
        floatArrayOf(
            73.5f, -85.0f, 71.0f, -70.0f, 66.5f, -62.0f, 62.5f, -65.0f, 64.5f, -77.0f,
            69.5f, -78.0f,
        ),
        floatArrayOf(
            73.2f, -118.0f, 73.0f, -104.0f, 69.0f, -102.0f, 69.2f, -116.0f,
        ),
        floatArrayOf(
            82.5f, -75.0f, 81.5f, -62.0f, 76.5f, -78.0f, 78.5f, -88.0f,
        ),
        floatArrayOf(
            51.6f, -55.6f, 47.5f, -52.7f, 46.6f, -54.0f, 47.6f, -59.2f, 50.5f, -57.5f,
        ),
        floatArrayOf(
            76.8f, 68.5f, 73.0f, 56.5f, 70.6f, 55.5f, 72.5f, 52.5f, 76.5f, 62.5f,
        ),
        floatArrayOf(
            54.4f, 142.6f, 51.0f, 143.6f, 46.0f, 143.4f, 46.0f, 141.9f, 51.5f, 142.0f,
        ),
    )

    /**
     * Major inland seas & large lakes cut cleanly back to water after land rasterization
     * (Caspian Sea, Great Lakes, Lake Victoria, Aral/Baikal).
     */
    val inlandWaterPolygons: List<FloatArray> = listOf(
        // Caspian Sea
        floatArrayOf(
            47.1f, 49.0f, 46.8f, 53.0f, 44.5f, 51.2f, 41.5f, 53.6f, 37.0f, 53.8f,
            37.0f, 49.5f, 40.5f, 50.0f, 43.5f, 47.5f, 46.0f, 48.0f,
        ),
        // Great Lakes (Superior + Michigan + Huron + Erie/Ontario)
        floatArrayOf(48.8f, -87.5f, 47.5f, -84.6f, 46.5f, -88.0f, 46.8f, -92.1f, 48.0f, -89.8f),
        floatArrayOf(46.0f, -86.5f, 45.8f, -82.0f, 43.2f, -81.8f, 42.0f, -83.5f, 41.7f, -87.5f, 44.5f, -87.8f),
        // Lake Victoria
        floatArrayOf(0.4f, 33.2f, -0.8f, 34.4f, -2.7f, 33.4f, -2.6f, 31.8f, -0.5f, 31.6f),
        // Lake Baikal
        floatArrayOf(55.7f, 109.5f, 53.5f, 108.5f, 51.6f, 104.2f, 52.3f, 105.6f, 54.6f, 108.4f),
    )

    /**
     * Real-world mountain belts & high plateaus for 3D bump-mapped relief and alpine snowlines.
     */
    val mountainRanges: List<GeoRegion> = listOf(
        // Himalayas & Tibetan Plateau
        GeoRegion(32.5f, 87.0f, 6.0f, 13.5f, 0.92f, -12f),
        GeoRegion(28.5f, 84.0f, 2.8f, 10.5f, 1.00f, -18f),
        GeoRegion(35.8f, 75.5f, 3.2f, 6.0f, 0.96f, -22f), // Karakoram / Hindu Kush
        GeoRegion(41.5f, 78.0f, 2.5f, 9.0f, 0.72f, 8f),   // Tien Shan
        // Andes (full western spine of South America)
        GeoRegion(-4.0f, -77.5f, 8.5f, 2.6f, 0.86f, -16f),
        GeoRegion(-18.5f, -68.5f, 9.5f, 3.2f, 0.94f, -14f),
        GeoRegion(-34.0f, -70.0f, 11.0f, 2.4f, 0.90f, 5f),
        GeoRegion(-47.0f, -72.5f, 7.5f, 2.2f, 0.80f, 8f),
        // Rocky Mountains & Sierra Nevada & Alaska Range
        GeoRegion(43.0f, -109.5f, 10.5f, 4.8f, 0.82f, -22f),
        GeoRegion(55.0f, -121.0f, 8.5f, 4.2f, 0.78f, -28f),
        GeoRegion(37.5f, -119.0f, 4.5f, 2.0f, 0.74f, -24f),
        GeoRegion(63.0f, -150.0f, 2.8f, 6.5f, 0.86f, 10f),
        GeoRegion(23.0f, -103.5f, 6.5f, 3.0f, 0.60f, -25f), // Sierra Madre
        // European Alps, Pyrenees, Caucasus, Scandinavia, Urals
        GeoRegion(46.5f, 10.0f, 2.2f, 5.5f, 0.88f, 12f),
        GeoRegion(42.7f, 0.5f, 1.3f, 3.0f, 0.66f, -8f),
        GeoRegion(42.8f, 44.5f, 1.8f, 4.8f, 0.84f, -22f),
        GeoRegion(63.0f, 11.0f, 6.0f, 2.8f, 0.64f, 24f),
        GeoRegion(60.0f, 59.5f, 8.0f, 2.2f, 0.48f, 4f),
        // Middle East & Africa
        GeoRegion(32.5f, 49.0f, 4.0f, 5.5f, 0.68f, -35f), // Zagros / Iranian Plateau
        GeoRegion(39.0f, 36.0f, 2.4f, 6.0f, 0.60f, 4f),   // Anatolian Highlands
        GeoRegion(9.5f, 39.0f, 4.5f, 3.5f, 0.72f, 12f),   // Ethiopian Highlands
        GeoRegion(32.5f, -4.0f, 2.2f, 6.0f, 0.62f, 16f),  // Atlas Mountains
        GeoRegion(-2.5f, 36.5f, 5.0f, 2.8f, 0.58f, 8f),   // East African Rift
        GeoRegion(-29.0f, 28.5f, 3.5f, 2.5f, 0.55f, 15f), // Drakensberg
        // India Western Ghats, Japan Alps, NZ Southern Alps, New Guinea spine
        GeoRegion(14.0f, 75.0f, 5.0f, 1.4f, 0.46f, -15f),
        GeoRegion(36.3f, 137.8f, 2.2f, 1.5f, 0.68f, 20f),
        GeoRegion(-43.8f, 170.0f, 2.4f, 1.4f, 0.78f, 35f),
        GeoRegion(-4.5f, 139.0f, 1.6f, 5.5f, 0.72f, -15f),
    )

    /**
     * Major arid desert & red-outback biome masks.
     */
    val desertRegions: List<GeoRegion> = listOf(
        // Sahara (west, central, east)
        GeoRegion(23.5f, -2.0f, 8.5f, 16.0f, 1.00f, 4f),
        GeoRegion(23.5f, 21.0f, 8.2f, 14.5f, 1.00f, -4f),
        // Arabian Peninsula & Syrian Desert
        GeoRegion(23.5f, 46.0f, 7.5f, 9.5f, 0.98f, -20f),
        // Iranian / Karakum / Kyzylkum
        GeoRegion(36.5f, 59.0f, 6.5f, 9.0f, 0.78f, -10f),
        // Thar Desert (NW India / Pakistan)
        GeoRegion(27.0f, 71.0f, 4.2f, 4.8f, 0.84f, 18f),
        // Taklamakan & Gobi Deserts
        GeoRegion(41.5f, 95.0f, 5.2f, 15.0f, 0.85f, 6f),
        // Australian Outback (terracotta red desert)
        GeoRegion(-24.8f, 132.5f, 7.5f, 13.5f, 0.96f, -6f),
        // Kalahari & Namib
        GeoRegion(-23.5f, 19.0f, 6.5f, 5.5f, 0.82f, -10f),
        // American Southwest (Mojave / Sonoran / Chihuahuan)
        GeoRegion(32.0f, -110.5f, 6.2f, 7.2f, 0.80f, -22f),
        // Atacama & Patagonian steppe
        GeoRegion(-22.0f, -69.5f, 6.5f, 2.2f, 0.88f, 4f),
        GeoRegion(-44.0f, -68.5f, 6.5f, 3.2f, 0.62f, 10f),
        // Horn of Africa arid lowlands
        GeoRegion(7.5f, 46.5f, 4.5f, 4.5f, 0.72f, 20f),
    )

    /**
     * Deep lush equatorial rainforest basins (Amazon, Congo, Maritime Continent, Western Ghats/NE India).
     */
    val rainforestRegions: List<GeoRegion> = listOf(
        GeoRegion(-3.5f, -63.0f, 8.5f, 13.5f, 1.00f, -5f),  // Amazon Basin
        GeoRegion(0.5f, 20.5f, 6.5f, 9.5f, 0.96f, 0f),      // Congo Basin
        GeoRegion(1.0f, 106.0f, 8.0f, 14.0f, 0.95f, -10f),  // Sumatra / Borneo / Malaysia / SE Asia
        GeoRegion(-4.5f, 140.0f, 5.0f, 9.0f, 0.92f, -10f),  // New Guinea
        GeoRegion(15.0f, 101.0f, 7.0f, 7.0f, 0.75f, 0f),    // Indochina
        GeoRegion(24.0f, 91.5f, 4.5f, 5.5f, 0.80f, 0f),     // Bangladesh / NE India / Assam
        GeoRegion(12.5f, 76.0f, 5.0f, 2.2f, 0.78f, -15f),   // Western Ghats / Kerala
        GeoRegion(11.0f, -84.0f, 5.5f, 5.0f, 0.82f, -25f),  // Central America
    )

    /**
     * Real-world major cities & urban light clusters (NASA Black Marble reference coordinates).
     */
    val cityLights: List<CityLight> = listOf(
        // India & South Asia
        CityLight(28.6f, 77.2f, 1.00f, 2.4f),  // Delhi NCR
        CityLight(19.1f, 72.9f, 0.98f, 2.0f),  // Mumbai / Pune
        CityLight(18.5f, 73.9f, 0.78f, 1.5f),  // Pune
        CityLight(12.97f, 77.6f, 0.95f, 1.8f), // Bengaluru
        CityLight(17.4f, 78.5f, 0.90f, 1.8f),  // Hyderabad
        CityLight(13.1f, 80.3f, 0.88f, 1.6f),  // Chennai
        CityLight(22.6f, 88.4f, 0.96f, 2.0f),  // Kolkata
        CityLight(23.0f, 72.6f, 0.88f, 1.8f),  // Ahmedabad / Surat
        CityLight(21.2f, 72.8f, 0.76f, 1.4f),  // Surat
        CityLight(26.8f, 80.9f, 0.84f, 2.0f),  // Lucknow / Kanpur
        CityLight(25.6f, 85.1f, 0.80f, 1.8f),  // Patna
        CityLight(26.9f, 75.8f, 0.78f, 1.6f),  // Jaipur
        CityLight(30.7f, 76.8f, 0.82f, 1.7f),  // Chandigarh / Ludhiana
        CityLight(22.7f, 75.9f, 0.68f, 1.5f),  // Indore / Bhopal
        CityLight(21.1f, 79.1f, 0.65f, 1.4f),  // Nagpur
        CityLight(10.0f, 76.3f, 0.78f, 1.6f),  // Kochi / Kerala coast
        CityLight(11.0f, 77.0f, 0.72f, 1.4f),  // Coimbatore
        CityLight(17.7f, 83.3f, 0.64f, 1.3f),  // Visakhapatnam
        CityLight(31.5f, 74.3f, 0.90f, 1.9f),  // Lahore
        CityLight(24.9f, 67.0f, 0.85f, 1.6f),  // Karachi
        CityLight(33.7f, 73.1f, 0.76f, 1.5f),  // Islamabad
        CityLight(23.8f, 90.4f, 0.86f, 1.7f),  // Dhaka
        CityLight(6.9f, 79.9f, 0.70f, 1.2f),   // Colombo
        CityLight(27.7f, 85.3f, 0.58f, 1.1f),  // Kathmandu

        // East & Southeast Asia
        CityLight(35.7f, 139.7f, 1.00f, 2.2f), // Tokyo / Yokohama
        CityLight(34.7f, 135.5f, 0.96f, 1.9f), // Osaka / Kyoto / Kobe
        CityLight(35.2f, 136.9f, 0.88f, 1.5f), // Nagoya
        CityLight(33.6f, 130.4f, 0.82f, 1.4f), // Fukuoka
        CityLight(43.1f, 141.3f, 0.70f, 1.2f), // Sapporo
        CityLight(37.6f, 127.0f, 1.00f, 1.9f), // Seoul / Incheon
        CityLight(35.2f, 129.1f, 0.82f, 1.4f), // Busan
        CityLight(39.9f, 116.4f, 1.00f, 2.6f), // Beijing / Tianjin
        CityLight(31.2f, 121.5f, 1.00f, 2.8f), // Shanghai / Suzhou / Nanjing
        CityLight(23.1f, 113.3f, 1.00f, 2.5f), // Guangzhou / Shenzhen / Hong Kong
        CityLight(30.6f, 104.1f, 0.84f, 2.0f), // Chengdu / Chongqing
        CityLight(30.6f, 114.3f, 0.86f, 2.0f), // Wuhan
        CityLight(34.3f, 108.9f, 0.78f, 1.8f), // Xi'an
        CityLight(36.7f, 117.0f, 0.82f, 2.2f), // Jinan / Shandong
        CityLight(41.8f, 123.4f, 0.78f, 1.8f), // Shenyang
        CityLight(25.0f, 121.5f, 0.92f, 1.3f), // Taipei
        CityLight(1.35f, 103.8f, 0.95f, 1.3f), // Singapore / Johor
        CityLight(3.1f, 101.7f, 0.85f, 1.4f),  // Kuala Lumpur
        CityLight(13.8f, 100.5f, 0.92f, 1.8f), // Bangkok
        CityLight(10.8f, 106.7f, 0.82f, 1.5f), // Ho Chi Minh City
        CityLight(21.0f, 105.8f, 0.78f, 1.4f), // Hanoi
        CityLight(14.6f, 121.0f, 0.86f, 1.5f), // Manila
        CityLight(-6.2f, 106.8f, 0.90f, 1.7f), // Jakarta
        CityLight(-7.3f, 112.7f, 0.76f, 1.5f), // Surabaya

        // Europe
        CityLight(51.5f, -0.1f, 1.00f, 2.1f),  // London
        CityLight(53.5f, -2.2f, 0.90f, 1.7f),  // Manchester / Liverpool / Leeds
        CityLight(55.9f, -3.6f, 0.75f, 1.4f),  // Glasgow / Edinburgh
        CityLight(53.3f, -6.3f, 0.72f, 1.2f),  // Dublin
        CityLight(48.9f, 2.35f, 1.00f, 2.1f),  // Paris
        CityLight(50.8f, 4.4f, 0.98f, 2.0f),   // Brussels / Benelux (brightest in Europe!)
        CityLight(52.4f, 4.9f, 0.96f, 1.8f),   // Amsterdam / Rotterdam
        CityLight(51.4f, 7.0f, 0.96f, 2.0f),   // Rhine-Ruhr
        CityLight(50.1f, 8.7f, 0.88f, 1.7f),   // Frankfurt
        CityLight(52.5f, 13.4f, 0.90f, 1.8f),  // Berlin
        CityLight(48.1f, 11.6f, 0.82f, 1.6f),  // Munich
        CityLight(45.5f, 9.2f, 0.98f, 2.2f),   // Milan / Po Valley
        CityLight(41.9f, 12.5f, 0.90f, 1.7f),  // Rome
        CityLight(40.8f, 14.3f, 0.88f, 1.5f),  // Naples
        CityLight(40.4f, -3.7f, 0.94f, 1.8f),  // Madrid
        CityLight(41.4f, 2.2f, 0.88f, 1.6f),   // Barcelona
        CityLight(38.7f, -9.1f, 0.80f, 1.4f),  // Lisbon
        CityLight(47.4f, 8.5f, 0.80f, 1.5f),   // Zurich
        CityLight(48.2f, 16.4f, 0.84f, 1.6f),  // Vienna
        CityLight(50.1f, 14.4f, 0.80f, 1.5f),  // Prague
        CityLight(52.2f, 21.0f, 0.86f, 1.8f),  // Warsaw
        CityLight(50.3f, 19.0f, 0.82f, 1.6f),  // Katowice / Krakow
        CityLight(47.5f, 19.0f, 0.78f, 1.5f),  // Budapest
        CityLight(38.0f, 23.7f, 0.84f, 1.4f),  // Athens
        CityLight(55.7f, 12.6f, 0.82f, 1.4f),  // Copenhagen / Malmo
        CityLight(59.3f, 18.1f, 0.82f, 1.5f),  // Stockholm
        CityLight(59.9f, 10.8f, 0.78f, 1.4f),  // Oslo
        CityLight(60.2f, 24.9f, 0.78f, 1.4f),  // Helsinki
        CityLight(55.8f, 37.6f, 1.00f, 2.5f),  // Moscow
        CityLight(59.9f, 30.3f, 0.88f, 1.8f),  // Saint Petersburg
        CityLight(50.5f, 30.5f, 0.78f, 1.6f),  // Kyiv

        // Middle East & North Africa
        CityLight(41.0f, 29.0f, 0.96f, 1.8f),  // Istanbul
        CityLight(39.9f, 32.9f, 0.76f, 1.4f),  // Ankara
        CityLight(30.05f, 31.2f, 1.00f, 2.2f), // Cairo & Nile Delta
        CityLight(31.2f, 29.9f, 0.88f, 1.4f),  // Alexandria
        CityLight(32.1f, 34.8f, 0.90f, 1.4f),  // Tel Aviv / Jerusalem
        CityLight(25.2f, 55.3f, 0.98f, 1.7f),  // Dubai / Abu Dhabi
        CityLight(25.3f, 51.5f, 0.90f, 1.4f),  // Doha / Bahrain
        CityLight(24.7f, 46.7f, 0.90f, 1.8f),  // Riyadh
        CityLight(21.5f, 39.2f, 0.84f, 1.5f),  // Jeddah / Mecca
        CityLight(29.4f, 47.9f, 0.86f, 1.4f),  // Kuwait
        CityLight(35.7f, 51.4f, 0.92f, 1.9f),  // Tehran
        CityLight(33.3f, 44.4f, 0.80f, 1.5f),  // Baghdad
        CityLight(33.6f, -7.6f, 0.78f, 1.4f),  // Casablanca
        CityLight(36.8f, 3.1f, 0.80f, 1.4f),   // Algiers
        CityLight(36.8f, 10.2f, 0.76f, 1.3f),  // Tunis

        // Sub-Saharan Africa
        CityLight(-26.2f, 28.0f, 0.92f, 1.8f), // Johannesburg / Pretoria
        CityLight(-33.9f, 18.4f, 0.76f, 1.3f), // Cape Town
        CityLight(6.5f, 3.4f, 0.82f, 1.5f),    // Lagos
        CityLight(-1.3f, 36.8f, 0.68f, 1.3f),  // Nairobi
        CityLight(9.0f, 38.7f, 0.60f, 1.2f),   // Addis Ababa

        // North America
        CityLight(40.7f, -74.0f, 1.00f, 2.5f), // New York City
        CityLight(42.4f, -71.1f, 0.90f, 1.8f), // Boston
        CityLight(39.95f, -75.2f, 0.94f, 2.0f),// Philadelphia
        CityLight(38.9f, -77.0f, 0.94f, 2.0f), // Washington DC / Baltimore
        CityLight(41.9f, -87.6f, 0.98f, 2.4f), // Chicago
        CityLight(42.3f, -83.0f, 0.90f, 2.0f), // Detroit
        CityLight(43.7f, -79.4f, 0.92f, 1.9f), // Toronto
        CityLight(45.5f, -73.6f, 0.86f, 1.7f), // Montreal
        CityLight(33.7f, -84.4f, 0.90f, 2.0f), // Atlanta
        CityLight(25.8f, -80.2f, 0.92f, 1.7f), // Miami
        CityLight(28.5f, -81.4f, 0.86f, 1.7f), // Orlando / Tampa
        CityLight(32.8f, -96.8f, 0.94f, 2.2f), // Dallas-Fort Worth
        CityLight(29.8f, -95.4f, 0.94f, 2.1f), // Houston
        CityLight(30.3f, -97.7f, 0.84f, 1.8f), // Austin / San Antonio
        CityLight(34.05f, -118.2f, 1.00f, 2.2f),// Los Angeles
        CityLight(37.7f, -122.2f, 0.94f, 1.9f),// San Francisco Bay Area
        CityLight(33.4f, -112.1f, 0.86f, 1.7f),// Phoenix
        CityLight(39.7f, -105.0f, 0.82f, 1.6f),// Denver
        CityLight(47.6f, -122.3f, 0.86f, 1.7f),// Seattle / Vancouver
        CityLight(44.97f, -93.3f, 0.80f, 1.7f),// Minneapolis
        CityLight(19.4f, -99.1f, 0.96f, 2.0f), // Mexico City
        CityLight(25.7f, -100.3f, 0.80f, 1.5f),// Monterrey
        CityLight(20.7f, -103.3f, 0.78f, 1.5f),// Guadalajara

        // South America
        CityLight(-23.55f, -46.6f, 0.98f, 2.1f),// São Paulo
        CityLight(-22.9f, -43.2f, 0.92f, 1.7f), // Rio de Janeiro
        CityLight(-34.6f, -58.4f, 0.94f, 1.9f), // Buenos Aires
        CityLight(-33.45f, -70.7f, 0.86f, 1.5f),// Santiago
        CityLight(4.7f, -74.1f, 0.80f, 1.4f),   // Bogotá
        CityLight(-12.0f, -77.0f, 0.78f, 1.4f), // Lima
        CityLight(10.5f, -66.9f, 0.74f, 1.4f),  // Caracas
        CityLight(-15.8f, -47.9f, 0.72f, 1.4f), // Brasília
        CityLight(-19.9f, -43.9f, 0.76f, 1.5f), // Belo Horizonte

        // Oceania
        CityLight(-33.9f, 151.2f, 0.92f, 1.7f), // Sydney
        CityLight(-37.8f, 145.0f, 0.88f, 1.6f), // Melbourne
        CityLight(-27.5f, 153.0f, 0.82f, 1.5f), // Brisbane
        CityLight(-31.95f, 115.9f, 0.74f, 1.3f),// Perth
        CityLight(-36.85f, 174.8f, 0.76f, 1.3f),// Auckland
    )

    /**
     * Iconic linear urban corridors visible from orbit (polylines `[lat0, lon0, lat1, lon1, ...]`).
     */
    val urbanCorridors: List<FloatArray> = listOf(
        // Nile River Valley (Cairo -> Aswan: Earth's signature luminous ribbon!)
        floatArrayOf(31.2f, 30.8f, 30.0f, 31.2f, 28.1f, 30.8f, 27.2f, 31.2f, 25.7f, 32.6f, 24.1f, 32.9f),
        // India Indo-Gangetic Belt (Lahore -> Delhi -> Agra -> Lucknow -> Varanasi -> Patna -> Kolkata)
        floatArrayOf(31.5f, 74.3f, 28.6f, 77.2f, 27.2f, 78.0f, 26.8f, 80.9f, 25.3f, 83.0f, 25.6f, 85.1f, 22.6f, 88.4f),
        // India West Coast Corridor (Ahmedabad -> Surat -> Mumbai -> Pune -> Bengaluru -> Chennai)
        floatArrayOf(23.0f, 72.6f, 21.2f, 72.8f, 19.1f, 72.9f, 18.5f, 73.9f, 12.97f, 77.6f, 13.1f, 80.3f),
        // Japan Tokaido Megalopolis (Tokyo -> Nagoya -> Osaka -> Hiroshima -> Fukuoka)
        floatArrayOf(35.7f, 139.7f, 35.2f, 136.9f, 34.7f, 135.5f, 34.4f, 132.5f, 33.6f, 130.4f),
        // US East Coast BosWash Corridor (Boston -> NYC -> Philly -> DC -> Raleigh -> Atlanta)
        floatArrayOf(42.4f, -71.1f, 40.7f, -74.0f, 39.95f, -75.2f, 38.9f, -77.0f, 35.8f, -78.6f, 33.7f, -84.4f),
        // US Great Lakes / Midwest to East
        floatArrayOf(41.9f, -87.6f, 42.3f, -83.0f, 43.7f, -79.4f, 45.5f, -73.6f),
        // Europe "Blue Banana" (London -> Brussels -> Rhine -> Milan -> Venice)
        floatArrayOf(53.5f, -2.2f, 51.5f, -0.1f, 50.8f, 4.4f, 51.4f, 7.0f, 49.0f, 8.4f, 45.5f, 9.2f, 45.4f, 12.3f),
        // China Eastern Seaboard (Beijing -> Jinan -> Shanghai -> Hangzhou -> Fuzhou -> Guangzhou)
        floatArrayOf(39.9f, 116.4f, 36.7f, 117.0f, 31.2f, 121.5f, 30.3f, 120.2f, 26.1f, 119.3f, 23.1f, 113.3f),
        // Java Island Belt
        floatArrayOf(-6.2f, 106.8f, -6.9f, 107.6f, -7.0f, 110.4f, -7.3f, 112.7f),
    )

    /**
     * Pure-JVM point-in-polygon geographic land query (no Android graphics dependency).
     * Used by unit tests to verify every selectable country lands cleanly on Earth's continents
     * and major ocean coordinates resolve to water.
     */
    fun isLandPoint(latDeg: Double, lonDeg: Double): Boolean {
        for (water in inlandWaterPolygons) {
            if (pointInPolygon(latDeg, lonDeg, water)) return false
        }
        for (land in landPolygons) {
            if (pointInPolygon(latDeg, lonDeg, land)) return true
        }
        return false
    }

    private fun pointInPolygon(lat: Double, lon: Double, poly: FloatArray): Boolean {
        val count = poly.size / 2
        if (count < 3) return false
        var inside = false
        var j = count - 1
        for (i in 0 until count) {
            val yi = poly[i * 2].toDouble()
            val xi = poly[i * 2 + 1].toDouble()
            val yj = poly[j * 2].toDouble()
            val xj = poly[j * 2 + 1].toDouble()
            val crosses = ((yi > lat) != (yj > lat)) &&
                (lon < (xj - xi) * (lat - yi) / ((yj - yi).let { if (kotlin.math.abs(it) < 1e-9) 1e-9 else it }) + xi)
            if (crosses) inside = !inside
            j = i
        }
        return inside
    }
}
