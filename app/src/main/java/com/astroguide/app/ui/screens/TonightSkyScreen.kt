package com.astroguide.app.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.location.Geocoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.astroguide.app.domain.PlanetCalculator
import com.astroguide.app.domain.MoonCalculator
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

@Composable
fun TonightSkyScreen(onOpenPlanetarium: () -> Unit = {}) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val fusedLocation = remember { LocationServices.getFusedLocationProviderClient(context) }
    val scope = rememberCoroutineScope()
    val catalog = remember { CatalogSeed.load(context) }
    val locationPrefs = remember { context.getSharedPreferences("astroguide_location", android.content.Context.MODE_PRIVATE) }
    var latitude by remember { mutableDoubleStateOf(locationPrefs.getFloat("latitude", 48.99f).toDouble()) }
    var longitude by remember { mutableDoubleStateOf(locationPrefs.getFloat("longitude", 2.10f).toDouble()) }
    var locationLabel by remember { mutableStateOf(locationPrefs.getString("label", "Localisation non définie") ?: "Localisation non définie") }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedInstant by remember { mutableStateOf(Instant.now()) }
    var liveMode by remember { mutableStateOf(true) }
    var skySection by remember { mutableStateOf("Vue d’ensemble") }
    val skySections = listOf("Vue d’ensemble", "Planétarium", "Étoiles", "Planètes", "Ciel profond", "Visibilité", "Lune", "Événements")

    LaunchedEffect(liveMode) {
        while (liveMode) {
            selectedInstant = Instant.now()
            delay(60_000)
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
            locationLabel = place ?: "Position GPS utilisée"
            locationPrefs.edit().putString("label", locationLabel).apply()
        }
    }

    fun requestLocation() {
        try {
            fusedLocation.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { location ->
                    if (location != null) {
                        latitude = location.latitude
                        longitude = location.longitude
                        locationPrefs.edit().putFloat("latitude", location.latitude.toFloat()).putFloat("longitude", location.longitude.toFloat()).apply()
                        loadPlaceName(location.latitude, location.longitude)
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

    val visible = remember(latitude, longitude, selectedInstant) {
        AstroCalculator.visibleObjects(catalog, latitude, longitude, selectedInstant)
    }
    val moon = remember(selectedInstant) { MoonCalculator.calculate(selectedInstant) }
    val bestTargets = remember(visible) { visible.filter { it.second >= 25.0 }.sortedByDescending { it.second }.take(12) }
    val planets = remember(latitude, longitude, selectedInstant) {
        PlanetCalculator.positions(selectedInstant, latitude, longitude)
    }
    val localDateTime = selectedInstant.atZone(zone).toLocalDateTime()
    val dateLabel = localDateTime.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.FRENCH))
    val timeLabel = localDateTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Explorer le ciel", style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            skySections.forEach { section -> FilterChip(selected = skySection == section, onClick = { skySection = section }, label = { Text(section) }) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Ciel en direct", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("📍 " + locationLabel, modifier = Modifier.widthIn(max = 185.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val current = selectedInstant.atZone(zone).toLocalDateTime()
                DatePickerDialog(context, { _, year, month, day ->
                    liveMode = false
                    selectedInstant = java.time.LocalDate.of(year, month + 1, day).atTime(current.toLocalTime()).atZone(zone).toInstant()
                }, current.year, current.monthValue - 1, current.dayOfMonth).show()
            }) { Text(dateLabel) }
            OutlinedButton(onClick = {
                val current = selectedInstant.atZone(zone).toLocalDateTime()
                TimePickerDialog(context, { _, hour, minute ->
                    liveMode = false
                    selectedInstant = current.withHour(hour).withMinute(minute).withSecond(0).atZone(zone).toInstant()
                }, current.hour, current.minute, true).show()
            }) { Text(timeLabel) }
        }
        if (!liveMode) TextButton(onClick = { liveMode = true; selectedInstant = Instant.now() }) { Text("Revenir à maintenant") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (skySection == "Vue d’ensemble" || skySection == "Lune") Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("LA LUNE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text(moon.phaseName, style = MaterialTheme.typography.titleLarge)
                Text("Éclairage : ${moon.illuminationPercent} % • Âge : ${String.format(Locale.FRENCH, "%.1f", moon.ageDays)} jours")
                Text("Prochaine Nouvelle Lune : ${moon.nextNewMoon.atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", style = MaterialTheme.typography.bodySmall)
                Text("Prochaine Pleine Lune : ${moon.nextFullMoon.atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (skySection == "Vue d’ensemble" || skySection == "Visibilité" || skySection == "Ciel profond") Text("Meilleures cibles du moment", style = MaterialTheme.typography.titleLarge)
        Text("Objets à plus de 25° au-dessus de l'horizon, classés par hauteur.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (skySection == "Vue d’ensemble" || skySection == "Visibilité" || skySection == "Ciel profond") if (bestTargets.isEmpty()) {
            Text("Aucun objet Messier du catalogue n'atteint actuellement 25° de hauteur.")
        } else {
            bestTargets.forEach { (obj, altitude) ->
                Card {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(obj.name, style = MaterialTheme.typography.titleSmall)
                            Text("${obj.id} • ${obj.type} • mag. ${obj.magnitude}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(String.format(Locale.FRENCH, "%.1f°", altitude), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        if (skySection == "Vue d’ensemble" || skySection == "Planètes") Text("Planètes", style = MaterialTheme.typography.titleLarge)
        Text("Positions géocentriques calculées pour la date et l'heure choisies.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (skySection == "Vue d’ensemble" || skySection == "Planètes") Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            planets.forEach { planet ->
                val altitude = planet.altitudeDegrees
                val visibility = when {
                    altitude < 0.0 -> "Sous l’horizon"
                    altitude < 15.0 -> "Très basse — difficile à observer"
                    altitude < 30.0 -> "Observable, mais basse"
                    else -> "Bonne hauteur d’observation"
                }
                val ocularAdvice = when {
                    altitude < 15.0 -> "Attends qu’elle monte davantage au-dessus de l’horizon."
                    planet.name == "Jupiter" || planet.name == "Saturne" -> "Commence à 75× (oculaire 10 mm). Essaie 150× avec une Barlow 2× si l’image est stable."
                    planet.name == "Mars" -> "Commence à 75×. Essaie 150× lorsque la planète est haute et que l’image reste nette."
                    planet.name == "Vénus" -> "Commence à 75× ; utilise 150× si la turbulence atmosphérique reste faible."
                    else -> "Utilise 30× pour la repérer, puis 75× si sa hauteur et la stabilité de l’image le permettent."
                }
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(planet.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    String.format(Locale.FRENCH, "AD %.1f° • Déc. %.1f° • mag. %.1f", planet.rightAscensionHours * 15.0, planet.declinationDegrees, planet.magnitude),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(String.format(Locale.FRENCH, "%.1f°", altitude), style = MaterialTheme.typography.titleMedium,
                                color = if (altitude >= 30.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                        }
                        Text(visibility, style = MaterialTheme.typography.labelLarge,
                            color = if (altitude < 0.0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        Text(ocularAdvice, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (skySection == "Vue d’ensemble" || skySection == "Ciel profond" || skySection == "Visibilité") Text("Objets du ciel profond au-dessus de l'horizon : " + visible.size, style = MaterialTheme.typography.titleLarge)
        if (skySection == "Vue d’ensemble" || skySection == "Ciel profond" || skySection == "Visibilité") Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            visible.forEach { pair ->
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
        if (skySection == "Planétarium") {
            Text("Explore le ciel en plein écran avec la boussole de ton téléphone.")
            Button(onClick = onOpenPlanetarium, modifier = Modifier.fillMaxWidth()) { Text("Ouvrir le planétarium") }
        }
        if (skySection == "Étoiles" || skySection == "Événements") {
            Card { Column(Modifier.padding(14.dp)) {
                Text(if (skySection == "Étoiles") "ÉTOILES ET CONSTELLATIONS" else "ÉVÉNEMENTS ASTRONOMIQUES", style = MaterialTheme.typography.titleMedium)
                Text(if (skySection == "Étoiles") "Retrouve les principales constellations dans le Planétarium." else "Le calendrier des événements sera ajouté dans une prochaine version.")
            } }
        }
        Text("Éphémérides planétaires simplifiées : positions indicatives, non destinées au pointage précis. Les objets Messier proviennent du catalogue local.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class PlanetariumStar(val name:String,val ra:Double,val dec:Double)
private val planetariumStars = listOf(
 PlanetariumStar("Polaris",2.53,89.26),PlanetariumStar("Dubhe",11.06,61.75),PlanetariumStar("Merak",11.03,56.38),PlanetariumStar("Phecda",11.90,53.69),PlanetariumStar("Megrez",12.26,57.03),PlanetariumStar("Alioth",12.90,55.96),PlanetariumStar("Mizar",13.40,54.93),PlanetariumStar("Alkaid",13.79,49.31),
 PlanetariumStar("Schedar",0.68,56.54),PlanetariumStar("Caph",0.15,59.15),PlanetariumStar("Gamma Cas",0.95,60.72),PlanetariumStar("Ruchbah",1.43,60.24),PlanetariumStar("Segin",1.91,63.67),
 PlanetariumStar("Betelgeuse",5.92,7.41),PlanetariumStar("Bellatrix",5.42,6.35),PlanetariumStar("Alnitak",5.68,-1.94),PlanetariumStar("Alnilam",5.60,-1.20),PlanetariumStar("Mintaka",5.53,-0.30),PlanetariumStar("Saiph",5.80,-9.67),PlanetariumStar("Rigel",5.24,-8.20),
 PlanetariumStar("Vega",18.62,38.78),PlanetariumStar("Deneb",20.69,45.28),PlanetariumStar("Albireo",19.51,27.96),PlanetariumStar("Altair",19.85,8.87)
)
private val planetariumLines = listOf(listOf(0,1,2,3,4,5,6,7),listOf(8,9,10,11,12,8),listOf(13,14,15,16,17,18,19,16,13),listOf(21,22))
@Composable
private fun PlanetariumChart(catalog:List<com.astroguide.app.data.model.CelestialObject>,lat:Double,lon:Double,instant:Instant) {
 var zoom by remember { mutableFloatStateOf(1f) }
 var pan by remember { mutableStateOf(Offset.Zero) }
 val transform=rememberTransformableState { z,p,_ -> zoom=(zoom*z).coerceIn(1f,10f); pan+=p }
 Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF050B1C))) {
  Canvas(Modifier.fillMaxWidth().height(430.dp).transformable(transform)) {
   val canvas=drawContext.canvas.nativeCanvas
   val paint=android.graphics.Paint(3)
   val cx=size.width/2f+pan.x; val cy=size.height/2f+pan.y
   val radius=min(size.width,size.height)*0.46f*zoom
   paint.color=android.graphics.Color.rgb(5,11,28); canvas.drawRect(0f,0f,size.width,size.height,paint)
   fun point(ra:Double,dec:Double):Offset? {
    val jd=instant.epochSecond/86400.0+2440587.5; val d=jd-2451545.0
    val gmst=(18.697374558+24.06570982441908*d)%24.0
    val lst=(gmst+lon/15.0+24.0)%24.0
    val ha=Math.toRadians((lst-ra)*15.0); val de=Math.toRadians(dec); val la=Math.toRadians(lat)
    val alt=asin((sin(de)*sin(la)+cos(de)*cos(la)*cos(ha)).coerceIn(-1.0,1.0))
    if(Math.toDegrees(alt)<0)return null
    val az=(Math.toDegrees(atan2(-sin(ha)*cos(de),sin(de)*cos(la)-cos(de)*sin(la)*cos(ha)))+360)%360
    val r=radius*(90-Math.toDegrees(alt))/90
    val a=Math.toRadians(az-90)
    return Offset(cx+(r*cos(a)).toFloat(),cy+(r*sin(a)).toFloat())
   }
   paint.style=android.graphics.Paint.Style.STROKE; paint.strokeWidth=1f; paint.color=android.graphics.Color.rgb(55,75,115)
   listOf(30,60,90).forEach { canvas.drawCircle(cx,cy,radius*(90-it)/90f,paint) }
   planetariumLines.forEach { line -> line.zipWithNext().forEach { (a,b) ->
    val p1=point(planetariumStars[a].ra,planetariumStars[a].dec); val p2=point(planetariumStars[b].ra,planetariumStars[b].dec)
    if(p1!=null&&p2!=null){paint.color=android.graphics.Color.rgb(95,125,190);canvas.drawLine(p1.x,p1.y,p2.x,p2.y,paint)}
   } }
   paint.style=android.graphics.Paint.Style.FILL; paint.textSize=11f
   planetariumStars.forEach { star -> point(star.ra,star.dec)?.let { p ->
    paint.color=android.graphics.Color.WHITE;canvas.drawCircle(p.x,p.y,3f,paint)
    paint.color=android.graphics.Color.LTGRAY;canvas.drawText(star.name,p.x+5,p.y-4,paint)
   } }
   catalog.forEach { obj -> point(obj.rightAscensionHours,obj.declinationDegrees)?.let { p ->
    paint.color=android.graphics.Color.rgb(75,220,180);canvas.drawCircle(p.x,p.y,4f,paint)
    paint.textSize=12f;canvas.drawText(obj.id,p.x+5,p.y+5,paint)
   } }
   paint.color=android.graphics.Color.WHITE;paint.textSize=14f
   canvas.drawText("NORD • ZÉNITH AU CENTRE",14f,22f,paint)
  }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
  TextButton(onClick={zoom=(zoom/1.5f).coerceAtLeast(1f);pan=Offset.Zero}){Text("−")}
  Text("Zoom "+String.format(Locale.FRENCH,"%.1f",zoom)+"×")
  TextButton(onClick={zoom=(zoom*1.5f).coerceAtMost(10f);pan=Offset.Zero}){Text("+")}
  TextButton(onClick={zoom=1f;pan=Offset.Zero}){Text("Réinitialiser")}
 }
 Text("Étoiles et constellations principales • objets Messier • carte indicative.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}

