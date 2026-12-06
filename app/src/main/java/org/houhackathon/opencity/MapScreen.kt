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

import android.widget.Toast
import androidx.compose.ui.layout.onSizeChanged
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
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
import kotlin.math.roundToInt

/** Chỉ dùng để mở bản đồ Hà Nội khi chưa có GPS. Không phải vị trí người dùng. */
private val HANOI_MAP_CENTER = LatLng(21.0285, 105.8542)
private const val MY_LOCATION_LABEL = "Vị trí của bạn"
private const val DEFAULT_ORIGIN_LABEL = "Chưa có GPS"

enum class MapCategory(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val themeColor: Color,
    val activeBg: Color
) {
    REPORTS(
        key = "reports",
        title = "Phản ánh",
        icon = Icons.Default.Place,
        themeColor = Color(0xFFEF4444),
        activeBg = Color(0xFFFEF2F2)
    ),
    AQI(
        key = "aqi",
        title = "Không khí",
        icon = Icons.Default.Air,
        themeColor = Color(0xFFD97706),
        activeBg = Color(0xFFFFFBEB)
    ),
    BUS(
        key = "bus",
        title = "Xe buýt",
        icon = Icons.Default.DirectionsBus,
        themeColor = Color(0xFF0284C7),
        activeBg = Color(0xFFEFF6FF)
    ),
    PARKING(
        key = "parking",
        title = "Đỗ xe",
        icon = Icons.Default.LocalParking,
        themeColor = Color(0xFF0284C7),
        activeBg = Color(0xFFE0F2FE)
    ),
    EDUCATION(
        key = "education",
        title = "Trường học",
        icon = Icons.Default.School,
        themeColor = Color(0xFF4F46E5),
        activeBg = Color(0xFFEEF2FF)
    ),
    HEALTHCARE(
        key = "healthcare",
        title = "Y tế",
        icon = Icons.Default.LocalHospital,
        themeColor = Color(0xFFE11D48),
        activeBg = Color(0xFFFFF1F2)
    ),
    TOURISM(
        key = "tourism",
        title = "Du lịch",
        icon = Icons.Default.Attractions,
        themeColor = Color(0xFFBE123C),
        activeBg = Color(0xFFFFF1F2)
    )
}

enum class GisLayer(
    val key: String,
    val title: String,
    val badgeLabel: String,
    val icon: ImageVector,
    val activeColor: Color,
    val activeBg: Color,
    val borderColor: Color
) {
    REPORTS(
        key = "reports",
        title = "Phản ánh",
        badgeLabel = "PHẢN ÁNH",
        icon = Icons.Default.Place,
        activeColor = Color(0xFFEF4444),
        activeBg = Color(0xFFFEF2F2),
        borderColor = Color(0xFFFECACA)
    ),
    PARKING(
        key = "parking",
        title = "Đỗ xe",
        badgeLabel = "ĐIỂM ĐỖ XE",
        icon = Icons.Default.LocalParking,
        activeColor = Color(0xFF0284C7),
        activeBg = Color(0xFFE0F2FE),
        borderColor = Color(0xFFBAE6FD)
    ),
    EDUCATION(
        key = "education",
        title = "Trường học",
        badgeLabel = "TRƯỜNG HỌC",
        icon = Icons.Default.School,
        activeColor = Color(0xFF4F46E5),
        activeBg = Color(0xFFEEF2FF),
        borderColor = Color(0xFFC7D2FE)
    ),
    HEALTHCARE(
        key = "healthcare",
        title = "Y tế",
        badgeLabel = "CƠ SỞ Y TẾ",
        icon = Icons.Default.LocalHospital,
        activeColor = Color(0xFFE11D48),
        activeBg = Color(0xFFFFF1F2),
        borderColor = Color(0xFFFECDD3)
    ),
    TOURISM(
        key = "tourism",
        title = "Du lịch",
        badgeLabel = "ĐIỂM DU LỊCH",
        icon = Icons.Default.Attractions,
        activeColor = Color(0xFFBE123C),
        activeBg = Color(0xFFFFF1F2),
        borderColor = Color(0xFFFECDD3)
    ),
    BUS_STOPS(
        key = "bus_stops",
        title = "Trạm buýt",
        badgeLabel = "TRẠM XE BUÝT",
        icon = Icons.Default.DirectionsBus,
        activeColor = Color(0xFF0284C7),
        activeBg = Color(0xFFEFF6FF),
        borderColor = Color(0xFFBFDBFE)
    ),
    AQI_SENSORS(
        key = "aqi_sensors",
        title = "Không khí",
        badgeLabel = "TRẠM KHÔNG KHÍ",
        icon = Icons.Default.Air,
        activeColor = Color(0xFFD97706),
        activeBg = Color(0xFFFFFBEB),
        borderColor = Color(0xFFFDE68A)
    )
}

data class BusRouteInfo(
    val code: String,
    val name: String,
    val startEnd: String,
    val operatingHours: String = "05:00 - 22:30",
    val interval: String = "10 - 15 phút",
    val fare: String = "7.000 đ"
)

val HANOI_BUS_ROUTES = listOf(
    BusRouteInfo("01", "Tuyến 01", "Bến xe Gia Lâm ⇄ Bến xe Yên Nghĩa", "05:00 - 21:00", "10 - 15 phút", "7.000 đ"),
    BusRouteInfo("02", "Tuyến 02", "Bác Cổ ⇄ Bến xe Yên Nghĩa", "05:00 - 22:30", "10 phút", "7.000 đ"),
    BusRouteInfo("07", "Tuyến 07", "Cầu Giấy ⇄ Sân bay Nội Bài", "05:00 - 21:35", "10 - 15 phút", "8.000 đ"),
    BusRouteInfo("26", "Tuyến 26", "Mai Động ⇄ SVĐ Quốc Gia", "05:00 - 22:30", "10 - 12 phút", "7.000 đ"),
    BusRouteInfo("32", "Tuyến 32", "Bến xe Giáp Bát ⇄ Nhổn", "05:05 - 22:30", "8 - 12 phút", "7.000 đ"),
    BusRouteInfo("34", "Tuyến 34", "Bến xe Mỹ Đình ⇄ Bến xe Gia Lâm", "05:07 - 21:00", "10 - 15 phút", "7.000 đ"),
    BusRouteInfo("BRT01", "BRT 01", "Kim Mã ⇄ Bến xe Yên Nghĩa", "05:00 - 22:00", "5 - 10 phút", "7.000 đ"),
    BusRouteInfo("86", "Tuyến 86", "Ga Hà Nội ⇄ Sân bay Nội Bài", "05:10 - 21:45", "25 - 30 phút", "45.000 đ"),
    BusRouteInfo("E01", "VinBus E01", "Bến xe Mỹ Đình ⇄ KĐT Ocean Park", "05:00 - 22:00", "12 - 15 phút", "8.000 đ"),
    BusRouteInfo("E03", "VinBus E03", "Cầu Diễn ⇄ KĐT Ocean Park", "05:00 - 22:00", "15 - 20 phút", "9.000 đ")
)

data class GisMapPoint(
    val id: String,
    val layer: GisLayer,
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val state: String = "",
    val isAlert: Boolean = false,
    val aqiValue: Int? = null,
    val aqiLevel: String = "",
    val aqiLabel: String = "",
    val routes: List<String> = emptyList(),
    val address: String = "",
    val category: String = "",
    val pm25: Double? = null,
    val pm10: Double? = null,
    val temperature: Double? = null,
    val humidity: Double? = null
)

private val reportStates = linkedMapOf(
    "submitted" to "Mới gửi",
    "triaged" to "Đã tiếp nhận",
    "assigned" to "Đang xử lý",
    "resolved" to "Đã hoàn tất"
)

private const val MAP_STYLE_POSITRON = "https://tiles.openfreemap.org/styles/positron"

private fun buildingTiltForZoom(zoom: Double): Double = when {
    zoom >= 15.0 -> 56.0
    zoom >= 14.0 -> 50.0
    zoom >= 13.0 -> 40.0
    zoom >= 12.2 -> 26.0
    else -> 0.0
}

private fun pitchedCamera(target: LatLng, zoom: Double, bearing: Double = -16.0): CameraPosition =
    CameraPosition.Builder()
        .target(target)
        .zoom(zoom)
        .tilt(buildingTiltForZoom(zoom))
        .bearing(bearing)
        .build()

private fun routeFitPoints(coords: List<LatLng>, origin: LatLng, dest: LatLng): List<LatLng> {
    val minLat = minOf(origin.latitude, dest.latitude) - 0.22
    val maxLat = maxOf(origin.latitude, dest.latitude) + 0.22
    val minLon = minOf(origin.longitude, dest.longitude) - 0.22
    val maxLon = maxOf(origin.longitude, dest.longitude) + 0.22
    val onRoute = coords.filter { it.latitude in minLat..maxLat && it.longitude in minLon..maxLon }
    return if (onRoute.size >= 2) onRoute else listOf(origin, dest)
}

/** Zoom vào vị trí xuất phát (người dùng), chừa chỗ cho bảng phía trên và bảng kết quả phía dưới. */
private fun MapLibreMap.focusOnStart(start: LatLng, topPx: Int, bottomPx: Int) {
    setPadding(0, topPx, 0, bottomPx)
    animateCamera(CameraUpdateFactory.newCameraPosition(pitchedCamera(start, 16.2)), 800)
}

private fun MapLibreMap.fitRouteBetween(points: List<LatLng>, topPx: Int, bottomPx: Int) {
    if (points.size < 2) return
    val bounds = LatLngBounds.Builder().apply { points.forEach { include(it) } }.build()
    setPadding(56, topPx, 56, bottomPx)
    animateCamera(
        CameraUpdateFactory.newLatLngBounds(bounds, 24),
        700,
        object : MapLibreMap.CancelableCallback {
            override fun onFinish() {
                val pos = cameraPosition
                val zoom = pos.zoom.coerceAtMost(15.2)
                val tilt = when {
                    zoom >= 14.6 -> 36.0
                    zoom >= 13.4 -> 26.0
                    zoom >= 12.2 -> 14.0
                    else -> 0.0
                }
                easeCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder(pos)
                            .zoom(zoom)
                            .tilt(tilt)
                            .bearing(-16.0)
                            .build()
                    ),
                    380
                )
            }

            override fun onCancel() {}
        }
    )
}

private fun MapLibreMap.easePitchForBuildings() {
    val current = cameraPosition
    val tilt = buildingTiltForZoom(current.zoom)
    if (kotlin.math.abs(current.tilt - tilt) < 6.0) return
    easeCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder(current)
                .tilt(tilt)
                .bearing(if (tilt > 0.0) -16.0 else current.bearing)
                .build()
        ),
        450
    )
}

private fun addOpenCity3dBuildings(style: Style) {
    if (style.getSource("openmaptiles") == null || style.getLayer("3d-buildings") != null) return
    val heightExpr = Expression.coalesce(Expression.get("render_height"), Expression.literal(12))
    val baseExpr = Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))
    val buildingsLayer = FillExtrusionLayer("3d-buildings", "openmaptiles").apply {
        sourceLayer = "building"
        minZoom = 12f
        setProperties(
            PropertyFactory.fillExtrusionColor(
                Expression.interpolate(
                    Expression.linear(),
                    heightExpr,
                    Expression.stop(0, Expression.color(android.graphics.Color.parseColor("#F4F6F8"))),
                    Expression.stop(18, Expression.color(android.graphics.Color.parseColor("#E4E8EE"))),
                    Expression.stop(45, Expression.color(android.graphics.Color.parseColor("#C5CED8"))),
                    Expression.stop(90, Expression.color(android.graphics.Color.parseColor("#8E9AAB"))),
                    Expression.stop(180, Expression.color(android.graphics.Color.parseColor("#5E6B7C")))
                )
            ),
            PropertyFactory.fillExtrusionHeight(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(12, Expression.literal(0)),
                    Expression.stop(13.4, heightExpr)
                )
            ),
            PropertyFactory.fillExtrusionBase(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(12, Expression.literal(0)),
                    Expression.stop(13.4, baseExpr)
                )
            ),
            PropertyFactory.fillExtrusionOpacity(0.92f)
        )
    }
    val firstLabelId = style.layers.firstOrNull { it is SymbolLayer }?.id
    if (firstLabelId != null) style.addLayerBelow(buildingsLayer, firstLabelId)
    else style.addLayer(buildingsLayer)
}

private fun foldVi(raw: String): String {
    val map = mapOf(
        'à' to 'a', 'á' to 'a', 'ạ' to 'a', 'ả' to 'a', 'ã' to 'a',
        'â' to 'a', 'ầ' to 'a', 'ấ' to 'a', 'ậ' to 'a', 'ẩ' to 'a', 'ẫ' to 'a',
        'ă' to 'a', 'ằ' to 'a', 'ắ' to 'a', 'ặ' to 'a', 'ẳ' to 'a', 'ẵ' to 'a',
        'è' to 'e', 'é' to 'e', 'ẹ' to 'e', 'ẻ' to 'e', 'ẽ' to 'e',
        'ê' to 'e', 'ề' to 'e', 'ế' to 'e', 'ệ' to 'e', 'ể' to 'e', 'ễ' to 'e',
        'ì' to 'i', 'í' to 'i', 'ị' to 'i', 'ỉ' to 'i', 'ĩ' to 'i',
        'ò' to 'o', 'ó' to 'o', 'ọ' to 'o', 'ỏ' to 'o', 'õ' to 'o',
        'ô' to 'o', 'ồ' to 'o', 'ố' to 'o', 'ộ' to 'o', 'ổ' to 'o', 'ỗ' to 'o',
        'ơ' to 'o', 'ờ' to 'o', 'ớ' to 'o', 'ợ' to 'o', 'ở' to 'o', 'ỡ' to 'o',
        'ù' to 'u', 'ú' to 'u', 'ụ' to 'u', 'ủ' to 'u', 'ũ' to 'u',
        'ư' to 'u', 'ừ' to 'u', 'ứ' to 'u', 'ự' to 'u', 'ử' to 'u', 'ữ' to 'u',
        'ỳ' to 'y', 'ý' to 'y', 'ỵ' to 'y', 'ỷ' to 'y', 'ỹ' to 'y',
        'đ' to 'd'
    )
    return buildString(raw.length) {
        raw.lowercase().forEach { ch -> append(map[ch] ?: ch) }
    }
}

private fun endpointSuggestions(
    draft: String,
    catalog: List<GreenPlaceSuggestion>,
    remote: List<FacilityRoutePoint>
): List<FacilityRoutePoint> {
    val q = draft.trim()
    if (q.isEmpty()) return emptyList()
    val qFold = foldVi(q)
    fun hit(pt: FacilityRoutePoint) =
        foldVi(pt.label).contains(qFold) || foldVi(pt.subtitle).contains(qFold)
    val local = catalog.asSequence().map { it.point }.filter(::hit).take(6).toList()
    // Đủ gợi ý local thì khỏi chờ Nominatim — search đỡ lag.
    if (local.size >= 5) return local.take(8)
    val extra = if (q.length >= 2) remote.asSequence().filter(::hit).take(5).toList() else emptyList()
    return (local + extra).distinctBy { "${it.lat},${it.lon},${it.label}" }.take(8)
}

