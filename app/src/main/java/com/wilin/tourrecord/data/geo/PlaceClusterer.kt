package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import com.wilin.tourrecord.data.model.formatPlaceId
import kotlin.math.floor
import kotlin.math.max

/**
 * 把带地理位置的照片整理成“地点 + 时间段”：
 *
 * 1. 先按空间距离把照片聚类成地点（默认 900 米内视为同一地点，且单个地点
 *    的散布不超过 1.6 公里，避免沿着路线一路“链式”合并）。
 * 2. 在同一城市内按拍摄时间排序，相邻两张照片间隔不超过 7 天即归为同一
 *    个时间段。因为规则作用于“相邻照片”，所以 11.1、11.5、11.8 会被归为
 *    同一段（相邻间隔分别为 4 天、3 天），而 11.19 因与 11.8 相隔 11 天被分开。
 */
object PlaceClusterer {

    const val DEFAULT_RADIUS_METERS = 900.0
    const val MAX_CLUSTER_SPREAD_METERS = 1_600.0

    /** 一周。间隔“不超过”一周即合并，因此恰好 7 天仍属于同一段。 */
    const val PERIOD_GAP_MILLIS = 7L * 24L * 60L * 60L * 1000L

    private const val DEFAULT_PERIOD_GAP_MILLIS = PERIOD_GAP_MILLIS
    private const val CELL_SIZE_DEGREES = 0.02

    fun build(
        photos: List<PhotoItem>,
        radiusMeters: Double = DEFAULT_RADIUS_METERS,
        periodGapMillis: Long = DEFAULT_PERIOD_GAP_MILLIS,
    ): List<PlaceGroup> {
        val located = photos
            .filter { it.hasLocation }
            .sortedWith(compareBy({ it.dateMillis }, { it.id }))
        if (located.isEmpty()) return emptyList()

        val clusters = clusterByLocation(located, radiusMeters)
        return clusters.mapNotNull { cluster ->
            val points = cluster.points.sortedBy { it.dateMillis }
            if (points.isEmpty()) return@mapNotNull null
            val centerLat = cluster.centerLat()
            val centerLng = cluster.centerLng()
            val maxDistance = points.maxOf {
                GeoUtils.distanceMeters(centerLat, centerLng, it.latitude!!, it.longitude!!)
            }
            PlaceGroup(
                id = formatPlaceId(centerLat, centerLng),
                name = "",
                address = "",
                latitude = centerLat,
                longitude = centerLng,
                radiusMeters = (maxDistance / 2.0 + 150.0).coerceIn(400.0, 2_000.0),
                photos = points,
                periods = splitPeriods(points, periodGapMillis),
            )
        }.sortedByDescending { it.endMillis }
    }

    /**
     * 把属于同一城市的空间聚类合并成一个地点。
     * 未识别城市的聚类保持原样（以坐标命名）。
     */
    fun mergeByCity(places: List<PlaceGroup>): List<PlaceGroup> {
        val grouped = LinkedHashMap<String, MutableList<PlaceGroup>>()
        val independent = ArrayList<PlaceGroup>()
        places.forEach { place ->
            val key = place.cityKey
            if (key.isNullOrBlank()) {
                independent += place
            } else {
                grouped.getOrPut(key) { mutableListOf() }.add(place)
            }
        }

        val merged = grouped.mapNotNull { (cityKey, group) ->
            val photos = group.flatMap { it.photos }.sortedBy { it.dateMillis }
            if (photos.isEmpty()) return@mapNotNull null
            val centerLat = photos.sumOf { it.latitude!! } / photos.size
            val centerLng = photos.sumOf { it.longitude!! } / photos.size
            val maxDistance = photos.maxOf {
                GeoUtils.distanceMeters(
                    centerLat, centerLng, it.latitude!!, it.longitude!!,
                )
            }
            val name = group.firstOrNull { it.name.isNotBlank() }?.name ?: cityKey
            val address = group.firstOrNull { it.address.isNotBlank() }?.address.orEmpty()
            val provinceKey = group.firstOrNull { !it.provinceKey.isNullOrBlank() }?.provinceKey
            PlaceGroup(
                id = "city_$cityKey",
                name = name,
                address = address,
                latitude = centerLat,
                longitude = centerLng,
                radiusMeters = (maxDistance / 2.0 + 1_000.0).coerceIn(1_500.0, 30_000.0),
                photos = photos,
                periods = splitPeriods(photos),
                cityKey = cityKey,
                provinceKey = provinceKey,
            )
        }
        return (independent + merged).sortedByDescending { it.endMillis }
    }

    /** 按时间顺序拆分时间段；只有相邻照片间隔超过 [gapMillis] 才开新段。 */
    fun splitPeriods(
        photos: List<PhotoItem>,
        gapMillis: Long = DEFAULT_PERIOD_GAP_MILLIS,
    ): List<TimePeriod> {
        if (photos.isEmpty()) return emptyList()
        val sorted = photos.sortedBy { it.dateMillis }
        val periods = mutableListOf<TimePeriod>()
        var startIndex = 0
        for (index in 1 until sorted.size) {
            val gap = sorted[index].dateMillis - sorted[index - 1].dateMillis
            if (gap > gapMillis) {
                periods += buildPeriod(sorted.subList(startIndex, index))
                startIndex = index
            }
        }
        periods += buildPeriod(sorted.subList(startIndex, sorted.size))
        return periods
    }

