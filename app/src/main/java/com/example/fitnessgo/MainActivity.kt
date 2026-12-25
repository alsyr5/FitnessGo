package com.example.fitnessgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.example.fitnessgo.ui.AppRoot
import com.example.fitnessgo.ui.theme.FitnessGOTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LaunchedEffect(Unit) {
                // Wait until the first frame has been drawn, then initialize WorkManager off the
                // main thread so background maintenance cannot delay the opening frame.
                withFrameNanos { }
                withFrameNanos { }
                withContext(Dispatchers.IO) {
                    (application as FitnessGoApp).startBackgroundJobs()
                }
            }
            FitnessGOTheme {
                AppRoot()
            }
        }
    }
}
