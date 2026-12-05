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
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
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
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.math.*

private data class RoutePoint(
    val label: String,
    val lat: Double,
    val lon: Double,
    val subtitle: String = ""
)

private data class RouteStep(
    val instruction: String,
    val street: String,
    val distanceMeters: Double
)

private data class RoadRouteResult(
    val geometryGeoJson: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val boundsPoints: List<LatLng>,
    val steps: List<RouteStep>
)

private fun translateOsrmManeuver(type: String, modifier: String, street: String): String {
    val road = if (street.isNotBlank()) " vào $street" else ""
    val dir = when (modifier) {
        "left" -> "trái"
        "right" -> "phải"
        "slight left" -> "nhẹ sang trái"
        "slight right" -> "nhẹ sang phải"
        "sharp left" -> "gắt sang trái"
        "sharp right" -> "gắt sang phải"
        "uturn" -> "quay đầu"
        else -> "thẳng"
    }
    return when (type) {
        "depart" -> "Xuất phát${if (street.isNotBlank()) " trên $street" else ""}"
        "arrive" -> "Đã đến điểm đỗ xe"
        "turn", "end of road", "fork", "on ramp", "off ramp" ->
            if (dir == "thẳng") "Đi thẳng$road" else "Rẽ $dir$road"
        "roundabout", "rotary" -> "Vào vòng xuyến, rẽ $dir$road"
        "merge" -> "Nhập làn$road"
        "continue", "new name" ->
            if (dir == "thẳng") "Đi tiếp${if (street.isNotBlank()) " theo $street" else ""}" else "Chếch $dir$road"
        else -> "Đi tiếp${if (street.isNotBlank()) " theo $street" else ""}"
    }
}

private val routingHttpClient = okhttp3.OkHttpClient.Builder()
    .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
    .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
    .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
    .build()

private suspend fun fetchOsrmRoadRoute(
    from: RoutePoint,
    to: RoutePoint,
    profile: String
): RoadRouteResult = withContext(Dispatchers.IO) {
    val coordsPart = "${from.lon},${from.lat};${to.lon},${to.lat}"
    val urls = if (profile == "foot") {
        listOf(
            "https://routing.openstreetmap.de/routed-foot/route/v1/foot/$coordsPart?overview=full&geometries=geojson&steps=true",
            "https://router.project-osrm.org/route/v1/foot/$coordsPart?overview=full&geometries=geojson&steps=true"
        )
    } else {
        listOf(
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coordsPart?overview=full&geometries=geojson&steps=true",
            "https://router.project-osrm.org/route/v1/driving/$coordsPart?overview=full&geometries=geojson&steps=true"
        )
    }

    var lastError: Exception? = null
    var body: String? = null
    for (urlStr in urls) {
        try {
            val req = okhttp3.Request.Builder()
                .url(urlStr)
                .header("User-Agent", "OpenCity-Android/1.0")
                .build()
            routingHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string()
                    if (!text.isNullOrBlank()) {
                        body = text
                    }
                }
            }
            if (body != null) break
        } catch (e: Exception) {
            lastError = e
        }
    }
    if (body == null) {
        throw lastError ?: IllegalStateException("Không kết nối được máy chủ chỉ đường")
    }
    val root = JSONObject(body!!)
    if (root.optString("code") != "Ok") {
        throw IllegalStateException("Không tìm được lộ trình phù hợp")
    }
    val route = root.getJSONArray("routes").getJSONObject(0)
    val geometry = route.getJSONObject("geometry")
    val coords = geometry.getJSONArray("coordinates")
    val boundsPoints = buildList {
        for (i in 0 until coords.length()) {
            val pt = coords.getJSONArray(i)
            add(LatLng(pt.getDouble(1), pt.getDouble(0)))
        }
    }
    val steps = buildList {
        val legs = route.optJSONArray("legs")
        if (legs != null && legs.length() > 0) {
            val rawSteps = legs.getJSONObject(0).optJSONArray("steps")
            if (rawSteps != null) {
                for (i in 0 until rawSteps.length()) {
                    val s = rawSteps.getJSONObject(i)
                    val maneuver = s.optJSONObject("maneuver")
                    val type = maneuver?.optString("type").orEmpty()
                    val modifier = maneuver?.optString("modifier").orEmpty()
                    val street = s.optString("name")
                    add(
                        RouteStep(
                            instruction = translateOsrmManeuver(type, modifier, street),
                            street = street,
                            distanceMeters = s.optDouble("distance", 0.0)
                        )
                    )
                }
            }
        }
    }
    val fc = JSONObject().apply {
        put("type", "FeatureCollection")
        put(
            "features",
            JSONArray().put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("properties", JSONObject())
                    put("geometry", geometry)
                }
            )
        )
    }
    RoadRouteResult(
        geometryGeoJson = fc.toString(),
        distanceMeters = route.optDouble("distance", 0.0),
        durationSeconds = route.optDouble("duration", 0.0),
        boundsPoints = boundsPoints,
        steps = steps
    )
}

