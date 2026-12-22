package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private data class AuroraThemeChoice(val id:String,val title:String,val detail:String,val swatches:List<Color>)
private val auroraThemeChoices = listOf(
 AuroraThemeChoice("aurora","Aurora","Signature teal · balanced and calm",listOf(Color(0xFF80D5CB),Color(0xFF0F766E),Color(0xFF101414))),
 AuroraThemeChoice("ocean","Ocean","Cool blue-green atmosphere",listOf(Color(0xFF67C7D4),Color(0xFF238DAB),Color(0xFF102027))),
 AuroraThemeChoice("forest","Forest","Natural greens and soft contrast",listOf(Color(0xFF86C7A6),Color(0xFF43866B),Color(0xFF14231C))),
 AuroraThemeChoice("cosmic","Cosmic","Violet accents for a deeper mood",listOf(Color(0xFFC4A5F2),Color(0xFF9A70C9),Color(0xFF1A1424))),
 AuroraThemeChoice("midnight","Midnight","Quiet indigo for low-light use",listOf(Color(0xFFA9A0F0),Color(0xFF8172C8),Color(0xFF11121E))),
 AuroraThemeChoice("sunrise","Sunrise","Warm peach and early-light tones",listOf(Color(0xFFFFB79B),Color(0xFFE18A65),Color(0xFF241713))),
 AuroraThemeChoice("sunset","Sunset","Warm rose with a soft glow",listOf(Color(0xFFF1A7BC),Color(0xFFC66B91),Color(0xFF24151C))),
 AuroraThemeChoice("spring","Spring","Fresh green seasonal palette",listOf(Color(0xFF9BD8A9),Color(0xFF56A77B),Color(0xFF142219))),
 AuroraThemeChoice("summer","Summer","Golden seasonal palette",listOf(Color(0xFFFFCF7A),Color(0xFFE29A36),Color(0xFF251D12))),
 AuroraThemeChoice("autumn","Autumn","Earthy amber and terracotta",listOf(Color(0xFFE8A17C),Color(0xFFC46A3D),Color(0xFF251912))),
 AuroraThemeChoice("winter","Winter","Glacial blue and slate",listOf(Color(0xFFB5D6F0),Color(0xFF6D9EC7),Color(0xFF121D27))),
 AuroraThemeChoice("daylight","Daylight","Clear blue for a brighter workspace",listOf(Color(0xFF9DC6F7),Color(0xFF477BC4),Color(0xFF142033))),
 AuroraThemeChoice("neon","Neon","Electric lime accents",listOf(Color(0xFFD6F27D),Color(0xFFB4D34A),Color(0xFF1A2110))),
 AuroraThemeChoice("amoled","AMOLED","Deep black with a cool accent",listOf(Color(0xFFB9B9FF),Color(0xFF8C8CFF),Color(0xFF000000)))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(themeMode:String, selectedPreset:String, onSetThemeMode:(String)->Unit, onSetThemePreset:(String)->Unit) {
 val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
 LazyColumn(modifier=Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),contentPadding=PaddingValues(horizontal=if(wideLayout) 36.dp else 18.dp, vertical=if(wideLayout) 28.dp else 18.dp),verticalArrangement=Arrangement.spacedBy(if(wideLayout) 20.dp else 16.dp)) {
  item { Column(verticalArrangement=Arrangement.spacedBy(5.dp)) { Text("Theme Studio",style=MaterialTheme.typography.headlineLarge); Text("Shape the atmosphere of your AURORA workspace.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) } }
  item { Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) { Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
   Text("Live preview",style=MaterialTheme.typography.titleMedium)
   Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) { Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) { Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) { Surface(Modifier.size(28.dp),shape=CircleShape,color=MaterialTheme.colorScheme.primary) {}; Column { Text("AURORA",style=MaterialTheme.typography.titleMedium); Text("Personal Intelligence",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) } }; Text("A calmer space to think, create and explore.",style=MaterialTheme.typography.bodyLarge); Text("ACTIVE INTELLIGENCE",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary) } }
   Text("Appearance",style=MaterialTheme.typography.titleSmall)
   Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("system" to "System","light" to "Light","dark" to "Dark").forEach { (mode,label) -> if(themeMode==mode) Button(onClick={onSetThemeMode(mode)},modifier=Modifier.weight(1f)){Text(label)} else OutlinedButton(onClick={onSetThemeMode(mode)},modifier=Modifier.weight(1f)){Text(label)} } }
  } } }
  item { Column { Text("Choose a palette",style=MaterialTheme.typography.titleLarge); Text("Changes apply immediately across the app.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) } }
  item {
   FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
    auroraThemeChoices.forEach { choice -> val selected=selectedPreset==choice.id; Card(modifier=Modifier.widthIn(min=260.dp,max=if(wideLayout) 420.dp else 760.dp).fillMaxWidth(if(wideLayout) 0.48f else 1f).clickable{onSetThemePreset(choice.id)},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=if(selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha=.22f) else MaterialTheme.colorScheme.surfaceContainer),border=BorderStroke(if(selected) 2.dp else 1.dp,if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) { Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) { Text(choice.title,style=MaterialTheme.typography.titleMedium); Text(choice.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant); Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){choice.swatches.forEach { Surface(Modifier.size(28.dp,9.dp),shape=CircleShape,color=it){} }} }; if(selected) Text("Applied",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary) else OutlinedButton(onClick={onSetThemePreset(choice.id)}){Text("Apply")} } } }
    }
   }
  }
  item { Text("Theme preferences use AURORA's existing settings storage. No backend changes are required.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
 }
}
