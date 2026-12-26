package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup

/** 地图缩放对应的行政层级。 */
enum class MapLevel(val label: String) {
    COUNTRY("国家"),
    PROVINCE("省份"),
    CITY("城市"),
    COUNTY("区县"),
    ;

    companion object {
        /**
         * 高德地图缩放级别与行政层级的大致对应：
         * 4 左右看全国，5–6 看省，7–9 看市，10+ 看区县。
         */
        fun fromZoom(zoom: Float): MapLevel = when {
            zoom < 5.0f -> COUNTRY
            zoom < 7.0f -> PROVINCE
            zoom < 9.5f -> CITY
            else -> COUNTY
        }
    }
}

/**
 * 根据地图层级把城市地点聚合为：
 * 国家 -> 一个圆环；省份 -> 每个省一个圆环；城市/区县 -> 最细地点圆环。
 */
object MapHierarchy {

    /** 国家/省级圆环不再按行政范围放大，统一到区县量级。 */
    private const val AGGREGATE_RADIUS_METERS = 10_000.0

    fun aggregate(places: List<PlaceGroup>, level: MapLevel): List<PlaceGroup> = when (level) {
        MapLevel.COUNTRY -> aggregateCountry(places)
        MapLevel.PROVINCE -> aggregateProvinces(places)
        // 城市与区县层级使用最细的已识别地点（区县目的地会保留为独立圆环）。
        MapLevel.CITY, MapLevel.COUNTY -> places
    }

    private fun provinceOf(place: PlaceGroup): String? =
        ChinaCities.normalizeProvince(place.provinceKey)
            ?: ChinaCities.nearestProvince(place.latitude, place.longitude)

    private fun aggregateCountry(places: List<PlaceGroup>): List<PlaceGroup> {
        val chinaPlaces = places.filter { provinceOf(it) != null }
        val source = if (chinaPlaces.isNotEmpty()) chinaPlaces else places
        if (source.isEmpty()) return emptyList()
        val photos = source.flatMap { it.photos }.sortedBy { it.dateMillis }
        val aggregate = buildAggregate(
            id = "level_country",
            name = "中国",
            address = "全国",
            photos = photos,
            provinceKey = null,
            minRadiusMeters = AGGREGATE_RADIUS_METERS,
            paddingMeters = 0.0,
            maxRadiusMeters = AGGREGATE_RADIUS_METERS,
        ) ?: return emptyList()
        return listOf(aggregate)
    }

    private fun aggregateProvinces(places: List<PlaceGroup>): List<PlaceGroup> {
        return places
            .groupBy { provinceOf(it) ?: "其他" }
            .mapNotNull { (province, group) ->
                val photos = group.flatMap { it.photos }.sortedBy { it.dateMillis }
                buildAggregate(
                    id = "province_$province",
                    name = province,
                    address = province,
                    photos = photos,
                    provinceKey = province.takeIf { it != "其他" },
                    minRadiusMeters = AGGREGATE_RADIUS_METERS,
                    paddingMeters = 0.0,
                    maxRadiusMeters = AGGREGATE_RADIUS_METERS,
                )
            }
            .sortedByDescending { it.endMillis }
    }

    private fun buildAggregate(
        id: String,
        name: String,
        address: String,
        photos: List<PhotoItem>,
        provinceKey: String?,
        minRadiusMeters: Double,
        paddingMeters: Double,
        maxRadiusMeters: Double,
    ): PlaceGroup? {
        if (photos.isEmpty()) return null
        val centerLat = photos.sumOf { it.latitude!! } / photos.size
        val centerLng = photos.sumOf { it.longitude!! } / photos.size
        val maxDistance = photos.maxOf {
            GeoUtils.distanceMeters(
                centerLat, centerLng, it.latitude!!, it.longitude!!,
            )
        }
        return PlaceGroup(
            id = id,
            name = name,
            address = address,
            latitude = centerLat,
            longitude = centerLng,
            radiusMeters = (maxDistance + paddingMeters)
                .coerceIn(minRadiusMeters, maxRadiusMeters),
            photos = photos,
            periods = PlaceClusterer.splitPeriods(photos),
            cityKey = null,
            provinceKey = provinceKey,
        )
    }
}