@Composable
private fun MapEndpointField(
    label: String,
    value: String,
    placeholder: String,
    accent: Color,
    pinBackground: Color,
    squareDot: Boolean,
    onValueChange: (String) -> Unit,
    onFocused: () -> Unit,
    onCleared: () -> Unit,
    onPickOnMap: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, Color(0xFFE6E8EC))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(if (squareDot) RoundedCornerShape(2.dp) else CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                color = OpenCityColors.TextMuted,
                modifier = Modifier.width(62.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = OpenCityColors.TextLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = OpenCityColors.TextMain
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { state ->
                            if (state.isFocused) onFocused() else onCleared()
                        }
                )
            }
            Icon(
                Icons.Default.AddLocationAlt,
                contentDescription = "Chọn $label trên bản đồ",
                tint = accent,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(pinBackground)
                    .clickable { onPickOnMap() }
                    .padding(5.dp)
            )
        }
    }
}

@Composable
private fun MapSuggestionList(
    items: List<FacilityRoutePoint>,
    loading: Boolean,
    onPick: (FacilityRoutePoint) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, Color(0xFFE6E8EC))
    ) {
        Column {
            if (items.isEmpty()) {
                Text(
                    text = if (loading) "Đang tìm địa điểm..." else "Không thấy địa điểm phù hợp",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    fontSize = 13.sp,
                    color = OpenCityColors.TextMuted
                )
            }
            items.forEach { pt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(pt) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFF1F4B7A),
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pt.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = OpenCityColors.TextMain,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pt.subtitle.isNotBlank() && pt.subtitle != pt.label) {
                            Text(
                                text = pt.subtitle,
                                fontSize = 12.sp,
                                color = OpenCityColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MapScreen(
    api: ApiClient,
    revision: Int,
    onDetail: (String, String) -> Unit,
    onNavigate: ((String) -> Unit)? = null
) {
    var allPoints by remember { mutableStateOf<List<GisMapPoint>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }

    var currentCategory by remember { mutableStateOf(MapCategory.REPORTS) }

    var allLayersSelection by remember {
        mutableStateOf(
            setOf(
                GisLayer.REPORTS,
                GisLayer.PARKING,
                GisLayer.EDUCATION,
                GisLayer.HEALTHCARE,
                GisLayer.TOURISM,
                GisLayer.BUS_STOPS,
                GisLayer.AQI_SENSORS
            )
        )
    }

    var reportStatusFilter by remember { mutableStateOf("all") }

    var selectedBusRoute by remember { mutableStateOf<String?>(null) }
    var busRouteDirection by remember { mutableStateOf("forward") } // "forward" | "backward"
    var allBusRoutes by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedRouteDetail by remember { mutableStateOf<JSONObject?>(null) }
    var loadingRouteLine by remember { mutableStateOf(false) }
    var showRouteDetailModal by remember { mutableStateOf(false) }

    var selectedRadius by remember { mutableFloatStateOf(3.0f) } // 3.0f, 5.0f, 10.0f, 25.0f (Toàn TP)

    var aqiFilterLevel by remember { mutableStateOf("all") }

    var searchQuery by remember { mutableStateOf("") }
    var endpointFocus by remember { mutableStateOf<String?>(null) }
    var originDraft by remember { mutableStateOf("") }
    var destDraft by remember { mutableStateOf("") }
    var placeCatalog by remember { mutableStateOf<List<GreenPlaceSuggestion>>(emptyList()) }
    var addressHits by remember { mutableStateOf<List<FacilityRoutePoint>>(emptyList()) }
    var addressLoading by remember { mutableStateOf(false) }

    var selectedPoint by remember { mutableStateOf<GisMapPoint?>(null) }

    var isListExpanded by remember { mutableStateOf(false) }
    var listFilterTab by remember { mutableStateOf("all") }

    val scope = rememberCoroutineScope()
    var lastLoadedCenter by remember { mutableStateOf(HANOI_MAP_CENTER) }
    var currentCameraTarget by remember { mutableStateOf(HANOI_MAP_CENTER) }
    var showSearchThisArea by remember { mutableStateOf(false) }
    var isSearchingArea by remember { mutableStateOf(false) }

    var mapLibreMapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    val context = LocalContext.current
    var userCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var userHeading by remember { mutableFloatStateOf(Float.NaN) }
    var lastGpsBearingAt by remember { mutableLongStateOf(0L) }

    var routeOrigin by remember {
        mutableStateOf(
            FacilityRoutePoint(
                DEFAULT_ORIGIN_LABEL,
                HANOI_MAP_CENTER.latitude,
                HANOI_MAP_CENTER.longitude,
                "Bật định vị hoặc chọn điểm đi"
            )
        )
    }
    var routeDest by remember { mutableStateOf<FacilityRoutePoint?>(null) }
    var locationPermissionAsked by remember { mutableStateOf(false) }
    var routeProfile by remember { mutableStateOf("bus") } // "foot" | "driving" | "bus"
    var greenComparison by remember { mutableStateOf<GreenRouteComparison?>(null) }
    var busJourney by remember { mutableStateOf<BusJourney?>(null) }
    var routeJob by remember { mutableStateOf<Job?>(null) }
    var topOverlayPx by remember { mutableIntStateOf(0) }
    var bottomOverlayPx by remember { mutableIntStateOf(0) }
    var greenSelectedMode by remember { mutableStateOf("green") } // "green" | "fastest"
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var routingPanelOpen by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<String?>(null) } // "origin" | "dest" | null
    var pickingTarget by remember { mutableStateOf<String?>(null) } // "origin" | "dest" | null
    var showRouteSteps by remember { mutableStateOf(false) }
    var lastRerouteAt by remember { mutableLongStateOf(0L) }
    // Người dùng đã tự vuốt/zoom bản đồ: không tự kéo camera về vị trí họ nữa cho tới khi bắt đầu tuyến mới.
    var userControlsCamera by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun applyRealLocation(lat: Double, lon: Double, moveCamera: Boolean = true) {
        userCoords = lat to lon
        if (routeOrigin.label == MY_LOCATION_LABEL || routeOrigin.label == DEFAULT_ORIGIN_LABEL) {
            routeOrigin = FacilityRoutePoint(MY_LOCATION_LABEL, lat, lon, MY_LOCATION_LABEL)
        }
        if (moveCamera) {
            try {
                mapLibreMapRef?.animateCamera(
                    CameraUpdateFactory.newCameraPosition(pitchedCamera(LatLng(lat, lon), 15.0)),
                    500
                )
            } catch (_: Exception) {
            }
        }
    }

    val askLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            scope.launch {
                resolveFacilityLocation(context)?.let { applyRealLocation(it.first, it.second) }
                    ?: run { routeError = "Đã cấp quyền nhưng chưa có tín hiệu GPS. Thử ra chỗ thoáng hoặc bấm nút định vị." }
            }
        } else {
            routeError = "Chưa cấp quyền vị trí. Vào Cài đặt → Ứng dụng → OpenCity → Quyền → Vị trí."
        }
    }

    fun requestLocationPermissionOrLoad() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            scope.launch {
                resolveFacilityLocation(context)?.let { applyRealLocation(it.first, it.second) }
            }
            return
        }
        askLocationLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    // Xin quyền khi màn Bản đồ đã RESUMED — tránh gọi sớm nên dialog không hiện.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (locationPermissionAsked) return@repeatOnLifecycle
            locationPermissionAsked = true
            delay(300)
            requestLocationPermissionOrLoad()
        }
    }

    val catalogKey = userCoords?.let { "${(it.first * 50).toInt()}_${(it.second * 50).toInt()}" } ?: "default"
    LaunchedEffect(catalogKey) {
        // Gợi ý địa điểm: quanh GPS thật, chưa có thì quanh trung tâm Hà Nội để vẫn duyệt được dữ liệu demo.
        val coords = userCoords ?: (HANOI_MAP_CENTER.latitude to HANOI_MAP_CENTER.longitude)
        placeCatalog = runCatching { loadOpenCityPlaceSuggestions(api, coords) }.getOrDefault(placeCatalog)
    }
    LaunchedEffect(endpointFocus, originDraft, destDraft, placeCatalog) {
        val q = (if (endpointFocus == "dest") destDraft else originDraft).trim()
        if (endpointFocus == null || q.length < 2) {
            addressHits = emptyList()
            addressLoading = false
            return@LaunchedEffect
        }
        // Local hiện ngay; Nominatim chỉ gọi khi local ít kết quả và đã dừng gõ.
        val localCount = endpointSuggestions(q, placeCatalog, emptyList()).size
        if (localCount >= 5) {
            addressHits = emptyList()
            addressLoading = false
            return@LaunchedEffect
        }
        delay(550)
        addressLoading = true
        addressHits = runCatching { searchNominatimPlaces(q) }.getOrDefault(emptyList())
        addressLoading = false
    }

    val aqiSamples = remember(allPoints) {
        allPoints.mapNotNull { pt ->
            if (pt.layer == GisLayer.AQI_SENSORS && pt.aqiValue != null) {
                AqiStationSample(pt.id, pt.title, pt.lat, pt.lon, pt.aqiValue)
            } else null
        }
    }

    fun startGreenRouteTo(
        dest: FacilityRoutePoint,
        prof: String = routeProfile,
        originOverride: FacilityRoutePoint? = null
    ) {
        val origin = originOverride ?: if (routeOrigin.label == MY_LOCATION_LABEL) {
            val c = userCoords
            if (c == null) {
                routingPanelOpen = true
                routeError = "Chưa lấy được GPS. Cho phép định vị hoặc chọn điểm đi trên bản đồ."
                return
            }
            FacilityRoutePoint(MY_LOCATION_LABEL, c.first, c.second, MY_LOCATION_LABEL)
        } else {
            routeOrigin
        }
        routeOrigin = origin
        routeDest = dest
        routeProfile = prof
        userControlsCamera = false
        routingPanelOpen = true
        selectedPoint = null
        isListExpanded = false
        showRouteSteps = false
        routeError = null
        busJourney = null
        if (prof == "bus") {
            greenComparison = null
            selectedBusRoute = null
        }
        routeJob?.cancel()
        routeJob = scope.launch {
            routeLoading = true
            try {
                if (prof == "bus") {
                    busJourney = planBusJourney(api, origin, dest)
                } else {
                    greenComparison = computeGreenRouteComparison(origin, dest, prof, aqiSamples)
                    greenSelectedMode = "green"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                routeError = e.message ?: "Không tìm được đường đi"
            }
            routeLoading = false
        }
    }

    // Ở mục Xe buýt thì mọi chỉ đường mặc định đi bằng buýt.
    LaunchedEffect(currentCategory) {
        val dest = routeDest
        if (currentCategory == MapCategory.BUS) {
            if (dest != null && busJourney == null) startGreenRouteTo(dest, "bus") else routeProfile = "bus"
        } else if (dest == null) {
            routeProfile = "bus"
        }
    }

    // Chọn xem một tuyến cụ thể thì đóng hành trình đang chỉ đường.
    LaunchedEffect(selectedBusRoute) {
        if (selectedBusRoute != null && routeProfile == "bus") {
            routeJob?.cancel()
            routeLoading = false
            routeError = null
            busJourney = null
            routeDest = null
        }
    }

    DeviceHeadingTracker(enabled = userCoords != null) { heading ->
        if (System.currentTimeMillis() - lastGpsBearingAt > 2500L) {
            userHeading = heading
        }
    }

    LiveLocationTracker(
        enabled = true,
        onGpsBearingUpdate = { bearing ->
            lastGpsBearingAt = System.currentTimeMillis()
            userHeading = bearing
        }
    ) { lat, lon ->
        applyRealLocation(lat, lon, moveCamera = false)
        val comp = greenComparison
        val dest = routeDest
        if (comp != null && dest != null && routeOrigin.label == MY_LOCATION_LABEL && !routeLoading) {
            val active = if (greenSelectedMode == "green") comp.greenRoute else comp.fastestRoute
            val offRouteMeters = distanceToRouteMeters(lat, lon, active.coords)
            val now = System.currentTimeMillis()
            if (offRouteMeters > 55.0 && now - lastRerouteAt > 10_000L) {
                lastRerouteAt = now
                val origin = FacilityRoutePoint(MY_LOCATION_LABEL, lat, lon, MY_LOCATION_LABEL)
                routeOrigin = origin
                scope.launch {
                    runCatching {
                        greenComparison = computeGreenRouteComparison(origin, dest, routeProfile, aqiSamples)
                    }
                }
            }
        }
    }

    LaunchedEffect(revision, reload) {
        if (userCoords == null) {
            userCoords = resolveFacilityLocation(context)
        }
        loading = true
        try {
            val reportList = try {
                val reps = api.list("/reports").mapNotNull { it.asReportPoint() }
                val alerts = api.list("/bulletins")
                    .filter { it.text("category") == "alert" }
                    .mapNotNull { it.asBulletinPoint() }
                reps + alerts
            } catch (_: Exception) {
                try {
                    api.list("/bulletins")
                        .filter { it.text("category") == "alert" }
                        .mapNotNull { it.asBulletinPoint() }
                } catch (_: Exception) {
                    emptyList()
                }
            }

            val busStopList = try {
                val stopsJson = api.list("/bus/stops")
                stopsJson.mapNotNull { it.asBusStopPoint() }
            } catch (_: Exception) {
                emptyList()
            }

            val aqiList = try {
                val stationsJson = api.list("/air-quality/stations")
                stationsJson.mapNotNull { it.asAqiPoint() }
            } catch (_: Exception) {
                emptyList()
            }

            val parkingList = try {
                api.list("/parking").mapNotNull { it.asUrbanPlacePoint(GisLayer.PARKING, "Điểm đỗ xe") }
            } catch (_: Exception) {
                emptyList()
            }

            val educationList = try {
                api.list("/facilities?facility_type=education").mapNotNull { it.asUrbanPlacePoint(GisLayer.EDUCATION, "Trường học") }
            } catch (_: Exception) {
                emptyList()
            }

            val healthcareList = try {
                api.list("/facilities?facility_type=healthcare").mapNotNull { it.asUrbanPlacePoint(GisLayer.HEALTHCARE, "Cơ sở y tế") }
            } catch (_: Exception) {
                emptyList()
            }

            val tourismList = try {
                api.list("/tourism/destinations").mapNotNull { it.asUrbanPlacePoint(GisLayer.TOURISM, "Điểm du lịch") }
            } catch (_: Exception) {
                emptyList()
            }

            allPoints = reportList + parkingList + educationList + healthcareList + tourismList + busStopList + aqiList

            val busRoutesList = try {
                api.list("/bus/routes")
            } catch (_: Exception) {
                emptyList()
            }
            allBusRoutes = busRoutesList
        } catch (_: Exception) {
        } finally {
            loading = false
        }
    }

    LaunchedEffect(selectedBusRoute) {
        if (selectedBusRoute == null || selectedBusRoute == "all") {
            selectedRouteDetail = null
            return@LaunchedEffect
        }
        loadingRouteLine = true
        try {
            val rObj = allBusRoutes.find { it.optString("route_number").equals(selectedBusRoute, ignoreCase = true) }
            val rId = rObj?.optString("id") ?: "hn-bus-${selectedBusRoute?.lowercase()}"
            val d = api.item("/bus/routes/$rId")
            selectedRouteDetail = d
        } catch (_: Exception) {
        } finally {
            loadingRouteLine = false
        }
    }

    val visiblePoints = remember(
        allPoints,
        currentCategory,
        allLayersSelection,
        reportStatusFilter,
        selectedBusRoute,
        aqiFilterLevel,
        searchQuery,
        selectedRouteDetail,
        busRouteDirection,
        selectedRadius
    ) {
        if (currentCategory == MapCategory.BUS && selectedBusRoute != null && selectedBusRoute != "all") {
            val pathStopsArr = if (busRouteDirection == "forward") {
                selectedRouteDetail?.optJSONArray("forward_stops")
            } else {
                selectedRouteDetail?.optJSONArray("backward_stops")
            }
            if (pathStopsArr != null && pathStopsArr.length() > 0) {
                val stopsList = mutableListOf<GisMapPoint>()
                for (i in 0 until pathStopsArr.length()) {
                    val s = pathStopsArr.optJSONObject(i) ?: continue
                    val sLat = s.optDouble("latitude")
                    val sLng = s.optDouble("longitude")
                    if (sLat == 0.0 || sLng == 0.0) continue
                    val order = s.optInt("stop_order", i + 1)
                    val sName = s.optString("name")
                    val sAddr = s.optString("address", "Hà Nội")
                    stopsList.add(
                        GisMapPoint(
                            id = s.optString("stop_id", "route-$selectedBusRoute-stop-$order"),
                            layer = GisLayer.BUS_STOPS,
                            title = sName,
                            subtitle = "Trạm #$order • Tuyến $selectedBusRoute",
                            lat = sLat,
                            lon = sLng,
                            address = sAddr,
                            routes = listOf(selectedBusRoute!!)
                        )
                    )
                }
                if (searchQuery.isBlank()) {
                    stopsList
                } else {
                    val q = searchQuery.trim().lowercase()
                    stopsList.filter {
                        it.title.lowercase().contains(q) ||
                            it.subtitle.lowercase().contains(q) ||
                            it.address.lowercase().contains(q)
                    }
                }
            } else {
                allPoints.filter { pt ->
                    pt.layer == GisLayer.BUS_STOPS && pt.routes.any { it.equals(selectedBusRoute, ignoreCase = true) }
                }
            }
        } else {
            allPoints.filter { pt ->
                val categoryMatches = when (currentCategory) {
                    MapCategory.REPORTS -> pt.layer == GisLayer.REPORTS
                    MapCategory.BUS -> pt.layer == GisLayer.BUS_STOPS
                    MapCategory.AQI -> pt.layer == GisLayer.AQI_SENSORS
                    MapCategory.PARKING -> pt.layer == GisLayer.PARKING
                    MapCategory.EDUCATION -> pt.layer == GisLayer.EDUCATION
                    MapCategory.HEALTHCARE -> pt.layer == GisLayer.HEALTHCARE
                    MapCategory.TOURISM -> pt.layer == GisLayer.TOURISM
                }
                if (!categoryMatches) return@filter false

                val subFilterMatches = when (currentCategory) {
                    MapCategory.REPORTS -> {
                        when (reportStatusFilter) {
                            "all" -> true
                            "alert" -> pt.isAlert
                            else -> pt.state == reportStatusFilter
                        }
                    }
                    MapCategory.BUS -> {
                        if (selectedBusRoute == null || selectedBusRoute == "all") {
                            true
                        } else {
                            pt.routes.any { it.equals(selectedBusRoute, ignoreCase = true) }
                        }
                    }
                    MapCategory.AQI -> {
                        val aqi = pt.aqiValue
                        when (aqiFilterLevel) {
                            "good" -> aqi != null && aqi <= 50
                            "moderate" -> aqi != null && aqi in 51..100
                            "unhealthy" -> aqi != null && aqi > 100
                            else -> true
                        }
                    }
                    MapCategory.PARKING, MapCategory.EDUCATION, MapCategory.HEALTHCARE, MapCategory.TOURISM -> true
                }
                if (!subFilterMatches) return@filter false

                if (selectedRadius < 25f && currentCategory in setOf(MapCategory.BUS, MapCategory.PARKING, MapCategory.EDUCATION, MapCategory.HEALTHCARE, MapCategory.TOURISM)) {
                    val ref = userCoords ?: (HANOI_MAP_CENTER.latitude to HANOI_MAP_CENTER.longitude)
                    val d = calcDistanceKm(pt.lat, pt.lon, ref.first, ref.second)
                    if (d > selectedRadius) return@filter false
                }

                if (searchQuery.isBlank()) {
                    true
                } else {
                    val q = searchQuery.trim().lowercase()
                    pt.title.lowercase().contains(q) ||
                        pt.subtitle.lowercase().contains(q) ||
                        pt.address.lowercase().contains(q) ||
                        pt.routes.any { it.lowercase().contains(q) }
                }
            }
        }
    }

    val currentRouteCoords = remember(selectedRouteDetail, busRouteDirection, selectedBusRoute, visiblePoints, currentCategory) {
        if (currentCategory != MapCategory.BUS || selectedBusRoute == null || selectedBusRoute == "all") {
            emptyList()
        } else {
            val pathKey = if (busRouteDirection == "forward") "forward_path" else "backward_path"
            val pathArr = selectedRouteDetail?.optJSONArray(pathKey)
            if (pathArr != null && pathArr.length() > 0) {
                val list = mutableListOf<LatLng>()
                for (i in 0 until pathArr.length()) {
                    val pt = pathArr.optJSONArray(i) ?: continue
                    list.add(LatLng(pt.optDouble(1), pt.optDouble(0)))
                }
                list
            } else {
                val routeStops = visiblePoints.filter { pt ->
                    pt.layer == GisLayer.BUS_STOPS && pt.routes.any { it.equals(selectedBusRoute, ignoreCase = true) }
                }
                routeStops.map { LatLng(it.lat, it.lon) }
            }
        }
    }

    val currentRouteColor = remember(selectedRouteDetail) {
        selectedRouteDetail?.optString("color")?.takeIf { it.isNotBlank() } ?: "#0284C7"
    }

    LaunchedEffect(currentRouteCoords, mapLibreMapRef, currentCategory) {
        if (currentCategory == MapCategory.BUS && currentRouteCoords.size >= 2) {
            val map = mapLibreMapRef ?: return@LaunchedEffect
            try {
                val boundsBuilder = LatLngBounds.Builder()
                currentRouteCoords.forEach { boundsBuilder.include(it) }
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 120),
                    700,
                    object : MapLibreMap.CancelableCallback {
                        override fun onFinish() { map.easePitchForBuildings() }
                        override fun onCancel() {}
                    }
                )
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(selectedRadius, mapLibreMapRef, userCoords != null, routeDest == null) {
        // Đang chỉ đường thì camera do lộ trình quyết định, không kéo về vị trí hiện tại.
        // Chỉ căn lại khi đổi bán kính hoặc lần đầu có GPS, không chạy lại mỗi lần vị trí nhúc nhích.
        if (routeDest != null || userControlsCamera) return@LaunchedEffect
        if (selectedBusRoute == null || selectedBusRoute == "all") {
            val map = mapLibreMapRef ?: return@LaunchedEffect
            val targetZoom = when {
                selectedRadius <= 3.5f -> 14.2
                selectedRadius <= 5.5f -> 13.2
                selectedRadius <= 12f -> 12.2
                else -> 11.0
            }
            val center = userCoords?.let { LatLng(it.first, it.second) } ?: HANOI_MAP_CENTER
            try {
                map.animateCamera(
                    CameraUpdateFactory.newCameraPosition(pitchedCamera(center, targetZoom)),
                    500
                )
            } catch (_: Exception) {
            }
        }
    }

    val reportsCount = remember(allPoints) { allPoints.count { it.layer == GisLayer.REPORTS } }
    val busStopsCount = remember(allPoints) { allPoints.count { it.layer == GisLayer.BUS_STOPS } }
    val aqiSensorsCount = remember(allPoints) { allPoints.count { it.layer == GisLayer.AQI_SENSORS } }

    Box(modifier = Modifier.fillMaxSize()) {
        GisMapLibreView(
            points = visiblePoints,
            selectedPoint = selectedPoint,
            userCoords = userCoords,
            userHeading = userHeading,
            showAqiZones = (currentCategory == MapCategory.AQI || (greenComparison != null && pickingTarget == null)),
            routeCoordinates = if (currentCategory == MapCategory.BUS && pickingTarget == null) currentRouteCoords else emptyList(),
            routeColorHex = currentRouteColor,
            greenComparison = if (pickingTarget == null) greenComparison else null,
            busJourney = if (pickingTarget == null) busJourney else null,
            topOverlayPx = topOverlayPx,
            bottomOverlayPx = bottomOverlayPx,
            routeProfile = routeProfile,
            greenSelectedMode = greenSelectedMode,
            routeOrigin = if (pickingTarget != "origin") routeOrigin else null,
            routeDest = if (pickingTarget != "dest") routeDest else null,
            isPicking = pickingTarget != null,
            userControlsCamera = userControlsCamera,
            onUserCameraGesture = { userControlsCamera = true },
            onMapReady = { map -> mapLibreMapRef = map },
            onMarkerClick = { point ->
                selectedPoint = point
                isListExpanded = false
            },
            onCameraMoved = { lat, lon, _ ->
                val dist = calcDistanceKm(lat, lon, lastLoadedCenter.latitude, lastLoadedCenter.longitude)
                if (selectedRadius >= 25f && dist >= 3.0 && !isSearchingArea) {
                    showSearchThisArea = true
                }
                currentCameraTarget = LatLng(lat, lon)
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = showSearchThisArea,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 220.dp)
        ) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(enabled = !isSearchingArea) {
                        scope.launch {
                            isSearchingArea = true
                            try {
                                val tLat = currentCameraTarget.latitude
                                val tLon = currentCameraTarget.longitude
                                val stopsJson = api.list("/bus/stops?radius_km=4.5&lat=$tLat&lng=$tLon")
                                val newStops = stopsJson.mapNotNull { it.asBusStopPoint() }
                                if (newStops.isNotEmpty()) {
                                    allPoints = (allPoints + newStops).distinctBy { it.id }
                                }
                                lastLoadedCenter = currentCameraTarget
                                showSearchThisArea = false
                            } catch (_: Exception) {
                            } finally {
                                isSearchingArea = false
                            }
                        }
                    },
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 6.dp,
                border = BorderStroke(1.2.dp, Color(0xFF0284C7))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSearchingArea) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF0284C7)
                        )
                        Text(
                            text = "Đang quét dữ liệu khu vực...",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0284C7)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "🔍 Tìm kiếm ở khu vực này",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0284C7)
                        )
                    }
                }
            }
        }

        if (pickingTarget != null) {
            val isOriginPick = pickingTarget == "origin"
            val pickAccent = if (isOriginPick) Color(0xFF059669) else Color(0xFFE11D48)

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(color = Color.White, shape = CircleShape, shadowElevation = 6.dp) {
                    IconButton(onClick = { pickingTarget = null }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = OpenCityColors.TextMain)
                    }
                }

                Surface(color = Color.White.copy(alpha = 0.96f), shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp) {
                    Text(
                        text = if (isOriginPick) "Kéo bản đồ chọn Điểm đi" else "Kéo bản đồ chọn Điểm đến",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextMain,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Surface(color = Color.White, shape = CircleShape, shadowElevation = 6.dp) {
                    IconButton(
                        onClick = {
                            val c = userCoords
                            if (c != null) {
                                mapLibreMapRef?.animateCamera(
                                    CameraUpdateFactory.newCameraPosition(pitchedCamera(LatLng(c.first, c.second), 15.5)),
                                    450
                                )
                            } else {
                                requestLocationPermissionOrLoad()
                            }
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Vị trí của bạn", tint = OpenCityColors.TextMain)
                    }
                }
            }

            Box(modifier = Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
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

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp),
                color = Color.White,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 10.dp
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
                            .background(Color(0xFFCBD5E1))
                    )
                    Text(
                        text = "Di chuyển bản đồ để điều chỉnh vị trí ngắm chọn",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = OpenCityColors.TextSecondary
                    )
                    Button(
                        onClick = {
                            val target = mapLibreMapRef?.cameraPosition?.target
                            if (target != null) {
                                val pt = FacilityRoutePoint(
                                    label = if (isOriginPick) "Điểm đi đã chọn" else "Điểm đến đã chọn",
                                    lat = target.latitude,
                                    lon = target.longitude,
                                    subtitle = String.format("%.4f, %.4f", target.latitude, target.longitude)
                                )
                                if (isOriginPick) {
                                    routeOrigin = pt
                                    routeDest?.let { startGreenRouteTo(it, routeProfile, pt) }
                                } else {
                                    startGreenRouteTo(pt)
                                }
                            }
                            pickingTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = pickAccent),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("CHỌN ĐỊA ĐIỂM", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        if (pickingTarget == null) Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topOverlayPx = it.height }
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            if (userCoords == null && pickingTarget == null) {
                Surface(
                    color = Color(0xFFFFF7ED),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable { requestLocationPermissionOrLoad() }
                ) {
                    Text(
                        text = "Chưa có GPS — đang xem tổng quan Hà Nội (không phải vị trí của bạn). Chạm để cấp quyền định vị.",
                        fontSize = 11.sp,
                        color = Color(0xFF9A3412),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            MapEndpointField(
                label = "Điểm đi",
                value = if (endpointFocus == "origin") originDraft else routeOrigin.label,
                placeholder = "Nhập điểm đi",
                accent = Color(0xFF1F4B7A),
                pinBackground = Color(0xFFE8EEF4),
                squareDot = false,
                onValueChange = { next ->
                    val cleaned = if (endpointFocus != "origin" && next.startsWith(routeOrigin.label)) {
                        next.removePrefix(routeOrigin.label)
                    } else next
                    endpointFocus = "origin"
                    originDraft = cleaned
                },
                onFocused = {
                    if (endpointFocus != "origin") {
                        endpointFocus = "origin"
                        originDraft = ""
                    }
                },
                onCleared = {
                    if (endpointFocus == "origin") endpointFocus = null
                },
                onPickOnMap = {
                    focusManager.clearFocus()
                    endpointFocus = null
                    pickingTarget = "origin"
                }
            )
            if (endpointFocus == "origin" && originDraft.isNotBlank()) {
                MapSuggestionList(
                    items = endpointSuggestions(originDraft, placeCatalog, addressHits),
                    loading = addressLoading,
                    onPick = { pt ->
                        focusManager.clearFocus()
                        endpointFocus = null
                        originDraft = ""
                        routeOrigin = pt
                        routeDest?.let { startGreenRouteTo(it, routeProfile, pt) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
            MapEndpointField(
                label = "Điểm đến",
                value = if (endpointFocus == "dest") destDraft else (routeDest?.label ?: ""),
                placeholder = "Nhập điểm đến",
                accent = Color(0xFFC2410C),
                pinBackground = Color(0xFFFFF1E8),
                squareDot = true,
                onValueChange = { next ->
                    val current = routeDest?.label ?: ""
                    val cleaned = if (endpointFocus != "dest" && current.isNotEmpty() && next.startsWith(current)) {
                        next.removePrefix(current)
                    } else next
                    endpointFocus = "dest"
                    destDraft = cleaned
                },
                onFocused = {
                    if (endpointFocus != "dest") {
                        endpointFocus = "dest"
                        destDraft = ""
                    }
                },
                onCleared = {
                    if (endpointFocus == "dest") endpointFocus = null
                },
                onPickOnMap = {
                    focusManager.clearFocus()
                    endpointFocus = null
                    pickingTarget = "dest"
                }
            )
            if (endpointFocus == "dest" && destDraft.isNotBlank()) {
                MapSuggestionList(
                    items = endpointSuggestions(destDraft, placeCatalog, addressHits),
                    loading = addressLoading,
                    onPick = { pt ->
                        focusManager.clearFocus()
                        endpointFocus = null
                        destDraft = ""
                        startGreenRouteTo(pt)
                    }
                )
            }

            if (busJourney == null) {
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentCategory in setOf(MapCategory.BUS, MapCategory.PARKING, MapCategory.EDUCATION, MapCategory.HEALTHCARE, MapCategory.TOURISM)) {
                        val radiusLabel = if (selectedRadius >= 25f) "Toàn TP" else "${selectedRadius.toInt()} km"
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    selectedRadius = when {
                                        selectedRadius < 4f -> 5.0f
                                        selectedRadius < 8f -> 10.0f
                                        selectedRadius < 20f -> 25.0f
                                        else -> 3.0f
                                    }
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(0.5.dp, Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = radiusLabel,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OpenCityColors.TextMain
                            )
                        }
                    }
                    MapCategory.entries.forEach { cat ->
                        val isSelected = currentCategory == cat
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    if (cat != MapCategory.BUS) {
                                        selectedBusRoute = null
                                    }
                                    currentCategory = cat
                                    selectedPoint = null
                                    isListExpanded = false
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) Color(0xFF0F172A) else Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(0.5.dp, if (isSelected) Color(0xFF0F172A) else Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else cat.themeColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = cat.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else OpenCityColors.TextMain,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                when (currentCategory) {
                    MapCategory.PARKING, MapCategory.EDUCATION, MapCategory.HEALTHCARE, MapCategory.TOURISM -> {}

                    MapCategory.REPORTS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "all" to "Tất cả ($reportsCount)",
                                "submitted" to "Mới gửi",
                                "assigned" to "Đang xử lý",
                                "resolved" to "Đã hoàn tất",
                                "alert" to "Cảnh báo"
                            ).forEach { (stKey, stLabel) ->
                                val isSel = reportStatusFilter == stKey
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { reportStatusFilter = stKey },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSel) Color(0xFF0F172A) else Color.White,
                                    border = BorderStroke(0.5.dp, if (isSel) Color(0xFF0F172A) else Color(0xFFE2E8F0)),
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        text = stLabel,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else OpenCityColors.TextMain
                                    )
                                }
                            }

                            if (onNavigate != null) {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onNavigate("new-report") },
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFF0284C7),
                                    shadowElevation = 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Text(text = "Gửi phản ánh", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    MapCategory.BUS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val isAllSelected = selectedBusRoute == null || selectedBusRoute == "all"
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { selectedBusRoute = null },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isAllSelected) Color(0xFF0284C7) else Color.White.copy(alpha = 0.95f),
                                    border = BorderStroke(1.dp, if (isAllSelected) Color(0xFF0284C7) else Color(0xFFCBD5E1)),
                                    shadowElevation = if (isAllSelected) 3.dp else 1.dp
                                ) {
                                    Text(
                                        text = "Tất cả trạm",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        fontSize = 11.sp,
                                        fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isAllSelected) Color.White else OpenCityColors.TextMain
                                    )
                                }

                                HANOI_BUS_ROUTES.forEach { r ->
                                    val isSel = selectedBusRoute == r.code
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable {
                                                 selectedBusRoute = if (isSel) null else r.code
                                            },
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isSel) Color(0xFF0284C7) else Color.White.copy(alpha = 0.95f),
                                        border = BorderStroke(1.dp, if (isSel) Color(0xFF0284C7) else Color(0xFFCBD5E1)),
                                        shadowElevation = if (isSel) 3.dp else 1.dp
                                    ) {
                                        Text(
                                            text = r.name,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) Color.White else OpenCityColors.TextMain
                                        )
                                    }
                                }
                            }

                            if (selectedBusRoute == null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.95f),
                                        shape = RoundedCornerShape(20.dp),
                                        shadowElevation = 3.dp,
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(imageVector = Icons.Default.DirectionsBus, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                                            Text(
                                                text = "${visiblePoints.size} trạm dừng (${if (selectedRadius >= 25f) "Toàn TP" else "${selectedRadius.toInt()} km"})",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = OpenCityColors.TextMain
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        listOf(3.0f to "3km", 5.0f to "5km", 10.0f to "10km", 25.0f to "Toàn TP").forEach { (r, label) ->
                                            val isSel = Math.abs(selectedRadius - r) < 0.1f
                                            Surface(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { selectedRadius = r },
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSel) Color(0xFF0284C7) else Color.White.copy(alpha = 0.92f),
                                                border = BorderStroke(1.dp, if (isSel) Color(0xFF0284C7) else Color(0xFFCBD5E1)),
                                                shadowElevation = if (isSel) 2.dp else 1.dp
                                            ) {
                                                Text(
                                                    text = label,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                    fontSize = 10.5.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSel) Color.White else Color(0xFF475569)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val activeRouteCode = selectedBusRoute
                            val activeRouteInfo = HANOI_BUS_ROUTES.firstOrNull { it.code == activeRouteCode }
                            if (activeRouteCode != null) {
                                val routeName = activeRouteInfo?.name ?: "Tuyến $activeRouteCode"
                                val routeStartEnd = activeRouteInfo?.startEnd ?: selectedRouteDetail?.optString("name") ?: "Lộ trình tuyến xe buýt"
                                val routeHours = activeRouteInfo?.operatingHours ?: selectedRouteDetail?.optString("operating_hours")?.let { formatBusHours(it) } ?: "05:00 - 21:00"
                                val routeFare = activeRouteInfo?.fare ?: selectedRouteDetail?.optString("fare")?.let { formatBusFare(it) } ?: "10.000 đ"
                                val fwdCount = selectedRouteDetail?.optJSONArray("forward_stops")?.length() ?: 38
                                val bwdCount = selectedRouteDetail?.optJSONArray("backward_stops")?.length() ?: 38

                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(32.dp)
                                            .background(Color.White, RoundedCornerShape(16.dp))
                                            .border(BorderStroke(1.dp, Color(0xFFCBD5E1)), RoundedCornerShape(16.dp))
                                            .padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val isFwd = busRouteDirection == "forward"
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { busRouteDirection = "forward" },
                                            color = if (isFwd) Color(0xFF0284C7) else Color.Transparent,
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "▶ Chiều đi ($fwdCount trạm)",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isFwd) Color.White else Color(0xFF334155)
                                                )
                                            }
                                        }
                                        val isBwd = busRouteDirection == "backward"
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { busRouteDirection = "backward" },
                                            color = if (isBwd) Color(0xFF0284C7) else Color.Transparent,
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "◀ Chiều về ($bwdCount trạm)",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isBwd) Color.White else Color(0xFF334155)
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFEFF6FF),
                                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                        shadowElevation = 2.dp
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(imageVector = Icons.Default.DirectionsBus, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                                                    Text(
                                                        text = "$routeName: $routeStartEnd",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF1E40AF),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { selectedBusRoute = null },
                                                    modifier = Modifier.size(20.dp)
                                                ) {
                                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Bỏ lọc", tint = Color(0xFF64748B), modifier = Modifier.size(14.dp))
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "$routeHours • $routeFare",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF2563EB),
                                                    fontWeight = FontWeight.Medium
                                                )

                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Surface(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable { showRouteDetailModal = true },
                                                        color = Color(0xFF0284C7),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(imageVector = Icons.Default.FormatListNumbered, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                            Text(text = "Lịch trình trạm", fontSize = 9.5.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                                        }
                                                    }

                                                    Surface(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable { onNavigate?.invoke("bus-routes") },
                                                        color = Color.White,
                                                        border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(imageVector = Icons.Default.AltRoute, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(12.dp))
                                                            Text(text = "Mạng lưới Bus ➔", fontSize = 9.5.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MapCategory.AQI -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "all" to "Tất cả ($aqiSensorsCount)",
                                "good" to "Tốt (<50)",
                                "moderate" to "Trung bình (51-100)",
                                "unhealthy" to "Kém (>100)"
                            ).forEach { (aqiKey, aqiLabel) ->
                                val isSel = aqiFilterLevel == aqiKey
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { aqiFilterLevel = aqiKey },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSel) Color(0xFFD97706) else Color.White,
                                    border = BorderStroke(0.5.dp, if (isSel) Color(0xFFD97706) else Color(0xFFE2E8F0)),
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        text = aqiLabel,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else OpenCityColors.TextMain
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pickingTarget == null) Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 12.dp,
                    bottom = when {
                        busJourney != null -> with(LocalDensity.current) { bottomOverlayPx.toDp() } + 12.dp
                        greenComparison != null || selectedPoint != null -> 210.dp
                        else -> 68.dp
                    }
                ),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FloatingActionMapButton(
                icon = Icons.Default.Add,
                contentDescription = "Phóng to",
                onClick = {
                    userControlsCamera = true
                    mapLibreMapRef?.animateCamera(CameraUpdateFactory.zoomIn(), 250)
                }
            )
            FloatingActionMapButton(
                icon = Icons.Default.Remove,
                contentDescription = "Thu nhỏ",
                onClick = {
                    userControlsCamera = true
                    mapLibreMapRef?.animateCamera(CameraUpdateFactory.zoomOut(), 250)
                }
            )
            FloatingActionMapButton(
                icon = Icons.Default.MyLocation,
                contentDescription = "Vị trí của bạn",
                onClick = {
                    val coords = userCoords
                    if (coords != null) {
                        mapLibreMapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                pitchedCamera(LatLng(coords.first, coords.second), 14.5)
                            ),
                            400
                        )
                    } else {
                        requestLocationPermissionOrLoad()
                    }
                }
            )
            FloatingActionMapButton(
                icon = Icons.Default.Refresh,
                contentDescription = "Tải lại",
                onClick = { reload++ }
            )
        }

        if (pickingTarget == null) Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomOverlayPx = it.height }
        ) {
            if (routeLoading || greenComparison != null || busJourney != null || routeError != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    shadowElevation = 10.dp,
                    border = BorderStroke(0.5.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = routeDest?.label ?: "Đang tìm đường...",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OpenCityColors.TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Từ: ${routeOrigin.label}",
                                    fontSize = 11.sp,
                                    color = OpenCityColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(
                                    selected = routeProfile == "bus",
                                    onClick = { routeDest?.let { startGreenRouteTo(it, "bus") } },
                                    label = { Text("Xe buýt", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = routeProfile == "foot",
                                    onClick = { routeDest?.let { startGreenRouteTo(it, "foot") } },
                                    label = { Text("Đi bộ", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = routeProfile == "driving",
                                    onClick = { routeDest?.let { startGreenRouteTo(it, "driving") } },
                                    label = { Text("Xe cộ", fontSize = 11.sp) }
                                )
                                IconButton(
                                    onClick = {
                                        routingPanelOpen = false
                                        routeJob?.cancel()
                                        routeLoading = false
                                        greenComparison = null
                                        busJourney = null
                                        routeDest = null
                                        routeError = null
                                        showRouteSteps = false
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (routeLoading) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF0284C7))
                                Text("Đang tính lộ trình phù hợp...", fontSize = 12.sp, color = OpenCityColors.TextSecondary)
                            }
                        } else if (routeError != null) {
                            Text(routeError ?: "", fontSize = 12.sp, color = Color(0xFFDC2626))
                        } else if (routeProfile == "bus" && busJourney != null) {
                            val journey = busJourney!!
                            Surface(
                                color = Color(0xFFEFF6FF),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                modifier = Modifier.fillMaxWidth().clickable { showRouteSteps = !showRouteSteps }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(color = Color(0xFF0284C7), shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = "Tuyến ${journey.routeLabel}",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "~${journey.totalMinutes} phút • ${journey.rideStopCount} trạm",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OpenCityColors.TextMain,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (showRouteSteps) "Ẩn" else "Xem trạm",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0284C7)
                                        )
                                    }
                                    Text(
                                        text = "${journey.boardStop.name} ➔ ${journey.alightStop.name}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OpenCityColors.TextMain,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Đi bộ ${journey.walkToBoard.meters}m ➔ Xe buýt ${journey.busMinutes}' ➔ Đi bộ ${journey.walkToDest.meters}m",
                                        fontSize = 11.sp,
                                        color = OpenCityColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (showRouteSteps) {
                                HorizontalDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    busJourneySteps(journey, routeOrigin.label, routeDest?.label ?: "điểm đến").forEachIndexed { idx, step ->
                                        Text("${idx + 1}. $step", fontSize = 11.5.sp, color = OpenCityColors.TextMain)
                                    }
                                    journey.legs.forEach { leg ->
                                        Text(
                                            text = "Các trạm dừng • Tuyến ${leg.routeNumber}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = parseHexColor(leg.colorHex, Color(0xFF0284C7)),
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                        leg.stops.forEachIndexed { idx, stop ->
                                            Text(
                                                text = "${idx + 1}  ${stop.name}",
                                                fontSize = 11.5.sp,
                                                color = OpenCityColors.TextMain,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        mapLibreMapRef?.animateCamera(
                                                            CameraUpdateFactory.newCameraPosition(pitchedCamera(stop.position, 16.0)),
                                                            400
                                                        )
                                                    }
                                                    .padding(vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            greenComparison?.let { comp ->
                                val active = if (greenSelectedMode == "green") comp.greenRoute else comp.fastestRoute
                                val aqiColor = greenAqiColor(active.avgAqi)
                                if (!comp.isSameRoute) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            color = if (greenSelectedMode == "green") Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, if (greenSelectedMode == "green") Color(0xFF059669) else Color(0xFFE2E8F0)),
                                            modifier = Modifier.weight(1f).clickable { greenSelectedMode = "green" }
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text("Lộ trình xanh", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                                Text("AQI TB ${comp.greenRoute.avgAqi.roundToInt()} • ${formatFacilityDistance(comp.greenRoute.distanceMeters / 1000.0)}", fontSize = 11.sp, color = OpenCityColors.TextMain)
                                            }
                                        }
                                        Surface(
                                            color = if (greenSelectedMode == "fastest") Color(0xFFFFF7ED) else Color(0xFFF8FAFC),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, if (greenSelectedMode == "fastest") Color(0xFFF97316) else Color(0xFFE2E8F0)),
                                            modifier = Modifier.weight(1f).clickable { greenSelectedMode = "fastest" }
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text("Tuyến ngắn nhất", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC2410C))
                                                Text("AQI TB ${comp.fastestRoute.avgAqi.roundToInt()} • ${formatFacilityDistance(comp.fastestRoute.distanceMeters / 1000.0)}", fontSize = 11.sp, color = OpenCityColors.TextMain)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(color = aqiColor, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "AQI ${active.avgAqi.roundToInt()} (${greenAqiLabel(active.avgAqi)})",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = "${formatFacilityDistance(active.distanceMeters / 1000.0)} • ${formatDurationMin(active.durationSeconds)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OpenCityColors.TextMain
                                        )
                                    }
                                    TextButton(onClick = { showRouteSteps = !showRouteSteps }) {
                                        Text(if (showRouteSteps) "Ẩn bước" else "Chỉ dẫn", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (showRouteSteps && active.steps.isNotEmpty()) {
                                    HorizontalDivider()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 130.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        active.steps.forEachIndexed { idx, step ->
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${idx + 1}. ${step.instruction}", fontSize = 11.sp, color = OpenCityColors.TextMain, modifier = Modifier.weight(1f))
                                                Text("${step.distanceMeters.roundToInt()} m", fontSize = 11.sp, color = OpenCityColors.TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedPoint != null) {
                GisInteractiveDetailCard(
                    point = selectedPoint!!,
                    onClose = { selectedPoint = null },
                    onDirections = {
                        val pt = selectedPoint ?: return@GisInteractiveDetailCard
                        startGreenRouteTo(FacilityRoutePoint(pt.title, pt.lat, pt.lon, pt.address))
                    },
                    onNavigateDetail = {
                        val pt = selectedPoint ?: return@GisInteractiveDetailCard
                        when (pt.layer) {
                            GisLayer.REPORTS -> onDetail(if (pt.isAlert) "bulletin" else "report", pt.id)
                            GisLayer.BUS_STOPS -> onNavigate?.invoke("find-bus")
                            GisLayer.AQI_SENSORS -> onNavigate?.invoke("air-quality")
                            GisLayer.PARKING -> onNavigate?.invoke("parking")
                            GisLayer.EDUCATION -> onNavigate?.invoke("education")
                            GisLayer.HEALTHCARE -> onNavigate?.invoke("healthcare")
                            GisLayer.TOURISM -> onNavigate?.invoke("tourism")
                        }
                    },
                    onSelectBusRoute = { routeCode ->
                        currentCategory = MapCategory.BUS
                        selectedBusRoute = routeCode
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            } else {
                GisContextualDrawer(
                    category = currentCategory,
                    totalVisible = visiblePoints.size,
                    points = visiblePoints,
                    isExpanded = isListExpanded,
                    onToggleExpand = { isListExpanded = !isListExpanded },
                    currentTab = listFilterTab,
                    onTabChange = { listFilterTab = it },
                    onPointClick = { pt ->
                        selectedPoint = pt
                        isListExpanded = false
                        mapLibreMapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(pitchedCamera(LatLng(pt.lat, pt.lon), 14.5)),
                            350
                        )
                    },
                    onActionNavigate = onNavigate
                )
            }
        }

        if (loading) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 110.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xEE0F172A),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Text(
                        text = "Đang nạp dữ liệu GIS đa tầng...",
                        fontSize = 11.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        pickerTarget?.let { target ->
            GreenRoutePlacePickerDialog(
                api = api,
                title = if (target == "origin") "Chọn Điểm đi" else "Chọn Điểm đến",
                userCoords = userCoords ?: (HANOI_MAP_CENTER.latitude to HANOI_MAP_CENTER.longitude),
                onDismiss = { pickerTarget = null },
                onPickOnMap = {
                    pickerTarget = null
                    pickingTarget = target
                },
                onSelect = { pt ->
                    pickerTarget = null
                    if (target == "origin") {
                        routeOrigin = pt
                        routeDest?.let { startGreenRouteTo(it, routeProfile, pt) }
                    } else {
                        startGreenRouteTo(pt)
                    }
                }
            )
        }

        if (showRouteDetailModal) {
            val activeRouteInfo = HANOI_BUS_ROUTES.firstOrNull { it.code == selectedBusRoute }
            BusRouteDetailModal(
                routeSummary = selectedRouteDetail,
                routeInfo = activeRouteInfo,
                direction = busRouteDirection,
                onDirectionChange = { busRouteDirection = it },
                onDismiss = { showRouteDetailModal = false },
                onNavigateToBusNetwork = { onNavigate?.invoke("bus-routes") },
                onSelectStop = { stopLat, stopLon, stopName ->
                    showRouteDetailModal = false
                    mapLibreMapRef?.animateCamera(
                        CameraUpdateFactory.newCameraPosition(pitchedCamera(LatLng(stopLat, stopLon), 15.5)),
                        400
                    )
                    val foundStop = visiblePoints.find { it.title == stopName || (Math.abs(it.lat - stopLat) < 0.001 && Math.abs(it.lon - stopLon) < 0.001) }
                        ?: allPoints.find { it.layer == GisLayer.BUS_STOPS && (it.title == stopName || calcDistanceKm(it.lat, it.lon, stopLat, stopLon) < 0.05) }
                        ?: GisMapPoint(
                            id = "route-stop-${System.currentTimeMillis()}",
                            layer = GisLayer.BUS_STOPS,
                            title = stopName,
                            subtitle = "Trạm đón/trả • Tuyến ${selectedBusRoute ?: "01"}",
                            lat = stopLat,
                            lon = stopLon,
                            routes = listOfNotNull(selectedBusRoute)
                        )
                    selectedPoint = foundStop
                }
            )
        }
    }
}

private fun parseHexColor(hex: String, fallback: Color = Color(0xFF16A34A)): Color {
    return try {
        val clean = hex.removePrefix("#")
        val colorInt = if (clean.length == 6) {
            (0xFF000000 or clean.toLong(16)).toInt()
        } else if (clean.length == 8) {
            clean.toLong(16).toInt()
        } else {
            fallback.toArgb()
        }
        Color(colorInt)
    } catch (_: Exception) {
        fallback
    }
}

private fun formatBusHours(raw: String): String {
    if (raw.isBlank()) return "05:00 - 21:00"
    return raw.split(";").first().trim()
        .replace("Mo-Su ", "")
        .replace("Mo-Sa ", "")
}

private fun formatBusFrequency(raw: String): String {
    if (raw.isBlank()) return "10 - 15p"
    if (raw.contains("phút", ignoreCase = true)) {
        return raw.replace("phút/chuyến", "p").replace("phút", "p").trim()
    }
    return raw.replace("00:", "").trim()
}

private fun formatBusFare(raw: String): String {
    if (raw.isBlank() || raw.equals("no", ignoreCase = true) || raw.equals("0", ignoreCase = true)) return "Miễn phí"
    if (raw.contains("đ", ignoreCase = true) || raw.contains("VND", ignoreCase = true)) {
        return raw.replace("VND", "đ").trim()
    }
    val numOnly = raw.filter { it.isDigit() }
    val num = numOnly.toLongOrNull() ?: return raw
    return java.text.NumberFormat.getIntegerInstance(java.util.Locale("vi", "VN")).format(num) + " đ"
}

@Composable
private fun BusRouteDetailModal(
    routeSummary: JSONObject?,
    routeInfo: BusRouteInfo?,
    direction: String,
    onDirectionChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onNavigateToBusNetwork: () -> Unit,
    onSelectStop: (lat: Double, lon: Double, name: String) -> Unit
) {
    val routeNum = routeInfo?.code ?: routeSummary?.optString("route_number") ?: "01"
    val name = routeInfo?.startEnd ?: routeSummary?.optString("name") ?: "Lộ trình tuyến xe buýt"
    val brandColor = parseHexColor(routeSummary?.optString("color") ?: "#16A34A")
    val hours = routeSummary?.optString("operating_hours")?.takeIf { it.isNotBlank() } ?: (routeInfo?.operatingHours ?: "05:00 - 21:00")
    val frequency = routeSummary?.optString("frequency")?.takeIf { it.isNotBlank() } ?: (routeInfo?.interval ?: "10 - 15 phút")
    val fare = routeSummary?.optString("fare")?.takeIf { it.isNotBlank() } ?: (routeInfo?.fare ?: "10.000 đ")

    val forwardStops = remember(routeSummary) {
        val arr = routeSummary?.optJSONArray("forward_stops")
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }
    val backwardStops = remember(routeSummary) {
        val arr = routeSummary?.optJSONArray("backward_stops")
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }
    val activeStops = if (direction == "forward") forwardStops else backwardStops

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = OpenCityColors.CardBg,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = brandColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .width(56.dp)
                                .height(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = routeNum,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "Tuyến $routeNum",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = OpenCityColors.TextMain
                            )
                            Text(
                                text = name,
                                fontSize = 12.sp,
                                color = OpenCityColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = OpenCityColors.TextMuted)
                    }
                }

                HorizontalDivider(color = OpenCityColors.BorderColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OpenCityColors.SurfaceBg)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Giờ chạy", fontSize = 10.sp, color = OpenCityColors.TextMuted)
                        Text(formatBusHours(hours), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Giãn cách", fontSize = 10.sp, color = OpenCityColors.TextMuted)
                        Text(formatBusFrequency(frequency), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Giá vé", fontSize = 10.sp, color = OpenCityColors.TextMuted)
                        Text(formatBusFare(fare), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = brandColor)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Đơn vị", fontSize = 10.sp, color = OpenCityColors.TextMuted)
                        Text("Transerco", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .height(36.dp)
                        .background(OpenCityColors.SurfaceBg, RoundedCornerShape(10.dp))
                        .padding(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (direction == "forward") brandColor else Color.Transparent)
                            .clickable { onDirectionChange("forward") },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Chiều đi (${forwardStops.size.takeIf { it > 0 } ?: 38} trạm)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (direction == "forward") Color.White else OpenCityColors.TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (direction == "backward") brandColor else Color.Transparent)
                            .clickable { onDirectionChange("backward") },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Chiều về (${backwardStops.size.takeIf { it > 0 } ?: 38} trạm)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (direction == "backward") Color.White else OpenCityColors.TextSecondary
                        )
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onNavigateToBusNetwork()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .height(38.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.AltRoute, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Mở toàn màn hình trong Mạng lưới Xe Buýt",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (activeStops.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Đang tải dữ liệu trạm dừng tuyến...", fontSize = 13.sp, color = OpenCityColors.TextMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        item {
                            Text(
                                text = if (direction == "forward") "Danh sách trạm đón/trả Chiều đi (chạm để xem vị trí):" else "Danh sách trạm đón/trả Chiều về (chạm để xem vị trí):",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = OpenCityColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }

                        itemsIndexed(activeStops) { index, stop ->
                            val isFirst = index == 0
                            val isLast = index == activeStops.size - 1
                            val stopName = stop.optString("name", "Trạm đón/trả")
                            val address = stop.optString("address", "")
                            val stopLat = stop.optDouble("latitude").takeIf { it != 0.0 } ?: stop.optDouble("lat", 0.0)
                            val stopLon = stop.optDouble("longitude").takeIf { it != 0.0 } ?: stop.optDouble("lon", 0.0)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (stopLat != 0.0 && stopLon != 0.0) {
                                            onSelectStop(stopLat, stopLon, stopName)
                                        }
                                    }
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Surface(
                                        color = if (isFirst) OpenCityColors.BrandMint else if (isLast) OpenCityColors.BrandRed else brandColor,
                                        shape = CircleShape,
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    if (!isLast) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(28.dp)
                                                .background(OpenCityColors.BorderColor)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stopName,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OpenCityColors.TextMain
                                    )
                                    if (address.isNotBlank()) {
                                        Text(
                                            text = address,
                                            fontSize = 10.5.sp,
                                            color = OpenCityColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun FilterPill(
    label: String,
    icon: ImageVector,
    isEnabled: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = if (isEnabled) activeColor else Color.White.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, if (isEnabled) activeColor else Color(0xFFCBD5E1)),
        shadowElevation = if (isEnabled) 3.dp else 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isEnabled) Color.White else activeColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isEnabled) Color.White else OpenCityColors.TextMain
            )
        }
    }
}

@Composable
private fun FloatingActionMapButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.95f),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = OpenCityColors.BrandAzure,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun GisInteractiveDetailCard(
    point: GisMapPoint,
    onClose: () -> Unit,
    onDirections: () -> Unit,
    onNavigateDetail: () -> Unit,
    onSelectBusRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 10.dp,
        border = BorderStroke(1.5.dp, point.layer.borderColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = point.layer.activeBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, point.layer.borderColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = point.layer.icon,
                                contentDescription = null,
                                tint = point.layer.activeColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = point.layer.badgeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = point.layer.activeColor
                            )
                        }
                    }

                    if (point.layer == GisLayer.REPORTS && point.state.isNotBlank()) {
                        Surface(
                            color = OpenCityColors.BrandAzureLight,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = reportStates[point.state] ?: point.state,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = OpenCityColors.BrandAzureDark
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Đóng thẻ",
                        tint = OpenCityColors.TextLight,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = point.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = OpenCityColors.TextMain
            )

            if (point.address.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = OpenCityColors.BrandAzure,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = point.address,
                        fontSize = 11.sp,
                        color = OpenCityColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (point.layer) {
                GisLayer.REPORTS -> {
                    if (point.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = point.subtitle,
                            fontSize = 11.sp,
                            color = OpenCityColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "Tiến độ xử lý:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                            Text(text = "Trong hạn giải quyết (Dưới 24h)", fontSize = 10.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onDirections,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = "Chỉ đường", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onNavigateDetail,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OpenCityColors.BrandAzure)
                        ) {
                            Text(text = "Chi tiết", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.BrandAzure)
                        }
                    }
                }

                GisLayer.BUS_STOPS -> {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Các tuyến xe buýt đón/trả tại trạm (chạm để vẽ lộ trình trên bản đồ):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.TextLight
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        point.routes.forEach { r ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectBusRoute(r) },
                                color = Color(0xFFDCFCE7),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF86EFAC))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.DirectionsBus, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "Tuyến $r ➔",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF15803D)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "Tiện ích trạm:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.TextMain)
                            Text(text = "Nhà chờ có mái che • Bảng LED thời gian thực", fontSize = 10.sp, color = OpenCityColors.TextSecondary)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDirections,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = "Chỉ đường", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        val firstR = point.routes.firstOrNull()
                        if (firstR != null) {
                            OutlinedButton(
                                onClick = { onSelectBusRoute(firstR) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF0284C7))
                            ) {
                                Text(text = "Tuyến $firstR", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onNavigateDetail,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF0284C7))
                            ) {
                                Text(text = "Mạng lưới Bus", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        }
                    }
                }

                GisLayer.PARKING, GisLayer.EDUCATION, GisLayer.HEALTHCARE, GisLayer.TOURISM -> {
                    if (point.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = point.subtitle,
                            fontSize = 12.sp,
                            color = OpenCityColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onDirections,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                        ) {
                            Icon(imageVector = Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = "Chỉ đường", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = onNavigateDetail,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, point.layer.activeColor)
                        ) {
                            Text(
                                text = "Chi tiết",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = point.layer.activeColor
                            )
                        }
                    }
                }

                GisLayer.AQI_SENSORS -> {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val aqiVal = point.aqiValue
                        val (aqiBg, aqiTextColor) = aqiVal?.let(::getAqiColors)
                            ?: (Color(0xFFE2E8F0) to Color(0xFF475569))
                        Surface(
                            color = aqiBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(text = aqiVal?.toString() ?: "—", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = aqiTextColor)
                                Text(text = "AQI", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = aqiTextColor)
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(text = "Chất lượng:", fontSize = 11.sp, color = OpenCityColors.TextLight)
                                Text(text = point.aqiLabel.ifBlank { "Chưa có AQI" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = aqiTextColor)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                point.pm25?.let { Text(text = "AQI PM2.5: $it", fontSize = 10.sp, color = OpenCityColors.TextSecondary) }
                                point.pm10?.let { Text(text = "AQI PM10: $it", fontSize = 10.sp, color = OpenCityColors.TextSecondary) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                point.temperature?.let { Text(text = "Nhiệt độ: $it°C", fontSize = 10.sp, color = OpenCityColors.TextLight) }
                                point.humidity?.let { Text(text = "Độ ẩm: $it%", fontSize = 10.sp, color = OpenCityColors.TextLight) }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    val adviceText = when {
                        point.aqiValue == null -> "Trạm chưa công bố AQI hiện tại."
                        point.aqiValue <= 50 -> "Vùng không khí sạch. Rất thuận lợi cho mọi hoạt động thể chất ngoài trời."
                        point.aqiValue <= 100 -> "Không khí ở mức chấp nhận được. Nhóm cực kỳ nhạy cảm nên chú ý nếu thấy mệt."
                        else -> "Không khí kém. Người già, trẻ nhỏ và người có bệnh hô hấp nên đeo khẩu trang chống bụi PM2.5."
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "Khuyến cáo:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                            Text(text = adviceText, fontSize = 10.sp, color = Color(0xFF92400E), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onDirections,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = "Chỉ đường", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onNavigateDetail,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFD97706))
                        ) {
                            Text(text = "Phân tích AQI", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GisContextualDrawer(
    category: MapCategory,
    totalVisible: Int,
    points: List<GisMapPoint>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    currentTab: String,
    onTabChange: (String) -> Unit,
    onPointClick: (GisMapPoint) -> Unit,
    onActionNavigate: ((String) -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(250)),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = Color.White,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFCBD5E1))
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(category.themeColor)
                    )
                    val label = when (category) {
                        MapCategory.REPORTS -> "$totalVisible phản ánh & cảnh báo"
                        MapCategory.BUS -> "$totalVisible trạm xe buýt"
                        MapCategory.AQI -> "$totalVisible trạm quan trắc không khí"
                        MapCategory.PARKING -> "$totalVisible điểm đỗ xe"
                        MapCategory.EDUCATION -> "$totalVisible trường học"
                        MapCategory.HEALTHCARE -> "$totalVisible cơ sở y tế"
                        MapCategory.TOURISM -> "$totalVisible điểm du lịch"
                    }
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OpenCityColors.TextMain
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isExpanded) "Thu gọn" else "Danh sách",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = category.themeColor
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = category.themeColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (isExpanded) {
                Spacer(Modifier.height(8.dp))

                val filteredList = remember(points, currentTab, category) {
                    points.take(150)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                ) {
                    items(filteredList, key = { it.id }) { pt ->
                        DrawerPointRow(point = pt, onClick = { onPointClick(pt) })
                    }
                }

                when (category) {
                    MapCategory.BUS -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("find-bus") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF16A34A))
                        ) {
                            Icon(imageVector = Icons.Default.DirectionsBus, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở ứng dụng Tra cứu & Lộ trình xe buýt đầy đủ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                        }
                    }
                    MapCategory.AQI -> {
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onActionNavigate?.invoke("green-route") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                        ) {
                            Icon(imageVector = Icons.Default.Eco, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Tìm lộ trình xanh (tránh vùng AQI xấu)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("air-quality") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFD97706))
                        ) {
                            Icon(imageVector = Icons.Default.Air, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở Bản tin & Dự báo Không khí chuyên sâu", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                        }
                    }
                    MapCategory.REPORTS -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("new-report") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7))
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Tạo phản ánh hiện trường mới tại đây", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }
                    MapCategory.PARKING -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("parking") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7))
                        ) {
                            Icon(imageVector = Icons.Default.LocalParking, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở danh sách bãi đỗ xe", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }
                    MapCategory.EDUCATION -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("education") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF4F46E5))
                        ) {
                            Icon(imageVector = Icons.Default.School, contentDescription = null, tint = Color(0xFF4F46E5), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở danh sách trường học", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                        }
                    }
                    MapCategory.HEALTHCARE -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("healthcare") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFE11D48))
                        ) {
                            Icon(imageVector = Icons.Default.LocalHospital, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở danh sách cơ sở y tế", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE11D48))
                        }
                    }
                    MapCategory.TOURISM -> {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onActionNavigate?.invoke("tourism") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFBE123C))
                        ) {
                            Icon(imageVector = Icons.Default.Attractions, contentDescription = null, tint = Color(0xFFBE123C), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Mở cẩm nang du lịch", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBE123C))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerPointRow(
    point: GisMapPoint,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable { onClick() },
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(point.layer.activeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = point.layer.icon,
                    contentDescription = null,
                    tint = point.layer.activeColor,
                    modifier = Modifier.size(14.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = point.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (point.address.isNotBlank()) {
                    Text(
                        text = point.address,
                        fontSize = 10.sp,
                        color = OpenCityColors.TextLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (point.routes.isNotEmpty()) {
                    Text(
                        text = "Tuyến: ${point.routes.joinToString(", ")}",
                        fontSize = 9.sp,
                        color = Color(0xFF16A34A),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (point.layer == GisLayer.AQI_SENSORS && point.aqiValue != null) {
                val (bg, textColor) = getAqiColors(point.aqiValue)
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "AQI ${point.aqiValue}",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textColor
                    )
                }
            } else if (point.layer == GisLayer.REPORTS && point.state.isNotBlank()) {
                Surface(
                    color = OpenCityColors.BrandAzureLight,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = reportStates[point.state] ?: point.state,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = OpenCityColors.BrandAzureDark
                    )
                }
            }
        }
    }
}

private fun getAqiColors(aqi: Int): Pair<Color, Color> {
    return when {
        aqi <= 50 -> Color(0xFFDCFCE7) to Color(0xFF15803D)      // Xanh lá - Tốt
        aqi <= 100 -> Color(0xFFFEF9C3) to Color(0xFFA16207)     // Vàng - Vừa phải
        aqi <= 150 -> Color(0xFFFFEDD5) to Color(0xFFC2410C)     // Cam - Kém
        aqi <= 200 -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)     // Đỏ - Xấu
        else -> Color(0xFFF3E8FF) to Color(0xFF6B21A8)           // Tím - Nguy hại
    }
}

private fun generateCircleCoords(
    lng: Double,
    lat: Double,
    radiusKm: Double = 1.8,
    numPoints: Int = 36
): List<Pair<Double, Double>> {
    val points = ArrayList<Pair<Double, Double>>(numPoints + 1)
    val latRadius = radiusKm / 111.0
    val lngRadius = radiusKm / (111.0 * Math.cos(Math.toRadians(lat)))
    for (i in 0..numPoints) {
        val angle = 2.0 * Math.PI * i / numPoints
        val x = lng + lngRadius * Math.cos(angle)
        val y = lat + latRadius * Math.sin(angle)
        points.add(Pair(x, y))
    }
    return points
}

private fun aqiHexColor(aqi: Int?): String = when {
    aqi == null -> "#64748b"
    aqi <= 50 -> "#10b981"
    aqi <= 100 -> "#eab308"
    aqi <= 150 -> "#f97316"
    aqi <= 200 -> "#ef4444"
    aqi <= 300 -> "#8b5cf6"
    else -> "#7f1d1d"
}

private fun buildAqiZonesGeoJson(
    aqiPoints: List<GisMapPoint>,
    selectedId: String? = null
): String {
    val root = JSONObject()
    root.put("type", "FeatureCollection")
    val features = JSONArray()

    aqiPoints.forEach { pt ->
        val aqi = pt.aqiValue ?: return@forEach
        val isSelected = selectedId == pt.id
        val color = aqiHexColor(aqi)

        val feature = JSONObject()
        feature.put("type", "Feature")

        val props = JSONObject()
        props.put("id", pt.id)
        props.put("color", color)
        props.put("fillOpacity", if (isSelected) 0.28 else 0.13)
        props.put("lineWidth", if (isSelected) 3.0 else 1.8)
        props.put("lineOpacity", 0.85)
        feature.put("properties", props)

        val geometry = JSONObject()
        geometry.put("type", "Polygon")
        val ring = JSONArray()
        val circleRing = generateCircleCoords(pt.lon, pt.lat, radiusKm = 1.8)
        circleRing.forEach { (lng, ltt) ->
            val p = JSONArray()
            p.put(lng)
            p.put(ltt)
            ring.put(p)
        }
        val coords = JSONArray()
        coords.put(ring)
        geometry.put("coordinates", coords)
        feature.put("geometry", geometry)

        features.put(feature)
    }

    root.put("features", features)
    return root.toString()
}

private fun buildBusRouteGeoJson(coords: List<LatLng>, hexColor: String): String {
    if (coords.isEmpty()) {
        return "{\"type\":\"FeatureCollection\",\"features\":[]}"
    }
    val root = JSONObject()
    root.put("type", "FeatureCollection")
    val features = JSONArray()

    val feature = JSONObject()
    feature.put("type", "Feature")

    val props = JSONObject()
    props.put("color", hexColor)
    feature.put("properties", props)

    val geometry = JSONObject()
    geometry.put("type", "LineString")
    val coordsArr = JSONArray()
    for (c in coords) {
        val pt = JSONArray()
        pt.put(c.longitude)
        pt.put(c.latitude)
        coordsArr.put(pt)
    }
    geometry.put("coordinates", coordsArr)
    feature.put("geometry", geometry)
    features.put(feature)

    root.put("features", features)
    return root.toString()
}

private data class GisCluster(
    val centerLat: Double,
    val centerLon: Double,
    val points: List<GisMapPoint>
) {
    val isSingle: Boolean get() = points.size == 1
    val singlePoint: GisMapPoint get() = points.first()
    val count: Int get() = points.size
    val layer: GisLayer get() = points.first().layer
    val hasAlert: Boolean get() = points.any { it.isAlert }
}

private fun projectToPixel(lat: Double, lng: Double, scale: Double): Pair<Double, Double> {
    val x = (lng + 180.0) / 360.0 * scale
    val sinY = Math.sin(Math.toRadians(lat)).coerceIn(-0.9999, 0.9999)
    val y = (0.5 - Math.log((1.0 + sinY) / (1.0 - sinY)) / (4.0 * Math.PI)) * scale
    return Pair(x, y)
}

private fun clusterGisPoints(points: List<GisMapPoint>, zoom: Double): List<GisCluster> {
    if (points.isEmpty()) return emptyList()

    if (zoom >= 14.0) {
        return points.map { GisCluster(it.lat, it.lon, listOf(it)) }
    }

    val clusterRadiusPx = when {
        zoom < 11.0 -> 55.0
        zoom < 12.5 -> 44.0
        zoom < 13.5 -> 36.0
        else -> 28.0
    }
    val clusterRadiusPx2 = clusterRadiusPx * clusterRadiusPx
    val scale = 256.0 * Math.pow(2.0, zoom)
    val result = mutableListOf<GisCluster>()
    val groupedByLayer = points.groupBy { it.layer }

    for ((layer, layerPoints) in groupedByLayer) {
        if (layer == GisLayer.AQI_SENSORS) {
            // Giữ từng trạm quan trắc trên bản đồ khi zoom xa để hiển thị đúng chỉ số của từng điểm.
            for (pt in layerPoints) {
                result.add(GisCluster(pt.lat, pt.lon, listOf(pt)))
            }
            continue
        }

        val clusters = mutableListOf<MutableList<GisMapPoint>>()
        val clusterCenters = mutableListOf<Pair<Double, Double>>()

        for (pt in layerPoints) {
            val (px, py) = projectToPixel(pt.lat, pt.lon, scale)
            var matchedIndex = -1
            var minD2 = Double.MAX_VALUE

            for (i in clusterCenters.indices) {
                val (cx, cy) = clusterCenters[i]
                val d2 = (px - cx) * (px - cx) + (py - cy) * (py - cy)
                if (d2 <= clusterRadiusPx2 && d2 < minD2) {
                    minD2 = d2
                    matchedIndex = i
                }
            }

            if (matchedIndex != -1) {
                clusters[matchedIndex].add(pt)
            } else {
                clusters.add(mutableListOf(pt))
                clusterCenters.add(Pair(px, py))
            }
        }

        for (group in clusters) {
            val avgLat = group.sumOf { it.lat } / group.size
            val avgLon = group.sumOf { it.lon } / group.size
            result.add(GisCluster(avgLat, avgLon, group))
        }
    }

    return result
}

@Composable
private fun GisMapLibreView(
    points: List<GisMapPoint>,
    selectedPoint: GisMapPoint?,
    userCoords: Pair<Double, Double>? = null,
    userHeading: Float = Float.NaN,
    showAqiZones: Boolean,
    routeCoordinates: List<LatLng> = emptyList(),
    routeColorHex: String = "#16A34A",
    greenComparison: GreenRouteComparison? = null,
    busJourney: BusJourney? = null,
    topOverlayPx: Int = 0,
    bottomOverlayPx: Int = 0,
    routeProfile: String = "foot",
    greenSelectedMode: String = "green",
    routeOrigin: FacilityRoutePoint? = null,
    routeDest: FacilityRoutePoint? = null,
    isPicking: Boolean = false,
    userControlsCamera: Boolean = false,
    onUserCameraGesture: () -> Unit = {},
    onMapReady: (MapLibreMap) -> Unit,
    onMarkerClick: (GisMapPoint) -> Unit,
    onCameraMoved: ((Double, Double, Double) -> Unit)? = null,
    modifier: Modifier
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }

    val latestOnUserCameraGesture by rememberUpdatedState(onUserCameraGesture)
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var currentZoom by remember { mutableDoubleStateOf(12.0) }
    var currentBounds by remember { mutableStateOf<org.maplibre.android.geometry.LatLngBounds?>(null) }
    val markerPointMap = remember { mutableMapOf<Long, GisMapPoint>() }
    val markerClusterMap = remember { mutableMapOf<Long, GisCluster>() }
    var userMarker by remember { mutableStateOf<Marker?>(null) }
    var layerEpoch by remember { mutableIntStateOf(0) }
    val headingBucket = if (userHeading.isNaN()) -1 else (userHeading / 8f).toInt()

    fun updateAqiZonesLayer(style: Style) {
        val source = style.getSourceAs<GeoJsonSource>("aqi-zones") ?: return
        val aqiList = if (showAqiZones) points.filter { it.layer == GisLayer.AQI_SENSORS } else emptyList()
        val newGeoJson = if (aqiList.isNotEmpty()) {
            buildAqiZonesGeoJson(aqiList, selectedPoint?.id)
        } else {
            "{\"type\":\"FeatureCollection\",\"features\":[]}"
        }
        source.setGeoJson(newGeoJson)
    }

    fun updateBusRouteLayer(style: Style) {
        val source = style.getSourceAs<GeoJsonSource>("bus-route-line") ?: return
        val newGeoJson = if (routeCoordinates.isNotEmpty()) {
            buildBusRouteGeoJson(routeCoordinates, routeColorHex)
        } else {
            "{\"type\":\"FeatureCollection\",\"features\":[]}"
        }
        source.setGeoJson(newGeoJson)
    }

    DisposableEffect(owner) {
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
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    ) { mv ->
        if (mapLibreMap == null) {
            mv.getMapAsync { map ->
                mapLibreMap = map
                onMapReady(map)

                map.setStyle(Style.Builder().fromUri(MAP_STYLE_POSITRON)) { style ->
                    addOpenCity3dBuildings(style)
                    // Zoom xa khi chưa có GPS — tránh cảm giác "đứng giữa Hồ Gươm".
                    map.cameraPosition = pitchedCamera(HANOI_MAP_CENTER, 11.6)
                    currentZoom = 11.6

                    // Cấu hình Lớp Vùng AQI GeoJSON chuẩn như AirQualityScreen (Đường nét đứt, độ mờ 0.13)
                    val aqiSource = GeoJsonSource("aqi-zones", "{\"type\":\"FeatureCollection\",\"features\":[]}")
                    style.addSource(aqiSource)

                    val fillLayer = FillLayer("aqi-zones-fill", "aqi-zones").apply {
                        setProperties(
                            PropertyFactory.fillColor(Expression.get("color")),
                            PropertyFactory.fillOpacity(Expression.get("fillOpacity"))
                        )
                    }
                    style.addLayer(fillLayer)

                    val lineLayer = LineLayer("aqi-zones-line", "aqi-zones").apply {
                        setProperties(
                            PropertyFactory.lineColor(Expression.get("color")),
                            PropertyFactory.lineWidth(Expression.get("lineWidth")),
                            PropertyFactory.lineOpacity(Expression.get("lineOpacity")),
                            PropertyFactory.lineDasharray(arrayOf(3f, 2f))
                        )
                    }
                    style.addLayer(lineLayer)

                    val busRouteSource = GeoJsonSource("bus-route-line", "{\"type\":\"FeatureCollection\",\"features\":[]}")
                    style.addSource(busRouteSource)

                    val busRouteCasing = LineLayer("bus-route-line-casing", "bus-route-line").apply {
                        setProperties(
                            PropertyFactory.lineColor(android.graphics.Color.WHITE),
                            PropertyFactory.lineWidth(7.0f),
                            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            PropertyFactory.lineOpacity(0.95f)
                        )
                    }
                    style.addLayer(busRouteCasing)

                    val busRouteLayer = LineLayer("bus-route-line-layer", "bus-route-line").apply {
                        setProperties(
                            PropertyFactory.lineColor(Expression.get("color")),
                            PropertyFactory.lineWidth(4.5f),
                            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            PropertyFactory.lineOpacity(0.98f)
                        )
                    }
                    style.addLayer(busRouteLayer)

                    val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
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
                                PropertyFactory.lineWidth(9.0f),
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
                                PropertyFactory.lineWidth(5.5f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                            )
                        }
                    )

                    addBusJourneyLayers(style)

                    updateAqiZonesLayer(style)
                    updateBusRouteLayer(style)

                    currentBounds = map.projection.visibleRegion.latLngBounds
                }

                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        latestOnUserCameraGesture()
                    }
                }

                map.addOnCameraIdleListener {
                    currentZoom = map.cameraPosition.zoom
                    currentBounds = map.projection.visibleRegion.latLngBounds
                    val target = map.cameraPosition.target
                    if (target != null) {
                        onCameraMoved?.invoke(target.latitude, target.longitude, map.cameraPosition.zoom)
                    }
                }

                map.setOnMarkerClickListener { marker ->
                    val singlePt = markerPointMap[marker.id]
                    val cluster = markerClusterMap[marker.id]
                    if (singlePt != null) {
                        onMarkerClick(singlePt)
                        true
                    } else if (cluster != null && !cluster.isSingle) {
                        val nextZoom = (map.cameraPosition.zoom + 2.3).coerceAtMost(16.5)
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                pitchedCamera(LatLng(cluster.centerLat, cluster.centerLon), nextZoom)
                            ),
                            350
                        )
                        true
                    } else {
                        false
                    }
                }

                map.addOnMapClickListener { latLng ->
                    val screenPoint = map.projection.toScreenLocation(latLng)
                    busBadgeLabelAt(map, screenPoint)?.let { label ->
                        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                        return@addOnMapClickListener true
                    }
                    val features = map.queryRenderedFeatures(screenPoint, "aqi-zones-fill")
                    if (features.isNotEmpty()) {
                        val id = features[0].getStringProperty("id")
                        val found = points.find { it.id == id }
                        if (found != null) {
                            onMarkerClick(found)
                            return@addOnMapClickListener true
                        }
                    }
                    false
                }
            }
        }
    }

    val zoomBucket = remember(currentZoom) {
        (Math.round(currentZoom * 2.0) / 2.0)
    }

    LaunchedEffect(showAqiZones, selectedPoint, points) {
        val style = mapLibreMap?.style
        if (style != null && style.isFullyLoaded) {
            updateAqiZonesLayer(style)
        } else {
            mapLibreMap?.getStyle { s ->
                updateAqiZonesLayer(s)
            }
        }
    }

    LaunchedEffect(routeCoordinates, routeColorHex) {
        val style = mapLibreMap?.style
        if (style != null && style.isFullyLoaded) {
            updateBusRouteLayer(style)
        } else {
            mapLibreMap?.getStyle { s ->
                updateBusRouteLayer(s)
            }
        }
    }

    val isRouteActive = routeCoordinates.isNotEmpty()
    val allClusters = remember(points, zoomBucket, isRouteActive) {
        if (isRouteActive && currentZoom >= 9.5) {
            points.map { GisCluster(it.lat, it.lon, listOf(it)) }
        } else {
            clusterGisPoints(points, currentZoom)
        }
    }

    val visibleClusters = remember(allClusters, currentBounds) {
        val bounds = currentBounds
        if (allClusters.size <= 80 || bounds == null) {
            allClusters
        } else {
            val latMargin = (bounds.latitudeNorth - bounds.latitudeSouth) * 0.35
            val lonMargin = (bounds.longitudeEast - bounds.longitudeWest) * 0.35
            val minLat = bounds.latitudeSouth - latMargin
            val maxLat = bounds.latitudeNorth + latMargin
            val minLon = bounds.longitudeWest - lonMargin
            val maxLon = bounds.longitudeEast + lonMargin
            allClusters.filter { cl ->
                cl.centerLat in minLat..maxLat && cl.centerLon in minLon..maxLon
            }
        }
    }

    // Cập nhật vị trí + hướng quay mặt riêng, không clear toàn bộ marker (tránh lag).
    LaunchedEffect(mapLibreMap, userCoords, headingBucket, isPicking, layerEpoch) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (isPicking || userCoords == null) {
            userMarker?.remove()
            userMarker = null
            return@LaunchedEffect
        }
        val (uLat, uLon) = userCoords
        val iconFactory = IconFactory.getInstance(context)
        val bitmap = if (userHeading.isNaN()) {
            createFacilityUserDot(context)
        } else {
            createFacilityUserArrow(context, userHeading)
        }
        val icon = iconFactory.fromBitmap(bitmap)
        val existing = userMarker
        if (existing != null) {
            existing.position = LatLng(uLat, uLon)
            existing.icon = icon
            existing.title = MY_LOCATION_LABEL
        } else {
            userMarker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(uLat, uLon))
                    .title(MY_LOCATION_LABEL)
                    .icon(icon)
            )
        }
    }

    LaunchedEffect(visibleClusters, mapLibreMap, routeCoordinates, routeColorHex, greenComparison, busJourney, routeProfile, greenSelectedMode, routeOrigin, routeDest, isPicking) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val emptyFc = "{\"type\":\"FeatureCollection\",\"features\":[]}"
        val activeGreen = if (isPicking) null else if (greenSelectedMode == "green") greenComparison?.greenRoute else greenComparison?.fastestRoute
        val altGreen = if (!isPicking && greenComparison != null && !greenComparison.isSameRoute) {
            if (greenSelectedMode == "green") greenComparison.fastestRoute else greenComparison.greenRoute
        } else null

        map.getStyle { style ->
            style.getSourceAs<GeoJsonSource>("green-fastest-source")?.setGeoJson(altGreen?.lineGeoJson ?: emptyFc)
            style.getSourceAs<GeoJsonSource>("green-active-source")?.setGeoJson(activeGreen?.segmentedGeoJson ?: emptyFc)
            updateBusJourneyLayers(style, if (!isPicking && routeProfile == "bus") busJourney else null)
        }

        map.clear()
        userMarker = null
        layerEpoch++
        markerPointMap.clear()
        markerClusterMap.clear()

        if (routeCoordinates.size >= 2) {
            val casingColor = android.graphics.Color.WHITE
            val routeColor = try {
                android.graphics.Color.parseColor(routeColorHex)
            } catch (_: Exception) {
                android.graphics.Color.parseColor("#0284C7")
            }
            map.addPolyline(
                PolylineOptions()
                    .addAll(routeCoordinates)
                    .color(casingColor)
                    .width(8.5f)
            )
            map.addPolyline(
                PolylineOptions()
                    .addAll(routeCoordinates)
                    .color(routeColor)
                    .width(5.5f)
            )
        }

        val iconFactory = IconFactory.getInstance(context)

        if (isPicking) {
            routeOrigin?.let { o ->
                if (o.label != MY_LOCATION_LABEL) {
                    map.addMarker(
                        MarkerOptions()
                            .position(LatLng(o.lat, o.lon))
                            .title(o.label)
                            .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.ORIGIN)))
                    )
                }
            }
            routeDest?.let { d ->
                map.addMarker(
                    MarkerOptions()
                        .position(LatLng(d.lat, d.lon))
                        .title(d.label)
                        .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.DESTINATION)))
                )
            }
            return@LaunchedEffect
        }

        if (routeProfile == "bus" && busJourney != null && routeDest != null) {
            // Huy hiệu trạm vẽ bằng layer: nằm trên đường đi và không phải nạp hàng chục marker.
            val badges = mutableListOf<BusBadge>()
            fun add(position: LatLng, key: String, bitmap: Bitmap, title: String, snippet: String) {
                val label = if (snippet.isBlank()) title else "$title • $snippet"
                badges.add(BusBadge(position, key, bitmap, label))
            }
            fun pin(position: LatLng, pin: RoutePin, title: String, snippet: String = "") =
                add(position, "bus-pin-${pin.name}", createRoutePinBitmap(context, pin), title, snippet)
            busJourney.legs.forEachIndexed { legIndex, leg ->
                // Trạm trung gian giữ số thứ tự để biết còn bao nhiêu trạm
                leg.stops.forEachIndexed { idx, stop ->
                    if (idx > 0 && idx < leg.stops.lastIndex) {
                        add(stop.position, "bus-stop-$idx-${leg.colorHex}", createFacilityBadgeBitmap(context, "$idx", leg.colorHex, 20),
                            stop.name, "Trạm dừng • Tuyến ${leg.routeNumber}")
                    }
                }
                if (legIndex > 0) {
                    pin(leg.stops.first().position, RoutePin.TRANSFER, leg.stops.first().name, "Đổi sang tuyến ${leg.routeNumber}")
                }
            }
            routeOrigin?.let { o ->
                if (o.label != MY_LOCATION_LABEL) pin(LatLng(o.lat, o.lon), RoutePin.ORIGIN, o.label, "Điểm đi")
            }
            pin(busJourney.boardStop.position, RoutePin.BOARD, busJourney.boardStop.name, "Đón tuyến ${busJourney.legs.first().routeNumber}")
            pin(busJourney.alightStop.position, RoutePin.ALIGHT, busJourney.alightStop.name, "Xuống tuyến ${busJourney.legs.last().routeNumber}")
            pin(LatLng(routeDest.lat, routeDest.lon), RoutePin.DESTINATION, routeDest.label, "Điểm đến")
            map.getStyle { setBusBadges(it, badges) }
            return@LaunchedEffect
        }

        if (greenComparison != null && routeDest != null) {
            routeOrigin?.let { o ->
                if (o.label != MY_LOCATION_LABEL) {
                    map.addMarker(
                        MarkerOptions()
                            .position(LatLng(o.lat, o.lon))
                            .title(o.label)
                            .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.ORIGIN)))
                    )
                }
            }
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(routeDest.lat, routeDest.lon))
                    .title(routeDest.label)
                    .icon(iconFactory.fromBitmap(createRoutePinBitmap(context, RoutePin.DESTINATION)))
            )
            return@LaunchedEffect
        }

        visibleClusters.forEach { cluster ->
            val iconBitmap = if (cluster.isSingle) {
                val pt = cluster.singlePoint
                when (pt.layer) {
                    GisLayer.REPORTS -> createReportMarkerBitmap(context, pt.isAlert)
                    GisLayer.BUS_STOPS -> {
                        val isOrigin = isRouteActive && points.firstOrNull()?.id == pt.id
                        val isDest = isRouteActive && points.size > 1 && points.lastOrNull()?.id == pt.id
                        createBusMarkerBitmap(context, isOrigin = isOrigin, isDestination = isDest)
                    }
                    GisLayer.AQI_SENSORS -> createAqiMarkerBitmap(context, pt.aqiValue)
                    GisLayer.PARKING -> createIconBadgeBitmap(context, GisLayer.PARKING.icon, "#0284C7", 26)
                    GisLayer.EDUCATION -> createIconBadgeBitmap(context, GisLayer.EDUCATION.icon, "#4F46E5", 26)
                    GisLayer.HEALTHCARE -> createIconBadgeBitmap(context, GisLayer.HEALTHCARE.icon, "#E11D48", 26)
                    GisLayer.TOURISM -> createIconBadgeBitmap(context, GisLayer.TOURISM.icon, "#BE123C", 26)
                }
            } else {
                createClusterMarkerBitmap(context, cluster.count, cluster.layer, cluster.hasAlert)
            }

            val icon = iconFactory.fromBitmap(iconBitmap)
            val title = if (cluster.isSingle) cluster.singlePoint.title else "Cụm ${cluster.count} điểm ${cluster.layer.title}"
            val snippet = if (cluster.isSingle) cluster.singlePoint.subtitle else "Chạm để phóng to xem ${cluster.count} điểm chi tiết"

            val markerOptions = MarkerOptions()
                .position(LatLng(cluster.centerLat, cluster.centerLon))
                .title(title)
                .snippet(snippet)
                .icon(icon)

            val marker = map.addMarker(markerOptions)
            if (marker != null) {
                markerClusterMap[marker.id] = cluster
                if (cluster.isSingle) {
                    markerPointMap[marker.id] = cluster.singlePoint
                }
            }
        }
    }

    LaunchedEffect(
        mapLibreMap,
        greenComparison?.greenRoute?.id,
        greenComparison?.fastestRoute?.id,
        greenSelectedMode,
        routeDest?.lat,
        routeDest?.lon,
        isPicking
    ) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val comparison = greenComparison
        val dest = routeDest
        val origin = routeOrigin
        if (isPicking || comparison == null || dest == null || origin == null) {
            map.setPadding(0, 0, 0, 0)
            return@LaunchedEffect
        }
        if (userControlsCamera) return@LaunchedEffect
        val active = if (greenSelectedMode == "green") comparison.greenRoute else comparison.fastestRoute
        val density = context.resources.displayMetrics.density
        map.focusOnStart(
            LatLng(origin.lat, origin.lon),
            topPx = (168 * density).toInt(),
            bottomPx = (248 * density).toInt()
        )
    }

    val latestTopPx by rememberUpdatedState(topOverlayPx)
    val latestBottomPx by rememberUpdatedState(bottomOverlayPx)
    val latestUserControls by rememberUpdatedState(userControlsCamera)
    LaunchedEffect(mapLibreMap, busJourney) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val journey = busJourney
        if (journey == null) {
            if (greenComparison == null) map.setPadding(0, 0, 0, 0)
            return@LaunchedEffect
        }
        delay(250) // chờ bảng kết quả đo xong chiều cao
        if (latestUserControls) return@LaunchedEffect
        val margin = (20 * context.resources.displayMetrics.density).toInt()
        map.focusOnStart(journey.allPoints.first(), topPx = latestTopPx + margin, bottomPx = latestBottomPx + margin)
    }

    LaunchedEffect(selectedPoint) {
        val map = mapLibreMap ?: return@LaunchedEffect
        selectedPoint?.let { pt ->
            map.animateCamera(CameraUpdateFactory.newCameraPosition(pitchedCamera(LatLng(pt.lat, pt.lon), 14.5)), 350)
        }
    }
}

