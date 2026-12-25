package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
import com.astroguide.app.domain.AstroCalculator
import androidx.compose.runtime.Composable
@Composable fun TonightSkyScreen() {
 val visible = AstroCalculator.visibleObjects(CatalogSeed.objects, 48.99, 2.10)
 Column(Modifier.fillMaxSize().padding(16.dp)) {
  Text("Ciel de ce soir", style = MaterialTheme.typography.headlineMedium)
  Text("Objets au-dessus de l'horizon • position de référence : région parisienne", color = MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.height(12.dp))
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
   items(visible) { (obj, altitude) -> Card { Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Column(Modifier.weight(1f)) { Text(obj.name, style = MaterialTheme.typography.titleMedium); Text("${obj.id} • ${obj.type}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    Text("${altitude.toInt()}°")
   } } }
  }
 }
}