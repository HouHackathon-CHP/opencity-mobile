// SPDX-FileCopyrightText: 2026 HouHackathon-CHP
// SPDX-License-Identifier: Apache-2.0

package org.houhackathon.opencity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng
import java.util.Locale

class RoutingLogicTest {
    @Test
    fun haversineDistanceBetweenHanoiLandmarks() {
        // Hồ Hoàn Kiếm -> Văn Miếu, khoảng 1,75 km theo đường chim bay.
        val km = facilityDistanceKm(21.0287, 105.8524, 21.0293, 105.8355)
        assertEquals(1.75, km, 0.05)
        assertEquals(0.0, facilityDistanceKm(21.0, 105.0, 21.0, 105.0), 1e-9)
    }

    @Test
    fun distanceIsSymmetric() {
        val a = facilityDistanceKm(21.03, 105.85, 20.98, 105.79)
        val b = facilityDistanceKm(20.98, 105.79, 21.03, 105.85)
        assertEquals(a, b, 1e-9)
    }

    @Test
    fun formatsShortDistancesInMetresAndLongerInKilometres() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("350 m", formatFacilityDistance(0.35))
            assertEquals("999 m", formatFacilityDistance(0.999))
            assertEquals("1.0 km", formatFacilityDistance(1.0))
            assertEquals("12.3 km", formatFacilityDistance(12.34))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun distanceToRouteIsZeroOnTheLineAndPerpendicularBesideIt() {
        val route = listOf(LatLng(21.03, 105.85), LatLng(21.03, 105.86))
        assertEquals(0.0, distanceToRouteMeters(21.03, 105.855, route), 0.01)
        // 0,001 độ vĩ ≈ 111 m.
        assertEquals(111.3, distanceToRouteMeters(21.031, 105.855, route), 0.5)
    }

    @Test
    fun distanceToRouteHandlesDegenerateRoutes() {
        assertEquals(Double.MAX_VALUE, distanceToRouteMeters(21.0, 105.0, emptyList()), 0.0)
        val single = distanceToRouteMeters(21.03, 105.85, listOf(LatLng(21.031, 105.85)))
        assertEquals(111.2, single, 0.5)
    }

    @Test
    fun translatesOsrmManeuversToVietnamese() {
        assertEquals("Xuất phát trên Phố Huế", translateFacilityManeuver("depart", "", "Phố Huế"))
        assertEquals("Đã đến nơi", translateFacilityManeuver("arrive", "", "Phố Huế"))
        assertEquals("Rẽ trái vào Hàng Bài", translateFacilityManeuver("turn", "left", "Hàng Bài"))
        assertEquals("Rẽ nhẹ sang phải", translateFacilityManeuver("fork", "slight right", ""))
        assertEquals("Đi thẳng vào Tràng Tiền", translateFacilityManeuver("turn", "straight", "Tràng Tiền"))
        assertEquals("Vào vòng xuyến, rẽ phải", translateFacilityManeuver("roundabout", "right", ""))
        assertEquals("Nhập làn vào Vành đai 2", translateFacilityManeuver("merge", "", "Vành đai 2"))
        assertEquals("Đi tiếp theo Lê Duẩn", translateFacilityManeuver("new name", "", "Lê Duẩn"))
        assertEquals("Chếch quay đầu", translateFacilityManeuver("continue", "uturn", ""))
        assertEquals("Đi tiếp", translateFacilityManeuver("notification", "", ""))
    }

    @Test
    fun aqiLabelsFollowUsEpaBands() {
        assertEquals("Tốt", greenAqiLabel(0.0))
        assertEquals("Tốt", greenAqiLabel(50.0))
        assertEquals("Trung bình", greenAqiLabel(50.1))
        assertEquals("Kém", greenAqiLabel(150.0))
        assertEquals("Xấu", greenAqiLabel(200.0))
        assertEquals("Rất xấu", greenAqiLabel(301.0))
    }

    @Test
    fun formatsTravelDuration() {
        assertEquals("1 phút", formatDurationMin(5.0))
        assertEquals("15 phút", formatDurationMin(900.0))
        assertEquals("1 giờ 0 phút", formatDurationMin(3600.0))
        assertEquals("2 giờ 5 phút", formatDurationMin(7500.0))
    }
}
