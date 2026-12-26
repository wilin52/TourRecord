package com.wilin.tourrecord.data.geo

import android.content.Context
import android.util.Log
import com.amap.api.services.core.AMapException
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.geocoder.GeocodeResult
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeAddress
import com.amap.api.services.geocoder.RegeocodeQuery
import com.amap.api.services.geocoder.RegeocodeResult
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 内置城市表没有覆盖的坐标，用高德逆地理兜底识别。
 * 县/旗/林区/特区会直接作为地点名，普通地级市则用“市”作为地点名。
 */
class ReverseGeocoder(context: Context) {

    private val appContext = context.applicationContext

    suspend fun resolve(latitude: Double, longitude: Double): CityInfo? =
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(TIMEOUT_MILLIS) { query(latitude, longitude) }
        }

    private suspend fun query(latitude: Double, longitude: Double): CityInfo? =
        suspendCancellableCoroutine { cont ->
            try {
                val search = GeocodeSearch(appContext)
                search.setOnGeocodeSearchListener(
                    object : GeocodeSearch.OnGeocodeSearchListener {
                        override fun onRegeocodeSearched(result: RegeocodeResult?, code: Int) {
                            val info = if (code == AMapException.CODE_AMAP_SUCCESS) {
                                parse(result?.regeocodeAddress)
                            } else {
                                null
                            }
                            if (cont.isActive) cont.resume(info)
                        }

                        override fun onGeocodeSearched(result: GeocodeResult?, code: Int) = Unit
                    },
                )
                val query = RegeocodeQuery(
                    LatLonPoint(latitude, longitude),
                    500f,
                    GeocodeSearch.AMAP,
                )
                search.getFromLocationAsyn(query)
            } catch (t: Throwable) {
                Log.w(TAG, "reverse geocode failed at $latitude,$longitude: ${t.message}")
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun parse(address: RegeocodeAddress?): CityInfo? {
        if (address == null) return null
        val province = address.province.orEmpty().trim()
        val city = address.city.orEmpty().trim().ifBlank { province }
        val district = address.district.orEmpty().trim()
        val countyLevel = district.isNotBlank() && (
            district.endsWith("县") ||
                district.endsWith("旗") ||
                district.endsWith("林区") ||
                district.endsWith("特区") ||
                (district.endsWith("市") && city.isNotBlank() && district != city)
            )
        val displayName = if (countyLevel) district else city.ifBlank { province }
        if (displayName.isBlank()) return null
        val key = ChinaCities.normalizeCityKey(displayName) ?: displayName
        val addressText = if (countyLevel) {
            buildString {
                append(province)
                if (city.isNotBlank() && city != province) append(city)
                append(district)
            }
        } else {
            ChinaCities.buildCityAddress(province, city, null)
        }
        return CityInfo(
            key = key,
            displayName = displayName,
            address = addressText,
            province = province.ifBlank { null },
        )
    }

    private companion object {
        const val TAG = "ReverseGeocoder"
        const val TIMEOUT_MILLIS = 8_000L
    }
}
