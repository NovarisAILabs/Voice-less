package com.example.data.ai

import com.example.domain.model.GenerativeBlock
import java.util.UUID

/**
 * Converts AURORA's existing native generative blocks into provider-neutral VERA segments.
 *
 * This adapter deliberately carries structured metadata rather than executable widget HTML.
 * The existing Compose renderers remain responsible for rendering their native block types.
 */
internal object VeraGenerativeBlockAdapter {

    fun toResponse(block: GenerativeBlock, provider: String? = null): VeraCore.Response {
        val segments = mutableListOf<VeraCore.Segment>()
        val sources = mutableListOf<VeraCore.Source>()

        fun add(
            kind: VeraCore.Kind,
            payload: Map<String, String>,
            importance: Double = 0.7,
            id: String,
            sourceIds: List<String> = emptyList()
        ) {
            segments += VeraCore.Segment(
                id = id,
                order = segments.size,
                kind = kind,
                payload = payload,
                sourceIds = sourceIds,
                importance = importance
            )
        }

        when (block) {
            is GenerativeBlock.SpatialMap -> {
                val map = block.data
                add(
                    VeraCore.Kind.MAP,
                    mapOf(
                        "title" to map.title,
                        "lat" to map.destination.lat.toString(),
                        "lng" to map.destination.lon.toString(),
                        "origin" to map.origin.name,
                        "destination" to map.destination.name,
                        "distance" to map.distance,
                        "eta" to map.eta,
                        "stepCount" to map.steps.size.toString(),
                        "pinCount" to map.pins.size.toString()
                    ),
                    importance = 0.95,
                    id = "spatial-map"
                )
            }
            is GenerativeBlock.FlowCardsAndTable -> {
                add(
                    VeraCore.Kind.TABLE,
                    mapOf(
                        "title" to "Flow cards and table",
                        "columnCount" to block.headers.size.toString(),
                        "rowCount" to block.rows.size.toString(),
                        "cardCount" to block.cards.size.toString()
                    ),
                    id = "flow-table"
                )
            }
            is GenerativeBlock.Flashcards -> {
                add(
                    VeraCore.Kind.INTERACTIVE,
                    mapOf("type" to "flashcards", "title" to block.title, "itemCount" to block.cards.size.toString()),
                    id = "flashcards"
                )
            }
            is GenerativeBlock.ChartAndTable -> {
                add(
                    VeraCore.Kind.CHART,
                    mapOf(
                        "title" to block.title,
                        "labelCount" to block.labels.size.toString(),
                        "seriesCount" to block.series.size.toString(),
                        "pointCount" to block.series.sumOf { it.values.size }.toString()
                    ),
                    importance = 0.9,
                    id = "chart"
                )
                if (block.headers.isNotEmpty()) {
                    add(
                        VeraCore.Kind.TABLE,
                        mapOf(
                            "title" to block.title,
                            "columnCount" to block.headers.size.toString(),
                            "rowCount" to block.rows.size.toString()
                        ),
                        id = "chart-table"
                    )
                }
            }
            is GenerativeBlock.SlidesPreview -> {
                add(
                    VeraCore.Kind.DOCUMENT,
                    mapOf("title" to block.artifactTitle, "slideCount" to block.slides.size.toString()),
                    id = "slides"
                )
            }
            is GenerativeBlock.VisualConcepts -> {
                block.sources.forEachIndexed { index, source ->
                    if (VeraCore.isSafeHttpUrl(source.url)) {
                        sources += VeraCore.Source(
                            id = "visual-source-$index",
                            title = source.title.ifBlank { source.domain },
                            url = source.url,
                            publisher = source.domain
                        )
                    }
                }
                add(
                    VeraCore.Kind.GALLERY,
                    mapOf(
                        "conceptCount" to block.concepts.size.toString(),
                        "sourceCount" to sources.size.toString()
                    ),
                    id = "visual-concepts",
                    sourceIds = sources.map { it.id }
                )
            }
            is GenerativeBlock.LiveCards -> {
                add(
                    VeraCore.Kind.INTERACTIVE,
                    mapOf("type" to "live-cards", "title" to block.title, "cardCount" to block.cards.size.toString()),
                    id = "live-cards"
                )
            }
            is GenerativeBlock.AutonomousWidget -> {
                // Never copy raw HTML into the VERA payload. The existing sandbox owns sanitization.
                add(
                    VeraCore.Kind.INTERACTIVE,
                    mapOf(
                        "type" to "autonomous-widget",
                        "widgetId" to block.id,
                        "title" to block.title,
                        "photoCount" to block.photoCount.toString()
                    ),
                    id = "widget-${block.id}"
                )
            }
        }

        return VeraCore.Response(
            id = "vera-block-${UUID.randomUUID()}",
            status = VeraCore.Status.COMPLETE,
            provider = provider,
            segments = segments,
            sources = sources
        )
    }
}
