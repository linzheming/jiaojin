package com.example.myapplication.alert

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.service.GuardService
import kotlinx.coroutines.delay

class ScreenFlashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        setContent {
            val alert by AlertStatus.activeAlert.collectAsStateWithLifecycle()
            LaunchedEffect(alert) {
                if (alert == null) finish()
            }
            alert?.let { active ->
                ScreenFlashContent(
                    sender = active.sender,
                    body = active.body,
                    onStop = {
                        GuardService.stopAlert(this)
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun ScreenFlashContent(
    sender: String,
    body: String,
    onStop: () -> Unit,
) {
    var bright by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(350)
            bright = !bright
        }
    }
    val backgroundColor = if (bright) ComposeColor(0xFFD92D20) else ComposeColor(0xFFFFF4F2)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ComposeColor(0xE61A0A0A), RoundedCornerShape(24.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "挪车提醒",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ComposeColor.White,
                )
                if (sender.isNotBlank()) {
                    Text(
                        text = sender,
                        fontSize = 13.sp,
                        color = ComposeColor(0xFFB8C4C2),
                    )
                }
                Text(
                    text = body,
                    fontSize = 16.sp,
                    color = ComposeColor.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "按电源键或点击下方按钮停止提醒",
                    fontSize = 12.sp,
                    color = ComposeColor(0xFFB8C4C2),
                )
                Button(
                    onClick = onStop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ComposeColor(0xFFFF5A4F),
                        contentColor = ComposeColor.White,
                    ),
                ) {
                    Text(
                        text = "停止提醒",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
