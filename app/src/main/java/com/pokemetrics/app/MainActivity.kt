package com.pokemetrics.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pokemetrics.app.ui.AppNavHost
import com.pokemetrics.app.ui.theme.PokemetricsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PokemetricsTheme {
                AppNavHost()
            }
        }
    }
}
