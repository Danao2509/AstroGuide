package com.astroguide.app.domain

import java.time.Instant
import kotlin.math.*

/**
 * Low-precision planetary positions from secular J2000 orbital elements.
 * Intended for visual planning, not telescope pointing or precision astrometry.
 */
data class PlanetPosition(
    val name: String,
    val rightAscensionHours: Double,
    val declinationDegrees: Double,
    val magnitude: Double,
    val altitudeDegrees: Double
)

object PlanetCalculator {
    private data class Elements(
        val name: String,
        val a: Double, val adot: Double,
        val e: Double, val edot: Double,
        val inclination: Double, val idot: Double,
        val meanLongitude: Double, val ldot: Double,
        val longitudePerihelion: Double, val pdot: Double,
        val ascendingNode: Double, val ndot: Double,
        val magnitude: Double
    )

    private val planets = listOf(
        Elements("Mercure", .38709927, .00000037, .20563593, .00001906, 7.00497902, -.00594749, 252.25032350, 149472.67411175, 77.45779628, .16047689, 48.33076593, -.12534081, -0.4),
        Elements("Vénus", .72333566, .00000390, .00677672, -.00004107, 3.39467605, -.00078890, 181.97909950, 58517.81538729, 131.60246718, .00268329, 76.67984255, -.27769418, -4.0),
        Elements("Terre", 1.00000261, .00000562, .01671123, -.00004392, -.00001531, -.01294668, 100.46457166, 35999.37244981, 102.93768193, .32327364, 0.0, 0.0, -3.9),
        Elements("Mars", 1.52371034, .00001847, .09339410, .00007882, 1.84969142, -.00813131, -4.55343205, 19140.30268499, -23.94362959, .44441088, 49.55953891, -.29257343, 1.0),
        Elements("Jupiter", 5.20288700, -.00011607, .04838624, -.00013253, 1.30439695, -.00183714, 34.39644051, 3034.74612775, 14.72847983, .21252668, 100.47390909, .20469106, -2.0),
        Elements("Saturne", 9.53667594, -.00125060, .05386179, -.00050991, 2.48599187, .00193609, 49.95424423, 1222.49362201, 92.59887831, -.41897216, 113.66242448, -.28867794, .7),
        Elements("Uranus", 19.18916464, -.00196176, .04725744, -.00004397, .77263783, -.00242939, 313.23810451, 428.48202785, 170.95427630, .40805281, 74.01692503, .04240589, 5.7),
        Elements("Neptune", 30.06992276, .00026291, .00859048, .00005105, 1.77004347, .00035372, -55.12002969, 218.45945325, 44.96476227, -.32241464, 131.78422574, -.00508664, 7.8)
    )

    private data class Vec3(val x: Double, val y: Double, val z: Double) {
        operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    }

    private fun heliocentric(e: Elements, centuries: Double): Vec3 {
        val a = e.a + e.adot * centuries
        val eccentricity = e.e + e.edot * centuries
        val inclination = Math.toRadians(e.inclination + e.idot * centuries)
        val meanLongitude = Math.toRadians(e.meanLongitude + e.ldot * centuries)
        val perihelion = Math.toRadians(e.longitudePerihelion + e.pdot * centuries)
        val node = Math.toRadians(e.ascendingNode + e.ndot * centuries)
        val meanAnomaly = ((meanLongitude - perihelion) % (2.0 * Math.PI) + 2.0 * Math.PI) % (2.0 * Math.PI)
        var eccentricAnomaly = meanAnomaly
        repeat(8) {
            eccentricAnomaly -= (eccentricAnomaly - eccentricity * sin(eccentricAnomaly) - meanAnomaly) /
                (1.0 - eccentricity * cos(eccentricAnomaly))
        }
        val xOrb = a * (cos(eccentricAnomaly) - eccentricity)
        val yOrb = a * sqrt(1.0 - eccentricity * eccentricity) * sin(eccentricAnomaly)
        val argument = perihelion - node
        val x = (cos(node) * cos(argument) - sin(node) * sin(argument) * cos(inclination)) * xOrb +
            (-cos(node) * sin(argument) - sin(node) * cos(argument) * cos(inclination)) * yOrb
        val y = (sin(node) * cos(argument) + cos(node) * sin(argument) * cos(inclination)) * xOrb +
            (-sin(node) * sin(argument) + cos(node) * cos(argument) * cos(inclination)) * yOrb
        val z = sin(argument) * sin(inclination) * xOrb + cos(argument) * sin(inclination) * yOrb
        return Vec3(x, y, z)
    }

    fun positions(
        instant: Instant,
        latitudeDegrees: Double,
        longitudeDegrees: Double
    ): List<PlanetPosition> {
        val jd = instant.epochSecond / 86400.0 + instant.nano / 86_400_000_000_000.0 + 2440587.5
        val t = (jd - 2451545.0) / 36525.0
        val earth = heliocentric(planets.first { it.name == "Terre" }, t)
        val obliquity = Math.toRadians(23.439291 - .0130042 * t)
        val result = mutableListOf<PlanetPosition>()
        for (planet in planets.filter { it.name != "Terre" }) {
            val geo = heliocentric(planet, t) - earth
            val xe = geo.x
            val ye = geo.y * cos(obliquity) - geo.z * sin(obliquity)
            val ze = geo.y * sin(obliquity) + geo.z * cos(obliquity)
            val ra = (Math.toDegrees(atan2(ye, xe)) + 360.0) % 360.0 / 15.0
            val dec = Math.toDegrees(atan2(ze, sqrt(xe * xe + ye * ye)))
            val altitude = AstroCalculator.altitudeDegrees(ra, dec, latitudeDegrees, longitudeDegrees, instant)
            result += PlanetPosition(planet.name, ra, dec, planet.magnitude, altitude)
        }
        return result.sortedByDescending { it.altitudeDegrees }
    }
}