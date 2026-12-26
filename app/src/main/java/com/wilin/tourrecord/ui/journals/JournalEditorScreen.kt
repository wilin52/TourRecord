package com.wilin.tourrecord.ui.journals

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.wilin.tourrecord.data.model.Journal
import com.wilin.tourrecord.ui.MainViewModel
import com.wilin.tourrecord.ui.common.photoModel
import com.wilin.tourrecord.ui.theme.SkyBlue
import com.wilin.tourrecord.ui.theme.SkyBlueSoft
import com.wilin.tourrecord.util.TourDates
import kotlinx.coroutines.launch

@Composable
fun JournalEditorScreen(
    viewModel: MainViewModel,
    journalId: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val loaded = remember(journalId) {
        if (journalId == null) {
            viewModel.journalDraft ?: Journal.newDraft()
        } else {
            viewModel.journalById(journalId)
        }
    }
    if (loaded == null) {
        MissingJournal(onBack = onBack)
        return
    }
    JournalEditorContent(
        viewModel = viewModel,
        initial = loaded,
        isNew = journalId == null,
        onBack = onBack,
        onSaved = onSaved,
    )
}

@Composable
private fun JournalEditorContent(
    viewModel: MainViewModel,
    initial: Journal,
    isNew: Boolean,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by rememberSaveable(initial.id) { mutableStateOf(initial.title) }
    var content by rememberSaveable(initial.id) { mutableStateOf(initial.content) }
    val photos = remember(initial.id) {
        mutableStateListOf<String>().apply { addAll(initial.photoPaths) }
    }
    val originalPhotos = remember(initial.id) { initial.photoPaths.toSet() }
    val removedOriginals = remember(initial.id) { mutableStateListOf<String>() }
    val newlyImported = remember(initial.id) { mutableStateListOf<String>() }

    var previewMode by rememberSaveable(initial.id) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    val dirty = title != initial.title ||
        content != initial.content ||
        photos.toList() != initial.photoPaths

    fun discardAndExit() {
        scope.launch {
            newlyImported.toList().forEach { viewModel.deleteJournalPhoto(it) }
            newlyImported.clear()
            viewModel.clearJournalDraft()
            onBack()
        }
    }

    fun save() {
        if (saving) return
        val fallbackTitle = content.trim().lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(20)
            ?: "未命名游记"
        val finalTitle = title.trim().ifBlank { fallbackTitle }
        if (finalTitle == "未命名游记" && content.isBlank() && photos.isEmpty()) {
            Toast.makeText(context, "写点内容或添加照片再保存吧", Toast.LENGTH_SHORT).show()
            return
        }
        saving = true
        scope.launch {
            try {
                val saved = viewModel.saveJournal(
                    initial.copy(
                        title = finalTitle,
                        content = content,
                        photoPaths = photos.toList(),
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                removedOriginals.toList().forEach { viewModel.deleteJournalPhoto(it) }
                removedOriginals.clear()
                newlyImported.clear()
                saving = false
                onSaved(saved.id)
            } catch (t: Throwable) {
                saving = false
                Toast.makeText(context, "保存失败：${t.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(9),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            var failed = 0
            uris.forEach { uri ->
                val path = viewModel.importJournalPhoto(uri)
                if (path != null) {
                    photos.add(path)
                    newlyImported.add(path)
                } else {
                    failed += 1
                }
            }
            importing = false
            if (failed > 0) {
                Toast.makeText(context, "有 $failed 张照片导入失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun removePhoto(path: String) {
        photos.remove(path)
        if (newlyImported.remove(path)) {
            scope.launch { viewModel.deleteJournalPhoto(path) }
        } else if (path in originalPhotos && path !in removedOriginals) {
            removedOriginals.add(path)
        }
    }

    BackHandler(enabled = !saving) {
        if (dirty) showExitDialog = true else discardAndExit()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    if (dirty) showExitDialog = true else discardAndExit()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    text = if (isNew) "写游记" else "编辑游记",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (importing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                TextButton(onClick = { previewMode = !previewMode }, enabled = !saving) {
                    Text(if (previewMode) "编辑" else "预览")
                }
                TextButton(onClick = { save() }, enabled = !saving) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("保存")
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            JournalMetaHeader(initial)

            if (previewMode) {
                JournalPreviewBody(
                    title = title.ifBlank { "未命名游记" },
                    content = content,
                    photos = photos,
                    onPhotoClick = { viewerIndex = it },
                )
            } else {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("标题") },
                    placeholder = { Text("给这篇游记起个标题") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp),
                    label = { Text("正文") },
                    placeholder = { Text("记录这一路的风景、路线与心情…") },
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "照片 ${photos.size}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            pickPhotos.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !importing,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("添加照片")
                    }
                }
                if (photos.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pickPhotos.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = SkyBlue)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "从相册添加照片",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    PhotoEditorGrid(
                        photos = photos,
                        onRemove = ::removePhoto,
                        onPhotoClick = { viewerIndex = it },
                    )
                }
            }
        }
    }

    viewerIndex?.let { index ->
        com.wilin.tourrecord.ui.common.PhotoViewerDialog(
            photos = photos.map { photoModel(it) },
            initialIndex = index,
            onDismiss = { viewerIndex = null },
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("保存这篇游记？") },
            text = { Text("还有未保存的修改，离开前是否保存？") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    save()
                }) { Text("保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExitDialog = false
                        discardAndExit()
                    }) { Text("不保存") }
                    TextButton(onClick = { showExitDialog = false }) { Text("继续编辑") }
                }
            },
        )
    }
}

@Composable
private fun JournalMetaHeader(journal: Journal) {
    val hasPlace = !journal.placeName.isNullOrBlank()
    val hasPeriod = journal.periodStartMillis != null && journal.periodEndMillis != null
    if (!hasPlace && !hasPeriod) return
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SkyBlueSoft,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Place, contentDescription = null, tint = SkyBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                if (hasPlace) {
                    Text(
                        text = journal.placeName.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (hasPeriod) {
                    Text(
                        text = TourDates.formatRange(
                            journal.periodStartMillis!!,
                            journal.periodEndMillis!!,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun JournalPreviewBody(
    title: String,
    content: String,
    photos: List<String>,
    onPhotoClick: (Int) -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = TourDates.formatDay(System.currentTimeMillis()) + " · 预览",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    if (photos.isNotEmpty()) {
        PhotoEditorGrid(
            photos = photos,
            onRemove = null,
            onPhotoClick = onPhotoClick,
        )
        Spacer(Modifier.height(14.dp))
    }
    if (content.isBlank()) {
        Text(
            text = "还没有正文，切换到编辑写点什么吧。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            text = content,
            style = MaterialTheme.typography.bodyLarge,
            lineHeight = 27.sp,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun PhotoEditorGrid(
    photos: List<String>,
    onRemove: ((String) -> Unit)?,
    onPhotoClick: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        photos.chunked(3).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEachIndexed { columnIndex, path ->
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clickable { onPhotoClick(rowIndex * 3 + columnIndex) },
                    ) {
                        AsyncImage(
                            model = photoModel(path),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        if (onRemove != null) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                    .clickable { onRemove(path) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MissingJournal(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("游记不存在或已被删除", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onBack) { Text("返回") }
    }
}