private fun createReportMarkerBitmap(context: Context, isAlert: Boolean): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (30 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = size / 2f

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(center, center, center - (1 * density), paint)

    paint.color = if (isAlert) android.graphics.Color.parseColor("#DC2626") else android.graphics.Color.parseColor("#EF4444")
    canvas.drawCircle(center, center, center - (3 * density), paint)

    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(center, center, 4.5f * density, paint)

    return bitmap
}

private fun createBusMarkerBitmap(
    context: Context,
    isOrigin: Boolean = false,
    isDestination: Boolean = false
): Bitmap {
    if (isOrigin) return createRoutePinBitmap(context, RoutePin.ORIGIN)
    if (isDestination) return createRoutePinBitmap(context, RoutePin.DESTINATION)
    val density = context.resources.displayMetrics.density
    val size = (30 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = size / 2f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x2E000000
    }
    canvas.drawCircle(center, center + 1.2f * density, 12f * density, shadowPaint)

    val bgColor = 0xFF1D4ED8.toInt()

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bgColor
    }
    canvas.drawCircle(center, center, 11f * density, bgPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = android.graphics.Color.WHITE
    }
    canvas.drawCircle(center, center, 11f * density, strokePaint)

    drawBusSilhouette(canvas, center, center, density, bgColor)

    return bitmap
}

