package com.example

import com.example.data.ai.VeraCore
import com.example.data.ai.VeraGenerativeBlockAdapter
import com.example.data.ai.VeraNativeRendererRegistry
import com.example.domain.model.ChartSeries
import com.example.domain.model.GenerativeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VeraNativeRendererRegistryTest {

    @Test
    fun registryAdvertisesOnlyImplementedNativeRendererFamilies() {
        val kinds = VeraNativeRendererRegistry.registeredKinds()
        assertTrue(kinds.contains(VeraCore.Kind.MAP))
        assertTrue(kinds.contains(VeraCore.Kind.CHART))
        assertTrue(kinds.contains(VeraCore.Kind.TABLE))
        assertTrue(kinds.contains(VeraCore.Kind.GALLERY))
        assertTrue(kinds.contains(VeraCore.Kind.DOCUMENT))
        assertTrue(kinds.contains(VeraCore.Kind.INTERACTIVE))
        assertFalse(kinds.contains(VeraCore.Kind.NEWS))
        assertFalse(kinds.contains(VeraCore.Kind.VIDEO))
    }

    @Test
    fun chartAndTablePlanSelectsRegisteredNativeRenderers() {
        val block = GenerativeBlock.ChartAndTable(
            title = "Monthly results",
            labels = listOf("Jan", "Feb"),
            series = listOf(ChartSeries("Sales", listOf(10.0, 12.0))),
            headers = listOf("Month", "Sales"),
            rows = listOf(listOf("Jan", "10"), listOf("Feb", "12"))
        )
        val response = VeraGenerativeBlockAdapter.toResponse(block)
        val plan = VeraNativeRendererRegistry.plan(
            response = response,
            request = VeraNativeRendererRegistry.nativeIntent(block),
            widthDp = 390,
            heightDp = 800
        )

        assertFalse(plan.fallbackToText)
        assertTrue(plan.selected.any { it.type == VeraCore.Kind.CHART })
        assertTrue(plan.selected.any { it.type == VeraCore.Kind.TABLE })
        assertEquals(VeraCore.Layout.CHART, plan.layout)
    }

    @Test
    fun galleryPlanUsesPhoneFriendlyCarousel() {
        val block = GenerativeBlock.VisualConcepts(
            concepts = listOf(
                com.example.domain.model.VisualConceptItem("A", "First", 0L),
                com.example.domain.model.VisualConceptItem("B", "Second", 0L),
                com.example.domain.model.VisualConceptItem("C", "Third", 0L)
            ),
            sources = emptyList()
        )
        val response = VeraGenerativeBlockAdapter.toResponse(block)
        val plan = VeraNativeRendererRegistry.plan(
            response = response,
            request = VeraNativeRendererRegistry.nativeIntent(block),
            widthDp = 390,
            heightDp = 800
        )

        assertFalse(plan.fallbackToText)
        assertEquals(VeraCore.Layout.CAROUSEL, plan.layout)
        assertTrue(plan.selected.any { it.type == VeraCore.Kind.GALLERY })
    }
}
