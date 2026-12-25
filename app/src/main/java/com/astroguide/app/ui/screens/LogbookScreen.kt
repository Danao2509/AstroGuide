package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.local.AstroDatabase
import com.astroguide.app.data.local.ObservationEntity
import kotlinx.coroutines.launch
import java.time.LocalDateTime
@Composable fun LogbookScreen() {
 val context = LocalContext.current
 val dao = remember { AstroDatabase.get(context).astroDao() }
 val observations by dao.observeObservations().collectAsState(initial = emptyList())
 val scope = rememberCoroutineScope()
 var name by remember { mutableStateOf("") }
 var comment by remember { mutableStateOf("") }
 Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  Text("Carnet d'observation", style = MaterialTheme.typography.headlineMedium)
  OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Objet observé") }, singleLine = true)
  OutlinedTextField(comment, { comment = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Notes") })
  Button(onClick = { if (name.isNotBlank()) { scope.launch {
   dao.insertObservation(ObservationEntity(objectName = name.trim(), observedAt = LocalDateTime.now().toString(), location = "À renseigner", telescope = "À renseigner", eyepiece = "À renseigner", magnification = "À renseigner", rating = 0, comments = comment.trim()))
   name = ""; comment = ""
  } } }, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer l'observation") }
  Text("Observations enregistrées : ${observations.size}")
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(observations) { item -> Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
   Text(item.objectName, style = MaterialTheme.typography.titleMedium); Text(item.observedAt, color = MaterialTheme.colorScheme.onSurfaceVariant); if (item.comments.isNotBlank()) Text(item.comments)
  } } } }
 }
}