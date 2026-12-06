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

import android.graphics.Bitmap
import android.graphics.PointF
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.roundToInt

private const val WALK_METERS_PER_MINUTE = 80.0
private const val WALK_PENALTY = 3.0
private const val TRANSFER_PENALTY_MINUTES = 8.0

private val LEG_COLORS = listOf("#0284C7", "#7C3AED")

internal data class BusJourneyStop(
    val id: String,
    val name: String,
    val position: LatLng
)

internal data class BusJourneyLeg(
    val routeNumber: String,
    val routeName: String,
    val colorHex: String,
    /** Các trạm đi qua, tính cả trạm đón và trạm xuống. */
    val stops: List<BusJourneyStop>,
    val path: List<LatLng>,
    /** Toàn bộ đường đi và các trạm của tuyến theo đúng chiều, để vẽ mờ làm nền. */
    val fullPath: List<LatLng>,
    val otherStops: List<BusJourneyStop>
)

internal data class BusWalk(
    val path: List<LatLng>,
    val meters: Int
) {
    val minutes: Int get() = if (meters <= 0) 0 else maxOf(1, (meters / WALK_METERS_PER_MINUTE).roundToInt())
}

internal data class BusJourney(
    val legs: List<BusJourneyLeg>,
    val walkToBoard: BusWalk,
    val walkToDest: BusWalk,
    val busMinutes: Int
) {
    val boardStop: BusJourneyStop get() = legs.first().stops.first()
    val alightStop: BusJourneyStop get() = legs.last().stops.last()
    val totalMinutes: Int get() = walkToBoard.minutes + busMinutes + walkToDest.minutes
    val routeLabel: String get() = legs.joinToString(" → ") { it.routeNumber }
    val rideStopCount: Int get() = legs.sumOf { it.stops.size - 1 }
    val allPoints: List<LatLng> get() = walkToBoard.path + legs.flatMap { it.path } + walkToDest.path
}

internal suspend fun planBusJourney(
    api: ApiClient,
    origin: FacilityRoutePoint,
    dest: FacilityRoutePoint
): BusJourney = withContext(Dispatchers.IO) {
    val found = api.list(
        "/bus/find?from_lat=${origin.lat}&from_lng=${origin.lon}&to_lat=${dest.lat}&to_lng=${dest.lon}"
    )
    val best = found
        .filter { (it.optJSONArray("trip_stops")?.length() ?: 0) >= 2 }
        .minByOrNull { busOptionScore(it, origin, dest) }
        ?: throw IllegalStateException("Chưa tìm thấy tuyến xe buýt phù hợp cho hành trình này. Thử chọn điểm khác hoặc chuyển sang Đi bộ / Xe cộ.")

    val tripStops = parseStops(best.optJSONArray("trip_stops"))
    val fullTripPath = parsePath(best.optJSONArray("path_segment"))
    val transfer = best.optJSONObject("transfer_stop")
    val secondRoute = best.optString("second_route_number")

    val rawLegs = mutableListOf<Triple<String, List<BusJourneyStop>, List<LatLng>>>()
    val transferIndex = transfer?.let { t -> tripStops.indexOfFirst { it.id == t.optString("stop_id") } } ?: -1
    if (transfer != null && transferIndex in 1 until tripStops.lastIndex) {
        val at = LatLng(transfer.optDouble("latitude"), transfer.optDouble("longitude"))
        val cut = nearestIndex(fullTripPath, at)
        val firstPath = if (cut > 0) fullTripPath.subList(0, cut + 1) else emptyList()
        val secondPath = if (cut > 0) fullTripPath.subList(cut, fullTripPath.size) else emptyList()
        rawLegs.add(Triple(best.optString("route_number"), tripStops.subList(0, transferIndex + 1), firstPath))
        rawLegs.add(Triple(secondRoute, tripStops.subList(transferIndex, tripStops.size), secondPath))
    } else {
        rawLegs.add(Triple(best.optString("route_number"), tripStops, fullTripPath))
    }

    val routes = runCatching { api.list("/bus/routes") }.getOrDefault(emptyList())
    val legs = rawLegs.mapIndexed { index, (number, stops, path) ->
        val summary = routes.firstOrNull { it.optString("route_number").equals(number, ignoreCase = true) }
        val routeId = summary?.optString("id") ?: "hn-bus-${number.lowercase()}"
        val detail = runCatching { api.item("/bus/routes/$routeId") }.getOrNull()
        val direction = detail?.let { directionOf(it, stops.first().id, stops.last().id) }
        val routeStops = direction?.let { parseStops(detail.optJSONArray("${it}_stops")) }.orEmpty()
        val usedIds = stops.map { it.id }.toSet()
        BusJourneyLeg(
            routeNumber = number,
            routeName = summary?.optString("name").orEmpty().ifBlank { best.optString("route_name") },
            colorHex = LEG_COLORS[index % LEG_COLORS.size],
            stops = stops,
            // Tuyến thiếu hình học thì nối qua các trạm.
            path = if (path.size >= 2) path else stops.map { it.position },
            fullPath = direction?.let { parsePath(detail.optJSONArray("${it}_path")) }.orEmpty(),
            otherStops = routeStops.filter { it.id !in usedIds }
        )
    }

    val board = legs.first().stops.first()
    val alight = legs.last().stops.last()
    val walkIn = async { busWalk(origin, FacilityRoutePoint(board.name, board.position.latitude, board.position.longitude)) }
    val walkOut = async { busWalk(FacilityRoutePoint(alight.name, alight.position.latitude, alight.position.longitude), dest) }

    BusJourney(
        legs = legs,
        walkToBoard = walkIn.await(),
        walkToDest = walkOut.await(),
        busMinutes = best.optInt("estimated_minutes")
    )
}

