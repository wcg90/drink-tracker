package com.drinktracker.app.ui.healthconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drinktracker.app.ui.theme.DrinkTrackerTheme

class PermissionsRationaleActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DrinkTrackerTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text("Health Connect Privacy") })
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = "How Drink Tracker Uses Health Connect",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Drink Tracker stores all drink plans, logs, and synced recovery summaries locally on your device, with no analytics or third-party servers. If you enable automatic daily backup, it writes only to the file you explicitly choose (such as in Google Drive).",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "If you enable Health Connect syncing in Settings, Drink Tracker can write alcohol consumption records for logged drinks and optionally read sleep sessions, heart rate, resting heart rate, heart rate variability (HRV), and respiratory rate to show overnight recovery metrics.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