private fun drawBusSilhouette(canvas: Canvas, cx: Float, cy: Float, density: Float, windowColor: Int) {
    val busPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val winPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = windowColor
        style = Paint.Style.FILL
    }

    val bW = 12f * density
    val bH = 13.5f * density
    val bL = cx - bW / 2f
    val bT = cy - bH / 2f
    val bR = cx + bW / 2f
    val bB = cy + bH / 2f - 1.2f * density
    val corner = 2f * density

    val body = RectF(bL, bT, bR, bB)
    canvas.drawRoundRect(body, corner, corner, busPaint)

    val wheelR = 1.1f * density
    canvas.drawCircle(bL + bW * 0.25f, bB + wheelR * 0.6f, wheelR, busPaint)
    canvas.drawCircle(bR - bW * 0.25f, bB + wheelR * 0.6f, wheelR, busPaint)

    val winW = bW * 0.74f
    val winH = bH * 0.35f
    val winRect = RectF(cx - winW / 2f, bT + 1.5f * density, cx + winW / 2f, bT + 1.5f * density + winH)
    canvas.drawRoundRect(winRect, 1.2f * density, 1.2f * density, winPaint)

    val headLightR = 0.7f * density
    val lightY = bB - 1.8f * density
    canvas.drawCircle(bL + bW * 0.24f, lightY, headLightR, winPaint)
    canvas.drawCircle(bR - bW * 0.24f, lightY, headLightR, winPaint)
}

