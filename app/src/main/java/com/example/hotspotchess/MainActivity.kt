package com.example.hotspotchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.hotspotchess.ui.PassedPawnApp

/** Compose host activity. All navigation and screens live in [PassedPawnApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PassedPawnApp()
        }
    }
}
