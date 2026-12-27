package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.AILabApp
import com.example.ui.theme.AILabTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as AILabApplication).container
        setContent {
            AILabTheme {
                AILabApp(appContainer = appContainer)
            }
        }
    }
}
