package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.remote.OpenMeteoApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@Composable fun HomeScreen() {
 var status by remember { mutableStateOf("Chargement des prévisions…") }
 var details by remember { mutableStateOf("Météo astronomique Open-Meteo") }
 LaunchedEffect(Unit) {
  try {
   val result = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(48.99, 2.10) }
   val h = result.hourly
   val cloud = h?.cloud_cover?.firstOrNull()
   val humidity = h?.relative_humidity_2m?.firstOrNull()
   val wind = h?.wind_speed_10m?.firstOrNull()
   status = when { cloud == null -> "Prévisions indisponibles"; cloud < 25 && (wind ?: 99.0) < 20 -> "Bon potentiel d'observation"; cloud < 60 -> "Conditions moyennes"; else -> "Ciel probablement couvert" }
   details = "Nuages : ${cloud ?: "—"} % • Humidité : ${humidity ?: "—"} % • Vent : ${wind ?: "—"} km/h"
  } catch (_: Exception) { status = "Météo indisponible"; details = "Vérifie ta connexion internet." }
 }
 Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
  Text("ASTROGUIDE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
  Text("Prépare ta prochaine nuit", style = MaterialTheme.typography.headlineMedium)
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
   Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("MÉTÉO ASTRONOMIQUE", style = MaterialTheme.typography.labelMedium)
    Text(status, style = MaterialTheme.typography.titleLarge)
    Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Prévisions horaires fournies par Open-Meteo", style = MaterialTheme.typography.labelSmall)
   }
  }
  Text("Ton ciel, tes observations, ton matériel.", style = MaterialTheme.typography.bodyLarge)
 }
}