internal fun busJourneySteps(journey: BusJourney, originLabel: String, destLabel: String): List<String> = buildList {
    add("Đi bộ ${journey.walkToBoard.meters} m từ $originLabel đến trạm ${journey.boardStop.name}")
    journey.legs.forEachIndexed { index, leg ->
        val verb = if (index == 0) "Đón" else "Đổi sang"
        add("$verb tuyến ${leg.routeNumber}, đi ${leg.stops.size - 1} trạm, xuống tại ${leg.stops.last().name}")
    }
    add("Đi bộ ${journey.walkToDest.meters} m đến $destLabel")
}

private fun busOptionScore(option: JSONObject, origin: FacilityRoutePoint, dest: FacilityRoutePoint): Double {
    fun metersTo(stop: JSONObject?, point: FacilityRoutePoint): Double =
        if (stop == null) 0.0
        else LatLng(stop.optDouble("latitude"), stop.optDouble("longitude")).distanceTo(LatLng(point.lat, point.lon))

    val walk = metersTo(option.optJSONObject("board_stop"), origin) + metersTo(option.optJSONObject("alight_stop"), dest)
    val transfer = if (option.optString("type") == "transfer") TRANSFER_PENALTY_MINUTES else 0.0
    return option.optInt("estimated_minutes") + walk / WALK_METERS_PER_MINUTE * WALK_PENALTY + transfer
}

private suspend fun busWalk(from: FacilityRoutePoint, to: FacilityRoutePoint): BusWalk {
    val start = LatLng(from.lat, from.lon)
    val end = LatLng(to.lat, to.lon)
    val direct = start.distanceTo(end)
    if (direct < 15.0) return BusWalk(listOf(start, end), direct.roundToInt())
    return try {
        val road = fetchFacilityRoadRoute(from, to, "foot")
        // Nối thêm hai đầu để nét đứt chạm đúng điểm đi và trạm.
        BusWalk(listOf(start) + road.boundsPoints + end, road.distanceMeters.roundToInt())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        BusWalk(listOf(start, end), direct.roundToInt())
    }
}

