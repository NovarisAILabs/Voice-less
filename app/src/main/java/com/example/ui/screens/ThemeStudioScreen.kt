package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

private data class AuroraThemeChoice(
    val id: String,
    val title: String,
    val detail: String,
    val group: String,
    val swatches: List<Color>
)

private val auroraThemeGroups = listOf("Atmospheric", "Seasonal", "Time-based", "Nature")
private val auroraThemeChoices = listOf(
    AuroraThemeChoice("aurora", "Aurora Borealis", "Glacial teal on midnight slate", "Atmospheric", listOf(Color(0xFF80D5CB), Color(0xFF0F766E), Color(0xFF101414))),
    AuroraThemeChoice("cosmic", "Cosmic", "Deep-space violet with crisp accents", "Atmospheric", listOf(Color(0xFFC4A5F2), Color(0xFF9A70C9), Color(0xFF1A1424))),
    AuroraThemeChoice("neon", "Neon", "Electric lime and high contrast", "Atmospheric", listOf(Color(0xFFD6F27D), Color(0xFFB4D34A), Color(0xFF1A2110))),
    AuroraThemeChoice("amoled", "AMOLED", "Pure dark surfaces for OLED displays", "Atmospheric", listOf(Color(0xFFB9B9FF), Color(0xFF8C8CFF), Color(0xFF000000))),
    AuroraThemeChoice("spring", "Spring", "Fresh green seasonal palette", "Seasonal", listOf(Color(0xFF9BD8A9), Color(0xFF56A77B), Color(0xFF142219))),
    AuroraThemeChoice("summer", "Summer", "Golden seasonal palette", "Seasonal", listOf(Color(0xFFFFCF7A), Color(0xFFE29A36), Color(0xFF251D12))),
    AuroraThemeChoice("autumn", "Autumn", "Earthy amber and terracotta", "Seasonal", listOf(Color(0xFFE8A17C), Color(0xFFC46A3D), Color(0xFF251912))),
    AuroraThemeChoice("winter", "Winter", "Glacial blue and slate", "Seasonal", listOf(Color(0xFFB5D6F0), Color(0xFF6D9EC7), Color(0xFF121D27))),
    AuroraThemeChoice("sunrise", "Sunrise", "Warm peach and early-light tones", "Time-based", listOf(Color(0xFFFFB79B), Color(0xFFE18A65), Color(0xFF241713))),
    AuroraThemeChoice("daylight", "Daylight", "Clear blue for a brighter workspace", "Time-based", listOf(Color(0xFF9DC6F7), Color(0xFF477BC4), Color(0xFF142033))),
    AuroraThemeChoice("sunset", "Sunset", "Warm rose with a soft glow", "Time-based", listOf(Color(0xFFF1A7BC), Color(0xFFC66B91), Color(0xFF24151C))),
    AuroraThemeChoice("midnight", "Midnight", "Quiet indigo for low-light use", "Time-based", listOf(Color(0xFFA9A0F0), Color(0xFF8172C8), Color(0xFF11121E))),
    AuroraThemeChoice("ocean", "Ocean", "Cool blue-green atmosphere", "Nature", listOf(Color(0xFF67C7D4), Color(0xFF238DAB), Color(0xFF102027))),
    AuroraThemeChoice("forest", "Forest", "Natural greens and soft contrast", "Nature", listOf(Color(0xFF86C7A6), Color(0xFF43866B), Color(0xFF14231C)))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    themeMode: String,
    selectedPreset: String,
    onSetThemeMode: (String) -> Unit,
    onSetThemePreset: (String) -> Unit
) {
    val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
    var activeGroup by remember(selectedPreset) { mutableStateOf(auroraThemeChoices.firstOrNull { it.id == selectedPreset }?.group ?: "Atmospheric") }
    var draftPreset by remember(selectedPreset) { mutableStateOf(selectedPreset) }
    val draftTheme = auroraThemeChoices.firstOrNull { it.id == draftPreset } ?: auroraThemeChoices.first()
    val visibleChoices = auroraThemeChoices.filter { it.group == activeGroup }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = if (wideLayout) 36.dp else 24.dp,
            top = if (wideLayout) 28.dp else 16.dp,
            end = if (wideLayout) 36.dp else 18.dp,
            bottom = if (wideLayout) 28.dp else 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (wideLayout) 20.dp else 16.dp)
    ) {
        if (wideLayout) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Theme Studio", style = MaterialTheme.typography.headlineLarge)
                    Text("Make AURORA feel like your workspace.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Live preview", style = MaterialTheme.typography.titleMedium)
                            Text("${draftTheme.title} · ${themeMode.replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Text("Preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Surface(Modifier.size(30.dp), shape = CircleShape, color = draftTheme.swatches.first()) {}
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text("AURORA", style = MaterialTheme.typography.titleMedium)
                                    Text("Personal Intelligence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("A calmer space to think, create and explore.", style = MaterialTheme.typography.bodyLarge)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(Modifier.size(7.dp), shape = CircleShape, color = draftTheme.swatches.first()) {}
                                Text("ACTIVE INTELLIGENCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                            if (themeMode == mode) {
                                Button(onClick = { onSetThemeMode(mode) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Text(label) }
                            } else {
                                OutlinedButton(onClick = { onSetThemeMode(mode) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Text(label) }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                auroraThemeGroups.forEach { group ->
                    val selected = activeGroup == group
                    if (selected) {
                        Button(onClick = { activeGroup = group }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) { Text(group) }
                    } else {
                        OutlinedButton(onClick = { activeGroup = group }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) { Text(group) }
                    }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visibleChoices.forEach { choice ->
                    val selected = draftPreset == choice.id
                    Card(
                        modifier = Modifier.widthIn(min = 260.dp, max = if (wideLayout) 440.dp else 760.dp)
                            .fillMaxWidth(if (wideLayout) 0.48f else 1f)
                            .clickable { draftPreset = choice.id },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(choice.title, style = MaterialTheme.typography.titleMedium)
                                if (selected) Text("Selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(choice.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                choice.swatches.forEach { swatch -> Surface(Modifier.size(34.dp, 9.dp), shape = CircleShape, color = swatch) {} }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { draftPreset = "aurora" }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Reset") }
                Button(onClick = { onSetThemePreset(draftPreset) }, modifier = Modifier.weight(1f), shape = CircleShape, colors = ButtonDefaults.buttonColors()) { Text("Apply theme") }
            }
            Text("Your theme is saved on this device and used across all AURORA destinations.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
        }
    }
}
