package com.drinktracker.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.drinktracker.app.ui.DrinkTrackerApp
import com.drinktracker.app.ui.theme.DrinkTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as DrinkTrackerApplication).container
        setContent {
            DrinkTrackerTheme {
                DrinkTrackerApp(container = appContainer)
            }
        }
    }
}