private fun createAqiMarkerBitmap(context: Context, aqi: Int?): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (38 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val color = android.graphics.Color.parseColor(aqiHexColor(aqi))

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = 0x33000000
    }

    val radius = size / 2f
    canvas.drawCircle(radius, radius + 2 * density, radius - 2 * density, shadowPaint)
    canvas.drawCircle(radius, radius, radius - 2 * density, paint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        this.color = android.graphics.Color.WHITE
    }
    canvas.drawCircle(radius, radius, radius - 3.5f * density, strokePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        textSize = 13f * density
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    val yPos = radius - (textPaint.descent() + textPaint.ascent()) / 2
    canvas.drawText(aqi?.toString() ?: "—", radius, yPos, textPaint)

    return bitmap
}

private fun createClusterMarkerBitmap(
    context: Context,
    count: Int,
    layer: GisLayer,
    hasAlert: Boolean
): Bitmap {
    val density = context.resources.displayMetrics.density
    val (radiusDp, textSizeSp) = when {
        count < 15 -> 18f to 12f
        count < 40 -> 22f to 13f
        count < 100 -> 25f to 14f
        else -> 28f to 15f
    }

    val totalDiameter = ((radiusDp * 2 + 8) * density).toInt()
    val bitmap = Bitmap.createBitmap(totalDiameter, totalDiameter, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = totalDiameter / 2f
    val r = radiusDp * density

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x33000000
    }
    canvas.drawCircle(center, center + 1.8f * density, r, shadowPaint)

    val bgColor = when {
        hasAlert -> {
            when {
                count < 15 -> 0xFFF87171.toInt()
                count < 40 -> 0xFFEF4444.toInt()
                else -> 0xFFDC2626.toInt()
            }
        }
        layer == GisLayer.BUS_STOPS -> {
            when {
                count < 15 -> 0xFF0284C7.toInt()
                count < 40 -> 0xFF2563EB.toInt()
                count < 100 -> 0xFF1D4ED8.toInt()
                else -> 0xFF1E40AF.toInt()
            }
        }
        layer == GisLayer.PARKING -> 0xFF0284C7.toInt()
        layer == GisLayer.EDUCATION -> 0xFF4F46E5.toInt()
        layer == GisLayer.HEALTHCARE -> 0xFFE11D48.toInt()
        layer == GisLayer.TOURISM -> 0xFFBE123C.toInt()
        layer == GisLayer.AQI_SENSORS -> {
            when {
                count < 15 -> 0xFFF59E0B.toInt()
                count < 40 -> 0xFFD97706.toInt()
                else -> 0xFFEA580C.toInt()
            }
        }
        else -> {
            when {
                count < 15 -> 0xFF0284C7.toInt()
                count < 40 -> 0xFF2563EB.toInt()
                count < 100 -> 0xFF4F46E5.toInt()
                else -> 0xFF4338CA.toInt()
            }
        }
    }
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bgColor
    }
    canvas.drawCircle(center, center, r, bgPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f * density
        color = android.graphics.Color.WHITE
    }
    canvas.drawCircle(center, center, r, strokePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = textSizeSp * density
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val textY = center - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(count.toString(), center, textY, textPaint)

    return bitmap
}

