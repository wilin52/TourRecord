package com.wilin.tourrecord.data

import android.content.Context
import com.wilin.tourrecord.data.geo.ChinaCities
import com.wilin.tourrecord.data.geo.CityInfo
import com.wilin.tourrecord.data.geo.GeoUtils
import com.wilin.tourrecord.data.geo.PlaceClusterer
import com.wilin.tourrecord.data.geo.ReverseGeocoder
import com.wilin.tourrecord.data.media.MediaPhotoSource
import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.store.CityGeocodeCache
import com.wilin.tourrecord.data.store.IndexedPhoto
import com.wilin.tourrecord.data.store.PhotoIndexStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ScanState(
    val initialized: Boolean = false,
    val scanning: Boolean = false,
    /** 正在识别新增/变化的照片。 */
    val recognizing: Boolean = false,
    val recognizingCount: Int = 0,
    val places: List<PlaceGroup> = emptyList(),
    val totalPhotos: Int = 0,
    val locatedPhotos: Int = 0,
    val lastScannedAt: Long? = null,
    val errorMessage: String? = null,
    val fromCache: Boolean = false,
)

/**
 * 相册识别仓库：
 *
 * 1. 识别结果（时间、GPS、手动城市）写入 SQLite，启动时直接读库展示；
 * 2. 每次启动/刷新只处理 MediaStore 中新增、修改、删除的文件；
 * 3. 按“城市”聚合，时间段仍遵循“相邻照片间隔不超过 7 天”；
 * 4. 用户手动修改城市后，立即从数据库重新聚合。
 */
class TourRepository(context: Context) {

    private val appContext = context.applicationContext
    private val mediaSource = MediaPhotoSource(appContext)
    private val photoIndex = PhotoIndexStore(appContext)
    private val reverseGeocoder = ReverseGeocoder(appContext)
    private val cityGeocodeCache = CityGeocodeCache(appContext)

    private val initMutex = Mutex()
    private val syncMutex = Mutex()

    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /** 启动时先从数据库恢复，避免空白等待。 */
    suspend fun initialize() {
        initMutex.withLock {
            if (_state.value.initialized) return@withLock
            val indexed = withContext(Dispatchers.IO) { photoIndex.loadAll() }
            val lastAnalyzedAt = withContext(Dispatchers.IO) { photoIndex.maxAnalyzedAt() }
            val groups = if (indexed.isEmpty()) {
                emptyList()
            } else {
                withContext(Dispatchers.Default) { buildGroups(indexed) }
            }
            _state.update {
                it.copy(
                    initialized = true,
                    places = groups,
                    totalPhotos = indexed.size,
                    locatedPhotos = indexed.count { photo -> photo.isMappable },
                    lastScannedAt = lastAnalyzedAt.takeIf { time -> time > 0L },
                    fromCache = true,
                )
            }
        }
    }

    /** 与 MediaStore 增量同步：只解析新增/变化的照片。 */
    suspend fun sync() {
        initialize()
        syncMutex.withLock {
            _state.update {
                it.copy(
                    scanning = true,
                    recognizing = false,
                    recognizingCount = 0,
                    errorMessage = null,
                )
            }
            try {
                val metas = mediaSource.loadMetadata()
                val existing = withContext(Dispatchers.IO) { photoIndex.loadAll() }
                    .associateBy { it.mediaId }
                val metaIds = metas.mapTo(HashSet()) { it.id }

                val deleted = existing.keys.filterNot { it in metaIds }
                if (deleted.isNotEmpty()) {
                    withContext(Dispatchers.IO) { photoIndex.delete(deleted) }
                }

                val pending = metas.filter { meta ->
                    val old = existing[meta.id]
                    old == null ||
                        old.dateModified != meta.dateModified ||
                        old.size != meta.size
                }

                if (pending.isNotEmpty()) {
                    _state.update {
                        it.copy(recognizing = true, recognizingCount = pending.size)
                    }
                    val details = mediaSource.loadDetails(pending)
                    withContext(Dispatchers.IO) { photoIndex.upsert(details) }
                }

                val all = withContext(Dispatchers.IO) { photoIndex.loadAll() }
                val groups = withContext(Dispatchers.Default) { buildGroups(all) }
                _state.update {
                    it.copy(
                        initialized = true,
                        scanning = false,
                        recognizing = false,
                        recognizingCount = 0,
                        places = groups,
                        totalPhotos = all.size,
                        locatedPhotos = all.count { photo -> photo.isMappable },
                        lastScannedAt = System.currentTimeMillis(),
                        fromCache = false,
                        errorMessage = null,
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        scanning = false,
                        recognizing = false,
                        recognizingCount = 0,
                        errorMessage = friendlyError(t),
                    )
                }
            }
        }
    }

    /** 用户手动指定城市；传 null 表示恢复自动识别。 */
    suspend fun setManualCity(mediaIds: Collection<Long>, cityName: String?) {
        if (mediaIds.isEmpty()) return
        initialize()
        syncMutex.withLock {
            val normalized = cityName
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { ChinaCities.normalizeCityKey(it) ?: it }
            val offline = normalized?.let { ChinaCities.byKey(it) }
            withContext(Dispatchers.IO) {
                photoIndex.setManualCity(
                    mediaIds = mediaIds,
                    city = normalized,
                    latitude = offline?.latitude,
                    longitude = offline?.longitude,
                )
            }
            rebuildFromDatabase()
        }
    }

