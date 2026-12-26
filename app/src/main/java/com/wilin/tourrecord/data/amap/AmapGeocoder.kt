package com.wilin.tourrecord.data.amap

import android.content.Context
import android.util.Log
import com.amap.api.services.core.AMapException
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.geocoder.GeocodeResult
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeAddress
import com.amap.api.services.geocoder.RegeocodeQuery
import com.amap.api.services.geocoder.RegeocodeResult
import com.wilin.tourrecord.data.geo.ChinaCities
import com.wilin.tourrecord.data.geo.CoordinateTransform
import com.wilin.tourrecord.data.store.GeoName
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** 高德逆地理编码：坐标 -> 详细地点名 / 地址。 */
class AmapGeocoder(private val context: Context) {

    suspend fun reverseGeocode(latitude: Double, longitude: Double): GeoName? =
        withContext(Dispatchers.Main.immediate) {
            if (!AmapPrivacy.isAgreed(context)) return@withContext null
            suspendCancellableCoroutine { continuation ->
                val search = try {
                    GeocodeSearch(context)
                } catch (t: Throwable) {
                    Log.w(TAG, "创建 GeocodeSearch 失败", t)
                    continuation.resume(null)
                    return@suspendCancellableCoroutine
                }

                search.setOnGeocodeSearchListener(
                    object : GeocodeSearch.OnGeocodeSearchListener {
                        override fun onRegeocodeSearched(
                            result: RegeocodeResult?,
                            errorCode: Int,
                        ) {
                            if (!continuation.isActive) return
                            val parsed = if (errorCode == AMapException.CODE_AMAP_SUCCESS) {
                                parse(result?.regeocodeAddress)
                            } else {
                                null
                            }
                            continuation.resume(parsed)
                        }

                        override fun onGeocodeSearched(result: GeocodeResult?, errorCode: Int) = Unit
                    },
                )

                continuation.invokeOnCancellation {
                    runCatching { search.setOnGeocodeSearchListener(null) }
                }

                // 高德使用 GCJ-02，照片坐标是 WGS-84，先转换再查询。
                val (gcjLat, gcjLng) = CoordinateTransform.wgs84ToGcj02(latitude, longitude)
                val query = RegeocodeQuery(
                    LatLonPoint(gcjLat, gcjLng),
                    300f,
                    GeocodeSearch.AMAP,
                )
                search.getFromLocationAsyn(query)
            }
        }

    private fun parse(address: RegeocodeAddress?): GeoName? {
        if (address == null) return null
        val formatted = address.formatAddress?.trim().orEmpty().cleanAmap()
        val poiName = address.pois
            ?.firstOrNull { !it.title.isNullOrBlank() }
            ?.title
            ?.trim()
            ?.cleanAmap()
            .orEmpty()
        val district = address.district?.trim().orEmpty().cleanAmap()
        val province = address.province?.trim().orEmpty().cleanAmap()
        val cityRaw = address.city?.trim().orEmpty().cleanAmap().ifBlank { province }
        val township = address.township?.trim().orEmpty().cleanAmap()
        val cityKey = ChinaCities.normalizeCityKey(cityRaw)

        val name = when {
            poiName.isNotBlank() -> poiName
            district.isNotBlank() -> district
            !cityKey.isNullOrBlank() -> cityKey
            township.isNotBlank() -> township
            province.isNotBlank() -> province
            else -> formatted
        }
        if (name.isBlank() && formatted.isBlank() && cityRaw.isBlank()) return null
        return GeoName(
            name = name.ifBlank { formatted },
            // 地点按城市聚合，地址优先展示“省 + 市”，而不是某个 POI 的门牌号。
            address = ChinaCities.buildCityAddress(province, cityRaw, formatted),
            city = cityRaw.ifBlank { null },
            province = province.ifBlank { null },
        )
    }

    /** 高德偶尔返回 "[]" 之类的空占位。 */
    private fun String.cleanAmap(): String =
        replace("[]", "").trim()

    private companion object {
        const val TAG = "AmapGeocoder"
    }
}