private fun directionOf(detail: JSONObject, fromId: String, toId: String): String? =
    listOf("forward", "backward").firstOrNull { direction ->
        val ids = parseStops(detail.optJSONArray("${direction}_stops")).map { it.id }
        val from = ids.indexOf(fromId)
        from >= 0 && ids.lastIndexOf(toId) > from
    }

private fun parseStops(array: JSONArray?): List<BusJourneyStop> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        val stop = array.optJSONObject(i) ?: continue
        add(
            BusJourneyStop(
                id = stop.optString("stop_id"),
                name = stop.optString("name"),
                position = LatLng(stop.optDouble("latitude"), stop.optDouble("longitude"))
            )
        )
    }
}

/** Server trả toạ độ theo thứ tự [kinh độ, vĩ độ]. */
private fun parsePath(array: JSONArray?): List<LatLng> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        val point = array.optJSONArray(i) ?: continue
        add(LatLng(point.optDouble(1), point.optDouble(0)))
    }
}

private fun nearestIndex(path: List<LatLng>, target: LatLng): Int =
    path.indices.minByOrNull { path[it].distanceTo(target) } ?: -1

// ---- Lớp bản đồ ----

private const val CONTEXT_LINE = "bus-journey-context-line"
private const val CONTEXT_STOPS = "bus-journey-context-stops"
private const val WALK_LINE = "bus-journey-walk"
private val RIDE_LINES = listOf("bus-journey-ride-0", "bus-journey-ride-1")
private const val BADGES = "bus-journey-badges"
private const val EMPTY_COLLECTION = "{\"type\":\"FeatureCollection\",\"features\":[]}"

