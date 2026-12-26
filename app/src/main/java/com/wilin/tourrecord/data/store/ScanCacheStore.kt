package com.wilin.tourrecord.data.store

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.wilin.tourrecord.data.model.PlaceGroup
import java.io.File
import java.util.Locale

data class ScanSnapshot(
    val version: Int = CURRENT_VERSION,
    val scannedAt: Long = 0L,
    val places: List<PlaceGroup> = emptyList(),
    val totalPhotos: Int = 0,
    val locatedPhotos: Int = 0,
) {
    companion object {
        const val CURRENT_VERSION = 2
    }
}

/** 相册扫描结果缓存，避免每次冷启动都等待全量扫描。 */
class ScanCacheStore(context: Context) {
    private val file = File(context.filesDir, "scan_cache.json")
    private val gson = Gson()

    fun read(): ScanSnapshot? {
        if (!file.exists()) return null
        return runCatching {
            val snapshot = gson.fromJson(file.readText(), ScanSnapshot::class.java) ?: return null
            if (snapshot.version != ScanSnapshot.CURRENT_VERSION) null else snapshot
        }.getOrNull()
    }

    fun write(snapshot: ScanSnapshot) {
        runCatching {
            JsonFiles.writeAtomically(file, gson.toJson(snapshot))
        }
    }
}

data class GeoName(
    val name: String,
    val address: String,
    /** 高德返回的行政城市名，如“深圳市”。 */
    val city: String? = null,
    /** 省份，如“广东省”。 */
    val province: String? = null,
)

/** 逆地理编码结果缓存，按约 11 米精度复用，减少高德配额消耗。 */
class GeocodeCacheStore(context: Context) {
    private val file = File(context.filesDir, "geocode_cache.json")
    private val gson = Gson()
    private val cache: MutableMap<String, GeoName> = load()

    @Synchronized
    fun get(latitude: Double, longitude: Double): GeoName? = cache[key(latitude, longitude)]

    @Synchronized
    fun put(latitude: Double, longitude: Double, value: GeoName) {
        cache[key(latitude, longitude)] = value
        persistLocked()
    }

    @Synchronized
    fun save() {
        persistLocked()
    }

    private fun persistLocked() {
        runCatching {
            JsonFiles.writeAtomically(file, gson.toJson(cache))
        }
    }

    private fun load(): MutableMap<String, GeoName> {
        if (!file.exists()) return mutableMapOf()
        return runCatching {
            val type = object : TypeToken<MutableMap<String, GeoName>>() {}.type
            val loaded: MutableMap<String, GeoName>? = gson.fromJson(file.readText(), type)
            loaded ?: mutableMapOf()
        }.getOrDefault(mutableMapOf())
    }

    private fun key(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.4f,%.4f", latitude, longitude)
}

internal object JsonFiles {
    /** 先写临时文件再替换，避免进程被杀导致 JSON 损坏。 */
    fun writeAtomically(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(text)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }
}
