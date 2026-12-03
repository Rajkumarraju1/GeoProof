package com.rkdevstudios.geoproof

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rkdevstudios.geoproof.ui.GeoProofApp
import com.rkdevstudios.geoproof.ui.theme.GeoProofTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GeoProofTheme {
                GeoProofApp()
            }
        }
    }
}
