package com.wilin.tourrecord.data.geo

import android.content.Context
import android.util.Log
import com.amap.api.services.district.DistrictItem
import com.amap.api.services.district.DistrictSearch
import com.amap.api.services.district.DistrictSearchQuery
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class District(
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

interface DistrictLookup {
    suspend fun districtsOf(city: String): List<District>
}

/**
 * 通过高德行政区查询拿到一个城市下的区县列表。
 * 只在用户放大到区县层级时调用，结果按城市缓存，失败则回退为原城市圆环。
 */
class DistrictResolver(context: Context) : DistrictLookup {

    private val appContext = context.applicationContext
    private val cache = ConcurrentHashMap<String, List<District>>()

    override suspend fun districtsOf(city: String): List<District> {
        val key = city.trim()
        if (key.isBlank()) return emptyList()
        cache[key]?.let { return it }
        var result = withTimeoutOrNull(QUERY_TIMEOUT_MILLIS) {
            query(key, DistrictSearchQuery.KEYWORDS_CITY)
        } ?: emptyList()
        // “北京/上海”这类直辖市直接用城市名查不到，补上“市”再试一次。
        if (result.isEmpty() && key.none { it == '市' || it == '县' || it == '区' }) {
            result = withTimeoutOrNull(QUERY_TIMEOUT_MILLIS) {
                query("${key}市", DistrictSearchQuery.KEYWORDS_CITY)
            } ?: emptyList()
        }
        cache[key] = result
        return result
    }

    private suspend fun query(city: String, keywordsLevel: String): List<District> = suspendCancellableCoroutine { cont ->
        try {
            val search = DistrictSearch(appContext)
            val query = DistrictSearchQuery().apply {
                setKeywords(city)
                setKeywordsLevel(keywordsLevel)
                setShowChild(true)
                setSubDistrict(1)
                setPageNum(1)
                setPageSize(20)
            }
            search.query = query
            search.setOnDistrictSearchListener { result ->
                val districts = flatten(result?.district.orEmpty())
                    .filter { it.level == "district" }
                    .mapNotNull { item ->
                        val center = item.center ?: return@mapNotNull null
                        District(
                            name = item.name,
                            latitude = center.latitude,
                            longitude = center.longitude,
                        )
                    }
                    .distinctBy { it.name }
                Log.d(TAG, "districts($city): ${districts.map { it.name }}")
                if (cont.isActive) cont.resume(districts)
            }
            search.searchDistrictAsyn()
        } catch (t: Throwable) {
            Log.w(TAG, "district query failed for $city: ${t.message}")
            if (cont.isActive) cont.resume(emptyList())
        }
    }

    private fun flatten(items: List<DistrictItem>): List<DistrictItem> =
        items + items.flatMap { flatten(it.subDistrict.orEmpty()) }

    private companion object {
        const val TAG = "DistrictResolver"
        const val QUERY_TIMEOUT_MILLIS = 10_000L
    }
}
