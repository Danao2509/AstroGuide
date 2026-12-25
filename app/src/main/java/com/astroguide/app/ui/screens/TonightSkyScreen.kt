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
import com.astroguide.app.data.model.CatalogSeed
import com.astroguide.app.domain.AstroCalculator
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TonightSkyScreen() {
    val context = LocalContext.current
    val fusedLocation = remember { LocationServices.getFusedLocationProviderClient(context) }
    var latitude by remember { mutableDoubleStateOf(48.99) }
    var longitude by remember { mutableDoubleStateOf(2.10) }
    var locationLabel by remember { mutableStateOf("Position approximative en région parisienne") }
    var message by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(60_000)
        }
    }

    fun requestLocation() {
        try {
            fusedLocation.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { location ->
                    if (location != null) {
                        latitude = location.latitude
                        longitude = location.longitude
                        locationLabel = "Position GPS utilisée"
                        message = null
                    } else message = "Position GPS indisponible."
                }
                .addOnFailureListener { message = "Impossible de récupérer la position GPS." }
        } catch (_: SecurityException) {
            message = "Autorisation de localisation refusée."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) requestLocation() else message = "Autorisation de localisation non accordée."
    }

    val visible = remember(latitude, longitude, now) {
        AstroCalculator.visibleObjects(CatalogSeed.objects, latitude, longitude, now)
    }
    val localTime = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
        .withZone(ZoneId.systemDefault()).format(now)

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ciel en direct", style = MaterialTheme.typography.headlineMedium)
        Text("Calcul des altitudes actualisé chaque minute • " + localTime, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(locationLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fine || coarse) requestLocation()
            else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }) { Text("Utiliser ma position GPS") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Objets au-dessus de l'horizon : " + visible.size, style = MaterialTheme.typography.titleMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(visible) { pair ->
                val obj = pair.first
                val altitude = pair.second
                Card {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(obj.name, style = MaterialTheme.typography.titleMedium)
                            Text(obj.id + " • " + obj.type + " • mag. " + obj.magnitude, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(String.format(Locale.FRENCH, "%.1f°", altitude), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Text("Les positions affichées concernent les objets du catalogue. Les planètes ne sont pas encore incluses.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}