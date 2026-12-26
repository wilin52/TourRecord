package com.wilin.tourrecord.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.Circle
import com.amap.api.maps.model.CircleOptions
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polygon
import com.amap.api.maps.model.PolygonOptions
import com.wilin.tourrecord.data.geo.BoundaryPoint
import com.wilin.tourrecord.data.geo.ChinaCities
import com.wilin.tourrecord.data.geo.CoordinateTransform
import com.wilin.tourrecord.data.geo.CountyAggregator
import com.wilin.tourrecord.data.geo.DistrictResolver
import com.wilin.tourrecord.data.geo.MapHierarchy
import com.wilin.tourrecord.data.geo.MapLevel
import com.wilin.tourrecord.data.geo.ProvinceBoundaryResolver
import com.wilin.tourrecord.data.model.PlaceGroup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

private val CHINA_CENTER = LatLng(34.5, 105.0)
private const val CHINA_ZOOM = 4.0f

private const val SKY_BLUE = 0xFF29B6F6.toInt()
private const val SKY_BLUE_DEEP = 0xFF0288D1.toInt()

/**
 * 高德地图容器：在 Compose 中托管 MapView 生命周期，并绘制天蓝色地点圆环。
 */
@Composable
fun AmapMapView(
    places: List<PlaceGroup>,
    selectedPlaceId: String?,
    onPlaceSelected: (PlaceGroup) -> Unit,
    onMapBlankClick: () -> Unit,
    onLevelChanged: (MapLevel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val onPlaceSelectedState = rememberUpdatedState(onPlaceSelected)
    val onBlankClickState = rememberUpdatedState(onMapBlankClick)
    val onLevelChangedState = rememberUpdatedState(onLevelChanged)

    // 当前地图层级：国家只画一个圆环，放大后切换为省/市/区县圆环。
    var mapLevel by remember { mutableStateOf(MapLevel.fromZoom(CHINA_ZOOM)) }
    val districtResolver = remember(context) { DistrictResolver(context) }
    val provinceBoundaryResolver = remember(context) { ProvinceBoundaryResolver(context) }
    val provinceHighlighter = remember(context) { ProvinceHighlighter(context) }
    var countyPlaces by remember { mutableStateOf<List<PlaceGroup>?>(null) }
    val basePlaces = remember(places, mapLevel) {
        MapHierarchy.aggregate(places, mapLevel)
    }
    val displayedPlaces = if (mapLevel == MapLevel.COUNTY) {
        countyPlaces ?: basePlaces
    } else {
        basePlaces
    }
    val displayedState = rememberUpdatedState(displayedPlaces)

    var map by remember { mutableStateOf<AMap?>(null) }
    var centeredOnVisits by remember { mutableStateOf(false) }
    val overlays = remember(context) { MapOverlays(context) }
    val mapView = remember(context) {
        MapView(context).apply { onCreate(Bundle()) }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> if (!destroyed) {
                    destroyed = true
                    mapView.onDestroy()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // 进入组合时 Activity 通常已处于 RESUMED，观察者不会再收到历史事件，需要主动恢复一次。
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            runCatching { mapView.onResume() }
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                destroyed = true
                runCatching { mapView.onDestroy() }
            }
            overlays.clear()
            provinceHighlighter.clear()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { view ->
            if (map == null) {
                val amap = runCatching { view.map }.getOrNull() ?: return@AndroidView
                configureMap(amap)
                val density = context.resources.displayMetrics.density
                amap.setOnMapClickListener { latLng ->
                    val hit = findPlaceAt(amap, latLng, displayedState.value, density)
                    if (hit != null) {
                        onPlaceSelectedState.value(hit)
                    } else {
                        onBlankClickState.value()
                    }
                }
                // 圆环标记本身也可以直接点击（低缩放下比圆环更好点）。
                amap.setOnMarkerClickListener { marker ->
                    val place = displayedState.value.firstOrNull { it.id == marker.title }
                    if (place != null) {
                        onPlaceSelectedState.value(place)
                        true
                    } else {
                        false
                    }
                }
                amap.setOnCameraChangeListener(
                    object : AMap.OnCameraChangeListener {
                        override fun onCameraChange(position: CameraPosition?) = Unit

                        override fun onCameraChangeFinish(position: CameraPosition?) {
                            val newLevel = MapLevel.fromZoom(position?.zoom ?: CHINA_ZOOM)
                            if (newLevel != mapLevel) {
                                mapLevel = newLevel
                                onLevelChangedState.value(newLevel)
                            }
                        }
                    },
                )
                map = amap
            }
        },
    )

    // 首次有数据时把视点移到访问城市附近，但仍保持国家层级（zoom 不变），
    // 这样往上放大会直接进入省/市层级，而不是停在没有圆环的中国中心。
    LaunchedEffect(map, places) {
        val amap = map ?: return@LaunchedEffect
        if (centeredOnVisits || places.isEmpty()) return@LaunchedEffect
        val currentZoom = runCatching { amap.cameraPosition.zoom }.getOrDefault(CHINA_ZOOM)
        if (currentZoom > CHINA_ZOOM + 0.5f) {
            // 用户已经主动放大，不要再把视点拉回国家层级。
            centeredOnVisits = true
            return@LaunchedEffect
        }
        val chinaPlaces = places.filter { !it.provinceKey.isNullOrBlank() }
        if (chinaPlaces.isEmpty()) {
            centeredOnVisits = true
            return@LaunchedEffect
        }
        val photos = chinaPlaces.flatMap { it.photos }
        if (photos.isEmpty()) {
            centeredOnVisits = true
            return@LaunchedEffect
        }
        val lat = photos.sumOf { it.latitude!! } / photos.size
        val lng = photos.sumOf { it.longitude!! } / photos.size
        val (gcjLat, gcjLng) = CoordinateTransform.wgs84ToGcj02(lat, lng)
        amap.moveCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(gcjLat, gcjLng), CHINA_ZOOM),
        )
        centeredOnVisits = true
    }

    // 区县层级：按高德行政区查询把城市照片拆到区县；查询期间先显示城市圆环。
    LaunchedEffect(mapLevel, places) {
        if (mapLevel != MapLevel.COUNTY || places.isEmpty()) {
            countyPlaces = null
            return@LaunchedEffect
        }
        countyPlaces = null
        val result = coroutineScope {
            places.map { place ->
                async { CountyAggregator.aggregate(place, districtResolver) }
            }.awaitAll().flatten()
        }
        countyPlaces = result.sortedByDescending { it.endMillis }
    }

    // 只按“省份集合”触发边界加载；照片数变化但省份不变时不取消正在进行的请求。
    val visitedProvinces = remember(places) {
        places.mapNotNull { place ->
            ChinaCities.normalizeProvince(place.provinceKey)
                ?: ChinaCities.nearestProvince(place.latitude, place.longitude)
        }.distinct()
    }

    // 访问过的省份在所有缩放层级都保持浅绿色。
    LaunchedEffect(map, visitedProvinces) {
        val amap = map ?: return@LaunchedEffect
        if (visitedProvinces.isEmpty()) {
            provinceHighlighter.clear()
            return@LaunchedEffect
        }
        provinceHighlighter.clear()
        val byProvince = provinceBoundaryResolver.provinceBoundaries(visitedProvinces)
        val boundaries = visitedProvinces.flatMap { byProvince[it].orEmpty() }
        provinceHighlighter.render(amap, boundaries)
    }

    // 地图始终默认以中国为中心；不因境外照片/地点集合变化自动缩放到全球。
    LaunchedEffect(map, displayedPlaces) {
        val amap = map ?: return@LaunchedEffect
        overlays.render(amap, displayedPlaces)
        overlays.setSelected(selectedPlaceId)
    }

    // 选中态只改圆环/标签样式，不重建全部覆盖物，避免点击圆环时地图闪烁。
    LaunchedEffect(selectedPlaceId) {
        overlays.setSelected(selectedPlaceId)
    }
}

