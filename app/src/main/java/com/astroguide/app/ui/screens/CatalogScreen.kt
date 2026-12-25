package com.astroguide.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
import androidx.compose.ui.platform.LocalContext

@Composable
fun CatalogScreen() {
    val context = LocalContext.current
    val objects = remember { CatalogSeed.load(context) }
    var query by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("Tout") }
    val types = listOf("Tout") + objects.map { it.type }.distinct().sorted()
    val filtered = objects.filter {
        (selectedType == "Tout" || it.type == selectedType) &&
            (it.name.contains(query, true) || it.type.contains(query, true) ||
                it.id.contains(query, true) || it.description.contains(query, true))
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Catalogue astronomique", style = MaterialTheme.typography.headlineMedium)
        Text(objects.size.toString() + " objets du catalogue Messier", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Rechercher un objet") },
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.take(3).forEach { type ->
                FilterChip(selected = selectedType == type, onClick = { selectedType = type }, label = { Text(type) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.drop(3).forEach { type ->
                FilterChip(selected = selectedType == type, onClick = { selectedType = type }, label = { Text(type) })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Text("Aucun objet ne correspond à cette recherche.")
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp)) {
                items(filtered) { obj ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(obj.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                obj.id + " • " + obj.type + " • magnitude " + obj.magnitude,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(obj.description)
                            Text(
                                String.format(java.util.Locale.FRENCH, "AD %.3fh • Déc. %.2f°", obj.rightAscensionHours, obj.declinationDegrees),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}