package com.wilin.tourrecord.data.store

import android.content.Context
import com.google.gson.Gson
import com.wilin.tourrecord.data.geo.CityInfo
import java.util.Locale

/** 逆地理识别结果的本地缓存，避免每次启动都重复请求高德。 */
class CityGeocodeCache(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("city_geocode_cache", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun get(latitude: Double, longitude: Double): CityInfo? {
        val raw = prefs.getString(key(latitude, longitude), null) ?: return null
        return runCatching { gson.fromJson(raw, CityInfo::class.java) }.getOrNull()
    }

    fun put(latitude: Double, longitude: Double, city: CityInfo) {
        prefs.edit()
            .putString(key(latitude, longitude), gson.toJson(city))
            .apply()
    }

    private fun key(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.3f,%.3f", latitude, longitude)
}
