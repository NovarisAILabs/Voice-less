package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CanvasArtifact
import com.example.domain.model.FlashcardItem
import com.example.domain.model.FlowCardItem
import com.example.domain.model.GenerativeBlock
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import kotlinx.coroutines.delay

@Composable
fun GenerativeBlockView(
    block: GenerativeBlock,
    telemetry: com.example.domain.model.DeviceTelemetryState = com.example.domain.model.DeviceTelemetryState(),
    onOpenArtifact: (CanvasArtifact) -> Unit,
    onFollowUpPrompt: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onExecuteDeviceAction: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveCards: () -> Unit = {}
) {
    when (block) {
        is GenerativeBlock.SpatialMap -> SpatialMapCard(block, onOpenArtifact)
        is GenerativeBlock.FlowCardsAndTable -> FlowCardsAndTableCard(block, onOpenArtifact, onFollowUpPrompt)
        is GenerativeBlock.Flashcards -> FlashcardsDeckCard(block, onSpeakText)
        is GenerativeBlock.ChartAndTable -> ChartAndTableCard(block)
        is GenerativeBlock.SlidesPreview -> SlidesPreviewCard(block, onOpenArtifact)
        is GenerativeBlock.VisualConcepts -> VisualConceptsCard(block, onOpenArtifact)
        is GenerativeBlock.LiveCards -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                block.cards.forEach { card ->
                    DynamicLiveCardItem(
                        card = card,
                        telemetry = telemetry,
                        focusSecondsRemaining = card.timerSeconds,
                        onExecuteAction = onExecuteDeviceAction,
                        onRefresh = onRefreshLiveCards,
                        onHandoff = onFollowUpPrompt,
                        darkGlassStyle = false
                    )
                }
            }
        }
        is GenerativeBlock.AutonomousWidget -> AuroraWidgetSandboxCard(
            widget = block,
            onOpenMapStudio = { placeName, lat, lng ->
                onOpenArtifact(
                    CanvasArtifact.SpatialMapDetail(
                        com.example.domain.model.SpatialMapData(
                            title = placeName,
                            initialMode = "2d",
                            origin = com.example.domain.model.MapPoint(placeName, lat, lng),
                            destination = com.example.domain.model.MapPoint(placeName, lat, lng),
                            distance = "Pinned Place",
                            eta = "Ready to navigate",
                            traffic = "Live",
                            steps = listOf(
                                com.example.domain.model.RouteStep(
                                    id = 1,
                                    title = "Explore $placeName",
                                    distance = "%.4f, %.4f".format(lat, lng),
                                    voiceGuidance = "Viewing $placeName on Aurora Map Studio."
                                )
                            ),
                            pins = listOf(
                                com.example.domain.model.MapPin(placeName, "Place", 0.5f, 0.5f)
                            )
                        )
                    )
                )
            }
        )
        is GenerativeBlock.CodeWorkspace -> CodeWorkspaceCard(block, onOpenArtifact)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpatialMapCard(
    block: GenerativeBlock.SpatialMap,
    onOpenArtifact: (CanvasArtifact) -> Unit
) {
    val mapData = block.data
    val ext = LocalAuroraColors.current
    var viewMode by remember(mapData.title) { mutableStateOf(mapData.initialMode) }
    var transportMode by remember { mutableStateOf("drive") }
    var activeStep by remember { mutableIntStateOf(1) }
    var isSimulating by remember { mutableStateOf(false) }
    var simProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isSimulating) {
        if (!isSimulating) return@LaunchedEffect
        simProgress = 0f
        while (isSimulating && simProgress < 1f) {
            delay(750)
            simProgress = (simProgress + 0.2f).coerceAtMost(1f)
            activeStep = ((simProgress * mapData.steps.size).toInt() + 1).coerceAtMost(mapData.steps.size)
            if (simProgress >= 1f) isSimulating = false
        }
    }

    val (distText, etaText) = when (transportMode) {
        "flight" -> "264 km" to "45 min"
        "transit" -> mapData.distance to "5 hr 20 min"
        else -> mapData.distance to mapData.eta
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(mapData.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { onOpenArtifact(CanvasArtifact.SpatialMapDetail(mapData)) }) {
                    Text("Map Studio", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open full map studio", modifier = Modifier.size(14.dp))
                }
            }

            // Mode toggles: 3D Globe | 2D Map | 3D Tilted
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ext.surfaceHigh)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("3d" to "3D Globe", "2d" to "2D Map", "tilted" to "3D Tilted").forEach { (key, label) ->
                        val selected = viewMode == key
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { viewMode = key }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "$distText · $etaText",
                    style = MonoTextStyle.copy(fontSize = 12.sp),
                    color = ext.success
                )
            }

            // Transport chips & Simulate Drive
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple("drive", "Drive", Icons.Default.DirectionsCar),
                    Triple("flight", "Flight", Icons.Default.Flight),
                    Triple("transit", "Transit", Icons.Default.Train)
                ).forEach { (key, label, icon) ->
                    val selected = transportMode == key
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else ext.surfaceContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { transportMode = key }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Button(
                    onClick = { isSimulating = !isSimulating },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(if (isSimulating) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSimulating) "Simulating" else "Simulate Drive", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color(0xFF0B1120))
            ) {
                if (viewMode == "3d") {
                    val simPoint = if (isSimulating) {
                        val t = simProgress.coerceIn(0f, 1f).toDouble()
                        com.example.domain.navigation.RouteCoordinate(
                            latitude = mapData.origin.lat + (mapData.destination.lat - mapData.origin.lat) * t,
                            longitude = mapData.origin.lon + (mapData.destination.lon - mapData.origin.lon) * t
                        )
                    } else null
                    AuroraCesiumGlobeView(
                        mapData = mapData,
                        liveLocation = simPoint,
                        compactControls = true,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AuroraGoogleMapViewport(
                        mapData = mapData,
                        activeStepId = activeStep,
                        tilted = viewMode == "tilted",
                        simProgress = simProgress,
                        isSimulating = isSimulating,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC020617),
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    ) {
                        Text(
                            text = "$distText · $etaText",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC020617),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    ) {
                        Text(
                            text = mapData.traffic,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCD34D),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // AI Copilot Turn-by-Turn Banner
            val currentStep = mapData.steps.find { it.id == activeStep } ?: mapData.steps.first()
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Step ${currentStep.id}: ${currentStep.voiceGuidance}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Clickable route steps
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                mapData.steps.forEach { step ->
                    val selected = step.id == activeStep
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { activeStep = step.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${step.id}. ${step.title}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(step.distance, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowCardsAndTableCard(
    block: GenerativeBlock.FlowCardsAndTable,
    onOpenArtifact: (CanvasArtifact) -> Unit,
    onFollowUpPrompt: (String) -> Unit
) {
    val ext = LocalAuroraColors.current
    val selectedIds = remember { mutableStateListOf<String>() }
    val gradients = listOf(
        listOf(Color(0xFF1D4ED8), Color(0xFF1E1B4B)),
        listOf(Color(0xFF0F766E), Color(0xFF134E4A)),
        listOf(Color(0xFF6D28D9), Color(0xFF3B0764)),
        listOf(Color(0xFFB45309), Color(0xFF7C2D12))
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Horizontal Flow Cards Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            block.cards.forEachIndexed { idx, card ->
                val isSelected = card.id in selectedIds
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else ext.surfaceLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.width(228.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .background(Brush.linearGradient(gradients[idx % gradients.size]))
                                .clickable { onOpenArtifact(CanvasArtifact.FlowCardDetail(card)) }
                                .padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = card.title,
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(30.dp).align(Alignment.CenterStart)
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.4f),
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                Text(
                                    text = card.price,
                                    style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .clickable { onOpenArtifact(CanvasArtifact.FlowCardDetail(card)) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(card.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(card.snippet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = CircleShape, color = ext.surfaceHigh) {
                                    Text(
                                        text = card.source,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(card.rating, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    if (isSelected) selectedIds.remove(card.id) else selectedIds.add(card.id)
                                }
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedIds.add(card.id) else selectedIds.remove(card.id)
                                    }
                                )
                                Text("Compare", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { onOpenArtifact(CanvasArtifact.FlowCardDetail(card)) }) {
                                Text("Details →", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        if (selectedIds.size >= 2) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedIds.size} selected for comparison", style = MaterialTheme.typography.labelLarge)
                    Button(
                        onClick = {
                            val names = block.cards.filter { it.id in selectedIds }.joinToString(" vs ") { it.title }
                            onFollowUpPrompt("Compare $names side by side")
                        },
                        shape = CircleShape
                    ) {
                        Text("Compare Selected", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Clean Comparison Table
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.surfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    block.headers.forEachIndexed { idx, h ->
                        Text(
                            text = h,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(if (idx == 0) 1.5f else 1f)
                        )
                    }
                }
                block.rows.forEach { row ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEachIndexed { idx, cell ->
                            Text(
                                text = cell,
                                style = if (idx == 1 || idx == 2) MonoTextStyle.copy(fontSize = 12.sp) else MaterialTheme.typography.bodyMedium,
                                color = if (idx == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(if (idx == 0) 1.5f else 1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlashcardsDeckCard(
    block: GenerativeBlock.Flashcards,
    onSpeakText: (String) -> Unit
) {
    val ext = LocalAuroraColors.current
    var deck by remember(block.title) { mutableStateOf(block.cards) }
    var currentIndex by remember(block.title) { mutableIntStateOf(0) }
    val ratings = remember(block.title) { mutableStateListOf<String?>().apply { repeat(block.cards.size) { add(null) } } }
    var isFlipped by remember(currentIndex, deck) { mutableStateOf(false) }
    var showSummary by remember(block.title) { mutableStateOf(false) }

    val total = deck.size.coerceAtLeast(1)
    val mastered = ratings.count { it == "good" || it == "easy" }
    val progress = mastered.toFloat() / total.toFloat()
    val pct = (progress * 100).toInt()
    val rotationY by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(360),
        label = "flashcard_flip"
    )
    val density = LocalDensity.current.density

    Surface(
        shape = MaterialTheme.shapes.large,
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        if (showSummary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        color = ext.success,
                        trackColor = ext.surfaceHighest,
                        strokeWidth = 7.dp
                    )
                    Text("$pct%", style = MaterialTheme.typography.titleMedium)
                }
                Text("Session Complete!", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "$mastered of $total cards mastered in ${block.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        showSummary = false
                        currentIndex = 0
                        isFlipped = false
                        for (i in ratings.indices) ratings[i] = null
                    },
                    shape = CircleShape
                ) {
                    Text("Study Again")
                }
            }
        } else {
            val item: FlashcardItem = deck[currentIndex]
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(block.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Card ${currentIndex + 1} of $total · $mastered mastered · Tap card to flip",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            deck = deck.shuffled()
                            currentIndex = 0
                            isFlipped = false
                            for (i in ratings.indices) ratings[i] = null
                        }) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle deck", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onSpeakText("${item.front}. ${item.back}") }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Read flashcard aloud", modifier = Modifier.size(18.dp))
                        }
                        Surface(shape = CircleShape, color = ext.successContainer) {
                            Text(
                                text = "$pct%",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = ext.onSuccessContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = ext.success,
                    trackColor = ext.surfaceHighest
                )

                // 3D Flip Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (rotationY <= 90f) ext.surfaceContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .graphicsLayer {
                            this.rotationY = rotationY
                            cameraDistance = 12f * density
                        }
                        .clip(MaterialTheme.shapes.large)
                        .clickable { isFlipped = !isFlipped }
                ) {
                    if (rotationY <= 90f) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("QUESTION / TERM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(item.front, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Tap card to flip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { this.rotationY = 180f }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("EXPLANATION", style = MaterialTheme.typography.labelSmall, color = ext.success)
                            Text(item.back, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Tap to return to question", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Prev/Next + SRS Rating Row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { if (currentIndex > 0) currentIndex-- },
                            enabled = currentIndex > 0,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Prev", style = MaterialTheme.typography.labelSmall)
                        }
                        FilledTonalButton(
                            onClick = { if (currentIndex < total - 1) currentIndex++ },
                            enabled = currentIndex < total - 1,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Next", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                ratings[currentIndex] = "again"
                                if (currentIndex < total - 1) currentIndex++ else showSummary = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Text("Again", style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = {
                                ratings[currentIndex] = "good"
                                if (currentIndex < total - 1) currentIndex++ else showSummary = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Text("Good", style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = {
                                ratings[currentIndex] = "easy"
                                if (currentIndex < total - 1) currentIndex++ else showSummary = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.success, contentColor = ext.onSuccess)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Easy", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartAndTableCard(block: GenerativeBlock.ChartAndTable) {
    val ext = LocalAuroraColors.current
    val clipboard = LocalClipboardManager.current
    var chartType by remember { mutableStateOf("bar") }
    var sortCol by remember { mutableStateOf<Int?>(null) }
    var sortAsc by remember { mutableStateOf(true) }
    var copiedLabel by remember { mutableStateOf("Copy") }
    var csvLabel by remember { mutableStateOf("Export CSV") }

    val sortedRows = remember(block.rows, sortCol, sortAsc) {
        val col = sortCol
        if (col == null) block.rows
        else block.rows.sortedWith { a, b ->
            val av = a.getOrNull(col).orEmpty()
            val bv = b.getOrNull(col).orEmpty()
            val an = av.toDoubleOrNull()
            val bn = bv.toDoubleOrNull()
            val cmp = if (an != null && bn != null) an.compareTo(bn) else av.compareTo(bv)
            if (sortAsc) cmp else -cmp
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = ext.surfaceLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(block.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ext.surfaceHigh)
                            .padding(3.dp)
                    ) {
                        listOf("bar" to "Bar", "line" to "Line", "doughnut" to "Donut").forEach { (key, label) ->
                            val selected = chartType == key
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(if (selected) ext.surfaceLowest else Color.Transparent)
                                    .clickable { chartType = key }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                AuroraChartCanvas(chartType = chartType, labels = block.labels, series = block.series)
            }
        }

        // Interactive Sortable Table
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Column {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.surfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Quarterly Breakdown", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val tsv = (listOf(block.headers) + sortedRows).joinToString("\n") { it.joinToString("\t") }
                                clipboard.setText(AnnotatedString(tsv))
                                copiedLabel = "Copied"
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(copiedLabel, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = {
                                val csv = (listOf(block.headers) + sortedRows).joinToString("\n") { it.joinToString(",") }
                                clipboard.setText(AnnotatedString(csv))
                                csvLabel = "CSV Copied"
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(csvLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.surfaceLow)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    block.headers.forEachIndexed { idx, h ->
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    sortAsc = if (sortCol == idx) !sortAsc else true
                                    sortCol = idx
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(h, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.SwapVert, contentDescription = "Sort $h", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                sortedRows.forEach { row ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        row.forEachIndexed { idx, cell ->
                            val formatted = when (idx) {
                                1, 2 -> "$${cell}M"
                                else -> cell
                            }
                            Text(
                                text = formatted,
                                style = if (idx > 0) MonoTextStyle.copy(fontSize = 12.sp) else MaterialTheme.typography.bodyMedium,
                                color = if (idx == 3) ext.success else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlidesPreviewCard(
    block: GenerativeBlock.SlidesPreview,
    onOpenArtifact: (CanvasArtifact) -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Slideshow, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(block.artifactTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text("${block.slides.size} slides", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                block.slides.forEach { slide ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ext.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(164.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("SLIDE ${slide.num}", style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary)
                            Text(slide.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = { onOpenArtifact(CanvasArtifact.SlidesArtifact(block.artifactTitle, block.slides)) },
                    shape = CircleShape
                ) {
                    Text("Open in Canvas")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodeWorkspaceCard(
    block: GenerativeBlock.CodeWorkspace,
    onOpenArtifact: (CanvasArtifact) -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(block.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    text = "${block.files.size} file(s)",
                    style = MonoTextStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (block.activeSkillBadges.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    block.activeSkillBadges.forEach { badge ->
                        Surface(shape = CircleShape, color = ext.surfaceHigh) {
                            Text(
                                text = badge,
                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (block.files.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    block.files.forEach { f ->
                        Surface(shape = CircleShape, color = ext.surfaceContainer) {
                            Text(
                                text = f.path,
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = {
                        onOpenArtifact(
                            CanvasArtifact.CodeWorkspaceArtifact(
                                title = block.title,
                                entryFile = block.entryFile,
                                files = block.files,
                                previewHtml = block.previewHtml,
                                activeSkillBadges = block.activeSkillBadges
                            )
                        )
                    },
                    shape = CircleShape
                ) {
                    Text("Open Live Preview")
                }
            }
        }
    }
}

@Composable
private fun VisualConceptsCard(
    block: GenerativeBlock.VisualConcepts,
    onOpenArtifact: (CanvasArtifact) -> Unit
) {
    val ext = LocalAuroraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            block.concepts.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.surfaceLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(item.paletteHint), Color(0xFF0F172A))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Layers, contentDescription = item.title, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(28.dp))
                                }
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = if (maxWidth < 380.dp) 1 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                block.sources.chunked(cols).forEach { rowSources ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSources.forEach { src ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = ext.surfaceLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        onOpenArtifact(
                                            CanvasArtifact.FlowCardDetail(
                                                FlowCardItem(
                                                    id = src.domain,
                                                    title = src.title,
                                                    price = "",
                                                    rating = "Research Source",
                                                    snippet = src.snippet,
                                                    source = src.domain,
                                                    badge = "Verified Source",
                                                    specs = listOf("Latent composition synthesis", "Multi-seed visual conditioning")
                                                )
                                            )
                                        )
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(src.domain, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary)
                                    Text(src.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(src.snippet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
