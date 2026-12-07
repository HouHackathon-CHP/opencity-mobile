// SPDX-FileCopyrightText: 2026 HouHackathon-CHP
// SPDX-License-Identifier: Apache-2.0

package org.houhackathon.opencity

import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class BusJourneyTest {
    private fun stop(id: String, name: String) = BusJourneyStop(id, name, LatLng(21.0, 105.8))

    private fun leg(number: String, vararg names: String) = BusJourneyLeg(
        routeNumber = number,
        routeName = "Tuyến $number",
        colorHex = "#0284C7",
        stops = names.mapIndexed { i, n -> stop("$number-$i", n) },
        path = emptyList(),
        fullPath = emptyList(),
        otherStops = emptyList()
    )

    private val transferJourney = BusJourney(
        legs = listOf(leg("32", "Cầu Giấy", "Kim Mã", "Nhổn"), leg("09", "Nhổn", "Bờ Hồ")),
        walkToBoard = BusWalk(emptyList(), 240),
        walkToDest = BusWalk(emptyList(), 0),
        busMinutes = 35
    )

    @Test
    fun summarisesStopsRoutesAndTime() {
        assertEquals("Cầu Giấy", transferJourney.boardStop.name)
        assertEquals("Bờ Hồ", transferJourney.alightStop.name)
        assertEquals("32 → 09", transferJourney.routeLabel)
        assertEquals(3, transferJourney.rideStopCount)
        // 240 m đi bộ ≈ 3 phút, 0 m = 0 phút.
        assertEquals(38, transferJourney.totalMinutes)
    }

    @Test
    fun walkingTimeIsAtLeastOneMinuteWhenThereIsAnyDistance() {
        assertEquals(0, BusWalk(emptyList(), 0).minutes)
        assertEquals(1, BusWalk(emptyList(), 10).minutes)
        assertEquals(5, BusWalk(emptyList(), 400).minutes)
    }

    @Test
    fun buildsStepByStepInstructions() {
        assertEquals(
            listOf(
                "Đi bộ 240 m từ Nhà đến trạm Cầu Giấy",
                "Đón tuyến 32, đi 2 trạm, xuống tại Nhổn",
                "Đổi sang tuyến 09, đi 1 trạm, xuống tại Bờ Hồ",
                "Đi bộ 0 m đến Hồ Gươm"
            ),
            busJourneySteps(transferJourney, "Nhà", "Hồ Gươm")
        )
    }
}
