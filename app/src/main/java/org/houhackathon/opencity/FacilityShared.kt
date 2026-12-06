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

import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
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
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.*

internal data class FacilityCategoryMeta(
    val key: String,
    val label: String,
    val shortBadge: String,
    val hex: String,
    val color: Color,
    val bg: Color,
    val icon: ImageVector
)

internal val FACILITY_CATEGORIES = mapOf(
    "all" to FacilityCategoryMeta("all", "Tất cả", "•", "#2563EB", Color(0xFF2563EB), Color(0xFFEFF6FF), Icons.Default.Apps),
    "hospital" to FacilityCategoryMeta("hospital", "Bệnh viện", "BV", "#E11D48", Color(0xFFE11D48), Color(0xFFFFF1F2), Icons.Default.LocalHospital),
    "clinic" to FacilityCategoryMeta("clinic", "Phòng khám", "PK", "#0284C7", Color(0xFF0284C7), Color(0xFFF0F9FF), Icons.Default.MedicalServices),
    "pharmacy" to FacilityCategoryMeta("pharmacy", "Nhà thuốc GPP", "NT", "#059669", Color(0xFF059669), Color(0xFFECFDF5), Icons.Default.Medication),
    "university" to FacilityCategoryMeta("university", "Đại học", "ĐH", "#4F46E5", Color(0xFF4F46E5), Color(0xFFEEF2FF), Icons.Default.AccountBalance),
    "high_school" to FacilityCategoryMeta("high_school", "THPT", "C3", "#D97706", Color(0xFFD97706), Color(0xFFFFFBEB), Icons.Default.School),
    "secondary_school" to FacilityCategoryMeta("secondary_school", "THCS", "C2", "#0D9488", Color(0xFF0D9488), Color(0xFFF0FDFA), Icons.Default.MenuBook),
    "primary_school" to FacilityCategoryMeta("primary_school", "Tiểu học", "C1", "#DB2777", Color(0xFFDB2777), Color(0xFFFDF2F8), Icons.Default.AutoStories),
    "kindergarten" to FacilityCategoryMeta("kindergarten", "Mầm non", "MN", "#16A34A", Color(0xFF16A34A), Color(0xFFF0FDF4), Icons.Default.ChildCare)
)

internal fun facilityCategoryMeta(key: String, facilityType: String): FacilityCategoryMeta =
    FACILITY_CATEGORIES[key] ?: if (facilityType == "education") {
        FACILITY_CATEGORIES.getValue("high_school")
    } else {
        FACILITY_CATEGORIES.getValue("hospital")
    }

internal fun facilityDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return r * 2 * atan2(sqrt(a), sqrt(1 - a))
}

internal fun formatFacilityDistance(km: Double): String =
    if (km < 1.0) "${(km * 1000).roundToInt()} m" else "${String.format("%.1f", km)} km"

internal suspend fun resolveFacilityLocation(context: Context): Pair<Double, Double>? = withContext(Dispatchers.Main) {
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

internal fun distanceToRouteMeters(lat: Double, lon: Double, polyline: List<LatLng>): Double {
    if (polyline.isEmpty()) return Double.MAX_VALUE
    if (polyline.size == 1) return facilityDistanceKm(lat, lon, polyline[0].latitude, polyline[0].longitude) * 1000.0
    val metersPerLat = 111320.0
    val metersPerLon = 111320.0 * cos(Math.toRadians(lat))
    var minDist = Double.MAX_VALUE
    for (i in 0 until polyline.size - 1) {
        val a = polyline[i]
        val b = polyline[i + 1]
        val ax = (a.longitude - lon) * metersPerLon
        val ay = (a.latitude - lat) * metersPerLat
        val bx = (b.longitude - lon) * metersPerLon
        val by = (b.latitude - lat) * metersPerLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq > 0.0) (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
        val px = ax + t * dx
        val py = ay + t * dy
        val d = hypot(px, py)
        if (d < minDist) minDist = d
    }
    return minDist
}

@Composable
internal fun LiveLocationTracker(
    enabled: Boolean,
    onGpsBearingUpdate: ((Float) -> Unit)? = null,
    onLocationUpdate: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val latestOnUpdate by rememberUpdatedState(onLocationUpdate)
    val latestBearing by rememberUpdatedState(onGpsBearingUpdate)

    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return@DisposableEffect onDispose {}

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@DisposableEffect onDispose {}
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                latestOnUpdate(location.latitude, location.longitude)
                if (location.hasBearing() && location.speed >= 0.8f) {
                    latestBearing?.invoke(location.bearing)
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            if (runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)) {
                runCatching {
                    lm.requestLocationUpdates(provider, 2500L, 5f, listener, Looper.getMainLooper())
                }
            }
        }

        onDispose {
            runCatching { lm.removeUpdates(listener) }
        }
    }
}

