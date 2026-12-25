package com.astroguide.app.domain
import com.astroguide.app.data.model.CelestialObject
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
object AstroCalculator {
 fun altitudeDegrees(raHours: Double, decDegrees: Double, latitudeDegrees: Double, longitudeDegrees: Double, instant: Instant = Instant.now()): Double {
  val jd = instant.epochSecond / 86400.0 + 2440587.5
  val d = jd - 2451545.0
  val gmst = (18.697374558 + 24.06570982441908 * d) % 24.0
  val lst = (gmst + longitudeDegrees / 15.0 + 24.0) % 24.0
  val ha = Math.toRadians((lst - raHours) * 15.0)
  val dec = Math.toRadians(decDegrees)
  val lat = Math.toRadians(latitudeDegrees)
  val sinAlt = sin(dec) * sin(lat) + cos(dec) * cos(lat) * cos(ha)
  return Math.toDegrees(asin(sinAlt.coerceIn(-1.0, 1.0)))
 }
 fun visibleObjects(objects: List<CelestialObject>, latitude: Double, longitude: Double, instant: Instant = Instant.now()): List<Pair<CelestialObject, Double>> =
  objects.map { it to altitudeDegrees(it.rightAscensionHours, it.declinationDegrees, latitude, longitude, instant) }.filter { it.second > 0.0 }.sortedByDescending { it.second }
}