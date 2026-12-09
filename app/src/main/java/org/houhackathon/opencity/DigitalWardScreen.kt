/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */

@file:Suppress("DEPRECATION")
package org.houhackathon.opencity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

private data class WardItem(
    val id: String,
    val code: String,
    val name: String,
    val fullName: String,
    val district: String,
    val centerLat: Double?,
    val centerLon: Double?,
    val bounds: LatLngBounds?
)

private fun parseWardItems(boundariesGeoJson: String): List<WardItem> {
    val root = runCatching { JSONObject(boundariesGeoJson) }.getOrNull() ?: return emptyList()
    val features = root.optJSONArray("features") ?: return emptyList()
    return buildList {
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val props = f.optJSONObject("properties") ?: JSONObject()
            val id = props.optString("id").ifBlank { f.optString("id") }
            val code = props.optString("code", id)
            val name = props.optString("name", "Phường/Xã")
            val fullName = props.optString("fullName", name)
            val district = props.optString("district", "")
            val boundsBuilder = LatLngBounds.Builder()
            var count = 0
            var sumLat = 0.0
            var sumLon = 0.0

            fun collectCoords(arr: JSONArray?) {
                if (arr == null || arr.length() == 0) return
                val first = arr.opt(0)
                if (first is Number) {
                    val lon = arr.optDouble(0, Double.NaN)
                    val lat = arr.optDouble(1, Double.NaN)
                    if (!lat.isNaN() && !lon.isNaN()) {
                        boundsBuilder.include(LatLng(lat, lon))
                        sumLat += lat
                        sumLon += lon
                        count++
                    }
                } else {
                    for (j in 0 until arr.length()) {
                        collectCoords(arr.optJSONArray(j))
                    }
                }
            }
            collectCoords(f.optJSONObject("geometry")?.optJSONArray("coordinates"))

            add(
                WardItem(
                    id = id,
                    code = code,
                    name = name,
                    fullName = fullName,
                    district = district,
                    centerLat = if (count > 0) sumLat / count else null,
                    centerLon = if (count > 0) sumLon / count else null,
                    bounds = if (count >= 2) runCatching { boundsBuilder.build() }.getOrNull() else null
                )
            )
        }
    }.sortedBy { it.name }
}