private fun configureMap(map: AMap) {
    map.setMapType(AMap.MAP_TYPE_NORMAL)
    map.uiSettings.apply {
        setZoomControlsEnabled(true)
        setScaleControlsEnabled(false)
        setCompassEnabled(false)
        setMyLocationButtonEnabled(false)
        setTiltGesturesEnabled(false)
        setRotateGesturesEnabled(false)
    }
    map.moveCamera(CameraUpdateFactory.newLatLngZoom(CHINA_CENTER, CHINA_ZOOM))
}

/**
 * 在屏幕像素空间做命中测试：低缩放时圆环只有几个像素，仍保留至少 30dp
 * 的触摸热区，保证地点可点击。
 */
private fun findPlaceAt(
    map: AMap,
    tap: LatLng,
    places: List<PlaceGroup>,
    density: Float,
): PlaceGroup? {
    if (places.isEmpty()) return null
    val projection = runCatching { map.projection }.getOrNull() ?: return null
    val tapPoint = runCatching { projection.toScreenLocation(tap) }.getOrNull() ?: return null
    val minTouchRadius = 48f * density
    var best: PlaceGroup? = null
    var bestDistance = Float.MAX_VALUE

    for (place in places) {
        val (lat, lng) = CoordinateTransform.wgs84ToGcj02(place.latitude, place.longitude)
        val center = runCatching {
            projection.toScreenLocation(LatLng(lat, lng))
        }.getOrNull() ?: continue
        val edge = runCatching {
            // 半径对应的屏幕像素长度（向北取一个点）
            projection.toScreenLocation(
                LatLng(lat + place.radiusMeters / 111_320.0, lng),
            )
        }.getOrNull()
        val radiusPx = if (edge != null) {
            hypot((edge.x - center.x).toFloat(), (edge.y - center.y).toFloat())
        } else {
            0f
        }
        val hitRadius = max(radiusPx, minTouchRadius)
        val distance = hypot(
            (tapPoint.x - center.x).toFloat(),
            (tapPoint.y - center.y).toFloat(),
        )
        if (distance <= hitRadius && distance < bestDistance) {
            best = place
            bestDistance = distance
        }
    }
    return best
}

