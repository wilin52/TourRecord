package com.wilin.tourrecord.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wilin.tourrecord.data.model.Journal
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import com.wilin.tourrecord.ui.common.PhotoThumbnail
import com.wilin.tourrecord.ui.theme.SkyBlue
import com.wilin.tourrecord.ui.theme.SkyBlueSoft
import com.wilin.tourrecord.util.TourDates

/** 点击地图圆环/地点卡片后弹出的时间段列表。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePeriodsSheet(
    place: PlaceGroup,
    journals: List<Journal>,
    onDismiss: () -> Unit,
    onPeriodClick: (TimePeriod) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .then(
                            Modifier.background(
                                color = SkyBlueSoft,
                                shape = CircleShape,
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = SkyBlue)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = place.address.ifBlank { "GPS 位置已记录" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill("${place.periodCount} 个时间段")
                InfoPill("${place.photoCount} 张照片")
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                val periodsNewestFirst = place.periods.asReversed()
                itemsIndexed(
                    periodsNewestFirst,
                    key = { _, period -> period.startMillis },
                ) { index, period ->
                    val hasJournal = journals.any { journal ->
                        journal.periodStartMillis == period.startMillis &&
                            journal.periodEndMillis == period.endMillis
                    }
                    PeriodRow(
                        period = period,
                        hasJournal = hasJournal,
                        onClick = { onPeriodClick(period) },
                    )
                    if (index != periodsNewestFirst.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodRow(
    period: TimePeriod,
    hasJournal: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = period.photos.lastOrNull()?.uri
        if (cover != null) {
            PhotoThumbnail(
                model = cover,
                modifier = Modifier.size(58.dp),
                contentDescription = null,
                cornerRadius = 12,
            )
        } else {
            Box(
                Modifier
                    .size(58.dp)
                    .then(Modifier.background(SkyBlueSoft, RoundedCornerShape(12.dp))),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = TourDates.formatRange(period.startMillis, period.endMillis),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${period.photoCount} 张照片 · 持续 ${
                    TourDates.inclusiveDayCount(period.startMillis, period.endMillis)
                } 天",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasJournal) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "已写游记",
                    style = MaterialTheme.typography.labelSmall,
                    color = SkyBlue,
                )
            }
        }
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoPill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
