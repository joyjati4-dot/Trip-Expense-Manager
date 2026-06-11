package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.AppDatabase
import com.example.data.TripRepository
import com.example.ui.NomadSyncViewModel
import com.example.ui.TravelHubApp
import com.example.ui.ViewModelFactory
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Edge-to-edge support
        enableEdgeToEdge()

        // Setup local storage data dependencies
        val database = AppDatabase.getDatabase(applicationContext)
        val repository = TripRepository(database)

        // Instantiate master view model with structured factories
        val viewModel = ViewModelProvider(
            this,
            ViewModelFactory(application, repository)
        )[NomadSyncViewModel::class.java]

        setContent {
            MyApplicationTheme {
                TravelHubApp(viewModel = viewModel)
            }
        }
    }
}
