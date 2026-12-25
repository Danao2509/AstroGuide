package com.astroguide.app.data.model

import android.content.Context
import org.json.JSONObject
import java.util.Locale

object CatalogSeed {
    fun load(context: Context): List<CelestialObject> = runCatching {
        val json = context.assets.open("messier.geojson").bufferedReader().use { it.readText() }
        val features = JSONObject(json).getJSONArray("features")
        buildList {
            for (index in 0 until features.length()) {
                val feature = features.getJSONObject(index)
                val properties = feature.getJSONObject("properties")
                val coordinates = feature.getJSONObject("geometry").getJSONArray("coordinates")
                val id = properties.optString("id", "M?")
                val raDegrees = coordinates.getDouble(0)
                val raHours = ((raDegrees % 360.0 + 360.0) % 360.0) / 15.0
                val dec = coordinates.getDouble(1)
                val magnitude = properties.optDouble("mag", 99.0)
                val rawType = properties.optString("type", "").lowercase(Locale.ROOT)
                val type = when (rawType) {
                    "gc" -> "Amas globulaire"
                    "oc" -> "Amas ouvert"
                    "snr" -> "Reste de supernova"
                    "sfr" -> "Nébuleuse diffuse"
                    "pn" -> "Nébuleuse planétaire"
                    "gal", "sg", "eg", "dsg" -> "Galaxie"
                    "ast" -> "Astérisme"
                    else -> "Autre objet"
                }
                val alternateName = properties.optString("alt", "").takeUnless { it == "null" }.orEmpty()
                val designation = properties.optString("desig", "").takeUnless { it == "null" }.orEmpty()
                val dimensions = properties.optString("dim", "").takeUnless { it == "null" }.orEmpty()
                val displayName = if (alternateName.isNotBlank()) alternateName else id
                val details = listOf(designation, dimensions.takeIf { it.isNotBlank() }?.let { "$it′" })
                    .filterNotNull().joinToString(" • ")
                add(CelestialObject(id, displayName, type, raHours, dec, magnitude, details))
            }
        }
    }.getOrElse { emptyList() }
}