/** La bàn thiết bị → hướng quay mặt (độ, 0 = Bắc, theo chiều kim đồng hồ). */
@Composable
internal fun DeviceHeadingTracker(
    enabled: Boolean,
    onHeading: (Float) -> Unit
) {
    val context = LocalContext.current
    val latestOnHeading by rememberUpdatedState(onHeading)

    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_ORIENTATION)
            ?: return@DisposableEffect onDispose {}

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var lastSent = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val heading = if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    val display = (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                        ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                    val axisX: Int
                    val axisY: Int
                    when (display) {
                        Surface.ROTATION_90 -> {
                            axisX = SensorManager.AXIS_Y
                            axisY = SensorManager.AXIS_MINUS_X
                        }
                        Surface.ROTATION_180 -> {
                            axisX = SensorManager.AXIS_MINUS_X
                            axisY = SensorManager.AXIS_MINUS_Y
                        }
                        Surface.ROTATION_270 -> {
                            axisX = SensorManager.AXIS_MINUS_Y
                            axisY = SensorManager.AXIS_X
                        }
                        else -> {
                            axisX = SensorManager.AXIS_X
                            axisY = SensorManager.AXIS_Y
                        }
                    }
                    val remapped = FloatArray(9)
                    SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remapped)
                    SensorManager.getOrientation(remapped, orientation)
                    Math.toDegrees(orientation[0].toDouble()).toFloat()
                } else {
                    event.values[0]
                }
                val normalized = ((heading % 360f) + 360f) % 360f
                if (lastSent.isNaN() || kotlin.math.abs(normalized - lastSent) >= 6f ||
                    kotlin.math.abs(normalized - lastSent) >= 354f
                ) {
                    lastSent = normalized
                    latestOnHeading(normalized)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
}

internal data class FacilityRoutePoint(
    val label: String,
    val lat: Double,
    val lon: Double,
    val subtitle: String = ""
)

internal data class FacilityRouteStep(
    val instruction: String,
    val distanceMeters: Double
)

internal data class FacilityRoadRoute(
    val geometryGeoJson: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val boundsPoints: List<LatLng>,
    val steps: List<FacilityRouteStep>
)

internal val facilityRoutingClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .callTimeout(20, TimeUnit.SECONDS)
    .build()

internal fun translateFacilityManeuver(type: String, modifier: String, street: String): String {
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
        "arrive" -> "Đã đến nơi"
        "turn", "end of road", "fork", "on ramp", "off ramp" ->
            if (dir == "thẳng") "Đi thẳng$road" else "Rẽ $dir$road"
        "roundabout", "rotary" -> "Vào vòng xuyến, rẽ $dir$road"
        "merge" -> "Nhập làn$road"
        "continue", "new name" ->
            if (dir == "thẳng") "Đi tiếp${if (street.isNotBlank()) " theo $street" else ""}" else "Chếch $dir$road"
        else -> "Đi tiếp${if (street.isNotBlank()) " theo $street" else ""}"
    }
}

internal suspend fun fetchFacilityRoadRoute(
    from: FacilityRoutePoint,
    to: FacilityRoutePoint,
    profile: String
): FacilityRoadRoute = withContext(Dispatchers.IO) {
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
            val req = Request.Builder().url(urlStr).header("User-Agent", "OpenCity-Android/1.0").build()
            facilityRoutingClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string()
                    if (!text.isNullOrBlank()) body = text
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
    FacilityRoadRoute(
        geometryGeoJson = fc.toString(),
        distanceMeters = route.optDouble("distance", 0.0),
        durationSeconds = route.optDouble("duration", 0.0),
        boundsPoints = boundsPoints,
        steps = steps
    )
}

