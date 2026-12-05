/* Copyright 2026 HouHackathon-CHP

 Licensed under the Apache License, Version 2.0 (the "License");
 you may not use this file except in compliance with the License.
 You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License. */

@file:Suppress("DEPRECATION")
package org.houhackathon.opencity

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private data class TourismCategoryMeta(
    val key: String,
    val label: String,
    val badge: String,
    val hex: String,
    val color: Color,
    val bg: Color,
    val icon: ImageVector
)

private val TOURISM_CATEGORIES = mapOf(
    "all" to TourismCategoryMeta("all", "Tất cả", "•", "#0F172A", Color(0xFF0F172A), Color(0xFFF1F5F9), Icons.Default.Explore),
    "monument" to TourismCategoryMeta("monument", "Di tích Lịch sử", "DT", "#BE123C", Color(0xFFBE123C), Color(0xFFFFF1F2), Icons.Default.AccountBalance),
    "museum" to TourismCategoryMeta("museum", "Bảo tàng", "BT", "#3730A3", Color(0xFF3730A3), Color(0xFFEEF2FF), Icons.Default.Museum),
    "religious" to TourismCategoryMeta("religious", "Chùa & Đền cổ", "ĐC", "#B45309", Color(0xFFB45309), Color(0xFFFFFBEB), Icons.Default.TempleBuddhist),
    "cultural" to TourismCategoryMeta("cultural", "Không gian Văn hóa", "VH", "#6D28D9", Color(0xFF6D28D9), Color(0xFFF5F3FF), Icons.Default.TheaterComedy),
    "landscape" to TourismCategoryMeta("landscape", "Danh lam Thắng cảnh", "TC", "#047857", Color(0xFF047857), Color(0xFFECFDF5), Icons.Default.Park)
)

private fun tourismMeta(key: String): TourismCategoryMeta =
    TOURISM_CATEGORIES[key] ?: TOURISM_CATEGORIES.getValue("monument")

