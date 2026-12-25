package com.astroguide.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import com.google.gson.JsonArray
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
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

private interface NoaaKpApi {
    @GET("products/noaa-planetary-k-index.json")
    suspend fun planetaryKp(): JsonArray

    companion object {
        fun create(): NoaaKpApi = Retrofit.Builder()
            .baseUrl("https://services.swpc.noaa.gov/")
            .addConverterFactory(GsonConverterFactory.create())
            .build().create(NoaaKpApi::class.java)
    }
}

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
    var selectedIndex by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var kpValue by remember { mutableStateOf<String?>(null) }
    var kpLoading by remember { mutableStateOf(false) }

    fun loadKp() {
        scope.launch {
            kpLoading = true
            try {
                val rows = withContext(Dispatchers.IO) { NoaaKpApi.create().planetaryKp() }
                // NOAA fournit désormais une liste d'objets JSON avec les clés time_tag et Kp.
                val latest = rows.mapNotNull { item ->
                    runCatching {
                        val row = item.asJsonObject
                        val value = row.get("Kp")?.takeIf { !it.isJsonNull }?.asDouble
                        val timestamp = row.get("time_tag")?.asString
                        if (timestamp != null && value != null && value.isFinite() && value in 0.0..9.0) value else null
                    }.getOrNull()
                }.lastOrNull()
                kpValue = latest?.let { String.format(Locale.FRENCH, "%.1f", it) }
            } catch (_: Exception) {
                kpValue = null
            } finally {
                kpLoading = false
            }
        }
    }

    fun loadForecast(lat: Double, lon: Double) {
        scope.launch {
            loading = true
            error = null
            try {
                val response = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(lat, lon) }
                forecast = response.hourly?.toForecastHours().orEmpty()
                selectedIndex = 0
                if (forecast.isEmpty()) error = "Aucune prévision horaire reçue."
            } catch (_: Exception) {
                error = "Météo indisponible. Vérifie ta connexion internet."
            } finally {
                loading = false
            }
        }
    }

    fun loadPlaceName(lat: Double, lon: Double) {
        scope.launch {
            val place = withContext(Dispatchers.IO) {
                runCatching {
                    if (!Geocoder.isPresent()) return@runCatching null
                    @Suppress("DEPRECATION")
                    val address = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                    val town = address?.locality ?: address?.subAdminArea ?: address?.subLocality
                    val region = address?.adminArea
                    when {
                        town != null && region != null -> town + ", " + region
                        town != null -> town
                        region != null -> region
                        else -> null
                    }
                }.getOrNull()
            }
            locationLabel = place?.let { "Lieu : " + it } ?: "Position GPS utilisée"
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
                    loadPlaceName(location.latitude, location.longitude)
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

    LaunchedEffect(Unit) {
        loadForecast(latitude, longitude)
        loadKp()
    }

    val selectedHour = forecast.getOrNull(selectedIndex)
    val score = selectedHour?.let { hour ->
        val cloud = hour.clouds ?: 100
        val humidity = hour.humidity ?: 60
        val wind = hour.wind ?: 20.0
        val rain = hour.rain ?: 0
        (((100-cloud)*0.45 + (100-rain)*0.30 + (100.0-wind*2.2).coerceIn(0.0,100.0)*0.15 + (100-humidity)*0.10)/10.0).toInt().coerceIn(0,10)
    } ?: -1
    val quality = observingQuality(selectedHour)
    val deepSkyScore = selectedHour?.let { hour ->
        val cloudQuality = (100 - (hour.clouds ?: 100)).toDouble()
        val humidityQuality = (100 - (hour.humidity ?: 100)).toDouble()
        val windQuality = (100.0 - (hour.wind ?: 40.0) * 2.0).coerceIn(0.0, 100.0)
        ((cloudQuality * 0.60 + humidityQuality * 0.15 + windQuality * 0.25) / 10.0).toInt().coerceIn(0, 10)
    } ?: -1
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("ASTROGUIDE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        Text("Prépare ta prochaine nuit", style = MaterialTheme.typography.headlineMedium)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("🌌 MÉTÉO ASTRONOMIQUE", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("📍 " + locationLabel.removePrefix("Lieu : "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { requestLocation() }, modifier = Modifier.size(36.dp)) {
                            Text("↻", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) requestLocation()
                            else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }, modifier = Modifier.size(36.dp)) {
                            Text("⌖", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherMetric("🌡️", "TEMPÉRATURE", selectedHour?.temperature?.let { String.format(Locale.FRENCH, "%.0f °C", it) } ?: "—", Modifier.weight(1f))
                        WeatherMetric("💧", "HUMIDITÉ", selectedHour?.humidity?.let { "$it %" } ?: "—", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherMetric("☁️", "NUAGES", selectedHour?.clouds?.let { "$it %" } ?: "—", Modifier.weight(1f))
                        WeatherMetric("🧲", "INDICE KP", kpValue ?: if (kpLoading) "…" else "Indisponible", Modifier.weight(1f))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherMetric("⭐", "NOTE MÉTÉO", if (score >= 0) "$score/10" else "—", Modifier.weight(1f))
                        WeatherMetric("🌌", "QUALITÉ CIEL PROFOND", if (deepSkyScore >= 0) "$deepSkyScore/10" else "—", Modifier.weight(1f))
                    }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Frise météo — déplace le curseur heure par heure", style = MaterialTheme.typography.titleLarge)
        if (forecast.isNotEmpty()) {
            Slider(value = selectedIndex.toFloat(), onValueChange = { selectedIndex = it.toInt().coerceIn(0, forecast.lastIndex) }, valueRange = 0f..forecast.lastIndex.coerceAtLeast(1).toFloat(), steps = (forecast.size - 2).coerceAtLeast(0))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(forecast.first().time, style = MaterialTheme.typography.labelSmall)
                Text(forecast.last().time, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (selectedHour != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(selectedHour.time, style = MaterialTheme.typography.titleMedium)
                        Text(selectedHour.temperature?.let { String.format(Locale.FRENCH, "%.0f°", it) } ?: "—", style = MaterialTheme.typography.headlineSmall)
                    }
                    Text("Nuages : " + (selectedHour.clouds?.toString() ?: "—") + " %")
                    Text("Humidité : " + (selectedHour.humidity?.toString() ?: "—") + " %")
                    Text("Vent : " + (selectedHour.wind?.let { String.format(Locale.FRENCH, "%.0f", it) } ?: "—") + " km/h")
                    Text("Risque de précipitations : " + (selectedHour.rain?.toString() ?: "—") + " %")
                    Text("Déplace le curseur pour consulter une autre heure.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (!loading) {
            Text("Les prévisions apparaîtront ici dès que les données seront disponibles.")
        }
        Text("Données météo : Open-Meteo. La qualité d'observation est une estimation indicative.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeatherMetric(icon: String, label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$icon  $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
