package com.astroguide.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
import com.astroguide.app.data.remote.OpenMeteoApi
import com.astroguide.app.domain.AstroCalculator
import com.astroguide.app.domain.MoonCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ln

private data class TargetAdvice(
    val name: String, val id: String, val kind: String, val altitude: Double,
    val magnitude: Double, val magnification: Double, val score: Int, val reason: String
)

@Composable
fun ObservationAdvisorScreen() {
    val context = LocalContext.current
    val objects = remember { CatalogSeed.load(context) }
    val scope = rememberCoroutineScope()
    var aperture by remember { mutableStateOf("150") }
    var focalLength by remember { mutableStateOf("750") }
    var eyepieces by remember { mutableStateOf("25, 10") }
    var latitude by remember { mutableStateOf("48.99") }
    var longitude by remember { mutableStateOf("2.10") }
    var clouds by remember { mutableStateOf("35") }
    var humidity by remember { mutableStateOf("65") }
    var wind by remember { mutableStateOf("10") }
    var weatherText by remember { mutableStateOf("Météo non chargée") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedTime by remember { mutableStateOf(Instant.now()) }

    val apertureMm = aperture.toDoubleOrNull()?.coerceIn(50.0, 600.0) ?: 150.0
    val focalMm = focalLength.toDoubleOrNull()?.coerceIn(200.0, 5000.0) ?: 750.0
    val eyepieceList = eyepieces.split(",", ";", " ").mapNotNull { it.trim().toDoubleOrNull() }.filter { it in 2.0..80.0 }
    val lat = latitude.toDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: 48.99
    val lon = longitude.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: 2.10
    val cloud = clouds.toIntOrNull()?.coerceIn(0, 100) ?: 35
    val moist = humidity.toIntOrNull()?.coerceIn(0, 100) ?: 65
    val breeze = wind.toDoubleOrNull()?.coerceIn(0.0, 150.0) ?: 10.0
    val moon = remember(selectedTime) { MoonCalculator.calculate(selectedTime) }

    val recommendations = remember(objects, apertureMm, focalMm, eyepieceList, lat, lon, cloud, moist, breeze, selectedTime, moon) {
        val usableEyepieces = eyepieceList.ifEmpty { listOf(25.0, 10.0) }
        val limitingMagnitude = 2.0 + 5.0 * (ln(apertureMm / 10.0) / ln(10.0))
        objects.mapNotNull { obj ->
            val altitude = AstroCalculator.altitudeDegrees(obj.rightAscensionHours, obj.declinationDegrees, lat, lon, selectedTime)
            if (altitude < 15.0) return@mapNotNull null
            val mag = usableEyepieces.minByOrNull { kotlin.math.abs((focalMm / it) - (apertureMm * 1.5)) } ?: 25.0
            val magnification = focalMm / mag
            val typeLower = obj.type.lowercase(Locale.ROOT)
            val isDiffuse = listOf("galax", "nébuleuse", "amas").any { it in typeLower }
            var score = 100.0
            score -= ((45.0 - altitude).coerceAtLeast(0.0) * 1.15)
            score -= (cloud * 0.48)
            score -= (moist * 0.10)
            score -= (breeze * 0.65).coerceAtMost(25.0)
            if (isDiffuse) score -= moon.illuminationPercent * 0.22
            if (obj.magnitude > limitingMagnitude) score -= ((obj.magnitude - limitingMagnitude) * 8.0).coerceAtMost(30.0)
            if (magnification > apertureMm * 2.0) score -= 15.0
            val reason = buildList {
                if (altitude >= 45) add("bonne hauteur")
                else add("encore bas")
                if (cloud <= 25) add("peu de nuages") else if (cloud >= 65) add("nuages gênants")
                if (isDiffuse && moon.illuminationPercent >= 60) add("Lune défavorable aux objets diffus")
                if (obj.magnitude > limitingMagnitude) add("objet exigeant pour cette ouverture")
            }.joinToString(" • ")
            TargetAdvice(obj.name, obj.id, obj.type, altitude, obj.magnitude, magnification, score.toInt().coerceIn(0, 100), reason)
        }.sortedByDescending { it.score }.take(20)
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Conseiller d'observation", style = MaterialTheme.typography.headlineMedium)
        Text("Les recommandations combinent ton instrument, les objets visibles, la météo saisie et la luminosité lunaire.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("SKY-WATCHER HERITAGE 150P VIRTUOSO GTi", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Text("Newton 150/750 mm • f/5 • oculaires fournis : 25 mm et 10 mm • monture GoTo motorisée", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(aperture, { aperture = it }, modifier = Modifier.weight(1f), label = { Text("Diamètre (mm)") }, singleLine = true)
            OutlinedTextField(focalLength, { focalLength = it }, modifier = Modifier.weight(1f), label = { Text("Focale (mm)") }, singleLine = true)
        }
        OutlinedTextField(eyepieces, { eyepieces = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Oculaires (mm, séparés par virgules)") }, singleLine = true)
        Text("LIEU ET CONDITIONS", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitude, { latitude = it }, modifier = Modifier.weight(1f), label = { Text("Latitude") }, singleLine = true)
            OutlinedTextField(longitude, { longitude = it }, modifier = Modifier.weight(1f), label = { Text("Longitude") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(clouds, { clouds = it }, modifier = Modifier.weight(1f), label = { Text("Nuages %") }, singleLine = true)
            OutlinedTextField(humidity, { humidity = it }, modifier = Modifier.weight(1f), label = { Text("Humidité %") }, singleLine = true)
            OutlinedTextField(wind, { wind = it }, modifier = Modifier.weight(1f), label = { Text("Vent km/h") }, singleLine = true)
        }
        Button(onClick = {
            scope.launch {
                loading = true
                error = null
                try {
                    val response = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(lat, lon) }
                    val hourly = response.hourly
                    val forecastTimes = hourly?.time.orEmpty()
                    val nowLocal = LocalDateTime.now()
                    val index = forecastTimes.indices.minByOrNull { i ->
                        kotlin.math.abs(runCatching { java.time.Duration.between(nowLocal, LocalDateTime.parse(forecastTimes[i])).toMinutes() }.getOrDefault(Long.MAX_VALUE))
                    }
                    if (hourly != null && index != null) {
                        clouds = hourly.cloud_cover.getOrNull(index)?.toString() ?: clouds
                        humidity = hourly.relative_humidity_2m.getOrNull(index)?.toString() ?: humidity
                        wind = hourly.wind_speed_10m.getOrNull(index)?.toInt()?.toString() ?: wind
                        weatherText = "Prévisions Open-Meteo actualisées"
                    } else error = "Prévisions horaires indisponibles."
                } catch (_: Exception) { error = "Impossible de charger la météo. Tu peux saisir les conditions manuellement." }
                finally { loading = false }
            }
        }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "Chargement météo…" else "Charger la météo de ce lieu") }
        Text(weatherText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Lune : ${moon.phaseName} • ${moon.illuminationPercent} % éclairée", style = MaterialTheme.typography.bodyMedium)
        Text("TOP DES CIBLES POUR TON INSTRUMENT", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Text("Ouverture utilisée : ${apertureMm.toInt()} mm • magnitude limite théorique indicative : ${String.format(Locale.FRENCH, "%.1f", 2.0 + 5.0 * (ln(apertureMm / 10.0) / ln(10.0)))}", style = MaterialTheme.typography.bodySmall)
        if (recommendations.isEmpty()) Text("Aucun objet Messier au-dessus de 15° pour ce lieu et cet horaire.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(recommendations) { target ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${target.name} (${target.id})", style = MaterialTheme.typography.titleMedium)
                                Text(target.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${target.score}/100", style = MaterialTheme.typography.titleLarge, color = when { target.score >= 75 -> MaterialTheme.colorScheme.primary; target.score >= 50 -> MaterialTheme.colorScheme.secondary; else -> MaterialTheme.colorScheme.error })
                        }
                        Text("Hauteur ${String.format(Locale.FRENCH, "%.1f", target.altitude)}° • mag. ${target.magnitude} • grossissement conseillé ~${target.magnification.toInt()}×")
                        Text(target.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text("Indice expérimental : la magnitude limite est théorique et ne modélise pas encore la taille apparente, le seeing mesuré, la pollution lumineuse ni la distance angulaire réelle à la Lune. Vérifie les conditions sur le terrain.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}