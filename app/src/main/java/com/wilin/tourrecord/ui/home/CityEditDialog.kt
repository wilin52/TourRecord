package com.wilin.tourrecord.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wilin.tourrecord.data.geo.ChinaCities

/** 手动修正城市位置；保存后会重新聚合。 */
@Composable
fun CityEditDialog(
    initialCity: String,
    photoCount: Int,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
    onReset: () -> Unit,
) {
    var query by rememberSaveable(initialCity) { mutableStateOf(initialCity) }
    val suggestions = remember(query) { ChinaCities.search(query) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改城市") },
        text = {
            Column {
                Text(
                    text = "这 $photoCount 张照片将归入指定城市，并按时间重新聚合；之后会和该城市其他照片合并。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("城市名称") },
                    placeholder = { Text("例如：深圳") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    listOf("深圳", "广州", "上海", "北京", "杭州", "平潭").forEach { name ->
                        TextButton(onClick = { query = name }) {
                            Text(name, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            suggestions.forEach { city ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { query = city.name }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = city.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = city.address,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                } else if (query.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "内置城市表中没有匹配项，仍可保存为该城市名称。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(query.trim()) },
                enabled = query.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("恢复自动") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
