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
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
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
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.net.URLEncoder
import kotlin.math.*

private val GreenEmerald = Color(0xFF059669)
private val GreenEmeraldBg = Color(0xFFECFDF5)
private val GreenMint = Color(0xFF10B981)

internal data class AqiStationSample(
    val code: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val aqi: Int
)

internal data class EvaluatedGreenRoute(
    val id: String,
    val title: String,
    val coords: List<LatLng>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val avgAqi: Double,
    val maxAqi: Int,
    val exposureScore: Double,
    val steps: List<FacilityRouteStep>,
    val segmentedGeoJson: String,
    val lineGeoJson: String
)

internal data class GreenRouteComparison(
    val greenRoute: EvaluatedRouteHolder,
    val fastestRoute: EvaluatedRouteHolder,
    val isSameRoute: Boolean,
    val aqiReductionPct: Int,
    val extraDistanceMeters: Double,
    val extraDurationSeconds: Double
)

internal typealias EvaluatedRouteHolder = EvaluatedGreenRoute

private fun greenAqiColorHex(aqi: Double): String = when {
    aqi <= 50.0 -> "#10B981"
    aqi <= 100.0 -> "#F59E0B"
    aqi <= 150.0 -> "#F97316"
    aqi <= 200.0 -> "#EF4444"
    else -> "#8B5CF6"
}

internal fun greenAqiColor(aqi: Double): Color = when {
    aqi <= 50.0 -> Color(0xFF10B981)
    aqi <= 100.0 -> Color(0xFFF59E0B)
    aqi <= 150.0 -> Color(0xFFF97316)
    aqi <= 200.0 -> Color(0xFFEF4444)
    else -> Color(0xFF8B5CF6)
}

internal fun greenAqiLabel(aqi: Double): String = when {
    aqi <= 50.0 -> "Tốt"
    aqi <= 100.0 -> "Trung bình"
    aqi <= 150.0 -> "Kém"
    aqi <= 200.0 -> "Xấu"
    else -> "Rất xấu"
}

private fun estimateAqiAt(lat: Double, lon: Double, stations: List<AqiStationSample>): Double {
    if (stations.isEmpty()) return 65.0
    var weightSum = 0.0
    var weightedAqi = 0.0
    var nearCount = 0
    for (st in stations) {
        val dKm = facilityDistanceKm(lat, lon, st.lat, st.lon)
        if (dKm <= 25.0) {
            val w = 1.0 / (dKm * dKm + 0.16)
            weightSum += w
            weightedAqi += w * st.aqi
            nearCount++
        }
    }
    if (nearCount > 0 && weightSum > 0.0) {
        return weightedAqi / weightSum
    }
    val nearest = stations.sortedBy { facilityDistanceKm(lat, lon, it.lat, it.lon) }.take(3)
    var fbWeight = 0.0
    var fbVal = 0.0
    for (st in nearest) {
        val dKm = facilityDistanceKm(lat, lon, st.lat, st.lon)
        val w = 1.0 / (dKm * dKm + 0.25)
        fbWeight += w
        fbVal += w * st.aqi
    }
    return if (fbWeight > 0.0) fbVal / fbWeight else 65.0
}

private fun buildGreenAqiZonesGeoJson(stations: List<AqiStationSample>): String {
    val features = JSONArray()
    val radiusKm = 1.6
    val steps = 24
    for (st in stations) {
        val coords = JSONArray()
        val latRad = Math.toRadians(st.lat)
        val dLat = (radiusKm / 6371.0) * (180.0 / PI)
        val dLon = dLat / cos(latRad).coerceAtLeast(0.1)
        for (i in 0..steps) {
            val angle = 2.0 * PI * i / steps
            coords.put(JSONArray().put(st.lon + dLon * cos(angle)).put(st.lat + dLat * sin(angle)))
        }
        val ring = JSONArray().put(coords)
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().apply {
                    put("color", greenAqiColorHex(st.aqi.toDouble()))
                    put("aqi", st.aqi)
                })
                put("geometry", JSONObject().apply {
                    put("type", "Polygon")
                    put("coordinates", ring)
                })
            }
        )
    }
    return JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", features)
    }.toString()
}

private fun buildLineGeoJson(coords: List<LatLng>): String {
    val arr = JSONArray()
    for (pt in coords) {
        arr.put(JSONArray().put(pt.longitude).put(pt.latitude))
    }
    return JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", JSONArray().put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject())
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", arr)
                })
            }
        ))
    }.toString()
}