@Composable
fun TourismScreen(
    api: ApiClient,
    revision: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    var viewMode by remember { mutableStateOf("list") }
    var showRoutePlanner by remember { mutableStateOf(false) }

    var selectedCategory by remember { mutableStateOf("all") }
    var selectedDistrict by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var showDistrictMenu by remember { mutableStateOf(false) }

    var userCoords by remember { mutableStateOf(21.0285 to 105.8542) }
    var isLocationLocked by remember { mutableStateOf(false) }

    var selectedItem by remember { mutableStateOf<JSONObject?>(null) }
    var detailData by remember { mutableStateOf<JSONObject?>(null) }
    var detailLoading by remember { mutableStateOf(false) }

    var routeOrigin by remember { mutableStateOf<FacilityRoutePoint?>(null) }
    var routeDest by remember { mutableStateOf<FacilityRoutePoint?>(null) }
    var routeProfile by remember { mutableStateOf("driving") }
    var roadRoute by remember { mutableStateOf<FacilityRoadRoute?>(null) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var pickingMapTarget by remember { mutableStateOf<String?>(null) }
    var pickerDialogTarget by remember { mutableStateOf<String?>(null) }
    var lastRerouteAt by remember { mutableLongStateOf(0L) }

    LiveLocationTracker(enabled = viewMode == "map") { newLat, newLon ->
        userCoords = newLat to newLon
        isLocationLocked = true
        val origin = routeOrigin
        val activeRoute = roadRoute
        if (origin != null && origin.label == "Vị trí của tôi" && activeRoute != null && !routeLoading) {
            val offRouteMeters = distanceToRouteMeters(newLat, newLon, activeRoute.boundsPoints)
            val now = System.currentTimeMillis()
            if (offRouteMeters > 45.0 && now - lastRerouteAt > 6000L) {
                lastRerouteAt = now
                routeOrigin = origin.copy(lat = newLat, lon = newLon)
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            scope.launch {
                resolveFacilityLocation(context)?.let {
                    userCoords = it
                    isLocationLocked = true
                }
            }
        }
    }

    LaunchedEffect(revision) {
        loading = true
        error = null
        resolveFacilityLocation(context)?.let {
            userCoords = it
            isLocationLocked = true
        }
        runCatching { api.list("/tourism/destinations") }
            .onSuccess { items = it }
            .onFailure { error = it.message ?: "Không tải được dữ liệu du lịch" }
        loading = false
    }

    LaunchedEffect(routeOrigin, routeDest, routeProfile) {
        val from = routeOrigin
        val to = routeDest
        if (from != null && to != null) {
            routeLoading = true
            routeError = null
            runCatching { fetchFacilityRoadRoute(from, to, routeProfile) }
                .onSuccess { roadRoute = it }
                .onFailure { e ->
                    roadRoute = null
                    routeError = e.message ?: "Không tính được lộ trình"
                }
            routeLoading = false
        } else {
            roadRoute = null
            routeError = null
        }
    }

    val categoryCounts = remember(items) { items.groupingBy { it.optString("category") }.eachCount() }
    val districts = remember(items) {
        items.mapNotNull { it.optString("district").takeIf { d -> d.isNotBlank() } }.distinct().sorted()
    }

    val filteredItems = remember(items, selectedCategory, selectedDistrict, searchQuery, userCoords) {
        val q = searchQuery.trim().lowercase()
        items.asSequence()
            .filter { item ->
                val catOk = selectedCategory == "all" || item.optString("category") == selectedCategory
                val distOk = selectedDistrict == "all" || item.optString("district") == selectedDistrict
                val qOk = q.isEmpty() ||
                    item.optString("name").lowercase().contains(q) ||
                    item.optString("address").lowercase().contains(q) ||
                    item.optString("district").lowercase().contains(q)
                catOk && distOk && qOk
            }
            .map { item ->
                item to facilityDistanceKm(
                    userCoords.first,
                    userCoords.second,
                    item.optDouble("latitude", 21.0285),
                    item.optDouble("longitude", 105.8542)
                )
            }
            .sortedBy { it.second }
            .toList()
    }

    fun openDetail(item: JSONObject) {
        selectedItem = item
        detailData = item
        val id = item.optString("id")
        if (id.isNotBlank()) {
            detailLoading = true
            scope.launch {
                runCatching { api.item("/tourism/destinations/$id") }.onSuccess { detailData = it }
                detailLoading = false
            }
        }
    }

    fun startRouteToDestination(item: JSONObject) {
        val lat = item.optDouble("latitude", Double.NaN)
        val lon = item.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return
        if (routeOrigin == null) {
            routeOrigin = FacilityRoutePoint(
                label = if (isLocationLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
                lat = userCoords.first,
                lon = userCoords.second,
                subtitle = "Điểm xuất phát"
            )
        }
        routeDest = FacilityRoutePoint(
            label = item.optString("name", "Điểm du lịch"),
            lat = lat,
            lon = lon,
            subtitle = item.optString("address")
        )
        showRoutePlanner = true
        selectedItem = null
        detailData = null
        viewMode = "map"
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = if (isLocationLocked) OpenCityColors.BrandMintLight else Color(0xFFFFF1F2),
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isLocationLocked) Icons.Default.MyLocation else Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = if (isLocationLocked) OpenCityColors.BrandMintDark else Color(0xFFBE123C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "${filteredItems.size} điểm du lịch & di tích",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = OpenCityColors.TextMain
                            )
                            Text(
                                text = if (isLocationLocked) "Sắp xếp từ vị trí của tôi" else "Mặc định trung tâm Hà Nội",
                                fontSize = 11.5.sp,
                                color = if (isLocationLocked) OpenCityColors.BrandMintDark else OpenCityColors.TextSecondary
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = OpenCityColors.BrandAzureLight,
                            contentColor = OpenCityColors.BrandAzure
                        )
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Định vị", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val activeTab = if (viewMode == "map" && showRoutePlanner) "route" else viewMode
                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf(
                            Triple("list", "Danh sách", Icons.Default.FormatListBulleted),
                            Triple("map", "Bản đồ 3D", Icons.Default.Map),
                            Triple("route", "Lộ trình", Icons.Default.Directions)
                        ).forEach { (key, label, icon) ->
                            val selected = activeTab == key
                            Surface(
                                color = if (selected) OpenCityColors.BrandAzure else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        when (key) {
                                            "list" -> { viewMode = "list"; showRoutePlanner = false }
                                            "map" -> { viewMode = "map"; showRoutePlanner = false }
                                            "route" -> {
                                                viewMode = "map"
                                                showRoutePlanner = true
                                                if (routeOrigin == null) {
                                                    routeOrigin = FacilityRoutePoint(
                                                        label = if (isLocationLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
                                                        lat = userCoords.first,
                                                        lon = userCoords.second,
                                                        subtitle = "Điểm xuất phát"
                                                    )
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, contentDescription = null, tint = if (selected) Color.White else OpenCityColors.TextSecondary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = if (selected) Color.White else OpenCityColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRoutePlanner && pickingMapTarget == null) {
            FacilityRoutePlannerCard(
                origin = routeOrigin,
                destination = routeDest,
                profile = routeProfile,
                loading = routeLoading,
                error = routeError,
                onPickOrigin = { pickerDialogTarget = "origin" },
                onPickDestination = { pickerDialogTarget = "destination" },
                onSwap = { val tmp = routeOrigin; routeOrigin = routeDest; routeDest = tmp },
                onProfileChange = { routeProfile = it },
                onClear = { routeDest = null; roadRoute = null; routeError = null; pickingMapTarget = null; showRoutePlanner = false }
            )
        }

        if (!(viewMode == "map" && showRoutePlanner) && pickingMapTarget == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OpenCityColors.CardBg)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm di tích, bảo tàng, chùa, quận...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("all", "monument", "museum", "religious", "cultural", "landscape")) { key ->
                        val meta = tourismMeta(key)
                        val count = if (key == "all") items.size else (categoryCounts[key] ?: 0)
                        val selected = selectedCategory == key
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = key },
                            leadingIcon = { Icon(meta.icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = {
                                Text(
                                    text = "${meta.label} ($count)",
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = meta.bg,
                                selectedLabelColor = meta.color,
                                selectedLeadingIconColor = meta.color
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box {
                        FilterChip(
                            selected = selectedDistrict != "all",
                            onClick = { showDistrictMenu = true },
                            leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text(if (selectedDistrict == "all") "Tất cả quận/huyện" else selectedDistrict, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                        )
                        DropdownMenu(expanded = showDistrictMenu, onDismissRequest = { showDistrictMenu = false }) {
                            DropdownMenuItem(text = { Text("Tất cả quận/huyện") }, onClick = { selectedDistrict = "all"; showDistrictMenu = false })
                            districts.forEach { d ->
                                DropdownMenuItem(text = { Text(d) }, onClick = { selectedDistrict = d; showDistrictMenu = false })
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = OpenCityColors.BorderColor)

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = OpenCityColors.BrandAzure)
                    Text("Đang tải 387 điểm du lịch & di tích...", fontSize = 13.sp, color = OpenCityColors.TextSecondary)
                }
            }
        } else if (error != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                ErrorBanner(error!!)
            }
        } else if (viewMode == "list") {
            if (filteredItems.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Không tìm thấy điểm du lịch phù hợp.", color = OpenCityColors.TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.first.optString("id") }) { (item, distKm) ->
                        TourismListCard(item = item, distKm = distKm, onClick = { openDetail(item) })
                    }
                }
            }
        } else {
            TourismMapView(
                items = filteredItems.take(250).map { it.first },
                userCoords = userCoords,
                routeOrigin = routeOrigin,
                routeDest = routeDest,
                roadRoute = roadRoute,
                pickingMapTarget = pickingMapTarget,
                onMapPick = { latLng ->
                    val target = pickingMapTarget ?: return@TourismMapView
                    val picked = FacilityRoutePoint(
                        label = if (target == "origin") "Điểm đầu đã chọn trên bản đồ" else "Điểm đến đã chọn trên bản đồ",
                        lat = latLng.latitude,
                        lon = latLng.longitude,
                        subtitle = "${String.format("%.4f", latLng.latitude)}, ${String.format("%.4f", latLng.longitude)}"
                    )
                    if (target == "origin") routeOrigin = picked else routeDest = picked
                    pickingMapTarget = null
                },
                onRouteTo = { startRouteToDestination(it) },
                onSelect = { openDetail(it) },
                onCancelPicking = { pickingMapTarget = null }
            )
        }
    }

    if (pickerDialogTarget != null) {
        val target = pickerDialogTarget!!
        FacilityRoutePointPickerDialog(
            target = target,
            items = items,
            userCoords = userCoords,
            isLocationLocked = isLocationLocked,
            onSelectPoint = { pt ->
                if (target == "origin") routeOrigin = pt else routeDest = pt
                pickerDialogTarget = null
            },
            onPickOnMap = {
                pickerDialogTarget = null
                viewMode = "map"
                showRoutePlanner = true
                pickingMapTarget = target
            },
            onDismiss = { pickerDialogTarget = null }
        )
    }

    if (selectedItem != null) {
        val current = detailData ?: selectedItem!!
        TourismDetailDialog(
            item = current,
            loading = detailLoading,
            distKm = facilityDistanceKm(
                userCoords.first,
                userCoords.second,
                current.optDouble("latitude", 21.0285),
                current.optDouble("longitude", 105.8542)
            ),
            onInAppRoute = { startRouteToDestination(current) },
            onExternalMap = {
                val lat = current.optDouble("latitude", 21.0285)
                val lon = current.optDouble("longitude", 105.8542)
                val label = current.optString("name", "Điểm du lịch")
                val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onDismiss = { selectedItem = null; detailData = null }
        )
    }
}

@Composable
private fun TourismListCard(item: JSONObject, distKm: Double, onClick: () -> Unit) {
    val meta = tourismMeta(item.optString("category"))
    val district = item.optString("district")
    val address = item.optString("address")
    val fee = item.optString("admission_fee")

    Surface(
        color = OpenCityColors.CardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OpenCityColors.BorderColor),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(color = meta.bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(meta.icon, contentDescription = null, tint = meta.color, modifier = Modifier.size(24.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = item.optString("name", "Điểm du lịch"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (district.isNotBlank()) {
                        Surface(color = OpenCityColors.BrandAzureLight, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = district,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OpenCityColors.BrandAzure,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (address.isNotBlank()) {
                    Text(address, fontSize = 12.sp, color = OpenCityColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cách ${formatFacilityDistance(distKm)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.BrandMintDark)
                    Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                    Text(meta.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = meta.color)
                    if (fee.isNotBlank()) {
                        Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                        Text(fee, fontSize = 11.5.sp, color = OpenCityColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = OpenCityColors.TextMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TourismMapView(
    items: List<JSONObject>,
    userCoords: Pair<Double, Double>,
    routeOrigin: FacilityRoutePoint?,
    routeDest: FacilityRoutePoint?,
    roadRoute: FacilityRoadRoute?,
    pickingMapTarget: String?,
    onMapPick: (LatLng) -> Unit,
    onRouteTo: (JSONObject) -> Unit,
    onSelect: (JSONObject) -> Unit,
    onCancelPicking: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var userMarkerRef by remember { mutableStateOf<Marker?>(null) }
    var focusedItem by remember { mutableStateOf<JSONObject?>(null) }
    var showSteps by remember { mutableStateOf(false) }
    val latestPickingTarget by rememberUpdatedState(pickingMapTarget)
    val latestOnMapPick by rememberUpdatedState(onMapPick)

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron")) { style ->
                    mapLibreMap = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(userCoords.first, userCoords.second))
                        .zoom(13.8)
                        .tilt(34.0)
                        .bearing(-10.0)
                        .build()

                    val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
                    style.addSource(GeoJsonSource("tourism-route-source", roadRoute?.geometryGeoJson ?: emptyFc))
                    style.addLayer(
                        LineLayer("tourism-route-casing", "tourism-route-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.WHITE),
                                PropertyFactory.lineWidth(8f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("tourism-route-line", "tourism-route-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.parseColor("#2563EB")),
                                PropertyFactory.lineWidth(5f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )

                    if (style.getSource("openmaptiles") != null && style.getLayer("3d-buildings") == null) {
                        val firstLabelId = style.layers.firstOrNull { it is SymbolLayer }?.id
                        val heightExpr = Expression.coalesce(Expression.get("render_height"), Expression.literal(14))
                        val baseExpr = Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))
                        val buildingsLayer = FillExtrusionLayer("3d-buildings", "openmaptiles").apply {
                            sourceLayer = "building"
                            minZoom = 12f
                            setProperties(
                                PropertyFactory.fillExtrusionColor(
                                    Expression.interpolate(
                                        Expression.linear(),
                                        heightExpr,
                                        Expression.stop(0, Expression.color(android.graphics.Color.parseColor("#f8fafc"))),
                                        Expression.stop(20, Expression.color(android.graphics.Color.parseColor("#e2e8f0"))),
                                        Expression.stop(50, Expression.color(android.graphics.Color.parseColor("#cbd5e1"))),
                                        Expression.stop(100, Expression.color(android.graphics.Color.parseColor("#94a3b8"))),
                                        Expression.stop(250, Expression.color(android.graphics.Color.parseColor("#64748b")))
                                    )
                                ),
                                PropertyFactory.fillExtrusionHeight(
                                    Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(12, Expression.literal(0)), Expression.stop(13.5, heightExpr))
                                ),
                                PropertyFactory.fillExtrusionBase(
                                    Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(12, Expression.literal(0)), Expression.stop(13.5, baseExpr))
                                ),
                                PropertyFactory.fillExtrusionOpacity(0.86f)
                            )
                        }
                        if (firstLabelId != null) style.addLayerBelow(buildingsLayer, firstLabelId) else style.addLayer(buildingsLayer)
                    }
                }
            }
        }
    }

    LaunchedEffect(roadRoute, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
        map.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("tourism-route-source")?.setGeoJson(roadRoute?.geometryGeoJson ?: emptyFc)
        }
        val pts = roadRoute?.boundsPoints.orEmpty()
        if (pts.size >= 2) {
            val bounds = LatLngBounds.Builder().apply { pts.forEach { include(it) } }.build()
            runCatching { map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120), 650) }
        }
    }

    LaunchedEffect(userCoords, mapLibreMap) {
        userMarkerRef?.position = LatLng(userCoords.first, userCoords.second)
    }

    LaunchedEffect(items, routeOrigin, routeDest, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        map.clear()
        val iconFactory = IconFactory.getInstance(context)
        userMarkerRef = map.addMarker(
            MarkerOptions()
                .position(LatLng(userCoords.first, userCoords.second))
                .title("Vị trí của tôi")
                .icon(iconFactory.fromBitmap(createFacilityUserDot(context)))
        )

        routeOrigin?.let { orig ->
            val isSameAsUser = abs(orig.lat - userCoords.first) <= 0.0002 && abs(orig.lon - userCoords.second) <= 0.0002
            if (!isSameAsUser) {
                map.addMarker(
                    MarkerOptions()
                        .position(LatLng(orig.lat, orig.lon))
                        .title("Điểm đầu: ${orig.label}")
                        .icon(iconFactory.fromBitmap(createFacilityBadgeBitmap(context, "A", "#16A34A", 36)))
                )
            }
        }
        routeDest?.let { dest ->
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(dest.lat, dest.lon))
                    .title("Điểm cuối: ${dest.label}")
                    .icon(iconFactory.fromBitmap(createFacilityBadgeBitmap(context, "B", "#DC2626", 36)))
            )
        }

        val itemByPos = mutableListOf<Pair<LatLng, JSONObject>>()
        items.forEach { item ->
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return@forEach
            val meta = tourismMeta(item.optString("category"))
            val pos = LatLng(lat, lon)
            map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(item.optString("name"))
                    .icon(iconFactory.fromBitmap(createFacilityBadgeBitmap(context, meta.badge, meta.hex, 30)))
            )
            itemByPos.add(pos to item)
        }

        map.setOnMarkerClickListener { marker ->
            if (marker.title == "Vị trí của tôi") return@setOnMarkerClickListener true
            val found = itemByPos.firstOrNull { (pos, _) ->
                abs(pos.latitude - marker.position.latitude) < 0.0001 && abs(pos.longitude - marker.position.longitude) < 0.0001
            }?.second
            if (found != null) {
                focusedItem = found
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.position, 15.5))
            }
            true
        }

        map.addOnMapClickListener { latLng ->
            if (latestPickingTarget != null) {
                latestOnMapPick(latLng)
                return@addOnMapClickListener true
            }
            false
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

        if (pickingMapTarget != null) {
            val isOriginPick = pickingMapTarget == "origin"
            val pickAccent = if (isOriginPick) Color(0xFF10B981) else Color(0xFF2563EB)

            // Top floating navigation bar: Back button + status pill + MyLocation
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = OpenCityColors.CardBg,
                    shape = CircleShape,
                    shadowElevation = 6.dp
                ) {
                    IconButton(
                        onClick = { onCancelPicking?.invoke() },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = OpenCityColors.TextMain
                        )
                    }
                }

                Surface(
                    color = OpenCityColors.CardBg.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, pickAccent.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(pickAccent)
                        )
                        Text(
                            text = if (isOriginPick) "Kéo bản đồ chọn Điểm đầu" else "Kéo bản đồ chọn Điểm đến",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OpenCityColors.TextMain
                        )
                    }
                }

                Surface(
                    color = OpenCityColors.CardBg,
                    shape = CircleShape,
                    shadowElevation = 6.dp
                ) {
                    IconButton(
                        onClick = {
                            mapLibreMap?.animateCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(userCoords.first, userCoords.second),
                                    15.5
                                ),
                                450
                            )
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Vị trí của tôi",
                            tint = OpenCityColors.BrandAzure
                        )
                    }
                }
            }

            // Center crosshair target pin (BusMap style)
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(pickAccent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GpsFixed,
                        contentDescription = null,
                        tint = pickAccent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Bottom floating BusMap-style sheet panel
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp),
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(OpenCityColors.TextMuted.copy(alpha = 0.35f))
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = pickAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Di chuyển bản đồ để điều chỉnh vị trí ngắm chọn",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = OpenCityColors.TextSecondary
                        )
                    }

                    Button(
                        onClick = {
                            val target = mapLibreMap?.cameraPosition?.target
                            if (target != null) {
                                onMapPick(target)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = pickAccent),
                        shape = RoundedCornerShape(26.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = "CHỌN ĐỊA ĐIỂM",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
            }
        }

        if (pickingMapTarget == null) Column(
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

            Surface(color = Color.White.copy(alpha = 0.95f), shape = CircleShape, shadowElevation = 4.dp, border = BorderStroke(1.dp, OpenCityColors.BorderColor)) {
                IconButton(
                    onClick = {
                        mapLibreMap?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(userCoords.first, userCoords.second)).zoom(14.5).tilt(38.0).build()
                            ),
                            500
                        )
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Vị trí của tôi", tint = OpenCityColors.BrandAzure)
                }
            }
        }

        roadRoute?.takeIf { focusedItem == null }?.let { route ->
            val kmText = formatFacilityDistance(route.distanceMeters / 1000.0)
            val minText = max(1, (route.durationSeconds / 60.0).roundToInt())
            Surface(
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("$kmText • ~$minText phút", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = OpenCityColors.BrandAzure)
                            Text("${routeOrigin?.label ?: "Điểm đầu"} → ${routeDest?.label ?: "Điểm đến"}", fontSize = 12.sp, color = OpenCityColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(onClick = { showSteps = !showSteps }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), shape = RoundedCornerShape(10.dp)) {
                            Text(if (showSteps) "Ẩn chặng" else "Chi tiết (${route.steps.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (showSteps && route.steps.isNotEmpty()) {
                        HorizontalDivider(color = OpenCityColors.BorderColor)
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            route.steps.forEachIndexed { idx, step ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${idx + 1}. ${step.instruction}", fontSize = 12.sp, color = OpenCityColors.TextMain, modifier = Modifier.weight(1f))
                                    if (step.distanceMeters >= 5) {
                                        Text(formatFacilityDistance(step.distanceMeters / 1000.0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = OpenCityColors.TextSecondary, modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        focusedItem?.let { item ->
            val distKm = facilityDistanceKm(userCoords.first, userCoords.second, item.optDouble("latitude", 21.0285), item.optDouble("longitude", 105.8542))
            Surface(
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TourismListCard(item = item, distKm = distKm, onClick = { onSelect(item) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { focusedItem = null }, shape = RoundedCornerShape(10.dp)) { Text("Đóng") }
                        OutlinedButton(onClick = { onSelect(item) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("Chi tiết") }
                        Button(
                            onClick = { focusedItem = null; onRouteTo(item) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure)
                        ) {
                            Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lộ trình", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TourismDetailDialog(
    item: JSONObject,
    loading: Boolean,
    distKm: Double,
    onInAppRoute: () -> Unit,
    onExternalMap: () -> Unit,
    onDismiss: () -> Unit
) {
    val meta = tourismMeta(item.optString("category"))
    val heritage = item.optString("heritage_level").takeIf { it.isNotBlank() && it != "null" }
    val fee = item.optString("admission_fee").takeIf { it.isNotBlank() && it != "null" }
    val hours = item.optString("opening_hours").takeIf { it.isNotBlank() && it != "null" }
    val desc = item.optString("description").takeIf { it.isNotBlank() && it != "null" }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = OpenCityColors.CardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(color = meta.bg, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(meta.icon, contentDescription = null, tint = meta.color, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.optString("name", "Điểm du lịch"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                        Text("${meta.label} • ${item.optString("district")}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = meta.color)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Đóng") }
                }

                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = OpenCityColors.BrandAzure)

                InfoLine("Khoảng cách", "Cách ${formatFacilityDistance(distKm)}")
                InfoLine("Địa chỉ", item.optString("address", "—"))
                if (heritage != null) InfoLine("Xếp hạng", heritage)
                if (hours != null) InfoLine("Giờ mở cửa", hours)
                if (fee != null) InfoLine("Vé tham quan", fee)
                if (item.optBoolean("audio_guide", false)) InfoLine("Thuyết minh", "Có hỗ trợ audio guide")

                if (desc != null) {
                    Surface(color = OpenCityColors.SurfaceBg, shape = RoundedCornerShape(12.dp)) {
                        Text(desc, fontSize = 12.5.sp, color = OpenCityColors.TextSecondary, modifier = Modifier.padding(12.dp))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExternalMap, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bản đồ ngoài", fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = onInAppRoute,
                        modifier = Modifier.weight(1.2f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure)
                    ) {
                        Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tìm lộ trình", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
