package com.astroguide.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.astroguide.app.domain.PlanetCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ln

private data class TargetAdvice(
    val name: String, val id: String, val kind: String, val altitude: Double,
    val magnitude: Double, val magnification: Int, val score: Int, val reason: String
)

private fun categoryOf(type: String): String = when (type.lowercase(Locale.ROOT)) {
    "oc" -> "Amas ouverts"
    "gc" -> "Amas globulaires"
    "g", "galaxy" -> "Galaxies"
    "pn", "sfr", "snr", "bn", "dn", "nebula" -> "Nébuleuses"
    else -> "Autres objets"
}

private fun recommendedMagnification(type: String, aperture: Double, focal: Double, eyepieces: List<Double>): Int {
    val category = categoryOf(type)
    val preferred = when (category) {
        "Amas ouverts" -> 35.0
        "Amas globulaires" -> 100.0
        "Galaxies" -> 60.0
        "Nébuleuses" -> if (type == "pn") 120.0 else 50.0
        else -> 75.0
    }.coerceAtMost(aperture * 1.8)
    val candidates = (eyepieces.ifEmpty { listOf(25.0, 10.0) })
        .map { focal / it }
        .filter { it <= aperture * 2.0 }
    return (candidates.minByOrNull { kotlin.math.abs(it - preferred) } ?: preferred).toInt()
}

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
    var rain by remember { mutableStateOf("10") }
    var weatherText by remember { mutableStateOf("Météo non chargée — tu peux aussi saisir les valeurs") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf("Tout") }
    var selectedTime by remember { mutableStateOf(Instant.now()) }

    val apertureMm = aperture.toDoubleOrNull()?.coerceIn(50.0, 600.0) ?: 150.0
    val focalMm = focalLength.toDoubleOrNull()?.coerceIn(200.0, 5000.0) ?: 750.0
    val eyepieceList = eyepieces.split(",", ";", " ").mapNotNull { it.trim().toDoubleOrNull() }.filter { it in 2.0..80.0 }
    val lat = latitude.toDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: 48.99
    val lon = longitude.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: 2.10
    val cloud = clouds.toIntOrNull()?.coerceIn(0, 100) ?: 35
    val moist = humidity.toIntOrNull()?.coerceIn(0, 100) ?: 65
    val breeze = wind.toDoubleOrNull()?.coerceIn(0.0, 150.0) ?: 10.0
    val precipitation = rain.toIntOrNull()?.coerceIn(0, 100) ?: 10
    val moon = remember(selectedTime) { MoonCalculator.calculate(selectedTime) }
    val planets = remember(selectedTime, lat, lon) { PlanetCalculator.positions(selectedTime, lat, lon) }

    val recommendations = remember(objects, apertureMm, focalMm, eyepieceList, lat, lon, cloud, moist, breeze, precipitation, selectedTime, moon) {
        val limitingMagnitude = 2.0 + 5.0 * (ln(apertureMm / 10.0) / ln(10.0))
        objects.mapNotNull { obj ->
            val altitude = AstroCalculator.altitudeDegrees(obj.rightAscensionHours, obj.declinationDegrees, lat, lon, selectedTime)
            if (altitude < 15.0) return@mapNotNull null
            val category = categoryOf(obj.type)
            val diffuse = category == "Galaxies" || category == "Nébuleuses"
            val magnification = recommendedMagnification(obj.type, apertureMm, focalMm, eyepieceList)
            var score = 100.0
            score -= ((55.0 - altitude).coerceAtLeast(0.0) * 0.8)
            score -= cloud * 0.55
            score -= moist * 0.12
            score -= (breeze * 0.8).coerceAtMost(30.0)
            score -= precipitation * 0.35
            if (diffuse) score -= moon.illuminationPercent * 0.30
            if (obj.magnitude > limitingMagnitude) score -= ((obj.magnitude - limitingMagnitude) * 9.0).coerceAtMost(35.0)
            if (altitude > 70.0) score += 4.0
            val reason = buildList {
                add(if (altitude >= 50) "bonne hauteur" else "hauteur moyenne")
                add(if (cloud <= 25) "ciel peu nuageux" else if (cloud >= 60) "nuages pénalisants" else "nébulosité modérée")
                if (diffuse && moon.illuminationPercent >= 50) add("Lune gênante pour les objets diffus")
                if (breeze >= 25) add("vent pouvant gêner la stabilité")
                if (obj.magnitude > limitingMagnitude) add("cible faible pour 150 mm")
            }.joinToString(" • ")
            TargetAdvice(obj.name, obj.id, category, altitude, obj.magnitude, magnification, score.toInt().coerceIn(0, 100), reason)
        }.sortedByDescending { it.score }
    }
    val categories = listOf("Tout", "Amas ouverts", "Amas globulaires", "Nébuleuses", "Galaxies", "Autres objets")
    val filtered = recommendations.filter { selectedCategory == "Tout" || it.kind == selectedCategory }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Conseiller d'observation", style = MaterialTheme.typography.headlineMedium)
        Text("Ton Dobson Sky-Watcher Heritage 150P Virtuoso GTi", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Text("Newton 150/750 mm • f/5 • GoTo motorisé • oculaires 25 et 10 mm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Grossissements disponibles : ${(focalMm / 25.0).toInt()}× avec 25 mm et ${(focalMm / 10.0).toInt()}× avec 10 mm. Limite pratique indicative : ${(apertureMm * 2).toInt()}× maximum, souvent moins selon la turbulence.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(eyepieces, { eyepieces = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tes oculaires en mm (séparés par virgules)") }, singleLine = true)
        Text("LIEU ET MÉTÉO", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitude, { latitude = it }, modifier = Modifier.weight(1f), label = { Text("Latitude") }, singleLine = true)
            OutlinedTextField(longitude, { longitude = it }, modifier = Modifier.weight(1f), label = { Text("Longitude") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(clouds, { clouds = it }, modifier = Modifier.weight(1f), label = { Text("Nuages %") }, singleLine = true)
            OutlinedTextField(humidity, { humidity = it }, modifier = Modifier.weight(1f), label = { Text("Humidité %") }, singleLine = true)
            OutlinedTextField(wind, { wind = it }, modifier = Modifier.weight(1f), label = { Text("Vent km/h") }, singleLine = true)
        }
        OutlinedTextField(rain, { rain = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Risque de pluie %") }, singleLine = true)
        Button(onClick = {
            scope.launch {
                loading = true
                error = null
                try {
                    val response = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(lat, lon) }
                    val hourly = response.hourly
                    val times = hourly?.time.orEmpty()
                    val now = LocalDateTime.now()
                    val index = times.indices.minByOrNull { i ->
                        kotlin.math.abs(runCatching { java.time.Duration.between(now, LocalDateTime.parse(times[i])).toMinutes() }.getOrDefault(Long.MAX_VALUE))
                    }
                    if (hourly != null && index != null) {
                        clouds = hourly.cloud_cover.getOrNull(index)?.toString() ?: clouds
                        humidity = hourly.relative_humidity_2m.getOrNull(index)?.toString() ?: humidity
                        wind = hourly.wind_speed_10m.getOrNull(index)?.toInt()?.toString() ?: wind
                        rain = hourly.precipitation_probability.getOrNull(index)?.toString() ?: rain
                        weatherText = "Prévisions horaires Open-Meteo chargées pour ce lieu"
                    } else error = "Prévisions horaires indisponibles."
                } catch (_: Exception) { error = "Météo indisponible. Saisis les conditions manuellement." }
                finally { loading = false }
            }
        }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "Chargement météo…" else "Charger la météo") }
        Text(weatherText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("LUNE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                Text("${moon.phaseName} • ${moon.illuminationPercent} % éclairée")
                Text("Observation de la Lune", style = MaterialTheme.typography.titleMedium)
                Text("Avec ton 150/750 : commence à 75× avec le 10 mm pour repérer les mers et les grands reliefs. Passe à 150× avec le 10 mm et une Barlow 2× si l’image reste stable.")
                Text("Oculaire conseillé : 10 mm → 75×. Détail supplémentaire : 10 mm + Barlow 2× → 150×. Le 25 mm → 30× donne une vue plus large du disque lunaire.")
                Text("Observe surtout le terminateur, la frontière entre la partie éclairée et la partie sombre : les cratères et reliefs y ressortent mieux.")
                Text("Pour le ciel profond, une Lune peu éclairée favorise surtout les galaxies et nébuleuses faibles. Quand elle est très éclairée, privilégie son observation et les étoiles doubles.")
            }
        }
        Text("PLANÈTES OBSERVABLES", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Text("Visibilité calculée pour l’heure sélectionnée, ton lieu et les conditions météo saisies. Positions planétaires indicatives.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        planets.forEach { planet ->
            val altitude = planet.altitudeDegrees
            val weatherBlocked = cloud >= 85 || precipitation >= 60
            val status = when {
                altitude < 0.0 -> "Sous l’horizon"
                weatherBlocked -> "Météo défavorable"
                altitude < 15.0 -> "Très basse — observation difficile"
                altitude < 25.0 -> "Observable avec difficulté"
                else -> "Observable"
            }
            val preferred = when (planet.name) {
                "Jupiter", "Saturne", "Mars" -> 150.0
                "Vénus" -> 90.0
                "Mercure" -> 75.0
                else -> 120.0
            }.coerceAtMost(apertureMm * 1.8)
            val combinations = eyepieceList.flatMap { eyepiece ->
                listOf(eyepiece to false, eyepiece to true)
            }.mapNotNull { (eyepiece, barlow) ->
                val magnification = focalMm / eyepiece * if (barlow) 2.0 else 1.0
                if (magnification > apertureMm * 2.0) null
                else Triple(eyepiece, barlow, magnification)
            }
            val recommended = combinations.minByOrNull { kotlin.math.abs(it.third - preferred) }
            val ocularText = recommended?.let { choice ->
                "${choice.first.toInt()} mm${if (choice.second) " + Barlow 2×" else ""} → ${choice.third.toInt()}×"
            } ?: "Oculaire adapté non renseigné"
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(planet.name, style = MaterialTheme.typography.titleMedium)
                        Text("${String.format(Locale.FRENCH, "%.0f", altitude)}°", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(status, color = when {
                        altitude < 0.0 || weatherBlocked -> MaterialTheme.colorScheme.error
                        altitude < 25.0 -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }, style = MaterialTheme.typography.labelLarge)
                    if (altitude >= 0.0) {
                        Text("Oculaire conseillé : $ocularText", style = MaterialTheme.typography.bodyMedium)
                        Text("Cible indicative : ${preferred.toInt()}×. Commence moins fort si l’image tremble, puis augmente si elle reste nette.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Elle n’est pas encore au-dessus de l’horizon à cette heure.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (weatherBlocked) Text("Les nuages ou le risque de pluie rendent l’observation peu favorable.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("CIBLES DU CIEL PROFOND", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.take(3).forEach { category -> FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.drop(3).forEach { category -> FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category) }) }
        }
        Text("${filtered.size} cible(s) visible(s) • ouverture ${apertureMm.toInt()} mm • magnitude limite théorique ${String.format(Locale.FRENCH, "%.1f", 2.0 + 5.0 * (ln(apertureMm / 10.0) / ln(10.0)))}", style = MaterialTheme.typography.bodySmall)
        if (filtered.isEmpty()) Text("Aucune cible de cette catégorie à plus de 15° de hauteur pour cet horaire.")
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            filtered.forEach { target ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${target.name} (${target.id})", style = MaterialTheme.typography.titleMedium)
                                Text(target.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${target.score}/100", style = MaterialTheme.typography.titleLarge, color = when { target.score >= 75 -> MaterialTheme.colorScheme.primary; target.score >= 50 -> MaterialTheme.colorScheme.secondary; else -> MaterialTheme.colorScheme.error })
                        }
                        Text("Hauteur ${String.format(Locale.FRENCH, "%.1f", target.altitude)}° • magnitude ${target.magnitude}")
                        Text("Grossissement conseillé : ${target.magnification}×", style = MaterialTheme.typography.titleSmall)
                        Text(target.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text("Conseils indicatifs : le score combine hauteur, nuages, humidité, vent, pluie et Lune. Il ne mesure pas directement la pollution lumineuse ni le seeing. Les grossissements sont choisis parmi tes oculaires saisis ; commence souvent à faible grossissement puis augmente si l'image reste stable.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
