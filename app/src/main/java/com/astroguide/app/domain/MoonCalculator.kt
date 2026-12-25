package com.astroguide.app.domain

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor

data class MoonInfo(
    val ageDays: Double,
    val illuminationPercent: Int,
    val phaseName: String,
    val nextNewMoon: Instant,
    val nextFullMoon: Instant
)

object MoonCalculator {
    private const val SYNODIC_MONTH = 29.530588853
    private val KNOWN_NEW_MOON = Instant.parse("2000-01-06T18:14:00Z")

    fun calculate(instant: Instant): MoonInfo {
        val days = (instant.toEpochMilli() - KNOWN_NEW_MOON.toEpochMilli()) / 86_400_000.0
        val age = ((days % SYNODIC_MONTH) + SYNODIC_MONTH) % SYNODIC_MONTH
        val phase = age / SYNODIC_MONTH
        val illumination = ((1.0 - cos(2.0 * PI * phase)) / 2.0 * 100.0).toInt().coerceIn(0, 100)
        val name = when {
            age < 1.0 -> "Nouvelle Lune"
            age < 6.0 -> "Premier croissant"
            age < 8.0 -> "Premier quartier"
            age < 13.0 -> "Lune gibbeuse croissante"
            age < 16.0 -> "Pleine Lune"
            age < 21.0 -> "Lune gibbeuse décroissante"
            age < 23.0 -> "Dernier quartier"
            age < 28.0 -> "Dernier croissant"
            else -> "Nouvelle Lune"
        }
        val nextNew = KNOWN_NEW_MOON.plusMillis(((floor(days / SYNODIC_MONTH) + 1.0) * SYNODIC_MONTH * 86_400_000.0).toLong())
        val fullOffset = if (age < SYNODIC_MONTH / 2.0) SYNODIC_MONTH / 2.0 - age else SYNODIC_MONTH * 1.5 - age
        val nextFull = instant.plusMillis((fullOffset * 86_400_000.0).toLong())
        return MoonInfo(age, illumination, name, nextNew, nextFull)
    }
}