// SPDX-License-Identifier: Apache-2.0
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

package org.houhackathon.opencity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

private const val TRAFFIC_MAP_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val EMPTY_TRAFFIC_SEGMENTS = "{\"type\":\"FeatureCollection\",\"features\":[]}"
private const val EMPTY_TRAFFIC_METRICS = "{\"features\":[]}"

private data class TrafficSimulationBounds(val west: Double, val south: Double, val east: Double, val north: Double)

private fun colorTrafficSegments(segmentsJson: String, metricsJson: String): String {
    val metricFeatures = JSONObject(metricsJson).optJSONArray("features") ?: JSONArray()
    val metricsByLane = (0 until metricFeatures.length()).mapNotNull { index ->
        val metric = metricFeatures.optJSONObject(index) ?: return@mapNotNull null
        metric.optString("lane_id").takeIf(String::isNotBlank)?.let { it to metric }
    }.toMap()
    val collection = JSONObject(segmentsJson)
    val features = collection.optJSONArray("features") ?: JSONArray()
    for (index in 0 until features.length()) {
        val feature = features.optJSONObject(index) ?: continue
        val properties = feature.optJSONObject("properties") ?: JSONObject().also {
            feature.put("properties", it)
        }
        val metric = metricsByLane[properties.optString("lane_id")]
        properties.put("color", metric?.optString("color")?.takeIf(String::isNotBlank) ?: "#10b981")
        properties.put("traffic_level", metric?.optString("traffic_level") ?: "no_data")
        if (metric != null) {
            properties.put("speed_kmh", metric.optDouble("speed_kmh"))
            properties.put("sample_count", metric.optInt("sample_count"))
        } else {
            properties.remove("speed_kmh")
            properties.put("sample_count", 0)
        }
    }
    return collection.toString()
}

private fun trafficSimulationBounds(segmentsJson: String): TrafficSimulationBounds? {
    val features = JSONObject(segmentsJson).optJSONArray("features") ?: return null
    var west = Double.POSITIVE_INFINITY
    var south = Double.POSITIVE_INFINITY
    var east = Double.NEGATIVE_INFINITY
    var north = Double.NEGATIVE_INFINITY
    for (index in 0 until features.length()) {
        val coordinates = features.optJSONObject(index)?.optJSONObject("geometry")?.optJSONArray("coordinates")
            ?: continue
        for (pointIndex in 0 until coordinates.length()) {
            val point = coordinates.optJSONArray(pointIndex) ?: continue
            if (point.length() < 2) continue
            val lon = point.optDouble(0, Double.NaN)
            val lat = point.optDouble(1, Double.NaN)
            if (!lon.isFinite() || !lat.isFinite()) continue
            west = minOf(west, lon)
            south = minOf(south, lat)
            east = maxOf(east, lon)
            north = maxOf(north, lat)
        }
    }
    return if (west.isFinite() && south.isFinite() && east.isFinite() && north.isFinite()) {
        TrafficSimulationBounds(west, south, east, north)
    } else null
}

