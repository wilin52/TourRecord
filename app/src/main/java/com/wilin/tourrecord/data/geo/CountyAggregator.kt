package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup

/**
 * 区县层级：把城市圆环内的照片按最近的区县中心分组。
 * 如果行政区查询失败，或这个地点本身是县级目的地（查询结果只有一个县），
 * 就保留原来的城市/县圆环。
 */
object CountyAggregator {

    suspend fun aggregate(
        place: PlaceGroup,
        resolver: DistrictLookup,
    ): List<PlaceGroup> {
        if (place.photos.isEmpty()) return listOf(place)
        val districts = resolver.districtsOf(place.name)
        if (districts.size <= 1) return listOf(place)

        val buckets = LinkedHashMap<String, MutableList<PhotoItem>>()
        place.photos.forEach { photo ->
            val lat = photo.latitude ?: return@forEach
            val lng = photo.longitude ?: return@forEach
            val (gcjLat, gcjLng) = CoordinateTransform.wgs84ToGcj02(lat, lng)
            val nearest = districts.minByOrNull { district ->
                GeoUtils.distanceMeters(
                    gcjLat, gcjLng, district.latitude, district.longitude,
                )
            } ?: return@forEach
            buckets.getOrPut(nearest.name) { mutableListOf() }.add(photo)
        }
        if (buckets.isEmpty()) return listOf(place)

        return buckets.mapNotNull { (name, photos) ->
            buildDistrictPlace(place, name, photos)
        }.sortedByDescending { it.endMillis }
    }

    private fun buildDistrictPlace(
        city: PlaceGroup,
        districtName: String,
        photos: List<PhotoItem>,
    ): PlaceGroup? {
        if (photos.isEmpty()) return null
        val sorted = photos.sortedBy { it.dateMillis }
        val centerLat = sorted.sumOf { it.latitude!! } / sorted.size
        val centerLng = sorted.sumOf { it.longitude!! } / sorted.size
        val maxDistance = sorted.maxOf {
            GeoUtils.distanceMeters(centerLat, centerLng, it.latitude!!, it.longitude!!)
        }
        val address = when {
            city.address.isBlank() -> districtName
            city.address.endsWith(districtName) -> city.address
            else -> city.address + districtName
        }
        return PlaceGroup(
            id = "county_${city.id}_$districtName",
            name = districtName,
            address = address,
            latitude = centerLat,
            longitude = centerLng,
            radiusMeters = (maxDistance / 2.0 + 1_000.0).coerceIn(1_500.0, 20_000.0),
            photos = sorted,
            periods = PlaceClusterer.splitPeriods(sorted),
            cityKey = city.cityKey,
            provinceKey = city.provinceKey,
        )
    }
}