    private fun buildPeriod(photos: List<PhotoItem>): TimePeriod = TimePeriod(
        startMillis = photos.first().dateMillis,
        endMillis = photos.last().dateMillis,
        photos = ArrayList(photos),
    )

    private fun clusterByLocation(
        photos: List<PhotoItem>,
        radiusMeters: Double,
    ): List<WorkingCluster> {
        val clusters = mutableListOf<WorkingCluster>()
        val index = HashMap<Long, MutableList<WorkingCluster>>()

        fun indexCluster(cluster: WorkingCluster) {
            index.getOrPut(cluster.cellKey) { mutableListOf() }.add(cluster)
        }

        fun unindexCluster(cluster: WorkingCluster, oldCell: Long) {
            index[oldCell]?.remove(cluster)
        }

        for (photo in photos) {
            val lat = photo.latitude!!
            val lng = photo.longitude!!
            val cell = cellKeyOf(lat, lng)
            var best: WorkingCluster? = null
            var bestDistance = Double.MAX_VALUE

            for (dLat in -1..1) {
                for (dLng in -1..1) {
                    val key = neighborKey(cell, dLat, dLng)
                    val candidates = index[key] ?: continue
                    for (cluster in candidates) {
                        val centerLat = cluster.centerLat()
                        val centerLng = cluster.centerLng()
                        val distance = GeoUtils.distanceMeters(lat, lng, centerLat, centerLng)
                        if (distance > radiusMeters || distance >= bestDistance) continue
                        if (cluster.spreadAfterAdding(photo) > MAX_CLUSTER_SPREAD_METERS) continue
                        best = cluster
                        bestDistance = distance
                    }
                }
            }

            if (best == null) {
                val cluster = WorkingCluster(cell)
                cluster.add(photo)
                clusters += cluster
                indexCluster(cluster)
            } else {
                val oldCell = best.cellKey
                best.add(photo)
                if (best.cellKey != oldCell) {
                    unindexCluster(best, oldCell)
                    indexCluster(best)
                }
            }
        }
        return clusters
    }

    private class WorkingCluster(var cellKey: Long) {
        val points = ArrayList<PhotoItem>()
        private var sumLat = 0.0
        private var sumLng = 0.0

        /** 相对于当前中心的保守散布（上界），用于限制地点无限扩大。 */
        private var spreadMeters = 0.0

        val size: Int
            get() = points.size

        fun centerLat(): Double = if (points.isEmpty()) 0.0 else sumLat / points.size

        fun centerLng(): Double = if (points.isEmpty()) 0.0 else sumLng / points.size

        fun add(photo: PhotoItem) {
            val hadPoints = points.isNotEmpty()
            val oldLat = if (hadPoints) centerLat() else 0.0
            val oldLng = if (hadPoints) centerLng() else 0.0
            points += photo
            sumLat += photo.latitude!!
            sumLng += photo.longitude!!
            val newLat = centerLat()
            val newLng = centerLng()
            // 第一个点没有“旧中心”，不能把 (0,0) 当作中心参与计算。
            val shift = if (hadPoints) {
                GeoUtils.distanceMeters(oldLat, oldLng, newLat, newLng)
            } else {
                0.0
            }
            val fromNewCenter = GeoUtils.distanceMeters(
                photo.latitude!!, photo.longitude!!, newLat, newLng,
            )
            spreadMeters = max(spreadMeters + shift, fromNewCenter)
            cellKey = cellKeyOf(newLat, newLng)
        }

        fun spreadAfterAdding(photo: PhotoItem): Double {
            val newSize = points.size + 1
            val newLat = (sumLat + photo.latitude!!) / newSize
            val newLng = (sumLng + photo.longitude!!) / newSize
            val shift = GeoUtils.distanceMeters(centerLat(), centerLng(), newLat, newLng)
            val fromNewCenter = GeoUtils.distanceMeters(
                photo.latitude!!, photo.longitude!!, newLat, newLng,
            )
            return max(spreadMeters + shift, fromNewCenter)
        }
    }

    private fun cellKeyOf(latitude: Double, longitude: Double): Long {
        val latIndex = floor(latitude / CELL_SIZE_DEGREES).toInt()
        val lngIndex = floor(longitude / CELL_SIZE_DEGREES).toInt()
        return (latIndex.toLong() shl 32) or (lngIndex.toLong() and 0xffffffffL)
    }

    private fun neighborKey(key: Long, dLat: Int, dLng: Int): Long {
        val latIndex = (key shr 32).toInt() + dLat
        val lngIndex = key.toInt() + dLng
        return (latIndex.toLong() shl 32) or (lngIndex.toLong() and 0xffffffffL)
    }
}
