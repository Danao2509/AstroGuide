package com.astroguide.app.data.model

import android.content.Context
import java.util.Locale

object CatalogSeed {
    fun load(context: Context): List<CelestialObject> {
        return runCatching {
            context.assets.open("messier_objects.csv").bufferedReader().useLines { lines ->
                lines.drop(1).mapNotNull { line ->
                    val columns = parseCsvLine(line)
                    if (columns.size < 12) return@mapNotNull null
                    val id = columns[0].trim()
                    val magnitude = columns[8].trim().replace(",", ".").toDoubleOrNull() ?: return@mapNotNull null
                    val ra = parseRightAscension(columns[10]) ?: return@mapNotNull null
                    val dec = parseDeclination(columns[11]) ?: return@mapNotNull null
                    val commonName = columns[2].trim().removeSurrounding("'").removeSurrounding("\"")
                    val ngc = columns[1].trim()
                    val constellation = columns[7].trim()
                    val rawType = columns[5].lowercase(Locale.ROOT)
                    val type = when {
                        "globular" in rawType -> "Amas globulaire"
                        "open cluster" in rawType -> "Amas ouvert"
                        "galaxy" in rawType -> "Galaxie"
                        "nebula" in rawType || "region nebula" in rawType -> "Nébuleuse"
                        "asterism" in rawType -> "Astérisme"
                        "double" in rawType -> "Étoile double"
                        "star cloud" in rawType -> "Nuage stellaire"
                        else -> "Autre objet"
                    }
                    val displayName = if (commonName.isNotBlank()) commonName else id
                    val details = listOf(ngc.takeIf { it.isNotBlank() }, constellation.takeIf { it.isNotBlank() }, columns[5])
                        .filterNotNull().joinToString(" • ")
                    CelestialObject(id, displayName, type, ra, dec, magnitude, details)
                }.toList()
            }
        }.getOrElse { emptyList() }
    }

    private fun parseCsvLine(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    current.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    fields += current.toString()
                    current.setLength(0)
                }
                else -> current.append(char)
            }
            index++
        }
        fields += current.toString()
        return fields
    }

    private fun parseRightAscension(value: String): Double? {
        val normalized = value.lowercase(Locale.ROOT).replace("h", " ").replace("m", " ").replace("s", " ").trim()
        val parts = normalized.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
        if (parts.isEmpty()) return null
        return parts[0] + (parts.getOrNull(1) ?: 0.0) / 60.0 + (parts.getOrNull(2) ?: 0.0) / 3600.0
    }

    private fun parseDeclination(value: String): Double? {
        val normalized = value.replace("−", "-")
            .replace("°", " ").replace("′", " ").replace("″", " ")
            .replace("'", " ").replace("\"", " ").trim()
        val parts = normalized.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
        if (parts.isEmpty()) return null
        val sign = if (parts[0] < 0.0) -1.0 else 1.0
        return sign * (kotlin.math.abs(parts[0]) + (parts.getOrNull(1) ?: 0.0) / 60.0 + (parts.getOrNull(2) ?: 0.0) / 3600.0)
    }
}