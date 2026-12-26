package com.wilin.tourrecord.data.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.wilin.tourrecord.data.store.IndexedPhoto
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** MediaStore 中的轻量元数据，用于和本地数据库比对。 */
data class MediaMeta(
    val id: Long,
    val uri: String,
    val dateMillis: Long,
    val latitude: Double?,
    val longitude: Double?,
    val dateModified: Long,
    val size: Long,
)

/**
 * 读取相册元数据，并只为新增/变化的照片解析 EXIF。
 *
 * 识别结果会写入 [com.wilin.tourrecord.data.store.PhotoIndexStore]，
 * 后续启动不再重复读取未变化的文件。
 */
class MediaPhotoSource(private val context: Context) {

    suspend fun loadMetadata(): List<MediaMeta> = withContext(Dispatchers.IO) {
        queryMetadata()
    }

    /** 只为待处理照片读 EXIF，返回可写入数据库的识别记录。 */
    suspend fun loadDetails(pending: List<MediaMeta>): List<IndexedPhoto> =
        withContext(Dispatchers.IO) {
            val canReadExif = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_MEDIA_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED

            val result = ArrayList<IndexedPhoto>(pending.size)
            pending.forEach { meta ->
                var dateMillis = meta.dateMillis
                var latitude = meta.latitude
                var longitude = meta.longitude

                if ((dateMillis <= 0L || latitude == null) && canReadExif) {
                    val exif = readExif(Uri.parse(meta.uri))
                    if (exif != null) {
                        if (latitude == null && exif.latitude != null) {
                            latitude = exif.latitude
                            longitude = exif.longitude
                        }
                        if (dateMillis <= 0L) dateMillis = exif.dateMillis ?: 0L
                    }
                }

                result += IndexedPhoto(
                    mediaId = meta.id,
                    uri = meta.uri,
                    dateMillis = dateMillis,
                    latitude = latitude,
                    longitude = longitude,
                    dateModified = meta.dateModified,
                    size = meta.size,
                )
            }
            Log.d(TAG, "识别 ${result.size} 张，有位置 ${result.count { it.hasLocation }} 张")
            result
        }

    private fun queryMetadata(): List<MediaMeta> {
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.SIZE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.LATITUDE)
                add(MediaStore.Images.Media.LONGITUDE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Images.Media.MIME_TYPE} LIKE ?"
        val selectionArgs = arrayOf("image/%")
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC"

        val metas = ArrayList<MediaMeta>()
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val addedIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val modifiedIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeIndex = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
            val latIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.LATITUDE)
            } else {
                -1
            }
            val lngIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.LONGITUDE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                if (id <= 0L) continue
                val uri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id,
                )

                var latitude: Double? = null
                var longitude: Double? = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    latIndex >= 0 && lngIndex >= 0 &&
                    !cursor.isNull(latIndex) && !cursor.isNull(lngIndex)
                ) {
                    latitude = cursor.getDouble(latIndex)
                    longitude = cursor.getDouble(lngIndex)
                    if (latitude == 0.0 && longitude == 0.0) {
                        latitude = null
                        longitude = null
                    }
                }

                val dateMillis = normalizeTakenMillis(
                    if (takenIndex >= 0 && !cursor.isNull(takenIndex)) {
                        cursor.getLong(takenIndex)
                    } else {
                        null
                    },
                ) ?: addedMillis(
                    if (addedIndex >= 0 && !cursor.isNull(addedIndex)) {
                        cursor.getLong(addedIndex)
                    } else {
                        null
                    },
                ) ?: 0L

                metas += MediaMeta(
                    id = id,
                    uri = uri.toString(),
                    dateMillis = dateMillis,
                    latitude = latitude,
                    longitude = longitude,
                    dateModified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) {
                        cursor.getLong(modifiedIndex)
                    } else {
                        0L
                    },
                    size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        cursor.getLong(sizeIndex)
                    } else {
                        0L
                    },
                )
            }
        }
        Log.d(TAG, "MediaStore 共 ${metas.size} 张照片")
        return metas
    }

    private data class ExifInfo(
        val latitude: Double?,
        val longitude: Double?,
        val dateMillis: Long?,
    )

    private fun readExif(uri: Uri): ExifInfo? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = runCatching { exif.latLong }.getOrNull()
                val dateRaw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ExifInfo(
                    latitude = latLong?.getOrNull(0),
                    longitude = latLong?.getOrNull(1),
                    dateMillis = parseExifDate(dateRaw),
                )
            }
        } catch (t: Throwable) {
            Log.d(TAG, "读取 EXIF 失败: $uri", t)
            null
        }
    }

    private fun parseExifDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy:MM:dd HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getDefault()
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun normalizeTakenMillis(raw: Long?): Long? {
        if (raw == null || raw <= 0L) return null
        // 个别机型把 DATE_TAKEN 存成秒。
        return if (raw < 100_000_000_000L) raw * 1000L else raw
    }

    private fun addedMillis(raw: Long?): Long? {
        if (raw == null || raw <= 0L) return null
        return raw * 1000L
    }

    private companion object {
        const val TAG = "MediaPhotoSource"
    }
}
