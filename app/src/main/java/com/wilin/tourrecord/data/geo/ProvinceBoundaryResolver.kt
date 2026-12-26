package com.wilin.tourrecord.data.geo

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BoundaryPoint(val latitude: Double, val longitude: Double)

/**
 * 内置的省级行政边界。数据随 APK 打包，避免逐省请求高德时被限流导致只画出少数省份。
 * 坐标来自 DataV GeoAtlas 中国省级 GeoJSON（经度在前、纬度在后）。
 */
class ProvinceBoundaryResolver(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var bundled: Map<String, List<List<BoundaryPoint>>>? = null

    suspend fun provinceBoundaries(
        provinces: Collection<String>,
    ): Map<String, List<List<BoundaryPoint>>> = withContext(Dispatchers.Default) {
        val wanted = provinces.mapNotNull { ChinaCities.normalizeProvince(it) }.toSet()
        if (wanted.isEmpty()) return@withContext emptyMap()
        val all = bundled ?: loadBundled().also { bundled = it }
        wanted.mapNotNull { province -> all[province]?.let { province to it } }.toMap()
    }

    private fun loadBundled(): Map<String, List<List<BoundaryPoint>>> {
        val text = try {
            appContext.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            Log.w(TAG, "load bundled boundaries failed: ${t.message}")
            return emptyMap()
        }
        val features = try {
            JSONObject(text).optJSONArray("features") ?: return emptyMap()
        } catch (t: Throwable) {
            Log.w(TAG, "parse bundled boundaries failed: ${t.message}")
            return emptyMap()
        }

        val result = LinkedHashMap<String, List<List<BoundaryPoint>>>()
        for (index in 0 until features.length()) {
            val feature = features.optJSONObject(index) ?: continue
            val name = feature.optJSONObject("properties")?.optString("name").orEmpty()
            val province = ChinaCities.normalizeProvince(name) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val type = geometry.optString("type")
            val coordinates = geometry.optJSONArray("coordinates") ?: continue
            val parts = when (type) {
                "Polygon" -> parsePolygon(coordinates)
                "MultiPolygon" -> buildList {
                    for (polygonIndex in 0 until coordinates.length()) {
                        val polygon = coordinates.optJSONArray(polygonIndex) ?: continue
                        addAll(parsePolygon(polygon))
                    }
                }

                else -> emptyList()
            }
            if (parts.isNotEmpty()) result[province] = parts
        }
        return result
    }

    /** Polygon 的 coordinates 是环列表，取第一个外环；忽略内环（洞）。 */
    private fun parsePolygon(coordinates: JSONArray): List<List<BoundaryPoint>> {
        val ring = coordinates.optJSONArray(0) ?: return emptyList()
        val points = ArrayList<BoundaryPoint>(ring.length())
        for (i in 0 until ring.length()) {
            val pair = ring.optJSONArray(i) ?: continue
            if (pair.length() < 2) continue
            val lng = pair.optDouble(0, Double.NaN)
            val lat = pair.optDouble(1, Double.NaN)
            if (lng.isNaN() || lat.isNaN()) continue
            points += BoundaryPoint(lat, lng)
        }
        return if (points.size >= 3) listOf(points) else emptyList()
    }

    private companion object {
        const val TAG = "ProvinceBoundary"
        const val ASSET_NAME = "china_provinces.json"
    }
}
