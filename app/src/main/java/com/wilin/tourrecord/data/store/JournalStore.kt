package com.wilin.tourrecord.data.store

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.gson.GsonBuilder
import com.wilin.tourrecord.data.model.Journal
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 游记本地存储：JSON 元数据 + 应用私有目录中的照片副本。
 * 使用 [StateFlow] 向 UI 广播最新列表，编辑/删除后各页面自动刷新。
 */
class JournalStore(private val context: Context) {

    private val file = File(context.filesDir, "journals.json")
    private val photosDir = File(context.filesDir, "journal_photos")
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val mutex = Mutex()

    private val _journals = MutableStateFlow<List<Journal>>(emptyList())
    val journals: StateFlow<List<Journal>> = _journals.asStateFlow()

    private var loaded = false

    suspend fun initialize() = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
        }
    }

    fun findById(id: String): Journal? = _journals.value.firstOrNull { it.id == id }

    suspend fun upsert(journal: Journal): Journal = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val existing = _journals.value.firstOrNull { it.id == journal.id }
            val stored = journal.copy(
                title = journal.title.trim(),
                content = journal.content.trimEnd(),
                createdAt = existing?.createdAt ?: journal.createdAt,
                updatedAt = System.currentTimeMillis(),
            )
            val next = (_journals.value.filterNot { it.id == stored.id } + stored)
                .sortedByDescending { it.updatedAt }
            _journals.value = next
            writeLocked(next)
            stored
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val target = _journals.value.firstOrNull { it.id == id } ?: return@withLock
            val next = _journals.value.filterNot { it.id == id }
            _journals.value = next
            writeLocked(next)
            target.photoPaths.forEach { path -> deletePhotoFileLocked(path) }
        }
    }

    /** 把相册选择的照片复制进应用私有目录，返回绝对路径。 */
    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            photosDir.mkdirs()
            val target = File(photosDir, "${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            if (target.length() <= 0L) {
                target.delete()
                return@withContext null
            }
            target.absolutePath
        } catch (t: Throwable) {
            Log.w(TAG, "导入照片失败", t)
            null
        }
    }

    suspend fun deletePhoto(path: String) = withContext(Dispatchers.IO) {
        mutex.withLock { deletePhotoFileLocked(path) }
    }

    private fun deletePhotoFileLocked(path: String) {
        runCatching {
            val photo = File(path)
            if (photo.canonicalPath.startsWith(photosDir.canonicalPath + File.separator)) {
                photo.delete()
            }
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        val stored = runCatching {
            if (!file.exists()) emptyList()
            else {
                val payload = gson.fromJson(file.readText(), JournalFile::class.java)
                payload?.journals.orEmpty()
            }
        }.getOrDefault(emptyList())
        loaded = true
        _journals.value = stored
            .filter { it.id.isNotBlank() }
            .sortedByDescending { it.updatedAt }
    }

    private fun writeLocked(journals: List<Journal>) {
        runCatching {
            JsonFiles.writeAtomically(
                file,
                gson.toJson(JournalFile(version = 1, journals = journals)),
            )
        }.onFailure { Log.w(TAG, "保存游记失败", it) }
    }

    private data class JournalFile(
        val version: Int = 1,
        val journals: List<Journal> = emptyList(),
    )

    private companion object {
        const val TAG = "JournalStore"
    }
}
