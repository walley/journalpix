package com.journalpix.ui.screen

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.preference.PreferenceManager

private const val TAG_SETTINGS = "JPXSS"

/** Preference key for the global synchronization switch (default OFF). */
const val PREF_SYNC_ENABLED = "sync_enabled"

/** True when the user enabled synchronization in Settings (default false). */
fun isSyncEnabled(context: android.content.Context): Boolean {
  return PreferenceManager.getDefaultSharedPreferences(context)
    .getBoolean(PREF_SYNC_ENABLED, false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
  Log.i(TAG_SETTINGS, "SettingsScreen: rendering settings screen")
  val context = LocalContext.current
  var syncEnabled by remember {
    mutableStateOf(isSyncEnabled(context))
  }

  Scaffold(
    topBar = {
      CenterAlignedTopAppBar(title = {Text("Settings")}, navigationIcon = {
        if (navController.previousBackStackEntry != null) {
          IconButton(onClick = {navController.popBackStack()}) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          }
        })
    }) {paddingValues ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
        .padding(bottom = 90.dp)
    ) {
      Card(
        modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp), verticalAlignment = Alignment.CenterVertically
        ) {
          Column(
            modifier = Modifier.weight(1f)
          ) {
            Text(
              text = "Synchronization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Sync trips, places and photos with the server (off = fully offline, no network access)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Switch(
            checked = syncEnabled, onCheckedChange = {checked ->
              Log.i(TAG_SETTINGS, "Synchronization toggled: $checked")
              syncEnabled = checked
              PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(PREF_SYNC_ENABLED, checked).apply()
            })
        }
      }
    }
  }
}