private fun JSONObject.asUrbanPlacePoint(layer: GisLayer, fallbackSubtitle: String): GisMapPoint? {
    val id = optString("id", optString("code", ""))
    if (id.isBlank()) return null
    val lat = optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("latitude", Double.NaN).takeIf { !it.isNaN() } ?: return null
    val lon = optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("longitude", Double.NaN).takeIf { !it.isNaN() } ?: return null
    val title = optString("name", fallbackSubtitle).ifBlank { fallbackSubtitle }
    val addr = optString("address", optString("district", "Hà Nội"))
    val desc = optString("description", optString("category", fallbackSubtitle)).ifBlank { fallbackSubtitle }
    return GisMapPoint(
        id = "${layer.key}-$id",
        layer = layer,
        title = title,
        subtitle = desc,
        lat = lat,
        lon = lon,
        address = addr,
        category = layer.title
    )
}

private fun JSONObject.asReportPoint(): GisMapPoint? {
    val id = optString("id", "")
    if (id.isBlank()) return null
    val rawLat = optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        ?: return null
    val rawLon = optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
        ?: return null

    // Phân tán bán kính nhẹ xác định cho các điểm trùng tọa độ chính xác
    val hash = kotlin.math.abs(id.hashCode())
    val angle = (hash % 12) * (2.0 * Math.PI / 12.0)
    val distanceDeg = ((hash / 12) % 4) * 0.00025
    val lat = rawLat + distanceDeg * kotlin.math.cos(angle)
    val lon = rawLon + distanceDeg * kotlin.math.sin(angle)

    return GisMapPoint(
        id = id,
        layer = GisLayer.REPORTS,
        title = optString("title", "Phản ánh hiện trường"),
        subtitle = optString("description", optString("category", "Hạ tầng")),
        lat = lat,
        lon = lon,
        state = optString("state", "submitted"),
        isAlert = false,
        address = optString("address", optString("location", "Hà Nội")),
        category = optString("category", "Hạ tầng")
    )
}