private data class ParkingCategoryStyle(
    val key: String,
    val label: String,
    val hex: String,
    val color: Color,
    val bg: Color,
    val icon: ImageVector
)

private val PARKING_CATEGORY_STYLES = mapOf(
    "all" to ParkingCategoryStyle("all", "Tất cả", "#2563EB", Color(0xFF2563EB), Color(0xFFEFF6FF), Icons.Default.LocalParking),
    "car_parking" to ParkingCategoryStyle("car_parking", "Ô tô", "#2563EB", Color(0xFF2563EB), Color(0xFFEFF6FF), Icons.Default.DirectionsCar),
    "motorcycle_parking" to ParkingCategoryStyle("motorcycle_parking", "Xe máy", "#059669", Color(0xFF059669), Color(0xFFECFDF5), Icons.Default.TwoWheeler),
    "mixed_parking" to ParkingCategoryStyle("mixed_parking", "Gửi chung", "#6366F1", Color(0xFF6366F1), Color(0xFFEEF2FF), Icons.Default.Layers),
    "street_parking" to ParkingCategoryStyle("street_parking", "Lòng đường", "#D97706", Color(0xFFD97706), Color(0xFFFFFBEB), Icons.Default.EditRoad)
)

private val PARKING_TYPE_LABELS = mapOf(
    "all" to "Tất cả loại",
    "surface" to "Mặt đất",
    "underground" to "Hầm ngầm",
    "multi-storey" to "Nhà cao tầng",
    "street_side" to "Lòng đường",
    "rooftop" to "Sân thượng"
)

private fun parkingCategoryStyle(key: String): ParkingCategoryStyle =
    PARKING_CATEGORY_STYLES[key] ?: PARKING_CATEGORY_STYLES.getValue("car_parking")

private fun parkingTypeLabel(type: String): String =
    PARKING_TYPE_LABELS[type] ?: type

private fun parkingDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return r * 2 * atan2(sqrt(a), sqrt(1 - a))
}

private fun formatParkingDistance(km: Double): String =
    if (km < 1.0) "${(km * 1000).roundToInt()} m" else "${String.format("%.1f", km)} km"

private suspend fun resolveParkingGps(context: Context): Pair<Double, Double>? = withContext(Dispatchers.Main) {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return@withContext null

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@withContext null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    val lastKnown = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    if (lastKnown != null) return@withContext lastKnown.latitude to lastKnown.longitude

    val activeProvider = providers.firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        ?: return@withContext null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
                lm.getCurrentLocation(activeProvider, signal, context.mainExecutor) { loc ->
                    if (cont.isActive) cont.resume(loc?.let { it.latitude to it.longitude })
                }
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    } else null
}

