package com.example.data.ai

/** Stable-ID reconciler for incremental VERA segments; updates cannot change identity or order. */
internal class VeraStreamController {
    private val segments = linkedMapOf<String, VeraCore.Segment>()

    @Synchronized fun add(segment: VeraCore.Segment) {
        require(segment.id.isNotBlank())
        segments.putIfAbsent(segment.id, segment)
    }

    @Synchronized fun update(id: String, patch: VeraCore.Segment): Boolean {
        val current = segments[id] ?: return false
        segments[id] = current.copy(
            kind = patch.kind,
            payload = current.payload + patch.payload,
            sourceIds = (current.sourceIds + patch.sourceIds).distinct(),
            ready = patch.ready,
            importance = patch.importance.coerceIn(0.0, 1.0)
        )
        return true
    }

    @Synchronized fun snapshot(): List<VeraCore.Segment> =
        segments.values.sortedWith(compareBy<VeraCore.Segment> { it.order }.thenBy { it.id })

    @Synchronized fun clear() = segments.clear()
}