/** 国家级省份浅绿色区域，绘制在圆环/标记下方。 */
private class ProvinceHighlighter(private val context: Context) {
    private val polygons = mutableListOf<Polygon>()

    fun clear() {
        polygons.forEach { runCatching { it.remove() } }
        polygons.clear()
    }

    fun render(map: AMap, parts: List<List<BoundaryPoint>>) {
        clear()
        val density = context.resources.displayMetrics.density
        parts.forEach { part ->
            // 只去掉极小的海上碎点，保留主要陆地/岛屿。
            if (part.size < 3) return@forEach
            val points = part.map { LatLng(it.latitude, it.longitude) }
            polygons += map.addPolygon(
                PolygonOptions()
                    .addAll(points)
                    .fillColor(0x334CAF50.toInt())
                    .strokeColor(0x994CAF50.toInt())
                    .strokeWidth(density * 1.2f)
                    .zIndex(0.5f),
            )
        }
    }
}

private class MapOverlays(private val context: Context) {
    private val circles = LinkedHashMap<String, Circle>()
    private val markers = LinkedHashMap<String, Marker>()
    private val names = mutableMapOf<String, String>()
    private var selectedId: String? = null

    fun clear() {
        circles.values.forEach { runCatching { it.remove() } }
        markers.values.forEach { runCatching { it.remove() } }
        circles.clear()
        markers.clear()
        names.clear()
        selectedId = null
    }

    fun render(map: AMap, places: List<PlaceGroup>) {
        clear()
        val density = context.resources.displayMetrics.density
        places.forEach { place ->
            val (lat, lng) = CoordinateTransform.wgs84ToGcj02(place.latitude, place.longitude)
            val center = LatLng(lat, lng)

            circles[place.id] = map.addCircle(
                CircleOptions()
                    .center(center)
                    .radius(place.radiusMeters)
                    .strokeWidth(density * 2.0f)
                    .strokeColor(SKY_BLUE)
                    .fillColor(0x2E29B6F6)
                    .zIndex(1f),
            )

            val icon = MapLabelIcon.create(context, place.name, selected = false)
            val marker = map.addMarker(
                MarkerOptions()
                    .position(center)
                    .icon(icon.descriptor)
                    .anchor(0.5f, icon.anchorY)
                    .title(place.id)
                    .snippet(place.name)
                    .zIndex(2f),
            )
            marker.setClickable(true)
            markers[place.id] = marker
            names[place.id] = place.name
        }
    }

