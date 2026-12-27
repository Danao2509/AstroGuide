package com.astroguide.app.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
import com.astroguide.app.data.model.CelestialObject
import com.astroguide.app.domain.PlanetCalculator
import com.astroguide.app.domain.PlanetPosition
import java.time.Instant
import java.util.Locale
import kotlin.math.*

private val SkyInk = Color(0xFF07132D)
private val SkyBlue = Color(0xFF8FC9FF)
private val SkyGold = Color(0xFFFFD18A)

@Composable
fun PlanetariumScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("astroguide_location", Context.MODE_PRIVATE)
    val latitude = prefs.getFloat("latitude", 48.99f).toDouble()
    val longitude = prefs.getFloat("longitude", 2.10f).toDouble()
    val locationLabel = remember { prefs.getString("label", "Position enregistrée") ?: "Position enregistrée" }
    val catalog = remember { CatalogSeed.load(context) }
    var azimuth by remember { mutableFloatStateOf(0f) }
    var altitude by remember { mutableFloatStateOf(45f) }
    var sensorReady by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("Tout") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var now by remember { mutableStateOf(Instant.now()) }
    val planets = remember(now, latitude, longitude) { PlanetCalculator.positions(now, latitude, longitude) }
    val transform = rememberTransformableState { scale, _, _ -> zoom = (zoom * scale).coerceIn(1f, 10f) }

    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                azimuth = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                altitude = (90.0 - abs(Math.toDegrees(orientation[1].toDouble()))).coerceIn(0.0, 90.0).toFloat()
                sensorReady = true
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }

    Column(Modifier.fillMaxSize().background(SkyInk)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹  RETOUR", color = Color.White) }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("PLANÉTARIUM", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(if (sensorReady) "BOUSSOLE ACTIVE" else "ORIENTATION MANUELLE", color = SkyBlue, style = MaterialTheme.typography.labelSmall)
                Text("⌖ $locationLabel", color = Color(0xFFD4E4FF), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { zoom = 1f }) { Text("1×", color = Color.White) }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            listOf("Tout", "Étoiles", "Planètes", "Ciel profond").forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF29466F),
                        selectedLabelColor = Color.White,
                        labelColor = Color(0xFFD4E4FF)
                    )
                )
            }
        }

        SkyAtlas(
            catalog = catalog,
            planets = planets,
            filter = filter,
            latitude = latitude,
            longitude = longitude,
            azimuth = azimuth.toDouble(),
            altitude = altitude.toDouble(),
            locationLabel = locationLabel,
            zoom = zoom,
            modifier = Modifier.weight(1f).fillMaxWidth().transformable(transform)
        )

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkyControl("−") { zoom = (zoom / 1.35f).coerceAtLeast(1f) }
            Text("ZOOM  ${String.format(Locale.FRANCE, "%.1f", zoom)}×", color = Color.White, style = MaterialTheme.typography.labelLarge)
            SkyControl("+") { zoom = (zoom * 1.35f).coerceAtMost(10f) }
            SkyControl("⌖") { azimuth = 180f; altitude = 45f }
        }
        Text(
            "Pointe ton téléphone vers le ciel • Glisse pour explorer • Pince pour zoomer",
            Modifier.fillMaxWidth().padding(bottom = 10.dp, top = 2.dp),
            color = Color(0xFF9EACC8),
            style = MaterialTheme.typography.labelSmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun SkyControl(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color(0x663B4E70), contentColor = Color.White) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun SkyAtlas(
    catalog: List<CelestialObject>,
    planets: List<PlanetPosition>,
    filter: String,
    latitude: Double,
    longitude: Double,
    azimuth: Double,
    altitude: Double,
    locationLabel: String,
    zoom: Float,
    modifier: Modifier
) {
    Canvas(modifier) {
        val canvas = drawContext.canvas.nativeCanvas
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.43f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(android.graphics.Color.rgb(8, 17, 43), android.graphics.Color.rgb(17, 34, 69), android.graphics.Color.rgb(8, 18, 38)),
            floatArrayOf(0f, 0.68f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Soft Milky Way glow.
        paint.shader = android.graphics.RadialGradient(w * .25f, h * .38f, w * .72f,
            intArrayOf(0x263B78B8, 0x103B78B8, 0x003B78B8), floatArrayOf(0f, .55f, 1f), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val fovAz = 58.0 / zoom
        val fovAlt = 43.0 / zoom
        val jd = nowJulian()
        val days = jd - 2451545.0
        val gmst = ((18.697374558 + 24.06570982441908 * days) % 24.0 + 24.0) % 24.0
        val lst = (gmst + longitude / 15.0 + 24.0) % 24.0

        fun horizontal(ra: Double, dec: Double): Pair<Double, Double>? {
            val ha = Math.toRadians((lst - ra) * 15.0)
            val de = Math.toRadians(dec)
            val la = Math.toRadians(latitude)
            val altRad = asin((sin(de) * sin(la) + cos(de) * cos(la) * cos(ha)).coerceIn(-1.0, 1.0))
            if (Math.toDegrees(altRad) < -2.0) return null
            val az = (Math.toDegrees(atan2(-sin(ha) * cos(de), sin(de) * cos(la) - cos(de) * sin(la) * cos(ha))) + 360.0) % 360.0
            return az to Math.toDegrees(altRad)
        }
        fun project(ra: Double, dec: Double): android.graphics.PointF? {
            val pos = horizontal(ra, dec) ?: return null
            val deltaAz = ((pos.first - azimuth + 540.0) % 360.0) - 180.0
            val dx = deltaAz * cos(Math.toRadians(altitude))
            val dy = pos.second - altitude
            if (abs(dx) > fovAz || abs(dy) > fovAlt) return null
            return android.graphics.PointF(cx + (dx / fovAz * w * .48).toFloat(), cy - (dy / fovAlt * h * .40).toFloat())
        }

        // Star field: deterministic positions, varied brightness and size.
        for (i in 0 until 360) {
            val x = ((i * 1973L + 9277L) % 10007L).toFloat() / 10007f * w
            val y = ((i * 7919L + 1237L) % 10009L).toFloat() / 10009f * h * .86f
            val radius = if (i % 19 == 0) 2.1f else if (i % 5 == 0) 1.35f else .7f
            paint.color = if (i % 7 == 0) 0xFFD8E5FF.toInt() else 0xFF9DB5D8.toInt()
            paint.alpha = 75 + (i * 31 % 160)
            canvas.drawCircle(x, y, radius, paint)
        }
        paint.alpha = 255

        val stars = listOf(
            Triple("Dubhe", 11.06, 61.75), Triple("Merak", 11.03, 56.38), Triple("Phecda", 11.90, 53.69),
            Triple("Megrez", 12.26, 57.03), Triple("Alioth", 12.90, 55.96), Triple("Mizar", 13.40, 54.93), Triple("Alkaid", 13.79, 49.31),
            Triple("Schedar", .68, 56.54), Triple("Caph", .15, 59.15), Triple("Gamma Cas", .95, 60.72), Triple("Ruchbah", 1.43, 60.24), Triple("Segin", 1.91, 63.67),
            Triple("Betelgeuse", 5.92, 7.41), Triple("Bellatrix", 5.42, 6.35), Triple("Alnitak", 5.68, -1.94), Triple("Alnilam", 5.60, -1.20), Triple("Mintaka", 5.53, -.30), Triple("Saiph", 5.80, -9.67), Triple("Rigel", 5.24, -8.20),
            Triple("Vega", 18.62, 38.78), Triple("Deneb", 20.69, 45.28), Triple("Albireo", 19.51, 27.96), Triple("Altair", 19.85, 8.87),
            Triple("Capella", 5.28, 46.0), Triple("Castor", 7.58, 31.9), Triple("Pollux", 7.76, 28.0), Triple("Procyon", 7.65, 5.2), Triple("Regulus", 10.14, 11.97),
            Triple("Spica", 13.42, -11.16), Triple("Arcturus", 14.26, 19.18), Triple("Antares", 16.49, -26.43), Triple("Fomalhaut", 22.96, -29.62)
        )
        val byName = stars.associate { it.first to it }
        val lines = listOf(
            listOf("Dubhe", "Merak", "Phecda", "Megrez", "Dubhe", "Alioth", "Mizar", "Alkaid"),
            listOf("Caph", "Schedar", "Gamma Cas", "Ruchbah", "Segin", "Caph"),
            listOf("Betelgeuse", "Bellatrix", "Alnitak", "Alnilam", "Mintaka", "Bellatrix", "Rigel", "Saiph", "Alnitak"),
            listOf("Deneb", "Vega", "Altair", "Deneb")
        )
        if (filter == "Tout" || filter == "Étoiles") {
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 2.1f
            paint.color = 0x997DB8F2.toInt()
            lines.forEach { chain ->
                chain.zipWithNext().forEach { (a, b) ->
                    val p1 = byName[a]?.let { project(it.second, it.third) }
                    val p2 = byName[b]?.let { project(it.second, it.third) }
                    if (p1 != null && p2 != null) canvas.drawLine(p1.x, p1.y, p2.x, p2.y, paint)
                }
            }
            paint.style = android.graphics.Paint.Style.FILL
            stars.forEach { star ->
                project(star.second, star.third)?.let { p ->
                    val radius = when (star.first) { "Vega", "Capella", "Arcturus", "Rigel", "Betelgeuse" -> 4.2f; else -> 2.4f }
                    paint.color = if (radius > 4f) 0xFFFFE6B8.toInt() else android.graphics.Color.WHITE
                    canvas.drawCircle(p.x, p.y, radius, paint)
                    paint.textSize = 23f
                    paint.color = 0xFFE0E9FA.toInt()
                    canvas.drawText(star.first, p.x + 8f, p.y - 8f, paint)
                }
            }
            listOf("GRANDE OURSE" to "Dubhe", "CASSIOPÉE" to "Schedar", "ORION" to "Betelgeuse", "CYGNE" to "Deneb").forEach { (label, starName) ->
                val s = byName[starName]!!
                project(s.second, s.third)?.let { p ->
                    paint.textSize = 20f
                    paint.letterSpacing = .12f
                    paint.color = 0xAFC3D7F5.toInt()
                    canvas.drawText(label, p.x + 20f, p.y + 38f, paint)
                    paint.letterSpacing = 0f
                }
            }
        }

        if (filter == "Tout" || filter == "Ciel profond") {
            catalog.filter { it.magnitude < 9.5 }.forEach { obj ->
                project(obj.rightAscensionHours, obj.declinationDegrees)?.let { p ->
                    paint.color = 0xFF8BDCCB.toInt()
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = 1.6f
                    canvas.drawCircle(p.x, p.y, 5f, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.textSize = 19f
                    canvas.drawText(obj.id, p.x + 8f, p.y + 5f, paint)
                }
            }
        }
        if (filter == "Tout" || filter == "Planètes") {
            planets.forEach { planet ->
                project(planet.rightAscensionHours, planet.declinationDegrees)?.let { p ->
                    paint.color = when (planet.name) { "Mars" -> 0xFFFFA06D.toInt(); "Jupiter" -> 0xFFFFE0A6.toInt(); "Vénus" -> 0xFFFFF2D2.toInt(); else -> 0xFFB8D9FF.toInt() }
                    canvas.drawCircle(p.x, p.y, if (planet.magnitude < 0) 8f else 5.5f, paint)
                    paint.textSize = 25f
                    paint.color = android.graphics.Color.WHITE
                    canvas.drawText(planet.name, p.x + 12f, p.y - 10f, paint)
                }
            }
        }

        // Compass rose in the upper-right corner.
        val compassX = w - 72f
        val compassY = 78f
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0x997FA8E8.toInt()
        canvas.drawCircle(compassX, compassY, 49f, paint)
        paint.style = android.graphics.Paint.Style.FILL
        listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "O" to 270.0).forEach { (label, bearing) ->
            val angle = Math.toRadians(bearing - azimuth)
            val x = compassX + sin(angle).toFloat() * 37f
            val y = compassY - cos(angle).toFloat() * 37f
            paint.textSize = 23f
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.color = if (label == "N") 0xFFFFD18A.toInt() else android.graphics.Color.WHITE
            canvas.drawText(label, x, y + 6f, paint)
        }
        paint.textAlign = android.graphics.Paint.Align.LEFT
        paint.color = 0xFFD4E4FF.toInt()
        paint.textSize = 20f
        canvas.drawText(locationLabel.take(30), 18f, 34f, paint)

        // Horizon and dark landscape silhouette.
        val horizon = h * .86f
        val hill = android.graphics.Path().apply {
            moveTo(0f, horizon)
            cubicTo(w * .18f, horizon - 26f, w * .28f, horizon + 16f, w * .48f, horizon - 8f)
            cubicTo(w * .68f, horizon - 30f, w * .82f, horizon + 12f, w, horizon - 12f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        paint.color = 0xFF101A22.toInt()
        canvas.drawPath(hill, paint)
        paint.color = 0xFF080E17.toInt()
        canvas.drawOval(-w * .1f, horizon + 12f, w * 1.1f, h * 1.22f, paint)

        paint.color = 0xBBD8E4FA.toInt()
        paint.textSize = 19f
        canvas.drawText("AZ. ${azimuth.toInt()}°  •  ALT. ${altitude.toInt()}°", 18f, h - 22f, paint)
    }
}

private fun nowJulian(): Double = Instant.now().epochSecond / 86400.0 + 2440587.5