@Composable
internal fun FacilityListCard(
    item: JSONObject,
    facilityType: String,
    distKm: Double,
    onClick: () -> Unit
) {
    val meta = facilityCategoryMeta(item.optString("category"), facilityType)
    val district = item.optString("district")
    val address = item.optString("address")
    val operatorType = item.optString("operator_type", "Công lập")
    val hours = item.optString("opening_hours")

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
            Surface(color = meta.bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(meta.icon, contentDescription = null, tint = meta.color, modifier = Modifier.size(24.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.optString("name", "Cơ sở"),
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
                        text = "Cách ${formatFacilityDistance(distKm)}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.BrandMintDark
                    )
                    Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                    Text(meta.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = meta.color)
                    if (operatorType.isNotBlank()) {
                        Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                        Text(operatorType, fontSize = 11.5.sp, color = OpenCityColors.TextSecondary)
                    }
                    if (hours.contains("24/7", ignoreCase = true)) {
                        Text("•", fontSize = 11.sp, color = OpenCityColors.TextMuted)
                        Text("24/7", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE11D48))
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
internal fun FacilityMapView(
    items: List<JSONObject>,
    facilityType: String,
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
                    style.addSource(GeoJsonSource("facility-route-source", roadRoute?.geometryGeoJson ?: emptyFc))
                    style.addLayer(
                        LineLayer("facility-route-casing", "facility-route-source").apply {
                            setProperties(
                                PropertyFactory.lineColor(android.graphics.Color.WHITE),
                                PropertyFactory.lineWidth(8f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )
                    style.addLayer(
                        LineLayer("facility-route-line", "facility-route-source").apply {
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

    LaunchedEffect(roadRoute, mapLibreMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
        map.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("facility-route-source")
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
        userMarkerRef = map.addMarker(
            MarkerOptions()
                .position(LatLng(userCoords.first, userCoords.second))
                .title("Vị trí của tôi")
                .icon(iconFactory.fromBitmap(createFacilityUserDot(context)))
        )

        routeOrigin?.let { orig ->
            val isSameAsUser = abs(orig.lat - userCoords.first) <= 0.0002 &&
                abs(orig.lon - userCoords.second) <= 0.0002
            if (!isSameAsUser) {
                map.addMarker(
                    MarkerOptions()
                        .position(LatLng(orig.lat, orig.lon))
                        .title("Điểm đầu: ${orig.label}")
                        .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.ORIGIN)))
                )
            }
        }
        routeDest?.let { dest ->
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(dest.lat, dest.lon))
                    .title("Điểm cuối: ${dest.label}")
                    .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.DESTINATION)))
            )
        }

        val itemByPos = mutableListOf<Pair<LatLng, JSONObject>>()
        items.forEach { item ->
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return@forEach
            val meta = facilityCategoryMeta(item.optString("category"), facilityType)
            val pos = LatLng(lat, lon)
            map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(item.optString("name"))
                    .icon(iconFactory.fromBitmap(createIconBadgeBitmap(context, meta.icon, meta.hex, 30)))
            )
            itemByPos.add(pos to item)
        }

        map.setOnMarkerClickListener { marker ->
            if (marker.title == "Vị trí của tôi") return@setOnMarkerClickListener true
            val found = itemByPos.firstOrNull { (pos, _) ->
                abs(pos.latitude - marker.position.latitude) < 0.0001 &&
                    abs(pos.longitude - marker.position.longitude) < 0.0001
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
                    IconButton(onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomIn(), 250) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Phóng to", tint = OpenCityColors.TextMain)
                    }
                    HorizontalDivider(modifier = Modifier.width(24.dp), color = OpenCityColors.BorderColor)
                    IconButton(onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomOut(), 250) }, modifier = Modifier.size(40.dp)) {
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

        roadRoute?.takeIf { focusedItem == null }?.let { route ->
            val kmText = formatFacilityDistance(route.distanceMeters / 1000.0)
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
                        FilledTonalButton(
                            onClick = { showSteps = !showSteps },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (showSteps) "Ẩn chặng" else "Chi tiết (${route.steps.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
                                            text = formatFacilityDistance(step.distanceMeters / 1000.0),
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
            val distKm = facilityDistanceKm(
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
                    FacilityListCard(item = item, facilityType = facilityType, distKm = distKm, onClick = { onSelect(item) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { focusedItem = null }, shape = RoundedCornerShape(10.dp)) {
                            Text("Đóng")
                        }
                        OutlinedButton(onClick = { onSelect(item) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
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
internal fun FacilityRoutePlannerCard(
    origin: FacilityRoutePoint?,
    destination: FacilityRoutePoint?,
    profile: String,
    loading: Boolean,
    error: String?,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onSwap: () -> Unit,
    onProfileChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Surface(color = OpenCityColors.CardBg, modifier = Modifier.fillMaxWidth(), shadowElevation = 2.dp) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                text = destination?.label ?: "Chọn điểm đến...",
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
                    Triple("foot", "Đi bộ", Icons.Default.DirectionsWalk),
                    Triple("bus", "Xe buýt", Icons.Default.DirectionsBus)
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
internal fun FacilityRoutePointPickerDialog(
    target: String,
    items: List<JSONObject>,
    userCoords: Pair<Double, Double>,
    isLocationLocked: Boolean,
    onSelectPoint: (FacilityRoutePoint) -> Unit,
    onPickOnMap: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val candidates = remember(query, items) {
        val q = query.trim().lowercase()
        items.asSequence()
            .filter {
                q.isEmpty() ||
                    it.optString("name").lowercase().contains(q) ||
                    it.optString("address").lowercase().contains(q) ||
                    it.optString("district").lowercase().contains(q)
            }
            .take(35)
            .map {
                FacilityRoutePoint(
                    label = it.optString("name", "Cơ sở"),
                    lat = it.optDouble("latitude", 21.0285),
                    lon = it.optDouble("longitude", 105.8542),
                    subtitle = it.optString("district")
                )
            }
            .toList()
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
                                FacilityRoutePoint(
                                    label = if (isLocationLocked) "Vị trí của tôi" else "Trung tâm Hà Nội",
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
                    placeholder = { Text("Tìm tên cơ sở, đường, quận...", fontSize = 12.5.sp) },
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
                            modifier = Modifier.fillMaxWidth().clickable { onSelectPoint(pt) }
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

@Composable
internal fun FacilityDetailDialog(
    item: JSONObject,
    facilityType: String,
    loading: Boolean,
    distKm: Double,
    onInAppRoute: () -> Unit,
    onExternalMap: () -> Unit,
    onCall: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val meta = facilityCategoryMeta(item.optString("category"), facilityType)
    val phone = item.optString("phone").takeIf { it.isNotBlank() && it != "null" }
    val emergencyPhone = item.optString("emergency_phone").takeIf { it.isNotBlank() && it != "null" }
    val level = item.optString("level").takeIf { it.isNotBlank() && it != "null" }
    val website = item.optString("website").takeIf { it.isNotBlank() && it != "null" }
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
                    Surface(color = meta.bg, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(meta.icon, contentDescription = null, tint = meta.color, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.optString("name", "Cơ sở"),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = OpenCityColors.TextMain
                        )
                        Text(
                            text = "${meta.label} • ${item.optString("district")}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = meta.color
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng")
                    }
                }

                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = OpenCityColors.BrandAzure)
                }

                InfoLine("Khoảng cách", "Cách ${formatFacilityDistance(distKm)}")
                InfoLine("Địa chỉ", item.optString("address", "—"))
                InfoLine("Loại hình", item.optString("operator_type", "Công lập"))
                InfoLine("Giờ mở cửa", item.optString("opening_hours", "07:30 - 17:00"))
                if (level != null) InfoLine("Cấp / Chuẩn", level)
                if (phone != null) InfoLine("Điện thoại", phone)
                if (emergencyPhone != null) InfoLine("Cấp cứu", emergencyPhone)
                if (website != null) InfoLine("Website", website)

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

                val dialNumber = emergencyPhone ?: phone
                if (dialNumber != null) {
                    OutlinedButton(
                        onClick = { onCall(dialNumber) },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gọi $dialNumber", fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onExternalMap,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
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

/** Marker hình tròn có icon ở giữa, thay cho các nhãn chữ trên bản đồ. */
internal fun createIconBadgeBitmap(context: Context, icon: ImageVector, hexColor: String, dpSize: Int): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (dpSize * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f

    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(hexColor)
    })
    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = android.graphics.Color.WHITE
    })

    val iconSize = size * 0.58f
    canvas.translate((size - iconSize) / 2f, (size - iconSize) / 2f)
    canvas.scale(iconSize / icon.viewportWidth, iconSize / icon.viewportHeight)
    drawVectorGroup(canvas, icon.root, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    return bitmap
}

private fun drawVectorGroup(canvas: Canvas, group: VectorGroup, paint: Paint) {
    for (node in group) {
        when (node) {
            is VectorGroup -> drawVectorGroup(canvas, node, paint)
            is VectorPath -> {
                val path = PathParser().addPathNodes(node.pathData).toPath().asAndroidPath()
                if (node.pathFillType == PathFillType.EvenOdd) path.fillType = Path.FillType.EVEN_ODD
                // Một số icon Material có path nền trong suốt, bỏ qua để không tô kín cả hình
                if (node.fill != null && node.fillAlpha > 0f) canvas.drawPath(path, paint)
            }
        }
    }
}

/** Các mốc trên một lộ trình: dùng chung icon và màu ở mọi bản đồ. */
internal enum class RoutePin(val icon: ImageVector, val hex: String, val dpSize: Int) {
    ORIGIN(Icons.Default.TripOrigin, "#059669", 30),
    DESTINATION(Icons.Default.Flag, "#E11D48", 34),
    BOARD(Icons.Default.DirectionsBus, "#0369A1", 36),
    ALIGHT(Icons.AutoMirrored.Filled.DirectionsWalk, "#D97706", 36),
    TRANSFER(Icons.Default.SwapHoriz, "#7C3AED", 34)
}

internal fun createRoutePinBitmap(context: Context, pin: RoutePin): Bitmap =
    createIconBadgeBitmap(context, pin.icon, pin.hex, pin.dpSize)

internal fun createFacilityBadgeBitmap(context: Context, text: String, hexColor: String, dpSize: Int): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (dpSize * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f

    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(hexColor)
    })
    canvas.drawCircle(radius, radius, radius - 2f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = android.graphics.Color.WHITE
    })
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = (if (text.length > 1) 10.5f else 14f) * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val yPos = radius - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, radius, yPos, textPaint)
    return bitmap
}

internal fun createFacilityUserDot(context: Context): Bitmap {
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

/** Chấm xanh + mũi tên hướng quay mặt. bearingDegrees: 0 = Bắc, theo chiều kim đồng hồ. */
internal fun createFacilityUserArrow(context: Context, bearingDegrees: Float): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (40 * density).toInt()
    val base = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(base)
    val cx = size / 2f
    val cy = size / 2f

    // Vòng sáng ngoài
    canvas.drawCircle(cx, cy, 12f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(70, 37, 99, 235)
    })
    canvas.drawCircle(cx, cy, 8f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    })
    canvas.drawCircle(cx, cy, 5.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#2563EB")
    })

    // Mũi tên hướng Bắc của bitmap (sẽ xoay theo bearing)
    val tipY = cy - 17f * density
    val arrow = Path().apply {
        moveTo(cx, tipY)
        lineTo(cx - 6.5f * density, cy - 5f * density)
        lineTo(cx, cy - 8f * density)
        lineTo(cx + 6.5f * density, cy - 5f * density)
        close()
    }
    canvas.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1D4ED8")
        style = Paint.Style.FILL
    })
    canvas.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    })

    if (bearingDegrees.isNaN()) return base
    val matrix = Matrix().apply { postRotate(bearingDegrees, cx, cy) }
    return Bitmap.createBitmap(base, 0, 0, size, size, matrix, true).also {
        if (it !== base) base.recycle()
    }
}
