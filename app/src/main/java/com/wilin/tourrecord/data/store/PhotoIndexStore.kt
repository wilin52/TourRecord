package com.wilin.tourrecord.data.store

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** 一张照片的本地识别记录：只保存分析结果，避免每次启动重新读 EXIF。 */
data class IndexedPhoto(
    val mediaId: Long,
    val uri: String,
    val dateMillis: Long,
    val latitude: Double?,
    val longitude: Double?,
    val dateModified: Long,
    val size: Long,
    /** 用户手动指定的城市（如“深圳”）；为空表示自动识别。 */
    val manualCity: String? = null,
    val manualLatitude: Double? = null,
    val manualLongitude: Double? = null,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null
}

/**
 * 照片识别索引（SQLite）。
 *
 * 启动时先读数据库立即展示，再与 MediaStore 的元数据比对，只处理新增/变化/删除
 * 的文件。手动修改的城市保存在 manual_* 列中，重新扫描不会丢失。
 */
class PhotoIndexStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                media_id INTEGER PRIMARY KEY,
                uri TEXT NOT NULL,
                date_millis INTEGER NOT NULL,
                latitude REAL,
                longitude REAL,
                date_modified INTEGER NOT NULL,
                size INTEGER NOT NULL,
                manual_city TEXT,
                manual_latitude REAL,
                manual_longitude REAL,
                analyzed_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE")
        onCreate(db)
    }

    fun loadAll(): List<IndexedPhoto> {
        val result = ArrayList<IndexedPhoto>()
        readableDatabase.query(
            TABLE,
            COLUMNS,
            null,
            null,
            null,
            null,
            "date_millis DESC",
        ).use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow("media_id")
            val uriIndex = cursor.getColumnIndexOrThrow("uri")
            val dateIndex = cursor.getColumnIndexOrThrow("date_millis")
            val latIndex = cursor.getColumnIndexOrThrow("latitude")
            val lngIndex = cursor.getColumnIndexOrThrow("longitude")
            val modifiedIndex = cursor.getColumnIndexOrThrow("date_modified")
            val sizeIndex = cursor.getColumnIndexOrThrow("size")
            val manualCityIndex = cursor.getColumnIndexOrThrow("manual_city")
            val manualLatIndex = cursor.getColumnIndexOrThrow("manual_latitude")
            val manualLngIndex = cursor.getColumnIndexOrThrow("manual_longitude")
            while (cursor.moveToNext()) {
                result += IndexedPhoto(
                    mediaId = cursor.getLong(idIndex),
                    uri = cursor.getString(uriIndex),
                    dateMillis = cursor.getLong(dateIndex),
                    latitude = if (cursor.isNull(latIndex)) null else cursor.getDouble(latIndex),
                    longitude = if (cursor.isNull(lngIndex)) null else cursor.getDouble(lngIndex),
                    dateModified = cursor.getLong(modifiedIndex),
                    size = cursor.getLong(sizeIndex),
                    manualCity = if (cursor.isNull(manualCityIndex)) null else cursor.getString(manualCityIndex),
                    manualLatitude = if (cursor.isNull(manualLatIndex)) null else cursor.getDouble(manualLatIndex),
                    manualLongitude = if (cursor.isNull(manualLngIndex)) null else cursor.getDouble(manualLngIndex),
                )
            }
        }
        return result
    }

    /** 只更新文件元数据，保留用户手动设置的城市。 */
    fun upsert(records: List<IndexedPhoto>) {
        if (records.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            records.forEach { record ->
                val values = ContentValues().apply {
                    put("uri", record.uri)
                    put("date_millis", record.dateMillis)
                    record.latitude?.let { put("latitude", it) } ?: putNull("latitude")
                    record.longitude?.let { put("longitude", it) } ?: putNull("longitude")
                    put("date_modified", record.dateModified)
                    put("size", record.size)
                    put("analyzed_at", now)
                }
                val updated = db.update(
                    TABLE,
                    values,
                    "media_id = ?",
                    arrayOf(record.mediaId.toString()),
                )
                if (updated == 0) {
                    values.put("manual_city", record.manualCity)
                    record.manualLatitude?.let { values.put("manual_latitude", it) }
                        ?: values.putNull("manual_latitude")
                    record.manualLongitude?.let { values.put("manual_longitude", it) }
                        ?: values.putNull("manual_longitude")
                    values.put("media_id", record.mediaId)
                    db.insertOrThrow(TABLE, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun delete(mediaIds: Collection<Long>) {
        if (mediaIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            mediaIds.chunked(500).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                db.delete(
                    TABLE,
                    "media_id IN ($placeholders)",
                    chunk.map { it.toString() }.toTypedArray(),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setManualCity(
        mediaIds: Collection<Long>,
        city: String?,
        latitude: Double?,
        longitude: Double?,
    ) {
        if (mediaIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                if (city.isNullOrBlank()) {
                    putNull("manual_city")
                    putNull("manual_latitude")
                    putNull("manual_longitude")
                } else {
                    put("manual_city", city)
                    latitude?.let { put("manual_latitude", it) } ?: putNull("manual_latitude")
                    longitude?.let { put("manual_longitude", it) } ?: putNull("manual_longitude")
                }
            }
            mediaIds.chunked(500).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                db.update(
                    TABLE,
                    values,
                    "media_id IN ($placeholders)",
                    chunk.map { it.toString() }.toTypedArray(),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun maxAnalyzedAt(): Long = readableDatabase.rawQuery(
        "SELECT MAX(analyzed_at) FROM $TABLE",
        null,
    ).use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
    }

    fun count(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE",
        null,
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    private companion object {
        const val DB_NAME = "photo_index.db"
        const val DB_VERSION = 1
        const val TABLE = "photos"
        val COLUMNS = arrayOf(
            "media_id", "uri", "date_millis", "latitude", "longitude",
            "date_modified", "size", "manual_city", "manual_latitude",
            "manual_longitude",
        )
    }
}
