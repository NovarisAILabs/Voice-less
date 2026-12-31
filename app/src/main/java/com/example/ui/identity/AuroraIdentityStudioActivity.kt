package com.example.ui.identity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class AuroraIdentityStudioActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val p=getSharedPreferences("aurora_onboarding", MODE_PRIVATE)
  setContent {
   var name by remember { mutableStateOf(p.getString("assistant_name","AURORA") ?: "AURORA") }
   var personality by remember { mutableStateOf(p.getString("personality","Balanced") ?: "Balanced") }
   var voice by remember { mutableStateOf(p.getString("voice","Heart") ?: "Heart") }
   var language by remember { mutableStateOf(p.getString("language","English") ?: "English") }
   var interests by remember { mutableStateOf(p.getString("interests","") ?: "") }
   Surface(Modifier.fillMaxSize(), color=Color(0xFF050816)) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF050816),Color(0xFF0B1230),Color(0xFF160D2D)))).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement=Arrangement.spacedBy(13.dp)) {
     Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
      Column { Text("AURORA",color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,letterSpacing=4.sp); Text("IDENTITY STUDIO",color=Color(0xFF9AB8F5),fontSize=10.sp,letterSpacing=3.sp) }
      TextButton(onClick=::finish) { Text("Close",color=Color(0xFFB9C8EE)) }
     }
     Text("Your assistant. Your rules.",color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold)
     Text("Edit your assistant profile at any time. Changes are saved on this device.",color=Color(0xFFB6C4E3),fontSize=13.sp)
     OutlinedTextField(value=name,onValueChange={name=it.take(24)},label={Text("Assistant name")},singleLine=true,modifier=Modifier.fillMaxWidth())
     IdentityChoices("Personality",listOf("Balanced","Friendly","Professional","Creative","Concise"),personality){personality=it}
     IdentityChoices("Voice",listOf("Heart","Bella","Adam","Emma"),voice){voice=it}
     IdentityChoices("Language",listOf("English","Nigerian Pidgin","Yoruba","Igbo","Hausa"),language){language=it}
     OutlinedTextField(value=interests,onValueChange={interests=it.take(180)},label={Text("Interests (optional)")},modifier=Modifier.fillMaxWidth(),minLines=2)
     Button(onClick={p.edit().putString("assistant_name",name.trim().ifBlank{"AURORA"}).putString("personality",personality).putString("voice",voice).putString("language",language).putString("interests",interests.trim()).apply();finish()},modifier=Modifier.fillMaxWidth().height(54.dp),shape=RoundedCornerShape(16.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF425FEA))) { Text("Save identity",color=Color.White,fontWeight=FontWeight.SemiBold) }
     Text("Voice selection saves your preference; availability depends on the installed voice engine.",color=Color(0xFF8292B8),fontSize=11.sp)
    }
   }
  }
 }
}
@Composable private fun IdentityChoices(title:String,choices:List<String>,selected:String,onSelect:(String)->Unit) {
 Column(verticalArrangement=Arrangement.spacedBy(5.dp)) { Text(title,color=Color(0xFFE5EAFB),fontWeight=FontWeight.SemiBold); choices.chunked(3).forEach { group -> Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { group.forEach { choice -> FilterChip(selected=selected==choice,onClick={onSelect(choice)},label={Text(choice,fontSize=11.sp)}) } } } }
}
