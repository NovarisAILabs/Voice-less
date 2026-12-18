package com.example.data.ai

import com.example.domain.model.GenerativeBlock

/**
 * Android's native renderer capability catalogue for VERA.
 *
 * These entries describe which existing Compose renderer can consume each structured segment.
 * They do not execute HTML or replace the native renderer; they let VERA plan against real
 * capabilities instead of assuming every segment kind is renderable.
 */
internal object VeraNativeRendererRegistry {
    private val registry = VeraCore.Registry(
        listOf(
            renderer(VeraCore.Kind.MAP) { it.containsKeys("lat", "lng", "destination") },
            renderer(VeraCore.Kind.TABLE) { it.containsKeys("columnCount", "rowCount") },
            renderer(VeraCore.Kind.CHART) { it.containsKeys("labelCount", "seriesCount", "pointCount") },
            renderer(VeraCore.Kind.GALLERY) { it.containsKeys("conceptCount", "sourceCount") },
            renderer(VeraCore.Kind.DOCUMENT) { it.containsKeys("slideCount", "title") },
            renderer(VeraCore.Kind.INTERACTIVE) { it.containsKey("type") && it.containsKey("title") },
            renderer(VeraCore.Kind.TEXT) { it.containsKey("markdown") }
        )
    )

    fun supports(segment: VeraCore.Segment): Boolean = registry.supports(segment)

    fun registeredKinds(): Set<VeraCore.Kind> = registry.registeredKinds()

    fun plan(
        response: VeraCore.Response,
        request: String,
        widthDp: Int,
        heightDp: Int,
        reducedMotion: Boolean = false
    ): VeraCore.RenderPlan = VeraCore.plan(
        response = response,
        request = request,
        viewport = VeraCore.Viewport(
            widthDp = widthDp.coerceAtLeast(1),
            heightDp = heightDp.coerceAtLeast(1),
            device = if (widthDp >= 840) VeraCore.Device.TABLET else VeraCore.Device.MOBILE,
            reducedMotion = reducedMotion
        ),
        registry = registry
    )

    fun nativeIntent(block: GenerativeBlock): String = when (block) {
        is GenerativeBlock.SpatialMap -> "directions and map"
        is GenerativeBlock.FlowCardsAndTable -> "compare structured information"
        is GenerativeBlock.Flashcards -> "interactive study cards"
        is GenerativeBlock.ChartAndTable -> "explain data chart"
        is GenerativeBlock.SlidesPreview -> "create document slides"
        is GenerativeBlock.VisualConcepts -> "show me visual concepts"
        is GenerativeBlock.LiveCards -> "show live interactive cards"
        is GenerativeBlock.AutonomousWidget -> "show interactive widget"
    }

    private fun renderer(
        kind: VeraCore.Kind,
        accepts: (Map<String, String>) -> Boolean
    ) = object : VeraCore.Renderer {
        override val kind: VeraCore.Kind = kind
        override fun supports(payload: Map<String, String>): Boolean =
            payload.isNotEmpty() && accepts(payload)
    }

    private fun Map<String, String>.containsKeys(vararg keys: String): Boolean =
        keys.all { containsKey(it) }
}
