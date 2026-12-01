package com.example.homeshieldai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {

    private val destinoPendiente = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {

        installSplashScreen()

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        destinoPendiente.value = intent?.getStringExtra("destino")

        setContent {
            HomeShieldApp(
                destino = destinoPendiente.value,
                onDestinoAtendido = {
                    destinoPendiente.value = null
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {

        super.onNewIntent(intent)

        setIntent(intent)

        destinoPendiente.value = intent.getStringExtra("destino")
    }
}
