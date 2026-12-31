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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
        setContent { AuroraWelcomeExperience(onContinue = ::finishOnboarding, onGlassViewCreated = { glassCoreView = it }) }
    }

    override fun onResume() {\n        super.onResume()\n        glassCoreView?.onResume()\n    }\n\n    override fun onPause() {\n        glassCoreView?.onPause()\n        super.onPause()\n    }\n\n    private fun finishOnboarding() {
        getSharedPreferences("aurora_onboarding", MODE_PRIVATE)
            .edit().putBoolean("welcome_seen", true).apply()
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        finish()
    }
}

@Composable
private fun AuroraWelcomeExperience(onContinue: () -> Unit, onGlassViewCreated: (AuroraGlassCoreView) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val background = Brush.verticalGradient(
        listOf(Color(0xFF050816), Color(0xFF080D25), Color(0xFF100A27))
    )
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF050816)) {
        Column(
            modifier = Modifier.fillMaxSize().background(background).padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AURORA", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 5.sp)
                    Text("PERSONAL INTELLIGENCE", color = Color(0xFF9AB8F5), fontSize = 9.sp, letterSpacing = 3.sp)
                }
                androidx.compose.material3.TextButton(onClick = onContinue) {
                    Text("Skip", color = Color(0xFFB9C8EE))
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().size(330.dp),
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
                        else "Personalise your assistant's name, personality and voice. You can change everything later.",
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
                onClick = { if (page == 0) page = 1 else onContinue() },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF425FEA))
            ) {
                Text(if (page == 0) "Begin personalisation  →" else "Enter AURORA  →", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Text("You can change everything later", color = Color(0xFF7F8FB8), fontSize = 11.sp)
        }
    }
}