    /** 只更新选中/取消选中的两个覆盖物，不重建地图上的其他点。 */
    fun setSelected(placeId: String?) {
        if (placeId == selectedId) return
        val previous = selectedId
        selectedId = placeId
        updateStyle(previous)
        updateStyle(placeId)
    }

    private fun updateStyle(placeId: String?) {
        if (placeId == null) return
        val selected = placeId == selectedId
        val density = context.resources.displayMetrics.density
        circles[placeId]?.apply {
            strokeWidth = density * if (selected) 2.8f else 2.0f
            strokeColor = if (selected) SKY_BLUE_DEEP else SKY_BLUE
            fillColor = if (selected) 0x5529B6F6.toInt() else 0x2E29B6F6.toInt()
            zIndex = if (selected) 2f else 1f
        }
        val marker = markers[placeId] ?: return
        val name = names[placeId] ?: return
        marker.setIcon(MapLabelIcon.create(context, name, selected).descriptor)
        marker.zIndex = if (selected) 3f else 2f
    }
}

/** 在地图中心绘制一个天蓝色圆点 + 地点名标签，作为可读的地点标记。 */
private object MapLabelIcon {
    data class Icon(val descriptor: BitmapDescriptor, val anchorY: Float)

    fun create(context: Context, name: String, selected: Boolean): Icon {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val scaledDensity = metrics.scaledDensity

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(23, 50, 63)
            textSize = 12f * scaledDensity
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val label = TextUtils.ellipsize(
            name.ifBlank { "未命名地点" },
            textPaint,
            108f * density,
            TextUtils.TruncateAt.END,
        ).toString()

        val horizontalPadding = 8f * density
        val ringDiameter = 15f * density
        val ringStroke = 1.8f * density
        val dotDiameter = 5f * density
        val topPadding = 1f * density
        val gap = 3f * density
        val labelHeight = 19f * density
        val width = max(
            textPaint.measureText(label) + horizontalPadding * 2f,
            ringDiameter + 10f * density,
        )
        val height = topPadding + ringDiameter + gap + labelHeight + 2f * density

        val bitmap = Bitmap.createBitmap(
            ceil(width).toInt().coerceAtLeast(1),
            ceil(height).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        val centerX = width / 2f
        val ringCenterY = topPadding + ringDiameter / 2f
        val ringRadius = ringDiameter / 2f

        // 固定屏幕尺寸的天空蓝圆环，保证国家尺度下也清晰可见。
        canvas.drawCircle(
            centerX,
            ringCenterY,
            ringRadius + 1.2f * density,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                style = Paint.Style.FILL
            },
        )
        canvas.drawCircle(
            centerX,
            ringCenterY,
            ringRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (selected) 0x400288D1 else 0x3329B6F6
                style = Paint.Style.FILL
            },
        )
        canvas.drawCircle(
            centerX,
            ringCenterY,
            ringRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (selected) SKY_BLUE_DEEP else SKY_BLUE
                style = Paint.Style.STROKE
                strokeWidth = ringStroke
            },
        )
        canvas.drawCircle(
            centerX,
            ringCenterY,
            dotDiameter / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (selected) SKY_BLUE_DEEP else SKY_BLUE
                style = Paint.Style.FILL
            },
        )

        val labelRect = RectF(
            0f,
            topPadding + ringDiameter + gap,
            width,
            height,
        )
        canvas.drawRoundRect(
            labelRect,
            6f * density,
            6f * density,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(238, 255, 255, 255)
                style = Paint.Style.FILL
            },
        )

        val fontMetrics = textPaint.fontMetrics
        val baseline = labelRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(label, centerX, baseline, textPaint)

        return Icon(
            descriptor = BitmapDescriptorFactory.fromBitmap(bitmap),
            anchorY = ringCenterY / height,
        )
    }
}