internal fun addBusJourneyLayers(style: Style) {
    style.addSource(GeoJsonSource(CONTEXT_LINE, EMPTY_COLLECTION))
    style.addLayer(
        LineLayer(CONTEXT_LINE, CONTEXT_LINE).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor("#64748B")),
            PropertyFactory.lineWidth(3.0f),
            PropertyFactory.lineOpacity(0.35f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )

    RIDE_LINES.forEachIndexed { index, id ->
        style.addSource(GeoJsonSource(id, EMPTY_COLLECTION))
        style.addLayer(
            LineLayer("$id-casing", id).withProperties(
                PropertyFactory.lineColor(android.graphics.Color.WHITE),
                PropertyFactory.lineWidth(9.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer(id, id).withProperties(
                PropertyFactory.lineColor(android.graphics.Color.parseColor(LEG_COLORS[index])),
                PropertyFactory.lineWidth(6.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    style.addSource(GeoJsonSource(CONTEXT_STOPS, EMPTY_COLLECTION))
    style.addLayer(
        CircleLayer(CONTEXT_STOPS, CONTEXT_STOPS).withProperties(
            PropertyFactory.circleRadius(4.0f),
            PropertyFactory.circleColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeColor(android.graphics.Color.parseColor("#64748B")),
            PropertyFactory.circleStrokeWidth(2.0f)
        )
    )

    style.addSource(GeoJsonSource(WALK_LINE, EMPTY_COLLECTION))
    style.addLayer(
        LineLayer(WALK_LINE, WALK_LINE).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor("#334155")),
            PropertyFactory.lineWidth(4.0f),
            PropertyFactory.lineDasharray(arrayOf(1.2f, 1.6f)),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )

    // Huy hiệu trạm ở lớp trên cùng để không bị đường đi che.
    style.addSource(GeoJsonSource(BADGES, EMPTY_COLLECTION))
    style.addLayer(
        SymbolLayer(BADGES, BADGES).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)
        )
    )
}

internal data class BusBadge(val position: LatLng, val key: String, val bitmap: Bitmap, val label: String)

/** Các huy hiệu sau vẽ đè lên huy hiệu trước. */
internal fun setBusBadges(style: Style, badges: List<BusBadge>) {
    val features = badges.map {
        style.addImage(it.key, it.bitmap)
        pointFeature(it.position).put("properties", JSONObject().put("icon", it.key).put("label", it.label))
    }
    style.getSourceAs<GeoJsonSource>(BADGES)?.setGeoJson(
        JSONObject().put("type", "FeatureCollection").put("features", JSONArray(features)).toString()
    )
}

/** Tên trạm của huy hiệu tại điểm chạm, nếu có. */
internal fun busBadgeLabelAt(map: MapLibreMap, point: PointF): String? =
    map.queryRenderedFeatures(point, BADGES).lastOrNull()?.getStringProperty("label")

/** Truyền null để xoá hành trình khỏi bản đồ. */
internal fun updateBusJourneyLayers(style: Style, journey: BusJourney?) {
    fun set(id: String, features: List<JSONObject>) {
        style.getSourceAs<GeoJsonSource>(id)?.setGeoJson(
            JSONObject().put("type", "FeatureCollection").put("features", JSONArray(features)).toString()
        )
    }

    val legs = journey?.legs.orEmpty()
    set(CONTEXT_LINE, legs.mapNotNull { lineFeature(it.fullPath) })
    set(CONTEXT_STOPS, legs.flatMap { it.otherStops }.map { pointFeature(it.position) })
    RIDE_LINES.forEachIndexed { index, id -> set(id, listOfNotNull(legs.getOrNull(index)?.let { lineFeature(it.path) })) }
    if (journey == null) set(BADGES, emptyList())
    set(WALK_LINE, listOfNotNull(journey?.walkToBoard?.let { lineFeature(it.path) }, journey?.walkToDest?.let { lineFeature(it.path) }))
}

// ---- Đường đi của tab Xe buýt: nằm dưới các marker bấm được ----

private const val TRIP_RIDE = "bus-trip-ride"
private const val TRIP_WALK = "bus-trip-walk"
private const val ANNOTATION_POINTS = "org.maplibre.annotations.points"

internal fun addTripLineLayers(style: Style) {
    style.addSource(GeoJsonSource(TRIP_RIDE, EMPTY_COLLECTION))
    style.addSource(GeoJsonSource(TRIP_WALK, EMPTY_COLLECTION))
    val layers = listOf(
        LineLayer("$TRIP_RIDE-casing", TRIP_RIDE).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.WHITE),
            PropertyFactory.lineWidth(9.5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        ),
        LineLayer(TRIP_RIDE, TRIP_RIDE).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor(LEG_COLORS[0])),
            PropertyFactory.lineWidth(6.0f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        ),
        LineLayer(TRIP_WALK, TRIP_WALK).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor("#334155")),
            PropertyFactory.lineWidth(4.0f),
            PropertyFactory.lineDasharray(arrayOf(1.2f, 1.6f)),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    layers.forEach {
        if (style.getLayer(ANNOTATION_POINTS) != null) style.addLayerBelow(it, ANNOTATION_POINTS) else style.addLayer(it)
    }
}

/** Truyền danh sách rỗng để xoá đường. */
internal fun setTripLines(style: Style, ride: List<LatLng>, walks: List<List<LatLng>>) {
    fun set(id: String, paths: List<List<LatLng>>) {
        style.getSourceAs<GeoJsonSource>(id)?.setGeoJson(
            JSONObject().put("type", "FeatureCollection").put("features", JSONArray(paths.mapNotNull(::lineFeature))).toString()
        )
    }
    set(TRIP_RIDE, listOf(ride))
    set(TRIP_WALK, walks)
}

private fun coordinate(point: LatLng): JSONArray = JSONArray().put(point.longitude).put(point.latitude)

private fun feature(type: String, coordinates: JSONArray): JSONObject = JSONObject()
    .put("type", "Feature")
    .put("properties", JSONObject())
    .put("geometry", JSONObject().put("type", type).put("coordinates", coordinates))

private fun lineFeature(path: List<LatLng>): JSONObject? =
    if (path.size < 2) null else feature("LineString", JSONArray(path.map(::coordinate)))

private fun pointFeature(point: LatLng): JSONObject = feature("Point", coordinate(point))
