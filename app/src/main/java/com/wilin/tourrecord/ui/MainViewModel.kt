package com.wilin.tourrecord.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wilin.tourrecord.data.TourRepository
import com.wilin.tourrecord.data.amap.AmapConfig
import com.wilin.tourrecord.data.amap.AmapPrivacy
import com.wilin.tourrecord.data.geo.GeoUtils
import com.wilin.tourrecord.data.model.Journal
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import com.wilin.tourrecord.data.store.JournalStore
import kotlinx.coroutines.launch

/**
 * Activity 级共享状态：扫描结果、地图选中的地点、时间段，以及游记存储。
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TourRepository(application)
    private val journalStore = JournalStore(application)

    val scanState = repository.state
    val journals = journalStore.journals
    val amapConfigured: Boolean = AmapConfig.isConfigured

    var privacyAgreed by mutableStateOf(AmapPrivacy.isAgreed(application))
        private set

    var showPrivacyGate by mutableStateOf(amapConfigured && !privacyAgreed)
        private set

    var selectedPlaceId by mutableStateOf<String?>(null)
        private set

    var selectedPeriodPlace by mutableStateOf<PlaceGroup?>(null)
        private set

    var selectedPeriod by mutableStateOf<TimePeriod?>(null)
        private set

    /** “写游记”时从地点/时间段带到编辑器的草稿，只在新建时使用。 */
    var journalDraft by mutableStateOf<Journal?>(null)
        private set

    private var syncInFlight = false

    init {
        viewModelScope.launch { journalStore.initialize() }
        viewModelScope.launch { repository.initialize() }
    }

    /** 每次回到前台都会调用；有新增照片时增量识别，没有则快速跳过。 */
    fun onGalleryPermissionGranted() {
        requestSync()
    }

    fun rescan() {
        requestSync()
    }

    private fun requestSync() {
        if (syncInFlight) return
        syncInFlight = true
        viewModelScope.launch {
            try {
                repository.sync()
            } finally {
                syncInFlight = false
            }
        }
    }

    fun dismissScanError() = repository.clearError()

    fun selectPlace(placeId: String) {
        selectedPlaceId = placeId
    }

    fun clearPlaceSelection() {
        selectedPlaceId = null
    }

    fun openPeriod(place: PlaceGroup, period: TimePeriod) {
        selectedPeriodPlace = place
        selectedPeriod = period
        selectedPlaceId = null
    }

    fun clearPeriodSelection() {
        selectedPeriodPlace = null
        selectedPeriod = null
    }

    fun agreeAmapPrivacy() {
        val app = getApplication<Application>()
        AmapPrivacy.setAgreed(app, true)
        AmapPrivacy.applySdkPrivacy(app)
        privacyAgreed = true
        showPrivacyGate = false
    }

    fun deferAmapPrivacy() {
        showPrivacyGate = false
    }

    fun requestAmapPrivacy() {
        if (amapConfigured && !privacyAgreed) {
            showPrivacyGate = true
        }
    }

    /** 由时间段页面进入“写游记”，把地点与时间范围带入草稿。 */
    fun prepareJournalDraft(place: PlaceGroup?, period: TimePeriod?): Journal {
        val draft = Journal.newDraft(
            title = if (place?.cityKey != null) "在${place.name}的旅行" else "",
            placeName = place?.name,
            placeAddress = place?.address,
            latitude = place?.latitude,
            longitude = place?.longitude,
            periodStartMillis = period?.startMillis,
            periodEndMillis = period?.endMillis,
        )
        journalDraft = draft
        return draft
    }

    fun clearJournalDraft() {
        journalDraft = null
    }

    /** 查找该地点、该时间段是否已有游记，用于“继续编辑”。 */
    fun findJournalForPeriod(place: PlaceGroup, period: TimePeriod): Journal? =
        journals.value.firstOrNull { journal ->
            val start = journal.periodStartMillis ?: return@firstOrNull false
            val end = journal.periodEndMillis ?: return@firstOrNull false
            start == period.startMillis && end == period.endMillis &&
                (journal.placeName == place.name ||
                    journal.latitude == null || journal.longitude == null ||
                    GeoUtils.distanceMeters(
                        journal.latitude, journal.longitude, place.latitude, place.longitude,
                    ) < 8_000.0)
        }

    fun journalById(id: String): Journal? = journalStore.findById(id)

    /** 手动修改单张照片的城市；修改后该照片会重新归入正确城市。 */
    fun updatePhotoCity(mediaId: Long, cityName: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.setManualCity(listOf(mediaId), cityName) }
            onDone()
        }
    }

    /** 清除这张照片的手动城市，恢复自动识别。 */
    fun resetPhotoCity(mediaId: Long, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.clearManualCity(listOf(mediaId)) }
            onDone()
        }
    }

    suspend fun saveJournal(journal: Journal): Journal {
        val saved = journalStore.upsert(journal)
        if (journalDraft?.id == saved.id) journalDraft = null
        return saved
    }

    suspend fun deleteJournal(id: String) {
        journalStore.delete(id)
    }

    suspend fun importJournalPhoto(uri: Uri): String? = journalStore.importPhoto(uri)

    suspend fun deleteJournalPhoto(path: String) = journalStore.deletePhoto(path)
}
