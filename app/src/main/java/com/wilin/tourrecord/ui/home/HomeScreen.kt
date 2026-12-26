package com.wilin.tourrecord.ui.home

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.wilin.tourrecord.data.geo.MapLevel
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.ui.MainViewModel
import com.wilin.tourrecord.ui.common.GalleryPermissions
import com.wilin.tourrecord.ui.common.findActivity
import com.wilin.tourrecord.ui.map.AmapMapView
import com.wilin.tourrecord.ui.theme.SkyBlue
import com.wilin.tourrecord.ui.theme.SkyBlueSoft

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenJournals: () -> Unit,
    onOpenPeriod: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val journals by viewModel.journals.collectAsStateWithLifecycle()

    var hasImagePermission by remember { mutableStateOf(GalleryPermissions.hasImageAccess(context)) }
    var hasLocationPermission by remember { mutableStateOf(GalleryPermissions.hasMediaLocation(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasImagePermission = GalleryPermissions.hasImageAccess(context)
        hasLocationPermission = GalleryPermissions.hasMediaLocation(context)
        if (hasImagePermission) viewModel.onGalleryPermissionGranted()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasImagePermission = GalleryPermissions.hasImageAccess(context)
                hasLocationPermission = GalleryPermissions.hasMediaLocation(context)
                if (hasImagePermission) viewModel.onGalleryPermissionGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (hasImagePermission) viewModel.onGalleryPermissionGranted()
    }

    var selectedPlace by remember { mutableStateOf<PlaceGroup?>(null) }
    var mapLevel by remember { mutableStateOf(MapLevel.COUNTRY) }
    val mapEnabled = viewModel.amapConfigured && viewModel.privacyAgreed
    val gradient = Brush.verticalGradient(
        listOf(SkyBlueSoft, MaterialTheme.colorScheme.background),
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(gradient),
    ) {
        when {
            !hasImagePermission -> PermissionContent(
                onRequestPermission = {
                    permissionLauncher.launch(GalleryPermissions.requiredPermissions())
                },
                onOpenSettings = { context.openAppSettings() },
            )

            mapEnabled -> {
                AmapMapView(
                    places = scanState.places,
                    selectedPlaceId = selectedPlace?.id,
                    onPlaceSelected = { selectedPlace = it },
                    onMapBlankClick = { selectedPlace = null },
                    onLevelChanged = { level ->
                        mapLevel = level
                        selectedPlace = null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                MapLegend(
                    level = mapLevel,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(16.dp),
                )
            }

            else -> PlaceListContent(
                viewModel = viewModel,
                scanState = scanState,
                hasLocationPermission = hasLocationPermission,
                onOpenSettings = { context.openAppSettings() },
                onRescan = viewModel::rescan,
                onPlaceClick = { selectedPlace = it },
            )
        }

        HomeTopBar(
            scanning = scanState.scanning,
            placeCount = scanState.places.size,
            photoCount = scanState.locatedPhotos,
            onScan = {
                if (hasImagePermission) viewModel.rescan()
                else permissionLauncher.launch(GalleryPermissions.requiredPermissions())
            },
            onOpenJournals = onOpenJournals,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )

        if (scanState.recognizing) {
            RecognitionBanner(
                count = scanState.recognizingCount,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 92.dp),
            )
        }

        if (scanState.errorMessage != null) {
            ErrorBanner(
                message = scanState.errorMessage.orEmpty(),
                onDismiss = viewModel::dismissScanError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(
                        top = if (scanState.recognizing) 146.dp else 92.dp,
                        start = 14.dp,
                        end = 14.dp,
                    ),
            )
        }

        if (hasImagePermission && !hasLocationPermission &&
            scanState.totalPhotos > 0 && scanState.locatedPhotos == 0
        ) {
            LocationPermissionBanner(
                onOpenSettings = { context.openAppSettings() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
            )
        }

        if (mapEnabled && scanState.places.isEmpty() && !scanState.scanning) {
            NoPlacesCard(
                photoCount = scanState.totalPhotos,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(28.dp),
            )
        }

        selectedPlace?.let { place ->
            PlacePeriodsSheet(
                place = place,
                journals = journals,
                onDismiss = { selectedPlace = null },
                onPeriodClick = { period ->
                    selectedPlace = null
                    viewModel.openPeriod(place, period)
                    onOpenPeriod()
                },
            )
        }
    }

    if (viewModel.showPrivacyGate) {
        AmapPrivacyDialog(
            onAgree = viewModel::agreeAmapPrivacy,
            onLater = viewModel::deferAmapPrivacy,
        )
    }
}

@Composable
private fun RecognitionBanner(count: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (count > 0) {
                    "正在识别最新图片…（$count 张）"
                } else {
                    "正在识别最新图片…"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HomeTopBar(
    scanning: Boolean,
    placeCount: Int,
    photoCount: Int,
    onScan: () -> Unit,
    onOpenJournals: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "旅途记录",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        scanning -> "正在识别最新图片…"
                        placeCount > 0 -> "$placeCount 个城市 · $photoCount 张带位置照片"
                        else -> "从相册里发现你的旅行"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onScan) {
                if (scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "重新扫描")
                }
            }
            TextButton(onClick = onOpenJournals) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("游记")
            }
        }
    }
}