private fun evaluateCandidateRoute(
    id: String,
    title: String,
    routeJson: JSONObject,
    stations: List<AqiStationSample>
): EvaluatedGreenRoute? {
    val geometry = routeJson.optJSONObject("geometry") ?: return null
    val rawCoords = geometry.optJSONArray("coordinates") ?: return null
    if (rawCoords.length() < 2) return null

    val coords = ArrayList<LatLng>(rawCoords.length())
    for (i in 0 until rawCoords.length()) {
        val pt = rawCoords.optJSONArray(i) ?: continue
        coords.add(LatLng(pt.optDouble(1), pt.optDouble(0)))
    }
    if (coords.size < 2) return null

    var totalWeightedAqi = 0.0
    var totalMeasuredKm = 0.0
    var maxAqi = 0

    // Sample points along polyline and build AQI-colored LineString segments
    val segFeatures = JSONArray()
    var activeBucketColor: String? = null
    var activeSegmentCoords = mutableListOf<LatLng>()

    fun flushSegment(colorHex: String, pts: List<LatLng>) {
        if (pts.size < 2) return
        val arr = JSONArray()
        for (p in pts) arr.put(JSONArray().put(p.longitude).put(p.latitude))
        segFeatures.put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().apply { put("color", colorHex) })
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", arr)
                })
            }
        )
    }

    for (i in 0 until coords.size - 1) {
        val a = coords[i]
        val b = coords[i + 1]
        val segKm = facilityDistanceKm(a.latitude, a.longitude, b.latitude, b.longitude).coerceAtLeast(0.005)
        val midLat = (a.latitude + b.latitude) / 2.0
        val midLon = (a.longitude + b.longitude) / 2.0
        val estAqi = estimateAqiAt(midLat, midLon, stations)
        val rounded = estAqi.roundToInt()
        if (rounded > maxAqi) maxAqi = rounded
        totalWeightedAqi += estAqi * segKm
        totalMeasuredKm += segKm

        val colorHex = greenAqiColorHex(estAqi)
        if (activeBucketColor == null) {
            activeBucketColor = colorHex
            activeSegmentCoords.add(a)
            activeSegmentCoords.add(b)
        } else if (activeBucketColor == colorHex) {
            activeSegmentCoords.add(b)
        } else {
            flushSegment(activeBucketColor, activeSegmentCoords)
            activeBucketColor = colorHex
            activeSegmentCoords = mutableListOf(a, b)
        }
    }
    activeBucketColor?.let { flushSegment(it, activeSegmentCoords) }

    val segmentedGeoJson = JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", segFeatures)
    }.toString()

    val steps = buildList {
        val legs = routeJson.optJSONArray("legs")
        if (legs != null) {
            for (l in 0 until legs.length()) {
                val rawSteps = legs.getJSONObject(l).optJSONArray("steps") ?: continue
                for (i in 0 until rawSteps.length()) {
                    val s = rawSteps.getJSONObject(i)
                    val maneuver = s.optJSONObject("maneuver")
                    add(
                        FacilityRouteStep(
                            instruction = translateFacilityManeuver(
                                maneuver?.optString("type").orEmpty(),
                                maneuver?.optString("modifier").orEmpty(),
                                s.optString("name")
                            ),
                            distanceMeters = s.optDouble("distance", 0.0)
                        )
                    )
                }
            }
        }
    }

    val distMeters = routeJson.optDouble("distance", totalMeasuredKm * 1000.0)
    val durationSec = routeJson.optDouble("duration", 0.0)
    val avgAqi = if (totalMeasuredKm > 0.0) totalWeightedAqi / totalMeasuredKm else 65.0
    val exposureScore = (distMeters / 1000.0) * avgAqi

    return EvaluatedGreenRoute(
        id = id,
        title = title,
        coords = coords,
        distanceMeters = distMeters,
        durationSeconds = durationSec,
        avgAqi = avgAqi,
        maxAqi = maxAqi,
        exposureScore = exposureScore,
        steps = steps,
        segmentedGeoJson = segmentedGeoJson,
        lineGeoJson = buildLineGeoJson(coords)
    )
}

