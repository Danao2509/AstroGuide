package com.astroguide.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.astroguide.app.data.remote.HourlyWeather
import com.astroguide.app.data.remote.OpenMeteoApi
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ForecastHour(
    val time: String,
    val clouds: Int?,
    val humidity: Int?,
    val wind: Double?,
    val rain: Int?,
    val temperature: Double?
)

private fun HourlyWeather.toForecastHours(): List<ForecastHour> {
    val now = LocalDateTime.now()
    return time.indices.mapNotNull { i ->
        val parsed = runCatching { LocalDateTime.parse(time[i]) }.getOrNull() ?: return@mapNotNull null
        if (parsed.isBefore(now.minusMinutes(30))) return@mapNotNull null
        ForecastHour(
            parsed.format(DateTimeFormatter.ofPattern("EEE HH'h'", Locale.FRENCH)),
            cloud_cover.getOrNull(i),
            relative_humidity_2m.getOrNull(i),
            wind_speed_10m.getOrNull(i),
            precipitation_probability.getOrNull(i),
            temperature_2m.getOrNull(i)
        )
    }.take(12)
}

private fun observingQuality(hour: ForecastHour?): Pair<String, String> {
    if (hour == null || hour.clouds == null) return "Données indisponibles" to "Impossible d'évaluer le ciel pour le moment."
    val cloud = hour.clouds
    val wind = hour.wind ?: 99.0
    val rain = hour.rain ?: 0
    return when {
        cloud <= 15 && wind < 15 && rain < 10 -> "Excellent potentiel" to "Faible couverture nuageuse et vent modéré."
        cloud <= 35 && wind < 25 && rain < 20 -> "Bon potentiel" to "Conditions plutôt favorables."
        cloud <= 65 -> "Conditions moyennes" to "Des nuages peuvent gêner les observations."
        else -> "Conditions difficiles" to "La couverture nuageuse est importante."
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val fusedLocation = remember { LocationServices.getFusedLocationProviderClient(context) }
    val scope = rememberCoroutineScope()
    var latitude by remember { mutableDoubleStateOf(48.99) }
    var longitude by remember { mutableDoubleStateOf(2.10) }
    var locationLabel by remember { mutableStateOf("Position approximative en région parisienne") }
    var forecast by remember { mutableStateOf<List<ForecastHour>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun loadForecast(lat: Double, lon: Double) {
        scope.launch {
            loading = true
            error = null
            try {
                val response = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(lat, lon) }
                forecast = response.hourly?.toForecastHours().orEmpty()
                if (forecast.isEmpty()) error = "Aucune prévision horaire reçue."
            } catch (_: Exception) {
                error = "Météo indisponible. Vérifie ta connexion internet."
            } finally {
                loading = false
            }
        }
    }

    fun requestLocation() {
        try {
            fusedLocation.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                CancellationTokenSource().token
            ).addOnSuccessListener { location ->
                if (location != null) {
                    latitude = location.latitude
                    longitude = location.longitude
                    locationLabel = "Position GPS utilisée"
                    loadForecast(location.latitude, location.longitude)
                } else {
                    error = "Position GPS indisponible. Active la localisation du téléphone."
                }
            }.addOnFailureListener {
                error = "Impossible de récupérer la position GPS."
            }
        } catch (_: SecurityException) {
            error = "Autorisation de localisation refusée."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) requestLocation() else error = "Autorisation de localisation non accordée."
    }

    LaunchedEffect(Unit) { loadForecast(latitude, longitude) }

    val quality = observingQuality(forecast.firstOrNull())
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("ASTROGUIDE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        Text("Prépare ta prochaine nuit", style = MaterialTheme.typography.headlineMedium)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🌌 MÉTÉO ASTRONOMIQUE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text((when { (forecast.firstOrNull()?.rain ?: 0) >= 50 -> "🌧️"; (forecast.firstOrNull()?.clouds ?: 100) >= 75 -> "☁️☁️"; (forecast.firstOrNull()?.clouds ?: 100) >= 35 -> "☁️🌙"; (forecast.firstOrNull()?.clouds ?: 100) <= 15 -> "✨🌙"; else -> "🌙☁️" }) + "  " + quality.first, style = MaterialTheme.typography.titleLarge)
                Text(quality.second, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(locationLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) requestLocation()
                        else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }) { Text("Utiliser ma position") }
                    OutlinedButton(onClick = { loadForecast(latitude, longitude) }) { Text("Actualiser") }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Prévisions heure par heure", style = MaterialTheme.typography.titleLarge)
        if (forecast.isEmpty() && !loading) {
            Text("Les prévisions apparaîtront ici dès que les données seront disponibles.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(forecast) { hour ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(hour.time, style = MaterialTheme.typography.titleMedium)
                                Text("Nuages " + (hour.clouds?.toString() ?: "—") + " % • Humidité " + (hour.humidity?.toString() ?: "—") + " %", style = MaterialTheme.typography.bodySmall)
                                Text("Vent " + (hour.wind?.let { String.format(Locale.FRENCH, "%.0f", it) } ?: "—") + " km/h • Pluie " + (hour.rain?.toString() ?: "—") + " %", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(hour.temperature?.let { String.format(Locale.FRENCH, "%.0f°", it) } ?: "—", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
        Text("Données météo : Open-Meteo. La qualité d'observation est une estimation indicative.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}