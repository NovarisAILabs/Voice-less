package com.example.ui.onboarding

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.MainActivity
import com.example.ui.orb.AuroraGlassCoreView

class AuroraOnboardingActivity : ComponentActivity() {
    private var glassCoreView: AuroraGlassCoreView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 22)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 22)
        setContent {
            AuroraWelcomeExperience(
                onContinue = ::finishOnboarding,
                onGlassViewCreated = { glassCoreView = it },
                onSaveProfile = ::saveProfile
            )
        }
    }

    override fun onResume() { super.onResume(); glassCoreView?.onResume() }
    override fun onPause() { glassCoreView?.onPause(); super.onPause() }

    private fun saveProfile(name: String, personality: String, voice: String, language: String, interests: String) {
        getSharedPreferences("aurora_onboarding", MODE_PRIVATE).edit()
            .putBoolean("welcome_seen", true)
            .putString("assistant_name", name.trim().ifBlank { "AURORA" })
            .putString("personality", personality)
            .putString("voice", voice)
            .putString("language", language)
            .putString("interests", interests.trim())
            .apply()
        finishOnboarding()
    }

    private fun finishOnboarding() {
        getSharedPreferences("aurora_onboarding", MODE_PRIVATE).edit().putBoolean("welcome_seen", true).apply()
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        finish()
    }
}

@Composable
private fun AuroraWelcomeExperience(
    onContinue: () -> Unit,
    onGlassViewCreated: (AuroraGlassCoreView) -> Unit,
    onSaveProfile: (String, String, String, String, String) -> Unit
) {
    var page by remember { mutableIntStateOf(0) }
    var assistantName by remember { mutableStateOf("AURORA") }
    var personality by remember { mutableStateOf("Balanced") }
    var voice by remember { mutableStateOf("Heart") }
    var language by remember { mutableStateOf("English") }
    var interests by remember { mutableStateOf("") }
    val background = Brush.verticalGradient(listOf(Color(0xFF050816), Color(0xFF080D25), Color(0xFF100A27)))
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF050816)) {
        Column(
            modifier = Modifier.fillMaxSize().background(background).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AURORA", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 5.sp)
                    Text("PERSONAL INTELLIGENCE", color = Color(0xFF9AB8F5), fontSize = 9.sp, letterSpacing = 3.sp)
                }
                TextButton(onClick = onContinue) { Text("Skip", color = Color(0xFFB9C8EE)) }
            }
            if (page < 2) {
                Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().size(270.dp),
                        factory = { ctx -> AuroraGlassCoreView(ctx).also(onGlassViewCreated) },
                        update = { it.setMotionEnabled(true) }
                    )
                }
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) },
                    label = "aurora_welcome_copy"
                ) { step ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (step == 0) "Intelligence, your way." else "Let's make this yours.",
                            color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center, lineHeight = 35.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (step == 0) "Meet your personal assistant. Shape how it thinks, speaks and works with you."
                            else "Choose a name, personality and voice. You can change these later.",
                            color = Color(0xFFB6C4E3), fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(2) { index ->
                        Box(Modifier.size(if (page == index) 20.dp else 6.dp, 6.dp)
                            .background(if (page == index) Color(0xFF7D78FF) else Color(0xFF38415F), RoundedCornerShape(8.dp)))
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { page++ }, modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF425FEA))
                ) { Text(if (page == 0) "Begin personalisation  →" else "Set up my assistant  →", color = Color.White, fontWeight = FontWeight.SemiBold) }
            } else {
                Text("Make AURORA yours", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("These choices are saved on this device. You can change them later.", color = Color(0xFFB6C4E3), fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(value = assistantName, onValueChange = { assistantName = it.take(24) }, label = { Text("Assistant name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                ChoiceSection("Personality", listOf("Balanced", "Friendly", "Professional", "Creative", "Concise"), personality) { personality = it }
                ChoiceSection("Voice", listOf("Heart", "Bella", "Adam", "Emma"), voice) { voice = it }
                ChoiceSection("Language", listOf("English", "Nigerian Pidgin", "Yoruba", "Igbo", "Hausa"), language) { language = it }
                OutlinedTextField(
                    value = interests, onValueChange = { interests = it.take(180) },
                    label = { Text("Interests (optional)") }, placeholder = { Text("e.g. coding, football, music") },
                    modifier = Modifier.fillMaxWidth(), minLines = 2
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { onSaveProfile(assistantName, personality, voice, language, interests) },
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF425FEA))
                ) { Text("Save and enter AURORA  →", color = Color.White, fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = onContinue) { Text("Skip setup", color = Color(0xFFB9C8EE)) }
            }
            Spacer(Modifier.height(12.dp))
            Text("No permissions are requested during setup. AURORA will ask only when a feature needs them.", color = Color(0xFF7F8FB8), fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ChoiceSection(title: String, choices: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(title, color = Color(0xFFE5EAFB), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
            choices.take(3).forEach { choice ->
                FilterChip(selected == choice, onClick = { onSelect(choice) }, label = { Text(choice, fontSize = 11.sp) })
            }
        }
        if (choices.size > 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                choices.drop(3).forEach { choice ->
                    FilterChip(selected == choice, onClick = { onSelect(choice) }, label = { Text(choice, fontSize = 11.sp) })
                }
            }
        }
    }
}