private fun JSONObject.asBulletinPoint(): GisMapPoint? {
    val id = optString("id", "")
    if (id.isBlank()) return null
    val rawLat = optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        ?: return null
    val rawLon = optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
        ?: return null

    // Với các cảnh báo có cùng tọa độ trong một khu vực (ví dụ các bản tin cùng phát tại KCN Hòa Lạc hoặc cùng trạm),
    // áp dụng phân tán bán kính nhẹ xác định (~70m - 250m) theo id.hashCode()
    // giúp các marker không bị đè khít lên nhau khi zoom gần (zoom >= 14), hiển thị tách bạch từng điểm để người dùng chọn xem chi tiết
    val hash = kotlin.math.abs(id.hashCode())
    val angle = (hash % 16) * (2.0 * Math.PI / 16.0)
    val distanceDeg = 0.0006 + ((hash / 16) % 5) * 0.00035 // ~70m - 250m
    val lat = rawLat + distanceDeg * kotlin.math.cos(angle)
    val lon = rawLon + distanceDeg * kotlin.math.sin(angle)

    val title = optString("title", "Cảnh báo khẩn cấp")
    val summary = optString("summary", optString("body", optString("content", "")))
    val address = optString("area", optString("location", "Hà Nội"))

    return GisMapPoint(
        id = id,
        layer = GisLayer.REPORTS,
        title = title,
        subtitle = summary,
        lat = lat,
        lon = lon,
        state = "alert",
        isAlert = true,
        address = address,
        category = "Cảnh báo"
    )
}