@Composable
fun DigitalWardScreen(api: ApiClient, revision: Int, onNavigate: (String) -> Unit) {
    var boundariesGeoJson by remember { mutableStateOf<String?>(null) }
    var wards by remember { mutableStateOf<List<WardItem>>(emptyList()) }
    var selectedWard by remember { mutableStateOf<WardItem?>(null) }
    var viewMode by remember { mutableStateOf("map") } // "map" | "list"
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(revision) {
        loading = true
        error = ""
        runCatching { api.raw("/wards/boundaries") }
            .onSuccess { raw ->
                boundariesGeoJson = raw
                wards = parseWardItems(raw)
            }
            .onFailure {
                error = it.message ?: "Không tải được ranh giới 126 xã/phường."
            }
        loading = false
    }

    val visibleWards = remember(wards, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) wards
        else wards.filter {
            it.name.lowercase().contains(q) ||
                it.fullName.lowercase().contains(q) ||
                it.district.lowercase().contains(q) ||
                it.code.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OpenCityColors.SurfaceBg)
    ) {
        Surface(color = OpenCityColors.CardBg, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(color = Color(0xFFECFDF5), shape = CircleShape, modifier = Modifier.size(34.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.LocationCity, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bản đồ hành chính ${wards.size} Xã/Phường",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = OpenCityColors.TextMain
                        )
                        Text(
                            text = "Chạm vào ranh giới đa giác để xem thông tin đơn vị",
                            fontSize = 11.5.sp,
                            color = OpenCityColors.TextSecondary
                        )
                    }
                }

                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf(
                            Triple("map", "Bản đồ ranh giới", Icons.Default.Map),
                            Triple("list", "Danh sách (${visibleWards.size})", Icons.Default.FormatListBulleted)
                        ).forEach { (key, label, icon) ->
                            val selected = viewMode == key
                            Surface(
                                color = if (selected) OpenCityColors.BrandAzure else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewMode = key }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, contentDescription = null, tint = if (selected) Color.White else OpenCityColors.TextSecondary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else OpenCityColors.TextSecondary)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Tìm tên phường, xã, quận, mã đơn vị...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        HorizontalDivider(color = OpenCityColors.BorderColor)

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = OpenCityColors.BrandAzure)
                    Text("Đang tải ranh giới 126 xã/phường...", fontSize = 13.sp, color = OpenCityColors.TextSecondary)
                }
            }
        } else if (error.isNotBlank()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                ErrorBanner(error)
            }
        } else if (viewMode == "list") {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleWards, key = { it.id }) { ward ->
                    Surface(
                        color = OpenCityColors.CardBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedWard = ward
                                viewMode = "map"
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(10.dp), modifier = Modifier.size(42.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(ward.fullName, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Quận/Huyện: ${ward.district.ifBlank { "Hà Nội" }} • Mã: ${ward.code}", fontSize = 12.sp, color = OpenCityColors.TextSecondary)
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = OpenCityColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        } else {
            WardBoundaryMapView(
                api = api,
                revision = revision,
                boundariesGeoJson = boundariesGeoJson,
                wards = wards,
                selectedWard = selectedWard,
                onSelectWard = { selectedWard = it },
                onNavigate = onNavigate
            )
        }
    }
}

@Composable
private fun WardBoundaryMapView(
    api: ApiClient,
    revision: Int,
    boundariesGeoJson: String?,
    wards: List<WardItem>,
    selectedWard: WardItem?,
    onSelectWard: (WardItem?) -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron")) { style ->
                    mapLibreMap = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(21.0285, 105.8542))
                        .zoom(11.4)
                        .tilt(22.0)
                        .build()

                    val data = boundariesGeoJson ?: "{\"type\":\"FeatureCollection\",\"features\":[]}"
                    style.addSource(GeoJsonSource("ward-boundaries-source", data))
                    style.addLayer(
                        FillLayer("ward-boundaries-fill", "ward-boundaries-source").apply {
                            setProperties(
                                PropertyFactory.fillColor(android.graphics.Color.parseColor("#10B981")),
                                PropertyFactory.fillOpacity(0.14f)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("ward-boundaries-line", "ward-boundaries-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.parseColor("#047857")),
                                PropertyFactory.lineWidth(1.4f),
                                PropertyFactory.lineOpacity(0.75f)
                            )
                        }
                    )
                    style.addLayer(
                        FillLayer("ward-selected-fill", "ward-boundaries-source").apply {
                            setFilter(Expression.eq(Expression.get("id"), Expression.literal("")))
                            setProperties(
                                PropertyFactory.fillColor(android.graphics.Color.parseColor("#2563EB")),
                                PropertyFactory.fillOpacity(0.32f)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("ward-selected-line", "ward-boundaries-source").apply {
                            setFilter(Expression.eq(Expression.get("id"), Expression.literal("")))
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.parseColor("#1D4ED8")),
                                PropertyFactory.lineWidth(3.2f)
                            )
                        }
                    )

                    if (style.getSource("openmaptiles") != null && style.getLayer("3d-buildings") == null) {
                        val firstLabelId = style.layers.firstOrNull { it is SymbolLayer }?.id
                        val heightExpr = Expression.coalesce(Expression.get("render_height"), Expression.literal(14))
                        val baseExpr = Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))
                        val buildingsLayer = FillExtrusionLayer("3d-buildings", "openmaptiles").apply {
                            sourceLayer = "building"
                            minZoom = 13f
                            setProperties(
                                PropertyFactory.fillExtrusionColor(android.graphics.Color.parseColor("#E2E8F0")),
                                PropertyFactory.fillExtrusionHeight(heightExpr),
                                PropertyFactory.fillExtrusionBase(baseExpr),
                                PropertyFactory.fillExtrusionOpacity(0.75f)
                            )
                        }
                        if (firstLabelId != null) style.addLayerBelow(buildingsLayer, firstLabelId) else style.addLayer(buildingsLayer)
                    }

                    map.addOnMapClickListener { latLng ->
                        val point = map.projection.toScreenLocation(latLng)
                        val features = map.queryRenderedFeatures(point, "ward-boundaries-fill")
                        if (features.isNotEmpty()) {
                            val clickedId = features[0].getStringProperty("id").orEmpty()
                            val found = wards.firstOrNull { it.id == clickedId }
                            if (found != null) {
                                onSelectWard(found)
                                return@addOnMapClickListener true
                            }
                        }
                        false
                    }
                }
            }
        }
    }

    LaunchedEffect(boundariesGeoJson, mapLibreMap) {
        val raw = boundariesGeoJson ?: return@LaunchedEffect
        mapLibreMap?.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("ward-boundaries-source")?.setGeoJson(raw)
        }
    }

    LaunchedEffect(selectedWard, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val wId = selectedWard?.id.orEmpty()
        map.getStyle { style ->
            (style.getLayer("ward-selected-fill") as? FillLayer)
                ?.setFilter(Expression.eq(Expression.get("id"), Expression.literal(wId)))
            (style.getLayer("ward-selected-line") as? LineLayer)
                ?.setFilter(Expression.eq(Expression.get("id"), Expression.literal(wId)))
        }
        selectedWard?.bounds?.let { b ->
            runCatching { map.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 100), 600) }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(color = Color.White.copy(alpha = 0.95f), shape = RoundedCornerShape(14.dp), shadowElevation = 4.dp, border = BorderStroke(1.dp, OpenCityColors.BorderColor)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomIn(), 250) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Phóng to", tint = OpenCityColors.TextMain)
                    }
                    HorizontalDivider(modifier = Modifier.width(24.dp), color = OpenCityColors.BorderColor)
                    IconButton(onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomOut(), 250) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Remove, contentDescription = "Thu nhỏ", tint = OpenCityColors.TextMain)
                    }
                }
            }
        }

        selectedWard?.let { ward ->
            val detail by produceState<JSONObject?>(null, ward.id, revision) {
                value = null
                try {
                    value = api.item("/wards/" + android.net.Uri.encode(ward.id))
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The boundary data still provides the ward name and code.
                }
            }
            Surface(
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ward.fullName, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                            Text("Quận/Huyện: ${ward.district.ifBlank { "Hà Nội" }} • Mã: ${ward.code}", fontSize = 12.sp, color = OpenCityColors.TextSecondary)
                        }
                        IconButton(onClick = { onSelectWard(null) }) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng")
                        }
                    }
                    detail?.let { info ->
                        val area = info.optDouble("area_km2", 0.0)
                        if (area > 0) Text("Diện tích: $area km²")
                        val population = info.optLong("population")
                        if (population > 0) Text("Dân số ước tính: $population")
                        for ((field, label) in listOf("office_address" to "Trụ sở", "phone" to "Điện thoại", "office_hours" to "Giờ làm việc")) {
                            info.optString(field).takeIf { it.isNotBlank() && it != "null" }?.let { Text("$label: $it") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onNavigate("hotlines") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Text("Đường dây nóng", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = { onNavigate("appointments") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure)
                        ) {
                            Text("Đặt lịch hẹn", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