@Composable
private fun MapLegend(level: MapLevel, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(12.dp)
                    .background(SkyBlue.copy(alpha = 0.18f), CircleShape)
                    .border(2.dp, SkyBlue, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "当前显示：${level.label} · 圆环表示${level.label}地点，点击查看时间段",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaceListContent(
    viewModel: MainViewModel,
    scanState: com.wilin.tourrecord.data.ScanState,
    hasLocationPermission: Boolean,
    onOpenSettings: () -> Unit,
    onRescan: () -> Unit,
    onPlaceClick: (PlaceGroup) -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 112.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MapUnavailableCard(
                amapConfigured = viewModel.amapConfigured,
                privacyAgreed = viewModel.privacyAgreed,
                onEnableMap = viewModel::requestAmapPrivacy,
            )
        }

        if (!hasLocationPermission && scanState.totalPhotos > 0) {
            item {
                LocationHintCard(onOpenSettings = onOpenSettings)
            }
        }

        if (scanState.scanning && scanState.places.isEmpty()) {
            item { LoadingCard() }
        }

        if (scanState.places.isEmpty() && !scanState.scanning) {
            item {
                EmptyPlacesCard(
                    totalPhotos = scanState.totalPhotos,
                    onRescan = onRescan,
                    onOpenSettings = { context.openAppSettings() },
                )
            }
        }

        if (scanState.places.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "到访城市",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "共 ${scanState.places.size} 个城市",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(scanState.places, key = { it.id }) { place ->
                PlaceCard(place = place, onClick = { onPlaceClick(place) })
            }
        }
    }
}

@Composable
private fun PlaceCard(place: PlaceGroup, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = place.periods.lastOrNull()?.photos?.lastOrNull()?.uri
                ?: place.photos.lastOrNull()?.uri
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                Box(
                    Modifier
                        .size(66.dp)
                        .background(SkyBlueSoft, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = SkyBlue)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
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
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "${place.periodCount} 个时间段 · ${place.photoCount} 张照片",
                    style = MaterialTheme.typography.labelSmall,
                    color = SkyBlue,
                )
            }
            Icon(
                Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MapUnavailableCard(
    amapConfigured: Boolean,
    privacyAgreed: Boolean,
    onEnableMap: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(SkyBlueSoft, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = SkyBlue)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "地图尚未启用",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "下方仍可浏览城市与照片",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!amapConfigured) {
                Text(
                    text = "在项目根目录 local.properties 中添加：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                ) {
                    Text(
                        text = "amap.api.key=你的高德Android Key",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                Text(
                    text = "配置后重新构建，即可显示中国地图与天蓝色圆环。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else if (!privacyAgreed) {
                Text(
                    text = "使用高德地图前，需要同意高德地图隐私政策。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onEnableMap) { Text("启用地图") }
            }
        }
    }
}

@Composable
private fun LoadingCard() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Text("正在扫描相册并聚合地点…", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EmptyPlacesCard(
    totalPhotos: Int,
    onRescan: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Default.Place,
                contentDescription = null,
                tint = SkyBlue,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (totalPhotos == 0) "相册里还没有照片" else "还没有带位置信息的照片",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (totalPhotos == 0) {
                    "添加照片后重新扫描，即可按地点与时间自动整理。"
                } else {
                    "扫描到 $totalPhotos 张照片，但都没有 GPS 信息。请允许读取照片位置信息后重试。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRescan) { Text("重新扫描") }
                TextButton(onClick = onOpenSettings) { Text("权限设置") }
            }
        }
    }
}

@Composable
private fun LocationHintCard(onOpenSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "允许“照片和视频的位置信息”权限，才能读取照片 GPS。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSettings) { Text("去设置") }
        }
    }
}

@Composable
private fun LocationPermissionBanner(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFF4E0),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "未读取到照片位置，请在设置中允许位置信息权限。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF6B4A00),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSettings) { Text("去设置") }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "关闭")
            }
        }
    }
}

@Composable
private fun NoPlacesCard(photoCount: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Default.Place,
                contentDescription = null,
                tint = SkyBlue,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (photoCount == 0) "相册里还没有照片" else "还没有旅行城市",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "带 GPS 信息的照片会出现在地图上。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionContent(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(88.dp)
                .background(SkyBlueSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Place,
                contentDescription = null,
                tint = SkyBlue,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "把相册里的旅程\n整理成地图",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "需要访问相册与照片位置信息，才能按地点归类照片并生成旅行时间段。照片只在本机处理。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Surface(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary,
        ) {
            Text(
                text = "授权访问相册",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 13.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onOpenSettings) { Text("打开系统设置") }
    }
}

@Composable
private fun AmapPrivacyDialog(onAgree: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = { Icon(Icons.Default.Place, contentDescription = null, tint = SkyBlue) },
        title = { Text("启用高德地图") },
        text = {
            Text(
                "地图展示由高德地图 SDK 提供，城市名称可在地点详情中手动修改。启用前，请阅读并同意高德地图的隐私政策。",
            )
        },
        confirmButton = {
            TextButton(onClick = onAgree) { Text("同意并启用") }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("稍后再说") }
        },
    )
}

private fun android.content.Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}