private suspend fun fetchOsrmRoutes(
    waypoints: List<Pair<Double, Double>>,
    profile: String,
    alternatives: Boolean
): List<JSONObject> = withContext(Dispatchers.IO) {
    val coordsPart = waypoints.joinToString(";") { "${it.second},${it.first}" }
    val altFlag = if (alternatives) "true" else "false"
    val urls = if (profile == "foot") {
        listOf(
            "https://routing.openstreetmap.de/routed-foot/route/v1/foot/$coordsPart?overview=full&geometries=geojson&steps=true&alternatives=$altFlag",
            "https://router.project-osrm.org/route/v1/foot/$coordsPart?overview=full&geometries=geojson&steps=true&alternatives=$altFlag"
        )
    } else {
        listOf(
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coordsPart?overview=full&geometries=geojson&steps=true&alternatives=$altFlag",
            "https://router.project-osrm.org/route/v1/driving/$coordsPart?overview=full&geometries=geojson&steps=true&alternatives=$altFlag"
        )
    }
    for (urlStr in urls) {
        try {
            val req = Request.Builder().url(urlStr).header("User-Agent", "OpenCity-Android/1.0").build()
            facilityRoutingClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string()
                    if (!text.isNullOrBlank()) {
                        val root = JSONObject(text)
                        if (root.optString("code") == "Ok") {
                            val arr = root.optJSONArray("routes")
                            if (arr != null && arr.length() > 0) {
                                return@withContext List(arr.length()) { idx -> arr.getJSONObject(idx) }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
    emptyList()
}

internal suspend fun computeGreenRouteComparison(
    from: FacilityRoutePoint,
    to: FacilityRoutePoint,
    profile: String,
    stations: List<AqiStationSample>
): GreenRouteComparison = withContext(Dispatchers.IO) {
    val baseRoutesJson = fetchOsrmRoutes(
        waypoints = listOf(from.lat to from.lon, to.lat to to.lon),
        profile = profile,
        alternatives = true
    )
    if (baseRoutesJson.isEmpty()) {
        throw IllegalStateException("Không kết nối được máy chủ tìm đường OSRM")
    }

    val candidates = mutableListOf<EvaluatedGreenRoute>()
    baseRoutesJson.forEachIndexed { idx, rJson ->
        evaluateCandidateRoute(
            id = "base-$idx",
            title = if (idx == 0) "Tuyến ngắn nhất" else "Tuyến thay thế $idx",
            routeJson = rJson,
            stations = stations
        )?.let { candidates.add(it) }
    }

    if (candidates.isEmpty()) {
        throw IllegalStateException("Không có dữ liệu tuyến đường hợp lệ")
    }

    val fastest = candidates.minBy { it.durationSeconds }

    // Generate clean-air detour waypoints perpendicular to the route if AQI is moderate/high
    if (stations.isNotEmpty() && fastest.avgAqi > 45.0) {
        val directKm = facilityDistanceKm(from.lat, from.lon, to.lat, to.lon)
        if (directKm >= 0.5) {
            val midLat = (from.lat + to.lat) / 2.0
            val midLon = (from.lon + to.lon) / 2.0
            val dLat = to.lat - from.lat
            val dLon = to.lon - from.lon
            val norm = hypot(dLat, dLon).coerceAtLeast(1e-6)
            val offsetKm = (directKm * 0.28).coerceIn(0.65, 3.0)
            val offsetDeg = offsetKm / 111.0
            val perpLat = (-dLon / norm) * offsetDeg
            val perpLon = (dLat / norm) * offsetDeg

            val leftWp = (midLat + perpLat) to (midLon + perpLon)
            val rightWp = (midLat - perpLat) to (midLon - perpLon)
            val leftAqi = estimateAqiAt(leftWp.first, leftWp.second, stations)
            val rightAqi = estimateAqiAt(rightWp.first, rightWp.second, stations)
            val cleanerWp = if (leftAqi <= rightAqi) leftWp else rightWp

            val detourRoutes = fetchOsrmRoutes(
                waypoints = listOf(from.lat to from.lon, cleanerWp, to.lat to to.lon),
                profile = profile,
                alternatives = false
            )
            detourRoutes.firstOrNull()?.let { dJson ->
                evaluateCandidateRoute(
                    id = "detour-clean",
                    title = "Lộ trình vòng tránh ô nhiễm",
                    routeJson = dJson,
                    stations = stations
                )?.let { evaluated ->
                    if (evaluated.distanceMeters <= fastest.distanceMeters * 1.85) {
                        candidates.add(evaluated)
                    }
                }
            }

            // Also test routing via the cleanest nearby station if it does not overshoot excessively
            val cleanStation = stations
                .filter { st ->
                    val viaKm = facilityDistanceKm(from.lat, from.lon, st.lat, st.lon) +
                        facilityDistanceKm(st.lat, st.lon, to.lat, to.lon)
                    viaKm <= directKm * 1.55
                }
                .minByOrNull { it.aqi }
            if (cleanStation != null) {
                val stationRoutes = fetchOsrmRoutes(
                    waypoints = listOf(from.lat to from.lon, cleanStation.lat to cleanStation.lon, to.lat to to.lon),
                    profile = profile,
                    alternatives = false
                )
                stationRoutes.firstOrNull()?.let { sJson ->
                    evaluateCandidateRoute(
                        id = "detour-station",
                        title = "Qua vùng sạch ${cleanStation.name}",
                        routeJson = sJson,
                        stations = stations
                    )?.let { evaluated ->
                        if (evaluated.distanceMeters <= fastest.distanceMeters * 1.85) {
                            candidates.add(evaluated)
                        }
                    }
                }
            }
        }
    }

    val practical = candidates.filter { it.distanceMeters <= fastest.distanceMeters * 1.85 }
    val green = practical.minWithOrNull(
        compareBy<EvaluatedGreenRoute> { (it.avgAqi * 10).roundToInt() / 10.0 }
            .thenBy { it.exposureScore }
            .thenBy { it.distanceMeters }
    ) ?: fastest

    val isSame = green.id == fastest.id ||
        (abs(green.distanceMeters - fastest.distanceMeters) < 40.0 && abs(green.avgAqi - fastest.avgAqi) < 0.8)

    val reductionPct = if (fastest.avgAqi > 0.0 && green.avgAqi < fastest.avgAqi) {
        (((fastest.avgAqi - green.avgAqi) / fastest.avgAqi) * 100.0).roundToInt().coerceIn(1, 95)
    } else {
        0
    }

    GreenRouteComparison(
        greenRoute = green,
        fastestRoute = fastest,
        isSameRoute = isSame,
        aqiReductionPct = reductionPct,
        extraDistanceMeters = (green.distanceMeters - fastest.distanceMeters).coerceAtLeast(0.0),
        extraDurationSeconds = (green.durationSeconds - fastest.durationSeconds).coerceAtLeast(0.0)
    )
}

private val nominatimClient = OkHttpClient.Builder()
    .connectTimeout(3, TimeUnit.SECONDS)
    .readTimeout(4, TimeUnit.SECONDS)
    .callTimeout(5, TimeUnit.SECONDS)
    .build()

private val nominatimCache = ConcurrentHashMap<String, List<FacilityRoutePoint>>()

internal suspend fun searchNominatimPlaces(query: String): List<FacilityRoutePoint> = withContext(Dispatchers.IO) {
    val trimmed = query.trim().lowercase()
    if (trimmed.length < 2) return@withContext emptyList()
    nominatimCache[trimmed]?.let { return@withContext it }

    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    val url = "https://nominatim.openstreetmap.org/search?format=json&limit=5&countrycodes=vn&q=$encoded"
    val req = Request.Builder().url(url).header("User-Agent", "OpenCity-Android/1.0").build()
    val call = nominatimClient.newCall(req)
    try {
        val body = suspendCancellableCoroutine<String?> { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val text = if (resp.isSuccessful) resp.body?.string() else null
                        if (cont.isActive) cont.resume(text)
                    }
                }
            })
        } ?: return@withContext emptyList()

        val arr = JSONArray(body)
        val result = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val display = obj.optString("display_name")
                val shortTitle = display.substringBefore(",").ifBlank { display }
                add(FacilityRoutePoint(shortTitle, lat, lon, display))
            }
        }
        if (result.isNotEmpty()) nominatimCache[trimmed] = result
        result
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun formatDurationMin(seconds: Double): String {
    val mins = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    return if (mins >= 60) "${mins / 60} giờ ${mins % 60} phút" else "$mins phút"
}

@Composable
fun GreenRouteScreen(
    api: ApiClient,
    revision: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stations by remember { mutableStateOf<List<AqiStationSample>>(emptyList()) }
    var userCoords by remember { mutableStateOf(21.0285 to 105.8542) }
    var hasRealGps by remember { mutableStateOf(false) }
    var originPoint by remember {
        mutableStateOf(FacilityRoutePoint("Trung tâm Hà Nội", 21.0285, 105.8542, "Mặc định khi chưa có GPS"))
    }
    var destPoint by remember { mutableStateOf<FacilityRoutePoint?>(null) }
    var profile by remember { mutableStateOf("foot") } // "foot" | "driving"

    var pickingTarget by remember { mutableStateOf<String?>(null) } // "origin" | "dest" | null
    var showPickerFor by remember { mutableStateOf<String?>(null) } // "origin" | "dest" | null
    var panelExpanded by remember { mutableStateOf(true) }
    var showSteps by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    var rerouting by remember { mutableStateOf(false) }
    var rerouteNotice by remember { mutableStateOf<String?>(null) }
    var lastRerouteAt by remember { mutableLongStateOf(0L) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var comparison by remember { mutableStateOf<GreenRouteComparison?>(null) }
    var selectedMode by remember { mutableStateOf("green") } // "green" | "fastest"

    LiveLocationTracker(enabled = true) { newLat, newLon ->
        userCoords = newLat to newLon
        hasRealGps = true
        val comp = comparison
        val dest = destPoint
        if (originPoint.label == "Vị trí của bạn" || originPoint.label == "Trung tâm Hà Nội") {
            originPoint = FacilityRoutePoint("Vị trí của bạn", newLat, newLon, "Vị trí của bạn")
        }
        if (comp != null && dest != null && originPoint.label == "Vị trí của bạn" && !loading && !rerouting) {
            val activeRoute = if (selectedMode == "green") comp.greenRoute else comp.fastestRoute
            val offRouteMeters = distanceToRouteMeters(newLat, newLon, activeRoute.coords)
            val now = System.currentTimeMillis()
            if (offRouteMeters > 55.0 && now - lastRerouteAt > 10_000L) {
                lastRerouteAt = now
                val newOrigin = FacilityRoutePoint("Vị trí của bạn", newLat, newLon, "Vị trí của bạn")
                originPoint = newOrigin
                rerouting = true
                rerouteNotice = "Đang cập nhật lại đường đi..."
                scope.launch {
                    try {
                        val updated = computeGreenRouteComparison(newOrigin, dest, profile, stations)
                        comparison = updated
                        rerouteNotice = null
                    } catch (_: Exception) {
                        rerouteNotice = null
                    } finally {
                        rerouting = false
                    }
                }
            }
        }
    }

    val askLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            scope.launch {
                val loc = resolveFacilityLocation(context)
                if (loc != null) {
                    userCoords = loc
                    hasRealGps = true
                    originPoint = FacilityRoutePoint("Vị trí của bạn", loc.first, loc.second, "Vị trí của bạn")
                }
            }
        }
    }

    LaunchedEffect(revision) {
        val loc = resolveFacilityLocation(context)
        if (loc != null) {
            userCoords = loc
            hasRealGps = true
            originPoint = FacilityRoutePoint("Vị trí của bạn", loc.first, loc.second, "Vị trí của bạn")
        }
        try {
            val rawStations = api.list("/air-quality/stations")
            stations = rawStations.mapNotNull { st ->
                val lat = if (!st.isNull("latitude")) st.optDouble("latitude") else return@mapNotNull null
                val lon = if (!st.isNull("longitude")) st.optDouble("longitude") else return@mapNotNull null
                val reading = st.optJSONObject("latest_reading") ?: return@mapNotNull null
                val aqi = if (!reading.isNull("aqi")) reading.optInt("aqi") else return@mapNotNull null
                AqiStationSample(
                    code = st.text("code"),
                    name = st.text("name").ifBlank { st.text("code") },
                    lat = lat,
                    lon = lon,
                    aqi = aqi
                )
            }
        } catch (_: Exception) {
        }
    }

    fun triggerSearch() {
        val dest = destPoint ?: return
        scope.launch {
            loading = true
            errorMsg = null
            try {
                val res = computeGreenRouteComparison(originPoint, dest, profile, stations)
                comparison = res
                selectedMode = "green"
                panelExpanded = false
            } catch (e: Exception) {
                errorMsg = e.message ?: "Không tìm được lộ trình xanh"
            } finally {
                loading = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        var mapController by remember { mutableStateOf<MapLibreMap?>(null) }

        GreenRouteMapView(
            stations = stations,
            userCoords = userCoords,
            origin = originPoint,
            dest = destPoint,
            comparison = comparison,
            selectedMode = selectedMode,
            pickingTarget = pickingTarget,
            onMapReady = { mapController = it },
            onMapPick = { latLng ->
                val pt = FacilityRoutePoint(
                    label = if (pickingTarget == "origin") "Điểm đi đã chọn" else "Điểm đến đã chọn",
                    lat = latLng.latitude,
                    lon = latLng.longitude,
                    subtitle = String.format("%.4f, %.4f", latLng.latitude, latLng.longitude)
                )
                if (pickingTarget == "origin") originPoint = pt else destPoint = pt
                pickingTarget = null
            }
        )

        // Floating Zoom In / Zoom Out / Center controls (hidden while picking on map)
        if (pickingTarget == null) Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = OpenCityColors.CardBg.copy(alpha = 0.96f),
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.width(40.dp)) {
                    IconButton(
                        onClick = {
                            mapController?.let { m ->
                                val cur = m.cameraPosition.zoom
                                m.animateCamera(CameraUpdateFactory.zoomTo((cur + 1.0).coerceAtMost(19.0)), 250)
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Phóng to", tint = OpenCityColors.TextMain, modifier = Modifier.size(20.dp))
                    }
                    HorizontalDivider(modifier = Modifier.width(40.dp), color = OpenCityColors.BorderColor)
                    IconButton(
                        onClick = {
                            mapController?.let { m ->
                                val cur = m.cameraPosition.zoom
                                m.animateCamera(CameraUpdateFactory.zoomTo((cur - 1.0).coerceAtLeast(5.0)), 250)
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Thu nhỏ", tint = OpenCityColors.TextMain, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Surface(
                color = OpenCityColors.CardBg.copy(alpha = 0.96f),
                shape = CircleShape,
                shadowElevation = 6.dp
            ) {
                IconButton(
                    onClick = {
                        val m = mapController ?: return@IconButton
                        val active = if (selectedMode == "green") comparison?.greenRoute else comparison?.fastestRoute
                        val pts = active?.coords ?: listOfNotNull(
                            LatLng(originPoint.lat, originPoint.lon),
                            destPoint?.let { LatLng(it.lat, it.lon) }
                        )
                        if (pts.size >= 2) {
                            val b = LatLngBounds.Builder().apply { pts.forEach { include(it) } }.build()
                            runCatching { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 120), 500) }
                        } else {
                            m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(originPoint.lat, originPoint.lon), 14.5), 500)
                        }
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Xem toàn tuyến", tint = GreenEmerald, modifier = Modifier.size(20.dp))
                }
            }

            Surface(
                color = OpenCityColors.CardBg.copy(alpha = 0.96f),
                shape = CircleShape,
                shadowElevation = 6.dp
            ) {
                IconButton(
                    onClick = {
                        mapController?.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(LatLng(userCoords.first, userCoords.second), 16.0),
                            450
                        )
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Vị trí của tôi", tint = OpenCityColors.BrandAzure, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (pickingTarget != null) {
            val isOriginPick = pickingTarget == "origin"
            val pickAccent = if (isOriginPick) GreenEmerald else Color(0xFFE11D48)

            // Top bar: Back button + title pill + MyLocation button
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
                    IconButton(onClick = { pickingTarget = null }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = OpenCityColors.TextMain)
                    }
                }

                Surface(
                    color = OpenCityColors.CardBg.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = if (isOriginPick) "Kéo bản đồ chọn Điểm đi" else "Kéo bản đồ chọn Điểm đến",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextMain,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    color = OpenCityColors.CardBg,
                    shape = CircleShape,
                    shadowElevation = 6.dp
                ) {
                    IconButton(
                        onClick = {
                            mapController?.animateCamera(
                                CameraUpdateFactory.newLatLngZoom(LatLng(userCoords.first, userCoords.second), 15.5),
                                450
                            )
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Vị trí của tôi", tint = OpenCityColors.TextMain)
                    }
                }
            }

            // Center crosshair pin (BusMap-style)
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(pickAccent.copy(alpha = 0.16f)),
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
                            val target = mapController?.cameraPosition?.target
                            if (target != null) {
                                val pt = FacilityRoutePoint(
                                    label = if (isOriginPick) "Điểm đi đã chọn" else "Điểm đến đã chọn",
                                    lat = target.latitude,
                                    lon = target.longitude,
                                    subtitle = String.format("%.4f, %.4f", target.latitude, target.longitude)
                                )
                                if (isOriginPick) originPoint = pt else destPoint = pt
                            }
                            pickingTarget = null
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

        // Top Planner Overlay (hidden while picking on map)
        if (pickingTarget == null) Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = OpenCityColors.CardBg.copy(alpha = 0.97f),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, GreenEmerald.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { panelExpanded = !panelExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(GreenEmeraldBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Eco, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lộ trình xanh (Ưu tiên không khí sạch)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OpenCityColors.TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!panelExpanded && destPoint != null) {
                                    Text(
                                        text = "${originPoint.label} → ${destPoint?.label}",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (panelExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = OpenCityColors.TextSecondary
                        )
                    }

                    if (panelExpanded) {
                        // Origin row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showPickerFor = "origin" }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.TripOrigin, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = originPoint.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = OpenCityColors.TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    askLocationLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                    )
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = "GPS", tint = OpenCityColors.BrandAzure, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { pickingTarget = "origin" },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = "Chọn bản đồ", tint = GreenEmerald, modifier = Modifier.size(18.dp))
                            }
                        }

                        // Destination row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showPickerFor = "dest" }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = destPoint?.label ?: "Chọn điểm đến...",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (destPoint != null) OpenCityColors.TextMain else OpenCityColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { pickingTarget = "dest" },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = "Chọn bản đồ", tint = Color(0xFFE11D48), modifier = Modifier.size(18.dp))
                            }
                        }

                        // Mode + Find button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = profile == "foot",
                                onClick = { profile = "foot" },
                                label = { Text("Đi bộ", fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                            )
                            FilterChip(
                                selected = profile == "driving",
                                onClick = { profile = "driving" },
                                label = { Text("Xe cộ", fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                            )
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { triggerSearch() },
                                enabled = !loading && destPoint != null,
                                colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Default.Eco, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tìm đường", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        errorMsg?.let { err ->
                            Text(err, fontSize = 11.sp, color = Color(0xFFDC2626))
                        }
                    }
                }
            }
        }

        // Bottom Comparison Card (hidden while picking on map)
        if (pickingTarget == null) comparison?.let { comp ->
            val activeRoute = if (selectedMode == "green") comp.greenRoute else comp.fastestRoute
            val aqiColor = greenAqiColor(activeRoute.avgAqi)

            Surface(
                color = OpenCityColors.CardBg.copy(alpha = 0.98f),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, GreenEmerald.copy(alpha = 0.25f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                comparison = null
                                showSteps = false
                                rerouteNotice = null
                                panelExpanded = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(14.dp), tint = OpenCityColors.TextMain)
                            Spacer(Modifier.width(4.dp))
                            Text("Chọn điểm khác", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = OpenCityColors.TextMain)
                        }

                        Surface(
                            color = if (rerouting) Color(0xFFFEF3C7) else GreenEmeraldBg,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (rerouting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(12.dp), color = Color(0xFFD97706))
                                } else {
                                    Icon(Icons.Default.GpsFixed, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(13.dp))
                                }
                                Text(
                                    text = rerouteNotice ?: "Vị trí của bạn",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (rerouting) Color(0xFFB45309) else GreenEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (comp.isSameRoute) {
                        Surface(color = GreenEmeraldBg, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Tuyến ngắn nhất hiện tại cũng có không khí sạch nhất!",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GreenEmerald
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (selectedMode == "green") GreenEmeraldBg else OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, if (selectedMode == "green") GreenEmerald else Color.Transparent),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedMode = "green" }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Lộ trình xanh", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GreenEmerald)
                                    Text(
                                        text = "AQI TB ${comp.greenRoute.avgAqi.roundToInt()} • ${formatFacilityDistance(comp.greenRoute.distanceMeters / 1000.0)}",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextMain
                                    )
                                }
                            }
                            Surface(
                                color = if (selectedMode == "fastest") Color(0xFFFFF7ED) else OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, if (selectedMode == "fastest") Color(0xFFF97316) else Color.Transparent),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedMode = "fastest" }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Tuyến ngắn nhất", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC2410C))
                                    Text(
                                        text = "AQI TB ${comp.fastestRoute.avgAqi.roundToInt()} • ${formatFacilityDistance(comp.fastestRoute.distanceMeters / 1000.0)}",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextMain
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(color = aqiColor, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "AQI ${activeRoute.avgAqi.roundToInt()} (${greenAqiLabel(activeRoute.avgAqi)})",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "${formatFacilityDistance(activeRoute.distanceMeters / 1000.0)} • ${formatDurationMin(activeRoute.durationSeconds)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OpenCityColors.TextMain
                                )
                            }
                            val subtitle = if (!comp.isSameRoute && selectedMode == "green" && comp.aqiReductionPct > 0) {
                                "Giảm ${comp.aqiReductionPct}% chỉ số AQI tiếp xúc (+${formatFacilityDistance(comp.extraDistanceMeters / 1000.0)}) • Đỉnh AQI ${activeRoute.maxAqi}"
                            } else {
                                "Đỉnh AQI dọc tuyến: ${activeRoute.maxAqi} • Số trạm tham chiếu: ${stations.size}"
                            }
                            Text(subtitle, fontSize = 11.sp, color = OpenCityColors.TextSecondary)
                        }

                        TextButton(onClick = { showSteps = !showSteps }) {
                            Text(if (showSteps) "Ẩn bước" else "Chỉ dẫn", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (showSteps && activeRoute.steps.isNotEmpty()) {
                        HorizontalDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            activeRoute.steps.forEachIndexed { idx, step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${step.instruction}",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextMain,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${step.distanceMeters.roundToInt()} m",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    showPickerFor?.let { target ->
        GreenRoutePlacePickerDialog(
            api = api,
            title = if (target == "origin") "Chọn Điểm đi" else "Chọn Điểm đến",
            userCoords = userCoords,
            onDismiss = { showPickerFor = null },
            onSelect = { pt ->
                if (target == "origin") originPoint = pt else destPoint = pt
                showPickerFor = null
            }
        )
    }
}

internal data class GreenPlaceSuggestion(
    val categoryKey: String,
    val categoryLabel: String,
    val badgeHex: String,
    val point: FacilityRoutePoint,
    val distanceKm: Double
)

internal suspend fun loadOpenCityPlaceSuggestions(
    api: ApiClient,
    userCoords: Pair<Double, Double>
): List<GreenPlaceSuggestion> = coroutineScope {
    fun parseItems(
        raw: List<JSONObject>,
        catKey: String,
        catLabel: String,
        hex: String,
        addressKey: String = "address"
    ): List<GreenPlaceSuggestion> = raw.mapNotNull { obj ->
        val lat = if (!obj.isNull("latitude")) obj.optDouble("latitude") else return@mapNotNull null
        val lon = if (!obj.isNull("longitude")) obj.optDouble("longitude") else return@mapNotNull null
        val name = obj.text("name").ifBlank { return@mapNotNull null }
        val addr = obj.text(addressKey).ifBlank { obj.text("district") }
        val dist = facilityDistanceKm(userCoords.first, userCoords.second, lat, lon)
        GreenPlaceSuggestion(
            categoryKey = catKey,
            categoryLabel = catLabel,
            badgeHex = hex,
            point = FacilityRoutePoint(name, lat, lon, addr),
            distanceKm = dist
        )
    }.sortedBy { it.distanceKm }

    val eduDef = async { runCatching { api.list("/facilities?facility_type=education") }.getOrDefault(emptyList()) }
    val healthDef = async { runCatching { api.list("/facilities?facility_type=healthcare") }.getOrDefault(emptyList()) }
    val busDef = async { runCatching { api.list("/bus/stops") }.getOrDefault(emptyList()) }
    val parkDef = async { runCatching { api.list("/parking") }.getOrDefault(emptyList()) }
    val tourDef = async { runCatching { api.list("/tourism/destinations") }.getOrDefault(emptyList()) }

    val combined = buildList {
        addAll(parseItems(eduDef.await(), "education", "Trường học", "#4F46E5"))
        addAll(parseItems(healthDef.await(), "healthcare", "Y tế", "#E11D48"))
        addAll(parseItems(busDef.await(), "bus", "Trạm buýt", "#2563EB"))
        addAll(parseItems(parkDef.await(), "parking", "Đỗ xe", "#0284C7"))
        addAll(parseItems(tourDef.await(), "tourism", "Du lịch", "#BE123C"))
    }
    combined
        .sortedBy { it.distanceKm }
        .distinctBy { "${it.point.label.lowercase()}|${String.format("%.4f", it.point.lat)}" }
}

@Composable
internal fun GreenRoutePlacePickerDialog(
    api: ApiClient,
    title: String,
    userCoords: Pair<Double, Double>,
    onDismiss: () -> Unit,
    onPickOnMap: (() -> Unit)? = null,
    onSelect: (FacilityRoutePoint) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("all") }
    var loadingPlaces by remember { mutableStateOf(true) }
    var allPlaces by remember { mutableStateOf<List<GreenPlaceSuggestion>>(emptyList()) }
    var searchingOsm by remember { mutableStateOf(false) }
    var osmResults by remember { mutableStateOf<List<FacilityRoutePoint>>(emptyList()) }

    LaunchedEffect(Unit) {
        loadingPlaces = true
        allPlaces = loadOpenCityPlaceSuggestions(api, userCoords)
        loadingPlaces = false
    }

    val filteredSuggestions = remember(allPlaces, selectedCategory, query) {
        val q = query.trim().lowercase()
        allPlaces.filter { item ->
            val catOk = selectedCategory == "all" || item.categoryKey == selectedCategory
            val qOk = q.isEmpty() ||
                item.point.label.lowercase().contains(q) ||
                item.point.subtitle.lowercase().contains(q) ||
                item.categoryLabel.lowercase().contains(q)
            catOk && qOk
        }.let { list ->
            if (selectedCategory == "all" && q.isEmpty()) list.take(40) else list.take(60)
        }
    }

    val focusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.apply {
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                setBackgroundDrawableResource(android.R.color.transparent)
            }
        }
        Surface(
            color = OpenCityColors.CardBg,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = OpenCityColors.TextMain)
                    }
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain, modifier = Modifier.weight(1f))
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isBlank()) osmResults = emptyList()
                    },
                    placeholder = { Text("Tìm trường, bệnh viện, trạm buýt, bãi xe, địa chỉ...", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; osmResults = emptyList() }) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa")
                            }
                        } else {
                            IconButton(onClick = {
                                scope.launch {
                                    searchingOsm = true
                                    osmResults = searchNominatimPlaces(query)
                                    searchingOsm = false
                                }
                            }) {
                                Icon(Icons.Default.Search, contentDescription = "Tìm thêm")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onSelect(FacilityRoutePoint("Vị trí của bạn", userCoords.first, userCoords.second, "Vị trí của bạn"))
                        },
                        label = { Text("Vị trí của bạn", fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp)) }
                    )
                    if (onPickOnMap != null) {
                        AssistChip(
                            onClick = {
                                onDismiss()
                                onPickOnMap()
                            },
                            label = { Text("Chọn trên bản đồ", fontSize = 11.5.sp) },
                            leadingIcon = { Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                    listOf(
                        "all" to "Tất cả",
                        "education" to "Trường học",
                        "healthcare" to "Y tế",
                        "bus" to "Trạm buýt",
                        "parking" to "Đỗ xe",
                        "tourism" to "Du lịch"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = {
                                selectedCategory = key
                                osmResults = emptyList()
                            },
                            label = { Text(label, fontSize = 11.5.sp) }
                        )
                    }
                }

                if (loadingPlaces || searchingOsm) {
                    Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (osmResults.isNotEmpty()) {
                            "Kết quả tìm kiếm (${osmResults.size})"
                        } else {
                            "Địa điểm gợi ý (${filteredSuggestions.size})"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextSecondary
                    )
                    if (query.trim().length >= 2 && osmResults.isEmpty()) {
                        TextButton(onClick = {
                            scope.launch {
                                searchingOsm = true
                                osmResults = searchNominatimPlaces(query)
                                searchingOsm = false
                            }
                        }) {
                            Text("Tìm thêm địa chỉ", fontSize = 12.sp)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (osmResults.isNotEmpty()) {
                        items(osmResults) { pt ->
                            Surface(
                                color = OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(pt) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(pt.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OpenCityColors.TextMain)
                                    if (pt.subtitle.isNotBlank()) {
                                        Text(pt.subtitle, fontSize = 11.sp, color = OpenCityColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredSuggestions) { item ->
                            val badgeColor = Color(android.graphics.Color.parseColor(item.badgeHex))
                            Surface(
                                color = OpenCityColors.SurfaceBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(item.point) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(color = badgeColor.copy(alpha = 0.14f), shape = RoundedCornerShape(4.dp)) {
                                                Text(
                                                    text = item.categoryLabel,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = item.point.label,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = OpenCityColors.TextMain,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (item.point.subtitle.isNotBlank()) {
                                            Text(
                                                text = item.point.subtitle,
                                                fontSize = 11.sp,
                                                color = OpenCityColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatFacilityDistance(item.distanceKm),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OpenCityColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GreenRouteMapView(
    stations: List<AqiStationSample>,
    userCoords: Pair<Double, Double>,
    origin: FacilityRoutePoint,
    dest: FacilityRoutePoint?,
    comparison: GreenRouteComparison?,
    selectedMode: String,
    pickingTarget: String?,
    onMapReady: (MapLibreMap) -> Unit = {},
    onMapPick: (LatLng) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var lastFittedKey by remember { mutableStateOf<String?>(null) }
    val latestPickingTarget by rememberUpdatedState(pickingTarget)
    val latestOnMapPick by rememberUpdatedState(onMapPick)

    val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron")) { style ->
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(origin.lat, origin.lon))
                        .zoom(13.2)
                        .tilt(28.0)
                        .build()

                    style.addSource(GeoJsonSource("green-aqi-zones", emptyFc))
                    style.addLayer(
                        FillLayer("green-aqi-fill", "green-aqi-zones").apply {
                            setProperties(
                                PropertyFactory.fillColor(Expression.get("color")),
                                PropertyFactory.fillOpacity(0.18f)
                            )
                        }
                    )

                    style.addSource(GeoJsonSource("green-fastest-source", emptyFc))
                    style.addLayer(
                        LineLayer("green-fastest-line", "green-fastest-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.parseColor("#94A3B8")),
                                PropertyFactory.lineWidth(4.5f),
                                PropertyFactory.lineDasharray(arrayOf(2.0f, 1.5f)),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
                            )
                        }
                    )

                    style.addSource(GeoJsonSource("green-active-source", emptyFc))
                    style.addLayer(
                        LineLayer("green-active-casing", "green-active-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.WHITE),
                                PropertyFactory.lineWidth(9.5f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("green-active-line", "green-active-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(
                                    Expression.coalesce(
                                        Expression.get("color"),
                                        Expression.literal("#059669")
                                    )
                                ),
                                PropertyFactory.lineWidth(6.0f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )

                    if (style.getSource("openmaptiles") != null && style.getLayer("3d-buildings") == null) {
                        val heightExpr = Expression.coalesce(Expression.get("render_height"), Expression.literal(14))
                        val baseExpr = Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))
                        style.addLayerBelow(
                            FillExtrusionLayer("3d-buildings", "openmaptiles").apply {
                                sourceLayer = "building"
                                minZoom = 12f
                                setProperties(
                                    PropertyFactory.fillExtrusionColor(android.graphics.Color.parseColor("#e2e8f0")),
                                    PropertyFactory.fillExtrusionHeight(heightExpr),
                                    PropertyFactory.fillExtrusionBase(baseExpr),
                                    PropertyFactory.fillExtrusionOpacity(0.55f)
                                )
                            },
                            "green-aqi-fill"
                        )
                    }

                    map.addOnMapClickListener { latLng ->
                        if (latestPickingTarget != null) {
                            latestOnMapPick(latLng)
                            true
                        } else {
                            false
                        }
                    }

                    mapLibreMap = map
                    onMapReady(map)
                }
            }
        }
    }

    LaunchedEffect(stations, userCoords, comparison, selectedMode, origin, dest, pickingTarget, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val isPicking = pickingTarget != null

        val activeRoute = if (isPicking) null else if (selectedMode == "green") comparison?.greenRoute else comparison?.fastestRoute
        val altRoute = if (!isPicking && comparison != null && !comparison.isSameRoute) {
            if (selectedMode == "green") comparison.fastestRoute else comparison.greenRoute
        } else null

        map.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("green-aqi-zones")
                ?.setGeoJson(if (stations.isNotEmpty()) buildGreenAqiZonesGeoJson(stations) else emptyFc)
            style.getSourceAs<GeoJsonSource>("green-fastest-source")
                ?.setGeoJson(altRoute?.lineGeoJson ?: emptyFc)
            style.getSourceAs<GeoJsonSource>("green-active-source")
                ?.setGeoJson(activeRoute?.segmentedGeoJson ?: emptyFc)
        }

        map.clear()
        val iconFactory = IconFactory.getInstance(context)
        if (!isPicking) {
            val userIcon = iconFactory.fromBitmap(createFacilityUserDot(context))
            map.addMarker(MarkerOptions().position(LatLng(userCoords.first, userCoords.second)).title("Vị trí của tôi").icon(userIcon))
        }
        if (pickingTarget != "origin" && origin.label != "Vị trí của bạn") {
            val startIcon = iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.ORIGIN))
            map.addMarker(MarkerOptions().position(LatLng(origin.lat, origin.lon)).title(origin.label).icon(startIcon))
        } else if (pickingTarget != "origin" && comparison == null) {
            val startIcon = iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.ORIGIN))
            map.addMarker(MarkerOptions().position(LatLng(origin.lat, origin.lon)).title(origin.label).icon(startIcon))
        }

        if (pickingTarget != "dest") {
            dest?.let { d ->
                val endIcon = iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.DESTINATION))
                map.addMarker(MarkerOptions().position(LatLng(d.lat, d.lon)).title(d.label).icon(endIcon))
            }
        }

        val fitKey = if (isPicking) null else "${comparison?.greenRoute?.id}|${selectedMode}|${dest?.lat}|${dest?.lon}"
        if (!isPicking && fitKey != lastFittedKey) {
            lastFittedKey = fitKey
            val fitPoints = activeRoute?.coords ?: listOfNotNull(LatLng(origin.lat, origin.lon), dest?.let { LatLng(it.lat, it.lon) })
            if (fitPoints.size >= 2) {
                val builder = LatLngBounds.Builder()
                fitPoints.forEach { builder.include(it) }
                runCatching {
                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 120), 650)
                }
            }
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
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}
