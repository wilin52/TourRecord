package com.wilin.tourrecord.data.geo

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** 地理位置计算与展示工具。 */
object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** 两点间大圆距离（米）。 */
    fun distanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double,
    ): Double {
        val lat1Rad = Math.toRadians(lat1)
        val lat2Rad = Math.toRadians(lat2)
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(lat1Rad) * cos(lat2Rad) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(a)))
    }

    fun formatCoordinate(latitude: Double, longitude: Double): String =
        String.format(java.util.Locale.US, "%.3f, %.3f", latitude, longitude)
}
