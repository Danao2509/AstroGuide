package com.astroguide.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import com.astroguide.app.notifications.ObservationReminderWorker
import com.astroguide.app.data.local.AstroDatabase
import com.astroguide.app.data.local.ObservationEntity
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

private data class SessionTarget(
    val id: String,
    val name: String,
    val type: String,
    val magnitude: Double,
    val altitude: Double,
    val score: Int,
    val eyepiece: String,
    val magnification: Int,
    val difficulty: String
)

@Composable
fun SessionPlannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("astroguide_location", android.content.Context.MODE_PRIVATE) }
    val latitude = prefs.getFloat("latitude", 48.99f).toDouble()
    val longitude = prefs.getFloat("longitude", 2.10f).toDouble()
    val place = prefs.getString("label", "Localisation non définie") ?: "Localisation non définie"
    val catalog = remember { CatalogSeed.load(context) }
    val dao = remember { AstroDatabase.get(context).astroDao() }
    var clouds by remember { mutableIntStateOf(-1) }
    var humidity by remember { mutableIntStateOf(-1) }
    var weatherLoading by remember { mutableStateOf(true) }
    var weatherMessage by remember { mutableStateOf("Analyse météo en cours…") }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var savedIds by remember { mutableStateOf(setOf<String>()) }
    var reminderMessage by remember { mutableStateOf<String?>(null) }
    var pendingReminderMinutes by remember { mutableIntStateOf(0) }
    var notificationsAllowed by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (notificationsAllowed && pendingReminderMinutes > 0) {
            scheduleObservationReminder(context, pendingReminderMinutes, latitude, longitude)
            reminderMessage = "Rappel programmé dans " + pendingReminderMinutes + " minutes."
        } else {
            reminderMessage = "Autorisation refusée. Active les notifications AstroGuide dans les réglages Android."
        }
        pendingReminderMinutes = 0
    }
    fun requestReminder(minutes: Int) {
        val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        notificationsAllowed = allowed
        if (allowed) {
            scheduleObservationReminder(context, minutes, latitude, longitude)
            reminderMessage = if (minutes == 60) "Rappel programmé dans 1 heure." else "Rappel programmé dans 30 minutes."
        } else if (Build.VERSION.SDK_INT >= 33) {
            pendingReminderMinutes = minutes
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            reminderMessage = "Autorise les notifications AstroGuide dans les réglages Android, puis réessaie."
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
    val now = remember { Instant.now() }
    val moon = remember { MoonCalculator.calculate(now) }
    val zone = remember { ZoneId.systemDefault() }

    LaunchedEffect(Unit) {
        try {
            val response = withContext(Dispatchers.IO) { OpenMeteoApi.create().forecast(latitude, longitude) }
            val hourly = response.hourly
            val index = hourly?.time?.indexOfFirst { runCatching { LocalDateTime.parse(it).isAfter(LocalDateTime.now().minusMinutes(30)) }.getOrDefault(false) } ?: -1
            if (hourly != null && index >= 0) {
                clouds = hourly.cloud_cover.getOrNull(index) ?: -1
                humidity = hourly.relative_humidity_2m.getOrNull(index) ?: -1
                weatherMessage = "Prévision horaire pour le début de soirée."
            } else weatherMessage = "Prévisions horaires indisponibles."
        } catch (_: Exception) {
            weatherMessage = "Météo indisponible : classement astronomique indicatif."
        } finally {
            weatherLoading = false
        }
    }

    val targets = remember(catalog, clouds, moon.illuminationPercent) {
        val deepSkyTargets = catalog.mapNotNull { obj ->
            val altitude = AstroCalculator.altitudeDegrees(obj.rightAscensionHours, obj.declinationDegrees, latitude, longitude, now)
            if (altitude < 20.0 || obj.magnitude > 10.5) return@mapNotNull null
            val isGalaxy = obj.type.contains("Galaxie", true)
            val isNebula = obj.type.contains("Nébuleuse", true)
            val moonPenalty = if (isGalaxy || isNebula) moon.illuminationPercent * 0.035 else moon.illuminationPercent * 0.008
            val weatherPenalty = if (clouds >= 0) clouds * 0.045 else 0.0
            val altitudePoints = (altitude / 9.0).coerceIn(0.0, 10.0)
            val magnitudePoints = (10.0 - obj.magnitude).coerceIn(0.0, 10.0) * 0.55
            val score = (altitudePoints + magnitudePoints - moonPenalty - weatherPenalty).toInt().coerceIn(0, 10)
            val (eyepiece, magnification) = when {
                obj.type.contains("Amas ouvert", true) -> "25 mm" to 30
                obj.type.contains("Amas globulaire", true) -> "10 mm" to 75
                obj.type.contains("Nébuleuse planétaire", true) -> "10 mm" to 75
                obj.type.contains("Galaxie", true) -> "25 mm" to 30
                else -> "25 mm" to 30
            }
            val difficulty = when {
                obj.magnitude <= 6.0 -> "Facile"
                obj.magnitude <= 8.0 -> "Intermédiaire"
                else -> "Difficile"
            }
            SessionTarget(obj.id, obj.name, obj.type, obj.magnitude, altitude, score, eyepiece, magnification, difficulty)
        }
        val planetTargets = PlanetCalculator.positions(now, latitude, longitude).mapNotNull { planet ->
            val altitude = planet.altitudeDegrees
            if (altitude < 10.0) return@mapNotNull null
            val weatherPenalty = if (clouds >= 0) clouds * 0.045 else 0.0
            val moonPenalty = if (planet.name == "Uranus" || planet.name == "Neptune") moon.illuminationPercent * 0.012 else 0.0
            val altitudePoints = (altitude / 9.0).coerceIn(0.0, 10.0)
            val brightnessPoints = (9.0 - planet.magnitude).coerceIn(0.0, 9.0) * 0.45
            val score = (altitudePoints + brightnessPoints - weatherPenalty - moonPenalty).toInt().coerceIn(0, 10)
            val (eyepiece, magnification) = when (planet.name) {
                "Jupiter", "Saturne", "Mars" -> "10 mm" to 75
                "Vénus" -> "10 mm" to 75
                "Mercure" -> "10 mm" to 75
                else -> "10 mm" to 75
            }
            val difficulty = when (planet.name) {
                "Jupiter", "Saturne" -> "Facile"
                "Vénus" -> "Facile à intermédiaire"
                "Mars" -> "Variable selon sa distance"
                "Mercure" -> "Difficile — proche du Soleil"
                else -> "Difficile — petite apparence"
            }
            SessionTarget("planet-${planet.name}", planet.name, "Planète", planet.magnitude, altitude, score, eyepiece, magnification, difficulty)
        }
        (planetTargets + deepSkyTargets)
            .sortedWith(compareByDescending<SessionTarget> { it.score }.thenByDescending { it.altitude })
            .take(20)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Ma soirée d’observation", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Retour") }
        }
        Text("📍 $place", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("MÉTÉO ET LUNE", style = MaterialTheme.typography.labelLarge)
                Text(if (weatherLoading) "Analyse météo…" else if (clouds >= 0) "Nuages : $clouds % • Humidité : ${if (humidity >= 0) "$humidity %" else "—"}" else weatherMessage)
                Text("Lune : ${moon.phaseName} • ${moon.illuminationPercent} % éclairée")
                Text(weatherMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("RAPPELS DE PRÉPARATION", style = MaterialTheme.typography.labelLarge)
                Text("Programme une alerte avant ta session d’observation.")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = { requestReminder(60) }) { Text("🔔 1 heure") }
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = { requestReminder(30) }) { Text("🔔 30 min") }
                }
                reminderMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                Text("Les notifications doivent être autorisées dans Android. Les heures optimales astronomiques automatiques arriveront dans une prochaine version.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Text("Cibles conseillées", style = MaterialTheme.typography.titleLarge)
        Text("Planètes et objets Messier visibles au-dessus de l’horizon, classés selon hauteur, éclat, météo et gêne lunaire. Ordre conseillé indicatif.", style = MaterialTheme.typography.bodySmall)
        if (targets.isEmpty()) {
            Text("Aucune cible ne répond aux critères à cet instant. Essaie plus tard dans la soirée.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                targets.forEach { target ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("${if (target.type == "Planète") "🪐" else "✦"} ${target.name}", style = MaterialTheme.typography.titleMedium)
                                    Text("${target.type} • ${if (target.type == "Planète") "éclat indicatif" else "mag."} ${String.format(Locale.FRENCH, "%.1f", target.magnitude)}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${target.score}/10", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Hauteur : ${String.format(Locale.FRENCH, "%.1f", target.altitude)}° • ${target.difficulty} • étape ${targets.indexOf(target) + 1}")
                            Text("Oculaire conseillé : ${target.eyepiece} (${target.magnification}×). Commence à 75× ; monte vers 150× avec une Barlow 2× seulement si l’image est stable.")
                            Button(
                                onClick = {
                                    scope.launch {
                                        dao.insertObservation(
                                            ObservationEntity(
                                                objectName = target.id + " • " + target.name,
                                                observedAt = LocalDateTime.now().toString(),
                                                location = place,
                                                telescope = "Sky-Watcher Heritage 150P Virtuoso GTi",
                                                eyepiece = target.eyepiece,
                                                magnification = target.magnification.toString() + "×",
                                                rating = 3,
                                                comments = "Ajouté depuis Ma soirée. À confirmer après observation."
                                            )
                                        )
                                        savedIds = savedIds + target.id
                                        savedMessage = "${target.id} ajouté au carnet comme cible planifiée."
                                    }
                                },
                                enabled = target.id !in savedIds
                            ) { Text(if (target.id in savedIds) "Ajouté au carnet" else "Ajouter au carnet") }
                        }
                    }
                }
            }
        }
        savedMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
    }
}

private fun scheduleObservationReminder(context: android.content.Context, minutes: Int, latitude: Double, longitude: Double) {
    val request = OneTimeWorkRequestBuilder<ObservationReminderWorker>()
        .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
        .setInputData(androidx.work.workDataOf("latitude" to latitude, "longitude" to longitude))
        .addTag("astroguide-observation-reminder")
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "astroguide-observation-reminder",
        androidx.work.ExistingWorkPolicy.REPLACE,
        request
    )
}