@Composable
fun TrafficSimulationScreen(api: ApiClient, revision: Int) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<JSONObject?>(null) }
    var segmentsGeoJson by remember { mutableStateOf(EMPTY_TRAFFIC_SEGMENTS) }
    var frameTimes by remember { mutableStateOf(emptyList<Int>()) }
    var frameIndex by remember { mutableStateOf(0) }
    var frameMetricsJson by remember { mutableStateOf(EMPTY_TRAFFIC_METRICS) }
    var frameSecond by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(api, revision) {
        loading = true
        error = ""
        try {
            val result = api.get("/traffic-simulation/summary")
            val segments = api.get("/traffic-simulation/segments")
            summary = result
            segmentsGeoJson = segments.toString()
            val times = result.optJSONArray("frame_times")
            frameTimes = if (times == null) emptyList() else (0 until times.length()).map { times.optInt(it) }
            frameIndex = 0
        } catch (exception: Exception) {
            error = exception.message ?: "Không tải được dữ liệu mô phỏng."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(api, frameTimes, frameIndex) {
        val requestedTime = frameTimes.getOrNull(frameIndex) ?: return@LaunchedEffect
        delay(160)
        loading = true
        try {
            val frame = api.get("/traffic-simulation/frame?time_sec=$requestedTime")
            frameMetricsJson = frame.toString()
            frameSecond = frame.optInt("time_sec", requestedTime)
            error = ""
        } catch (exception: Exception) {
            error = exception.message ?: "Không tải được khung mô phỏng."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(playing, frameTimes) {
        if (!playing || frameTimes.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(1_200)
            frameIndex = (frameIndex + 1) % frameTimes.size
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { mapInstance ->
            mapInstance.setStyle(Style.Builder().fromUri(TRAFFIC_MAP_STYLE)) { style ->
                style.addSource(GeoJsonSource("traffic-simulation-source", EMPTY_TRAFFIC_SEGMENTS))
                style.addLayer(
                    LineLayer("traffic-simulation-segments", "traffic-simulation-source").withProperties(
                        PropertyFactory.lineColor(Expression.get("color")),
                        PropertyFactory.lineWidth(3.5f),
                        PropertyFactory.lineCap("round"),
                        PropertyFactory.lineJoin("round"),
                        PropertyFactory.lineOpacity(0.95f)
                    )
                )
                mapInstance.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(21.02, 105.83))
                    .zoom(11.0)
                    .build()
                map = mapInstance
                styleReady = true
            }
        }
    }

    LaunchedEffect(map, styleReady, segmentsGeoJson, frameMetricsJson) {
        if (!styleReady || segmentsGeoJson == EMPTY_TRAFFIC_SEGMENTS) return@LaunchedEffect
        val styledSegments = withContext(Dispatchers.Default) {
            colorTrafficSegments(segmentsGeoJson, frameMetricsJson)
        }
        map?.getStyle()?.getSourceAs<GeoJsonSource>("traffic-simulation-source")?.setGeoJson(styledSegments)
    }

    LaunchedEffect(map, styleReady, segmentsGeoJson) {
        if (!styleReady || segmentsGeoJson == EMPTY_TRAFFIC_SEGMENTS) return@LaunchedEffect
        val bounds = withContext(Dispatchers.Default) { trafficSimulationBounds(segmentsGeoJson) } ?: return@LaunchedEffect
        val mapBounds = org.maplibre.android.geometry.LatLngBounds.Builder()
            .include(LatLng(bounds.north, bounds.west))
            .include(LatLng(bounds.south, bounds.east))
            .build()
        map?.animateCamera(CameraUpdateFactory.newLatLngBounds(mapBounds, 36))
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
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    val features = runCatching { JSONObject(frameMetricsJson).optJSONArray("features") }.getOrNull()
    val featureCount = features?.length() ?: 0
    val congestedCount = (0 until featureCount).count { index ->
        features?.optJSONObject(index)?.optString("traffic_level") == "congested"
    }
    val sampleCount = (0 until featureCount).sumOf { index -> features?.optJSONObject(index)?.optInt("sample_count") ?: 0 }
    val averageSpeed = if (sampleCount == 0) "—" else {
        val total = (0 until featureCount).sumOf { index ->
            val feature = features?.optJSONObject(index)
            (feature?.optDouble("speed_kmh") ?: 0.0) * (feature?.optInt("sample_count") ?: 0)
        }
        String.format("%.1f", total / sampleCount)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("DỮ LIỆU MÔ PHỎNG · SUMO", color = Color(0xFF1D4ED8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Phát lại mô phỏng giao thông", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(summary?.optString("description") ?: "Đang tải dữ liệu mô phỏng của nhóm.", fontSize = 12.sp, color = Color(0xFF64748B))
            }
        }

        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().height(390.dp))
        }

        if (loading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Đang tải khung mô phỏng…", fontSize = 12.sp)
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFB91C1C), fontSize = 12.sp)

        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { playing = !playing },
                        enabled = frameTimes.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        androidx.compose.material3.Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Text(if (playing) "Tạm dừng" else "Phát", modifier = Modifier.padding(start = 4.dp))
                    }
                    Button(onClick = { playing = false; frameIndex = 0 }, shape = RoundedCornerShape(12.dp)) {
                        androidx.compose.material3.Icon(Icons.Default.Refresh, contentDescription = "Về đầu")
                    }
                    Spacer(Modifier.weight(1f))
                    Text("%02d:%02d".format(frameSecond / 60, frameSecond % 60), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                }
                Slider(
                    value = frameIndex.toFloat(),
                    onValueChange = { frameIndex = it.toInt().coerceIn(0, (frameTimes.size - 1).coerceAtLeast(0)) },
                    valueRange = 0f..(frameTimes.size - 1).coerceAtLeast(0).toFloat(),
                    enabled = frameTimes.size > 1
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("${summary?.optInt("frame_count", 0) ?: 0} khung", fontSize = 11.sp, color = Color(0xFF64748B))
                    Text("Mỗi ${summary?.optInt("interval_sec", 0) ?: 0} giây", fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TrafficStatCard("Đoạn có dữ liệu", featureCount.toString(), Modifier.weight(1f))
            TrafficStatCard("Ùn tắc", congestedCount.toString(), Modifier.weight(1f))
            TrafficStatCard("Tốc độ TB", "$averageSpeed km/h", Modifier.weight(1f))
        }
        Text("Mỗi nét là một làn SUMO; màu thể hiện tốc độ trung bình của khung đang chọn. Dữ liệu mô phỏng, không phải trực tiếp.", fontSize = 11.sp, color = Color(0xFF64748B))
    }
}

@Composable
private fun TrafficStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, fontSize = 10.sp, color = Color(0xFF64748B))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
        }
    }
}
