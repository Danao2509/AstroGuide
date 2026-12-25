package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
@Composable fun CatalogScreen() {
 var query by remember { mutableStateOf("") }
 val filtered = CatalogSeed.objects.filter { it.name.contains(query, true) || it.type.contains(query, true) || it.id.contains(query, true) }
 Column(Modifier.fillMaxSize().padding(16.dp)) {
  Text("Catalogue", style = MaterialTheme.typography.headlineMedium)
  OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Rechercher un objet") }, singleLine = true)
  Spacer(Modifier.height(10.dp))
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(filtered) { obj -> Card { Column(Modifier.fillMaxWidth().padding(14.dp)) {
   Text(obj.name, style = MaterialTheme.typography.titleMedium)
   Text("${obj.id} • ${obj.type} • magnitude ${obj.magnitude}", color = MaterialTheme.colorScheme.secondary)
   Text(obj.description)
  } } } }
 }
}