private fun openGoogleMapsDirections(context: Context, lat: Double, lon: Double, label: String) {
    val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
fun ParkingScreen(api: ApiClient, revision: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var categories by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var districts by remember { mutableStateOf<List<String>>(emptyList()) }
    var footprintsGeoJson by remember { mutableStateOf<String?>(null) }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf("list") } // "list" | "map"

    var selectedCategory by remember { mutableStateOf("all") }
    var selectedType by remember { mutableStateOf("all") }
    var selectedDistrict by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var showDistrictMenu by remember { mutableStateOf(false) }

    var userCoords by remember { mutableStateOf(21.0285 to 105.8542) }
    var isGpsLocked by remember { mutableStateOf(false) }

    var selectedParking by remember { mutableStateOf<JSONObject?>(null) }
    var detailData by remember { mutableStateOf<JSONObject?>(null) }
    var detailLoading by remember { mutableStateOf(false) }

    var showRoutePlanner by remember { mutableStateOf(false) }
    var routeOrigin by remember { mutableStateOf<RoutePoint?>(null) }
    var routeDest by remember { mutableStateOf<RoutePoint?>(null) }
    var routeProfile by remember { mutableStateOf("driving") } // "driving" | "foot"
    var roadRoute by remember { mutableStateOf<RoadRouteResult?>(null) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var pickingMapTarget by remember { mutableStateOf<String?>(null) } // "origin" | "destination"
    var pickerDialogTarget by remember { mutableStateOf<String?>(null) } // "origin" | "destination"
    var busStopsCache by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var lastRerouteAt by remember { mutableLongStateOf(0L) }

    LiveLocationTracker(enabled = viewMode == "map") { newLat, newLon ->
        userCoords = newLat to newLon
        isGpsLocked = true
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
                resolveParkingGps(context)?.let {
                    userCoords = it
                    isGpsLocked = true
                }
            }
        }
    }

    LaunchedEffect(revision) {
        loading = true
        error = null
        resolveParkingGps(context)?.let {
            userCoords = it
            isGpsLocked = true
        }
        runCatching {
            val listRes = api.list("/parking")
            val catsRes = runCatching { api.list("/parking/categories") }.getOrDefault(emptyList())
            val distRes = runCatching { api.stringList("/parking/districts") }.getOrDefault(emptyList())
            items = listRes
            categories = catsRes
            districts = distRes
        }.onFailure { e ->
            error = e.message ?: "Không tải được dữ liệu điểm đỗ xe"
        }
        loading = false
    }

    LaunchedEffect(viewMode) {
        if (viewMode == "map" && footprintsGeoJson == null) {
            footprintsGeoJson = runCatching { api.raw("/parking/footprints") }.getOrNull()
        }
    }

    LaunchedEffect(pickerDialogTarget) {
        if (pickerDialogTarget != null && busStopsCache.isEmpty()) {
            busStopsCache = runCatching { api.list("/bus/stops") }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(routeOrigin, routeDest, routeProfile) {
        val from = routeOrigin
        val to = routeDest
        if (from != null && to != null) {
            routeLoading = true
            routeError = null
            runCatching { fetchOsrmRoadRoute(from, to, routeProfile) }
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

    fun startRouteToParking(item: JSONObject) {
        val lat = item.optDouble("latitude", Double.NaN)
        val lon = item.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return
        if (routeOrigin == null) {
            routeOrigin = RoutePoint(
                label = if (isGpsLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
                lat = userCoords.first,
                lon = userCoords.second,
                subtitle = "Điểm xuất phát"
            )
        }
        routeDest = RoutePoint(
            label = item.optString("name", "Điểm đỗ xe"),
            lat = lat,
            lon = lon,
            subtitle = item.optString("address")
        )
        showRoutePlanner = true
        selectedParking = null
        detailData = null
        viewMode = "map"
    }

    val filteredItems = remember(items, selectedCategory, selectedType, selectedDistrict, searchQuery, userCoords) {
        val q = searchQuery.trim().lowercase()
        items.asSequence()
            .filter { item ->
                (selectedCategory == "all" || item.optString("category") == selectedCategory) &&
                    (selectedType == "all" || item.optString("parking_type") == selectedType) &&
                    (selectedDistrict == "all" || item.optString("district") == selectedDistrict) &&
                    (q.isEmpty() ||
                        item.optString("name").lowercase().contains(q) ||
                        item.optString("address").lowercase().contains(q) ||
                        item.optString("district").lowercase().contains(q))
            }
            .map { item ->
                val lat = item.optDouble("latitude", 21.0285)
                val lon = item.optDouble("longitude", 105.8542)
                item to parkingDistanceKm(userCoords.first, userCoords.second, lat, lon)
            }
            .sortedBy { it.second }
            .toList()
    }

    fun openDetail(item: JSONObject) {
        selectedParking = item
        detailData = item
        val id = item.optString("id")
        if (id.isNotBlank()) {
            detailLoading = true
            scope.launch {
                runCatching { api.item("/parking/$id") }.onSuccess { detailData = it }
                detailLoading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OpenCityColors.SurfaceBg)
    ) {
        // Header + GPS + View Toggle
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
                            color = if (isGpsLocked) OpenCityColors.BrandMintLight else OpenCityColors.BrandAzureLight,
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isGpsLocked) Icons.Default.MyLocation else Icons.Default.LocationSearching,
                                    contentDescription = null,
                                    tint = if (isGpsLocked) OpenCityColors.BrandMintDark else OpenCityColors.BrandAzure,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "${filteredItems.size} điểm đỗ xe tại Hà Nội",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = OpenCityColors.TextMain
                            )
                            Text(
                                text = if (isGpsLocked) "Sắp xếp từ vị trí của tôi" else "Mặc định trung tâm Hà Nội",
                                fontSize = 11.5.sp,
                                color = if (isGpsLocked) OpenCityColors.BrandMintDark else OpenCityColors.TextSecondary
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
                Surface(
                    color = Color(0xFFF1F5F9),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                                            "list" -> {
                                                viewMode = "list"
                                                showRoutePlanner = false
                                            }
                                            "map" -> {
                                                viewMode = "map"
                                                showRoutePlanner = false
                                            }
                                            "route" -> {
                                                viewMode = "map"
                                                showRoutePlanner = true
                                                if (routeOrigin == null) {
                                                    routeOrigin = RoutePoint(
                                                        label = if (isGpsLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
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
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else OpenCityColors.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = if (selected) Color.White else OpenCityColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRoutePlanner && pickingMapTarget == null) {
            RoutePlannerCard(
                origin = routeOrigin,
                destination = routeDest,
                profile = routeProfile,
                loading = routeLoading,
                error = routeError,
                onPickOrigin = { pickerDialogTarget = "origin" },
                onPickDestination = { pickerDialogTarget = "destination" },
                onSwap = {
                    val tmp = routeOrigin
                    routeOrigin = routeDest
                    routeDest = tmp
                },
                onProfileChange = { routeProfile = it },
                onClear = {
                    routeDest = null
                    roadRoute = null
                    routeError = null
                    pickingMapTarget = null
                    showRoutePlanner = false
                }
            )
        }

        // Category + Search + Type/District Filters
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
                placeholder = { Text("Tìm tên bãi đỗ, đường, quận...", fontSize = 13.sp) },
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
                val catKeys = listOf("all", "car_parking", "motorcycle_parking", "mixed_parking", "street_parking")
                items(catKeys) { key ->
                    val style = parkingCategoryStyle(key)
                    val count = categories.firstOrNull { it.optString("key") == key }?.optInt("count")
                    val selected = selectedCategory == key
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = key },
                        leadingIcon = {
                            Icon(style.icon, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = {
                            Text(
                                text = if (count != null) "${style.label} ($count)" else style.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = style.bg,
                            selectedLabelColor = style.color,
                            selectedLeadingIconColor = style.color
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
                        label = {
                            Text(
                                text = if (selectedDistrict == "all") "Tất cả quận/huyện" else selectedDistrict,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    DropdownMenu(expanded = showDistrictMenu, onDismissRequest = { showDistrictMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Tất cả quận/huyện") },
                            onClick = {
                                selectedDistrict = "all"
                                showDistrictMenu = false
                            }
                        )
                        districts.forEach { d ->
                            DropdownMenuItem(
                                text = { Text(d) },
                                onClick = {
                                    selectedDistrict = d
                                    showDistrictMenu = false
                                }
                            )
                        }
                    }
                }

                listOf("all", "surface", "underground", "multi-storey", "street_side").forEach { typeKey ->
                    val selected = selectedType == typeKey
                    FilterChip(
                        selected = selected,
                        onClick = { selectedType = typeKey },
                        label = {
                            Text(
                                text = parkingTypeLabel(typeKey),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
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
                    Text("Đang tải dữ liệu điểm đỗ xe...", fontSize = 13.sp, color = OpenCityColors.TextSecondary)
                }
            }
        } else if (error != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                ErrorBanner(error!!)
            }
        } else if (viewMode == "list") {
            if (filteredItems.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Không tìm thấy điểm đỗ xe phù hợp bộ lọc.", color = OpenCityColors.TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.first.optString("id") }) { (item, distKm) ->
                        ParkingListCard(item = item, distKm = distKm, onClick = { openDetail(item) })
                    }
                }
            }
        } else {
            ParkingMapView(
                items = filteredItems.take(250).map { it.first },
                footprintsGeoJson = footprintsGeoJson,
                userCoords = userCoords,
                routeOrigin = routeOrigin,
                routeDest = routeDest,
                roadRoute = roadRoute,
                pickingMapTarget = pickingMapTarget,
                onMapPick = { latLng ->
                    val target = pickingMapTarget ?: return@ParkingMapView
                    val picked = RoutePoint(
                        label = if (target == "origin") "Điểm đầu đã chọn trên bản đồ" else "Điểm đến đã chọn trên bản đồ",
                        lat = latLng.latitude,
                        lon = latLng.longitude,
                        subtitle = "${String.format("%.4f", latLng.latitude)}, ${String.format("%.4f", latLng.longitude)}"
                    )
                    if (target == "origin") routeOrigin = picked else routeDest = picked
                    pickingMapTarget = null
                },
                onRouteTo = { startRouteToParking(it) },
                onSelect = { openDetail(it) },
                onCancelPicking = { pickingMapTarget = null }
            )
        }
    }

    if (pickerDialogTarget != null) {
        val target = pickerDialogTarget!!
        RoutePointPickerDialog(
            target = target,
            parkingItems = items,
            busStops = busStopsCache,
            userCoords = userCoords,
            isGpsLocked = isGpsLocked,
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

    if (selectedParking != null) {
        val current = detailData ?: selectedParking!!
        ParkingDetailDialog(
            item = current,
            loading = detailLoading,
            distKm = parkingDistanceKm(
                userCoords.first,
                userCoords.second,
                current.optDouble("latitude", 21.0285),
                current.optDouble("longitude", 105.8542)
            ),
            onInAppRoute = { startRouteToParking(current) },
            onDirections = {
                openGoogleMapsDirections(
                    context = context,
                    lat = current.optDouble("latitude", 21.0285),
                    lon = current.optDouble("longitude", 105.8542),
                    label = current.optString("name", "Điểm đỗ xe")
                )
            },
            onDismiss = {
                selectedParking = null
                detailData = null
            }
        )
    }
}

@Composable
private fun ParkingListCard(item: JSONObject, distKm: Double, onClick: () -> Unit) {
    val style = parkingCategoryStyle(item.optString("category"))
    val district = item.optString("district")
    val address = item.optString("address")
    val parkingType = parkingTypeLabel(item.optString("parking_type"))
    val fee = item.optString("fee", "Có phí")
    val capacity = if (!item.isNull("capacity")) item.optInt("capacity", 0).takeIf { it > 0 } else null

    Surface(
        color = OpenCityColors.CardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OpenCityColors.BorderColor),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = style.bg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(24.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.optString("name", "Điểm đỗ xe"),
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
                    Text(
                        text = address,
                        fontSize = 12.sp,
                        color = OpenCityColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Cách ${formatParkingDistance(distKm)}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.BrandMintDark
                    )
                    Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                    Text(parkingType, fontSize = 11.5.sp, color = OpenCityColors.TextSecondary)
                    if (fee.isNotBlank()) {
                        Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                        Text(
                            text = fee,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (fee == "Miễn phí") OpenCityColors.BrandMintDark else style.color
                        )
                    }
                    if (capacity != null) {
                        Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                        Text("$capacity chỗ", fontSize = 11.5.sp, color = OpenCityColors.TextSecondary)
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = OpenCityColors.TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ParkingMapView(
    items: List<JSONObject>,
    footprintsGeoJson: String?,
    userCoords: Pair<Double, Double>,
    routeOrigin: RoutePoint?,
    routeDest: RoutePoint?,
    roadRoute: RoadRouteResult?,
    pickingMapTarget: String?,
    onMapPick: (LatLng) -> Unit,
    onRouteTo: (JSONObject) -> Unit,
    onSelect: (JSONObject) -> Unit,
    onCancelPicking: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var userMarkerRef by remember { mutableStateOf<org.maplibre.android.annotations.Marker?>(null) }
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
                        .zoom(14.0)
                        .tilt(36.0)
                        .bearing(-12.0)
                        .build()

                    val fpData = footprintsGeoJson ?: "{\"type\":\"FeatureCollection\",\"features\":[]}"
                    style.addSource(GeoJsonSource("parking-footprints", fpData))
                    style.addLayer(
                        FillLayer("parking-footprints-fill", "parking-footprints").apply {
                            minZoom = 11.5f
                            setProperties(
                                PropertyFactory.fillColor(
                                    Expression.match(
                                        Expression.get("amenity"),
                                        Expression.color(android.graphics.Color.parseColor("#3b82f6")),
                                        Expression.stop("motorcycle_parking", Expression.color(android.graphics.Color.parseColor("#10b981")))
                                    )
                                ),
                                PropertyFactory.fillOpacity(
                                    Expression.interpolate(
                                        Expression.linear(),
                                        Expression.zoom(),
                                        Expression.stop(11.5, 0.25f),
                                        Expression.stop(15.5, 0.45f),
                                        Expression.stop(18, 0.65f)
                                    )
                                )
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("parking-footprints-line", "parking-footprints").apply {
                            minZoom = 11.5f
                            setProperties(
                                PropertyFactory.lineColor(
                                    Expression.match(
                                        Expression.get("amenity"),
                                        Expression.color(android.graphics.Color.parseColor("#1d4ed8")),
                                        Expression.stop("motorcycle_parking", Expression.color(android.graphics.Color.parseColor("#059669")))
                                    )
                                ),
                                PropertyFactory.lineWidth(
                                    Expression.interpolate(
                                        Expression.linear(),
                                        Expression.zoom(),
                                        Expression.stop(11.5, 1.4f),
                                        Expression.stop(16, 2.5f),
                                        Expression.stop(18, 3.8f)
                                    )
                                ),
                                PropertyFactory.lineDasharray(arrayOf(2f, 1f))
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("selected-footprint-outline", "parking-footprints").apply {
                            minZoom = 11.5f
                            setFilter(Expression.eq(Expression.get("id"), Expression.literal("")))
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.parseColor("#f59e0b")),
                                PropertyFactory.lineWidth(4.5f)
                            )
                        }
                    )

                    val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
                    style.addSource(GeoJsonSource("parking-route-source", roadRoute?.geometryGeoJson ?: emptyFc))
                    style.addLayer(
                        LineLayer("parking-route-casing", "parking-route-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.WHITE),
                                PropertyFactory.lineWidth(8f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("parking-route-line", "parking-route-source").apply {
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
                                    Expression.interpolate(
                                        Expression.linear(),
                                        Expression.zoom(),
                                        Expression.stop(12, Expression.literal(0)),
                                        Expression.stop(13.5, heightExpr)
                                    )
                                ),
                                PropertyFactory.fillExtrusionBase(
                                    Expression.interpolate(
                                        Expression.linear(),
                                        Expression.zoom(),
                                        Expression.stop(12, Expression.literal(0)),
                                        Expression.stop(13.5, baseExpr)
                                    )
                                ),
                                PropertyFactory.fillExtrusionOpacity(0.86f)
                            )
                        }
                        if (firstLabelId != null) style.addLayerBelow(buildingsLayer, firstLabelId)
                        else style.addLayer(buildingsLayer)
                    }
                }
            }
        }
    }

    LaunchedEffect(footprintsGeoJson, mapLibreMap) {
        val data = footprintsGeoJson ?: return@LaunchedEffect
        mapLibreMap?.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("parking-footprints")?.setGeoJson(data)
        }
    }

    LaunchedEffect(roadRoute, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
        map.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("parking-route-source")
                ?.setGeoJson(roadRoute?.geometryGeoJson ?: emptyFc)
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
        val userIcon = iconFactory.fromBitmap(createParkingUserMarker(context))
        userMarkerRef = map.addMarker(
            MarkerOptions()
                .position(LatLng(userCoords.first, userCoords.second))
                .title("Vị trí của tôi")
                .icon(userIcon)
        )

        routeOrigin?.let { orig ->
            val isSameAsUser = abs(orig.lat - userCoords.first) <= 0.0002 &&
                abs(orig.lon - userCoords.second) <= 0.0002
            if (!isSameAsUser) {
                map.addMarker(
                    MarkerOptions()
                        .position(LatLng(orig.lat, orig.lon))
                        .title("Điểm đầu: ${orig.label}")
                        .icon(iconFactory.fromBitmap(createRouteEndpointBitmap(context, "A", "#16A34A")))
                )
            }
        }
        routeDest?.let { dest ->
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(dest.lat, dest.lon))
                    .title("Điểm cuối: ${dest.label}")
                    .icon(iconFactory.fromBitmap(createRouteEndpointBitmap(context, "B", "#DC2626")))
            )
        }

        val itemByMarkerPos = mutableListOf<Pair<LatLng, JSONObject>>()
        items.forEach { item ->
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return@forEach
            val style = parkingCategoryStyle(item.optString("category"))
            val icon = iconFactory.fromBitmap(createParkingPinBitmap(context, style.hex))
            val pos = LatLng(lat, lon)
            map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(item.optString("name"))
                    .icon(icon)
            )
            itemByMarkerPos.add(pos to item)
        }

        map.setOnMarkerClickListener { marker ->
            if (marker.title == "Vị trí của bạn") return@setOnMarkerClickListener true
            val found = itemByMarkerPos.firstOrNull { (pos, _) ->
                abs(pos.latitude - marker.position.latitude) < 0.0001 &&
                    abs(pos.longitude - marker.position.longitude) < 0.0001
            }?.second
            if (found != null) {
                focusedItem = found
                map.getStyle { st ->
                    (st.getLayer("selected-footprint-outline") as? LineLayer)
                        ?.setFilter(Expression.eq(Expression.get("id"), Expression.literal(found.optString("id"))))
                }
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.position, 15.6))
            }
            true
        }

        map.addOnMapClickListener { latLng ->
            if (latestPickingTarget != null) {
                latestOnMapPick(latLng)
                return@addOnMapClickListener true
            }
            val point = map.projection.toScreenLocation(latLng)
            val features = map.queryRenderedFeatures(point, "parking-footprints-fill")
            if (features.isNotEmpty()) {
                val fpId = features[0].getStringProperty("id").orEmpty()
                val found = items.firstOrNull { it.optString("id") == fpId }
                if (found != null) {
                    focusedItem = found
                    map.getStyle { st ->
                        (st.getLayer("selected-footprint-outline") as? LineLayer)
                            ?.setFilter(Expression.eq(Expression.get("id"), Expression.literal(fpId)))
                    }
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15.6))
                    return@addOnMapClickListener true
                }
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

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.95f),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomIn(), 250) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Phóng to", tint = OpenCityColors.TextMain)
                    }
                    HorizontalDivider(modifier = Modifier.width(24.dp), color = OpenCityColors.BorderColor)
                    IconButton(
                        onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomOut(), 250) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Thu nhỏ", tint = OpenCityColors.TextMain)
                    }
                }
            }

            Surface(
                color = Color.White.copy(alpha = 0.95f),
                shape = CircleShape,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor)
            ) {
                IconButton(
                    onClick = {
                        mapLibreMap?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(userCoords.first, userCoords.second))
                                    .zoom(14.5)
                                    .tilt(38.0)
                                    .build()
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

        roadRoute?.takeIf { focusedItem == null }?.let { route ->
            val kmText = formatParkingDistance(route.distanceMeters / 1000.0)
            val minText = max(1, (route.durationSeconds / 60.0).roundToInt())
            Surface(
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$kmText • ~$minText phút",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = OpenCityColors.BrandAzure
                            )
                            Text(
                                text = "${routeOrigin?.label ?: "Điểm đầu"} → ${routeDest?.label ?: "Điểm đến"}",
                                fontSize = 12.sp,
                                color = OpenCityColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { showSteps = !showSteps },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (showSteps) "Ẩn chặng" else "Chi tiết (${route.steps.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            if (routeDest != null) {
                                IconButton(
                                    onClick = {
                                        openGoogleMapsDirections(context, routeDest.lat, routeDest.lon, routeDest.label)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = "Mở Google Maps", tint = OpenCityColors.BrandAzure, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (showSteps && route.steps.isNotEmpty()) {
                        HorizontalDivider(color = OpenCityColors.BorderColor)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            route.steps.forEachIndexed { idx, step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${step.instruction}",
                                        fontSize = 12.sp,
                                        color = OpenCityColors.TextMain,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (step.distanceMeters >= 5) {
                                        Text(
                                            text = formatParkingDistance(step.distanceMeters / 1000.0),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = OpenCityColors.TextSecondary,
                                            modifier = Modifier.padding(start = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        focusedItem?.let { item ->
            val distKm = parkingDistanceKm(
                userCoords.first,
                userCoords.second,
                item.optDouble("latitude", 21.0285),
                item.optDouble("longitude", 105.8542)
            )
            Surface(
                color = OpenCityColors.CardBg,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParkingListCard(item = item, distKm = distKm, onClick = { onSelect(item) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { focusedItem = null },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Đóng")
                        }
                        OutlinedButton(
                            onClick = { onSelect(item) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Chi tiết")
                        }
                        Button(
                            onClick = {
                                focusedItem = null
                                onRouteTo(item)
                            },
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
private fun ParkingDetailDialog(
    item: JSONObject,
    loading: Boolean,
    distKm: Double,
    onInAppRoute: () -> Unit,
    onDirections: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = parkingCategoryStyle(item.optString("category"))
    val capacity = if (!item.isNull("capacity")) item.optInt("capacity", 0).takeIf { it > 0 } else null
    val feeDetails = item.optString("fee_details").takeIf { it.isNotBlank() && it != "null" }
    val operator = item.optString("operator").takeIf { it.isNotBlank() && it != "null" }
    val contact = item.optString("contact").takeIf { it.isNotBlank() && it != "null" }
    val description = item.optString("description").takeIf { it.isNotBlank() && it != "null" }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = OpenCityColors.CardBg,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = style.bg, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.optString("name", "Điểm đỗ xe"),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = OpenCityColors.TextMain
                        )
                        Text(
                            text = "${style.label} • ${item.optString("district")}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = style.color
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng")
                    }
                }

                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = OpenCityColors.BrandAzure)
                }

                InfoLine("Khoảng cách", "Cách ${formatParkingDistance(distKm)}")
                InfoLine("Địa chỉ", item.optString("address", "—"))
                InfoLine("Hình thức", parkingTypeLabel(item.optString("parking_type")))
                InfoLine("Phí gửi xe", feeDetails ?: item.optString("fee", "—"))
                if (capacity != null) InfoLine("Sức chứa", "$capacity chỗ")
                InfoLine("Giờ mở cửa", item.optString("opening_hours", "24/7"))
                InfoLine("Phạm vi", item.optString("access", "Công cộng"))
                InfoLine("Trông giữ", if (item.optBoolean("supervised", true)) "Có bảo vệ" else "Tự quản")
                if (operator != null) InfoLine("Đơn vị vận hành", operator)
                if (contact != null) InfoLine("Liên hệ", contact)

                if (description != null) {
                    Surface(color = OpenCityColors.SurfaceBg, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            text = description,
                            fontSize = 12.5.sp,
                            color = OpenCityColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDirections,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Google Maps", fontSize = 12.5.sp)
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

@Composable
private fun RoutePlannerCard(
    origin: RoutePoint?,
    destination: RoutePoint?,
    profile: String,
    loading: Boolean,
    error: String?,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onSwap: () -> Unit,
    onProfileChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Surface(
        color = OpenCityColors.CardBg,
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onPickOrigin)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(color = Color(0xFF16A34A), shape = CircleShape, modifier = Modifier.size(18.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("A", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Text(
                                text = origin?.label ?: "Chọn điểm đầu",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OpenCityColors.TextMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onPickDestination)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(color = Color(0xFFDC2626), shape = CircleShape, modifier = Modifier.size(18.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("B", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Text(
                                text = destination?.label ?: "Chọn bãi đỗ / điểm đến...",
                                fontSize = 12.5.sp,
                                fontWeight = if (destination != null) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (destination != null) OpenCityColors.TextMain else OpenCityColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onSwap, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.SwapVert, contentDescription = "Đảo điểm", tint = OpenCityColors.BrandAzure)
                    }
                    IconButton(onClick = onClear, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng lộ trình", tint = OpenCityColors.TextMuted)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple("driving", "Ô tô / Xe máy", Icons.Default.DirectionsCar),
                    Triple("foot", "Đi bộ", Icons.Default.DirectionsWalk)
                ).forEach { (key, label, icon) ->
                    val selected = profile == key
                    FilterChip(
                        selected = selected,
                        onClick = { onProfileChange(key) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text(label, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
                    )
                }
                if (loading) {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = OpenCityColors.BrandAzure)
                }
            }

            error?.let {
                Text(it, fontSize = 11.5.sp, color = Color(0xFFDC2626))
            }
        }
    }
}

@Composable
private fun RoutePointPickerDialog(
    target: String,
    parkingItems: List<JSONObject>,
    busStops: List<JSONObject>,
    userCoords: Pair<Double, Double>,
    isGpsLocked: Boolean,
    onSelectPoint: (RoutePoint) -> Unit,
    onPickOnMap: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val candidates = remember(query, parkingItems, busStops) {
        val q = query.trim().lowercase()
        val pMatches = parkingItems.asSequence()
            .filter {
                q.isEmpty() ||
                    it.optString("name").lowercase().contains(q) ||
                    it.optString("address").lowercase().contains(q) ||
                    it.optString("district").lowercase().contains(q)
            }
            .take(30)
            .map {
                RoutePoint(
                    label = it.optString("name", "Điểm đỗ xe"),
                    lat = it.optDouble("latitude", 21.0285),
                    lon = it.optDouble("longitude", 105.8542),
                    subtitle = "Bãi đỗ xe • ${it.optString("district")}"
                )
            }
            .toList()
        val bMatches = if (q.isNotEmpty()) {
            busStops.asSequence()
                .filter {
                    it.optString("name").lowercase().contains(q) ||
                        it.optString("address").lowercase().contains(q)
                }
                .take(15)
                .map {
                    RoutePoint(
                        label = it.optString("name", "Điểm dừng"),
                        lat = it.optDouble("latitude", 21.0285),
                        lon = it.optDouble("longitude", 105.8542),
                        subtitle = "Điểm dừng buýt"
                    )
                }
                .toList()
        } else emptyList()
        pMatches + bMatches
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = OpenCityColors.CardBg,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (target == "origin") "Chọn điểm đầu (A)" else "Chọn điểm đến (B)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextMain
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            onSelectPoint(
                                RoutePoint(
                                    label = if (isGpsLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
                                    lat = userCoords.first,
                                    lon = userCoords.second,
                                    subtitle = "Vị trí hiện tại"
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vị trí của tôi", fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = onPickOnMap,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Chạm bản đồ", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Tìm bãi đỗ xe, phố, quận, điểm buýt...", fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(candidates) { pt ->
                        Surface(
                            color = Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPoint(pt) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(pt.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OpenCityColors.TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (pt.subtitle.isNotBlank()) {
                                    Text(pt.subtitle, fontSize = 11.sp, color = OpenCityColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun createRouteEndpointBitmap(context: Context, letter: String, hexColor: String): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (36 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f

    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(hexColor)
    })
    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = android.graphics.Color.WHITE
    })
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 15f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val yPos = radius - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(letter, radius, yPos, textPaint)
    return bitmap
}

private fun createParkingPinBitmap(context: Context, hexColor: String): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (32 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor(hexColor)
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = android.graphics.Color.WHITE
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 13f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    canvas.drawCircle(radius, radius, radius - 2f * density, bgPaint)
    canvas.drawCircle(radius, radius, radius - 2f * density, borderPaint)
    val yPos = radius - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText("P", radius, yPos, textPaint)
    return bitmap
}

private fun createParkingUserMarker(context: Context): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (26 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    })
    canvas.drawCircle(radius, radius, radius - 5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#2563EB")
    })
    return bitmap
}
