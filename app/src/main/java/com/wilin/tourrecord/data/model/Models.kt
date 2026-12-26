package com.wilin.tourrecord.data.model

import java.util.Locale

/**
 * 相册中的一张照片。
 *
 * [dateMillis] 优先使用拍摄时间，其次使用入库时间；[latitude]/[longitude] 来自
 * MediaStore（Android 10+）或 EXIF（旧系统）。
 */
data class PhotoItem(
    val id: Long,
    val uri: String,
    val dateMillis: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null
}

/** 同一地点内，按“相邻照片间隔不超过一周”聚合出的一个时间段。 */
data class TimePeriod(
    val startMillis: Long,
    val endMillis: Long,
    val photos: List<PhotoItem>,
) {
    val photoCount: Int
        get() = photos.size
}

/**
 * 一个“地点”：空间上相近的照片聚合结果。
 *
 * [radiusMeters] 用于地图上的天蓝色圆环展示，覆盖该地点的所有照片。
 */
data class PlaceGroup(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val photos: List<PhotoItem>,
    val periods: List<TimePeriod>,
    /** 归一化后的城市名（如“深圳”）；为空表示尚未识别城市。 */
    val cityKey: String? = null,
    /** 省份（如“浙江省”），用于省份层级的圆环聚合。 */
    val provinceKey: String? = null,
) {
    val photoCount: Int
        get() = photos.size

    val periodCount: Int
        get() = periods.size

    val startMillis: Long
        get() = periods.firstOrNull()?.startMillis ?: 0L

    val endMillis: Long
        get() = periods.lastOrNull()?.endMillis ?: 0L
}

/** 一篇游记。照片保存在应用私有目录，[photoPaths] 记录绝对路径。 */
data class Journal(
    val id: String,
    val title: String,
    val content: String,
    val photoPaths: List<String> = emptyList(),
    val placeName: String? = null,
    val placeAddress: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val periodStartMillis: Long? = null,
    val periodEndMillis: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val hasPeriod: Boolean
        get() = periodStartMillis != null && periodEndMillis != null

    companion object {
        fun newDraft(
            title: String = "",
            placeName: String? = null,
            placeAddress: String? = null,
            latitude: Double? = null,
            longitude: Double? = null,
            periodStartMillis: Long? = null,
            periodEndMillis: Long? = null,
        ): Journal = Journal(
            id = java.util.UUID.randomUUID().toString(),
            title = title,
            content = "",
            placeName = placeName,
            placeAddress = placeAddress,
            latitude = latitude,
            longitude = longitude,
            periodStartMillis = periodStartMillis,
            periodEndMillis = periodEndMillis,
        )
    }
}

fun formatPlaceId(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.4f_%.4f", latitude, longitude)
