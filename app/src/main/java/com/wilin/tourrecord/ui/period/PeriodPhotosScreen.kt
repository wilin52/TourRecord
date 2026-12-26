package com.wilin.tourrecord.ui.period

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import com.wilin.tourrecord.ui.MainViewModel
import com.wilin.tourrecord.ui.common.PhotoThumbnail
import com.wilin.tourrecord.ui.common.PhotoViewerDialog
import com.wilin.tourrecord.ui.common.photoModel
import com.wilin.tourrecord.ui.home.CityEditDialog
import com.wilin.tourrecord.util.TourDates

/** 某个地点、某个时间段内的照片墙。 */
@Composable
fun PeriodPhotosScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenJournal: (journalId: String?) -> Unit,
) {
    val place = viewModel.selectedPeriodPlace
    val period = viewModel.selectedPeriod
    if (place == null || period == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val context = LocalContext.current
    val journals by viewModel.journals.collectAsStateWithLifecycle()
    val existingJournal = remember(journals, place.id, period.startMillis) {
        viewModel.findJournalForPeriod(place, period)
    }

    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var editingPhoto by remember { mutableStateOf<PhotoItem?>(null) }
    val photoModels = remember(period) { period.photos.map { photoModel(it.uri) } }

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
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = TourDates.formatRange(period.startMillis, period.endMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = {
                        if (existingJournal != null) {
                            onOpenJournal(existingJournal.id)
                        } else {
                            viewModel.prepareJournalDraft(place, period)
                            onOpenJournal(null)
                        }
                    },
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (existingJournal != null) "继续游记" else "写游记")
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PeriodSummary(place = place, period = period)
            }
            items(
                count = period.photos.size,
                key = { period.photos[it].id },
            ) { index ->
                PhotoThumbnail(
                    model = period.photos[index].uri,
                    contentDescription = "第 ${index + 1} 张照片",
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clickable { viewerIndex = index },
                    cornerRadius = 6,
                )
            }
        }
    }

    viewerIndex?.let { index ->
        PhotoViewerDialog(
            photos = photoModels,
            initialIndex = index,
            onDismiss = { viewerIndex = null },
            onEditCity = { page ->
                viewerIndex = null
                editingPhoto = period.photos.getOrNull(page)
            },
        )
    }

    editingPhoto?.let { photo ->
        CityEditDialog(
            initialCity = place.cityKey.orEmpty(),
            photoCount = 1,
            onDismiss = { editingPhoto = null },
            onApply = { city ->
                editingPhoto = null
                viewModel.updatePhotoCity(photo.id, city) {
                    Toast.makeText(
                        context,
                        "已改为$city，正在重新聚合",
                        Toast.LENGTH_SHORT,
                    ).show()
                    onBack()
                }
            },
            onReset = {
                editingPhoto = null
                viewModel.resetPhotoCity(photo.id) {
                    Toast.makeText(
                        context,
                        "已恢复自动识别，正在重新聚合",
                        Toast.LENGTH_SHORT,
                    ).show()
                    onBack()
                }
            },
        )
    }
}

@Composable
private fun PeriodSummary(place: PlaceGroup, period: TimePeriod) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "这段时间",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${period.photoCount} 张照片",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "时间范围",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = TourDates.formatRange(period.startMillis, period.endMillis),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "跨度",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${TourDates.inclusiveDayCount(period.startMillis, period.endMillis)} 天",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "地点",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (place.address.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = place.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
