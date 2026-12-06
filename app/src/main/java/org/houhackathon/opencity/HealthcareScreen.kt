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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun HealthcareScreen(
    api: ApiClient,
    revision: Int,
    initialCategory: String = "all"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    var viewMode by remember { mutableStateOf("list") }
    var showRoutePlanner by remember { mutableStateOf(false) }

    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var selectedOperator by remember { mutableStateOf("all") }
    var selectedDistrict by remember { mutableStateOf("all") }
    var emergencyOnly by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showDistrictMenu by remember { mutableStateOf(false) }

    var userCoords by remember { mutableStateOf(21.0285 to 105.8542) }
    var isLocationLocked by remember { mutableStateOf(false) }

    var selectedFacility by remember { mutableStateOf<JSONObject?>(null) }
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
        runCatching { api.list("/facilities?facility_type=healthcare") }
            .onSuccess { items = it }
            .onFailure { error = it.message ?: "Không tải được dữ liệu y tế" }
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

    val filteredItems = remember(items, selectedCategory, selectedOperator, selectedDistrict, emergencyOnly, searchQuery, userCoords) {
        val q = searchQuery.trim().lowercase()
        items.asSequence()
            .filter { item ->
                val catOk = selectedCategory == "all" || item.optString("category") == selectedCategory
                val opOk = selectedOperator == "all" || item.optString("operator_type") == selectedOperator
                val distOk = selectedDistrict == "all" || item.optString("district") == selectedDistrict
                val emgOk = !emergencyOnly || (
                    item.optString("emergency_phone").takeIf { it.isNotBlank() && it != "null" } != null ||
                        item.optString("opening_hours").contains("24/7", ignoreCase = true)
                    )
                val qOk = q.isEmpty() ||
                    item.optString("name").lowercase().contains(q) ||
                    item.optString("address").lowercase().contains(q) ||
                    item.optString("district").lowercase().contains(q)
                catOk && opOk && distOk && emgOk && qOk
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
        selectedFacility = item
        detailData = item
        val id = item.optString("id")
        if (id.isNotBlank()) {
            detailLoading = true
            scope.launch {
                runCatching { api.item("/facilities/$id") }.onSuccess { detailData = it }
                detailLoading = false
            }
        }
    }

    fun startRouteToFacility(item: JSONObject) {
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
            label = item.optString("name", "Cơ sở y tế"),
            lat = lat,
            lon = lon,
            subtitle = item.optString("address")
        )
        showRoutePlanner = true
        selectedFacility = null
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
                                    imageVector = if (isLocationLocked) Icons.Default.MyLocation else Icons.Default.LocalHospital,
                                    contentDescription = null,
                                    tint = if (isLocationLocked) OpenCityColors.BrandMintDark else Color(0xFFE11D48),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "${filteredItems.size} cơ sở y tế & nhà thuốc",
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
                    placeholder = { Text("Tìm bệnh viện, phòng khám, nhà thuốc...", fontSize = 13.sp) },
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
                    items(listOf("all", "hospital", "clinic", "pharmacy")) { key ->
                        val meta = facilityCategoryMeta(key, "healthcare")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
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

                    FilterChip(
                        selected = emergencyOnly,
                        onClick = { emergencyOnly = !emergencyOnly },
                        leadingIcon = { Icon(Icons.Default.Emergency, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Cấp cứu 24/7", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFFF1F2),
                            selectedLabelColor = Color(0xFFE11D48),
                            selectedLeadingIconColor = Color(0xFFE11D48)
                        )
                    )

                    listOf("all" to "Mọi loại hình", "Công lập" to "Công lập", "Tư nhân" to "Tư nhân", "Quốc tế" to "Quốc tế").forEach { (k, label) ->
                        FilterChip(
                            selected = selectedOperator == k,
                            onClick = { selectedOperator = k },
                            label = { Text(label, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = OpenCityColors.BorderColor)

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = OpenCityColors.BrandAzure)
                    Text("Đang tải dữ liệu y tế...", fontSize = 13.sp, color = OpenCityColors.TextSecondary)
                }
            }
        } else if (error != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                ErrorBanner(error!!)
            }
        } else if (viewMode == "list") {
            if (filteredItems.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Không tìm thấy cơ sở y tế phù hợp.", color = OpenCityColors.TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.first.optString("id") }) { (item, distKm) ->
                        FacilityListCard(item = item, facilityType = "healthcare", distKm = distKm, onClick = { openDetail(item) })
                    }
                }
            }
        } else {
            FacilityMapView(
                items = filteredItems.take(250).map { it.first },
                facilityType = "healthcare",
                userCoords = userCoords,
                routeOrigin = routeOrigin,
                routeDest = routeDest,
                roadRoute = roadRoute,
                pickingMapTarget = pickingMapTarget,
                onMapPick = { latLng ->
                    val target = pickingMapTarget ?: return@FacilityMapView
                    val picked = FacilityRoutePoint(
                        label = if (target == "origin") "Điểm đầu đã chọn trên bản đồ" else "Điểm đến đã chọn trên bản đồ",
                        lat = latLng.latitude,
                        lon = latLng.longitude,
                        subtitle = "${String.format("%.4f", latLng.latitude)}, ${String.format("%.4f", latLng.longitude)}"
                    )
                    if (target == "origin") routeOrigin = picked else routeDest = picked
                    pickingMapTarget = null
                },
                onRouteTo = { startRouteToFacility(it) },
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

    if (selectedFacility != null) {
        val current = detailData ?: selectedFacility!!
        FacilityDetailDialog(
            item = current,
            facilityType = "healthcare",
            loading = detailLoading,
            distKm = facilityDistanceKm(
                userCoords.first,
                userCoords.second,
                current.optDouble("latitude", 21.0285),
                current.optDouble("longitude", 105.8542)
            ),
            onInAppRoute = { startRouteToFacility(current) },
            onExternalMap = {
                val lat = current.optDouble("latitude", 21.0285)
                val lon = current.optDouble("longitude", 105.8542)
                val label = current.optString("name", "Cơ sở y tế")
                val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onCall = { phone ->
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onDismiss = { selectedFacility = null; detailData = null }
        )
    }
}