private fun JSONObject.asBusStopPoint(): GisMapPoint? {
    val id = optString("id", "")
    if (id.isBlank()) return null
    val lat = optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("latitude", Double.NaN).takeIf { !it.isNaN() } ?: return null
    val lon = optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("longitude", Double.NaN).takeIf { !it.isNaN() } ?: return null

    val routesArray = optJSONArray("routes")
    val routeList = mutableListOf<String>()
    if (routesArray != null) {
        for (i in 0 until routesArray.length()) {
            val r = routesArray.optString(i)
            if (r.isNotBlank()) routeList.add(r)
        }
    }

    return GisMapPoint(
        id = id,
        layer = GisLayer.BUS_STOPS,
        title = optString("name", "Trạm xe buýt"),
        subtitle = optString("description", "Điểm đón/trả khách"),
        lat = lat,
        lon = lon,
        routes = routeList,
        address = optString("address", "")
    )
}

private fun JSONObject.asAqiPoint(): GisMapPoint? {
    val id = optString("id", optString("code", optString("station_code", "")))
    if (id.isBlank()) return null
    val lat = optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("latitude", Double.NaN).takeIf { !it.isNaN() } ?: return null
    val lon = optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
        ?: optDouble("longitude", Double.NaN).takeIf { !it.isNaN() } ?: return null

    val latest = optJSONObject("latest_reading")
    val classification = optJSONObject("classification")

    val aqi = latest?.optInt("aqi") ?: if (has("aqi") && !isNull("aqi")) optInt("aqi") else null
    val level = classification?.optString("level") ?: optString("level", "unknown")
    val label = classification?.optString("label") ?: optString("label", "Chưa có AQI")

    val pm25Val = latest?.optDouble("pm25", Double.NaN)?.takeIf { !it.isNaN() }
        ?: if (has("pm25") && !isNull("pm25")) optDouble("pm25") else null
    val pm10Val = latest?.optDouble("pm10", Double.NaN)?.takeIf { !it.isNaN() }
        ?: if (has("pm10") && !isNull("pm10")) optDouble("pm10") else null
    val tempVal = latest?.optDouble("temperature", Double.NaN)?.takeIf { !it.isNaN() }
        ?: if (has("temperature") && !isNull("temperature")) optDouble("temperature") else null
    val humVal = latest?.optDouble("humidity", Double.NaN)?.takeIf { !it.isNaN() }
        ?: if (has("humidity") && !isNull("humidity")) optDouble("humidity") else null

    return GisMapPoint(
        id = id,
        layer = GisLayer.AQI_SENSORS,
        title = optString("station_name", optString("name", "Trạm quan trắc")),
        subtitle = optString("district", optString("area_type", "Hà Nội")),
        lat = lat,
        lon = lon,
        aqiValue = aqi,
        aqiLevel = level,
        aqiLabel = label,
        address = optString("address", optString("location", "")),
        pm25 = pm25Val,
        pm10 = pm10Val,
        temperature = tempVal,
        humidity = humVal
    )
}

private fun calcDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2)
    val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return r * c
}
