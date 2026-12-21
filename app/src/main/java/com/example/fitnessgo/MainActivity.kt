package com.example.fitnessgo

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.lifecycleScope
import com.example.fitnessgo.data.AppDatabase
import com.example.fitnessgo.ui.theme.FitnessGOTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Temporary check: reads the prebuilt database and logs the result
        lifecycleScope.launch {
            val dao = AppDatabase.getInstance(applicationContext).exerciseDao()
            Log.d("FitnessGO", "total=${dao.count()}")
            val first = dao.search(null, null, null, null).first().firstOrNull()
            Log.d("FitnessGO", "first=$first")
            first?.let { Log.d("FitnessGO", "details=${dao.getDetails(it.id)}") }
        }

        setContent {
            FitnessGOTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("FitnessGO")
                    }
                }
            }
        }
    }
}