    suspend fun clearManualCity(mediaIds: Collection<Long>) {
        setManualCity(mediaIds, null)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private suspend fun rebuildFromDatabase() {
        val all = withContext(Dispatchers.IO) { photoIndex.loadAll() }
        val groups = withContext(Dispatchers.Default) { buildGroups(all) }
        _state.update {
            it.copy(
                places = groups,
                totalPhotos = all.size,
                locatedPhotos = all.count { photo -> photo.isMappable },
            )
        }
    }

    /**
     * 从数据库记录构建城市地点：
     * 未手动修改的照片先空间聚类再归入最近城市；手动修改的照片直接按指定城市分组，
     * 最后合并同一城市。
     */
    private suspend fun buildGroups(indexed: List<IndexedPhoto>): List<PlaceGroup> {
        val mappable = indexed.filter { it.isMappable }
        val automatic = mappable.filter { it.manualCity.isNullOrBlank() }
        val manual = mappable.filter { !it.manualCity.isNullOrBlank() }

        val automaticPlaces = ArrayList<PlaceGroup>()
        if (automatic.isNotEmpty()) {
            val photos = automatic.map { it.toPhotoItem() }
            for (cluster in PlaceClusterer.build(photos)) {
                val offline = ChinaCities.nearest(cluster.latitude, cluster.longitude)
                val city = if (offline == null) {
                    resolveUnknownCity(cluster.latitude, cluster.longitude)
                } else {
                    CityInfo(
                        key = offline.key,
                        displayName = offline.name,
                        address = offline.address,
                        province = offline.province,
                    )
                }
                if (city == null) {
                    automaticPlaces += cluster.copy(
                        name = GeoUtils.formatCoordinate(cluster.latitude, cluster.longitude),
                        address = "",
                        cityKey = null,
                    )
                } else {
                    automaticPlaces += cluster.copy(
                        name = city.displayName,
                        address = city.address,
                        cityKey = city.key,
                        provinceKey = city.province,
                    )
                }
            }
        }

        val manualPlaces = manual
            .groupBy { ChinaCities.normalizeCityKey(it.manualCity) ?: it.manualCity!! }
            .mapNotNull { (cityKey, photos) ->
                buildManualCityPlace(cityKey, photos)
            }

        return PlaceClusterer.mergeByCity(automaticPlaces + manualPlaces)
    }

    private suspend fun resolveUnknownCity(latitude: Double, longitude: Double): CityInfo? {
        // 只对中国范围内的未知聚类做逆地理，境外照片不触发额外请求。
        if (latitude !in 18.0..54.0 || longitude !in 73.0..136.0) return null
        cityGeocodeCache.get(latitude, longitude)?.let { cached ->
            if (!cached.isCountryLike()) return cached
        }
        val resolved = reverseGeocoder.resolve(latitude, longitude) ?: return null
        if (resolved.isCountryLike()) return null
        cityGeocodeCache.put(latitude, longitude, resolved)
        return resolved
    }

    /** 高德偶尔会把沿海/特殊位置返回成“中华人民共和国”，不能当城市/省份。 */
    private fun CityInfo.isCountryLike(): Boolean =
        displayName == "中华人民共和国" || displayName == "中国" ||
            key == "中华人民共和国" || key == "中国"

    private fun buildManualCityPlace(
        cityKey: String,
        photos: List<IndexedPhoto>,
    ): PlaceGroup? {
        val photoItems = photos.mapNotNull { photo ->
            val latitude = photo.manualLatitude ?: photo.latitude
            val longitude = photo.manualLongitude ?: photo.longitude
            if (latitude == null || longitude == null) {
                null
            } else {
                PhotoItem(
                    id = photo.mediaId,
                    uri = photo.uri,
                    dateMillis = photo.dateMillis,
                    latitude = latitude,
                    longitude = longitude,
                )
            }
        }.sortedBy { it.dateMillis }
        if (photoItems.isEmpty()) return null

        val centerLat = photoItems.sumOf { it.latitude!! } / photoItems.size
        val centerLng = photoItems.sumOf { it.longitude!! } / photoItems.size
        val maxDistance = photoItems.maxOf {
            GeoUtils.distanceMeters(
                centerLat, centerLng, it.latitude!!, it.longitude!!,
            )
        }
        val offline = ChinaCities.byKey(cityKey)
        return PlaceGroup(
            id = "manual_$cityKey",
            name = cityKey,
            address = offline?.address ?: "手动指定城市",
            latitude = centerLat,
            longitude = centerLng,
            radiusMeters = (maxDistance / 2.0 + 1_000.0).coerceIn(1_500.0, 30_000.0),
            photos = photoItems,
            periods = PlaceClusterer.splitPeriods(photoItems),
            cityKey = cityKey,
            provinceKey = offline?.province,
        )
    }

    private fun IndexedPhoto.toPhotoItem(): PhotoItem = PhotoItem(
        id = mediaId,
        uri = uri,
        dateMillis = dateMillis,
        latitude = latitude,
        longitude = longitude,
    )

    private val IndexedPhoto.isMappable: Boolean
        get() = dateMillis > 0L && hasLocation

    private fun friendlyError(t: Throwable): String = when (t) {
        is SecurityException -> "无法读取相册，请授予照片访问权限"
        else -> "同步相册失败：${t.message ?: "未知错误"}"
    }
}
