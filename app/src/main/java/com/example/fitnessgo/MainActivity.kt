package com.example.fitnessgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.fitnessgo.ui.AppRoot
import com.example.fitnessgo.ui.theme.FitnessGOTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            FitnessGOTheme {
                AppRoot()
            }
        }
    }
}