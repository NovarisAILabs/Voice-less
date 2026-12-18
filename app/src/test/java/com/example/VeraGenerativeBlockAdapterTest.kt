package com.example

import com.example.data.ai.VeraCore
import com.example.data.ai.VeraGenerativeBlockAdapter
import com.example.domain.model.ChartSeries
import com.example.domain.model.GenerativeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VeraGenerativeBlockAdapterTest {

    @Test
    fun chartBlockProducesChartAndTableSegments() {
        val response = VeraGenerativeBlockAdapter.toResponse(
            GenerativeBlock.ChartAndTable(
                title = "Monthly results",
                labels = listOf("Jan", "Feb"),
                series = listOf(ChartSeries("Sales", listOf(10.0, 12.0))),
                headers = listOf("Month", "Sales"),
                rows = listOf(listOf("Jan", "10"), listOf("Feb", "12"))
            )
        )

        assertEquals(listOf(VeraCore.Kind.CHART, VeraCore.Kind.TABLE), response.segments.map { it.kind })
        assertEquals(listOf(0, 1), response.segments.map { it.order })
        assertEquals("2", response.segments.first().payload["pointCount"])
    }

    @Test
    fun spatialMapCarriesCoordinatesForCoreValidation() {
        val response = VeraGenerativeBlockAdapter.toResponse(
            GenerativeBlock.SpatialMap(
                com.example.domain.model.SpatialMapData(
                    title = "Route",
                    initialMode = "2d",
                    origin = com.example.domain.model.MapPoint("Start", 6.3, 5.6),
                    destination = com.example.domain.model.MapPoint("End", 6.4, 5.7),
                    distance = "5 km",
                    eta = "12 min",
                    traffic = "Normal",
                    steps = emptyList(),
                    pins = emptyList()
                )
            )
        )

        val map = response.segments.single()
        assertEquals(VeraCore.Kind.MAP, map.kind)
        assertTrue(map.payload["lat"]!!.toDouble() in -90.0..90.0)
        assertTrue(map.payload["lng"]!!.toDouble() in -180.0..180.0)
    }

    @Test
    fun autonomousWidgetDoesNotCopyExecutableHtmlIntoVeraPayload() {
        val response = VeraGenerativeBlockAdapter.toResponse(
            GenerativeBlock.AutonomousWidget(
                id = "widget-1",
                title = "Demo",
                html = "<script>run()</script>",
                photoCount = 2
            )
        )

        assertEquals(VeraCore.Kind.INTERACTIVE, response.segments.single().kind)
        assertFalse(response.segments.single().payload.values.any { it.contains("<script>") })
    }
}
