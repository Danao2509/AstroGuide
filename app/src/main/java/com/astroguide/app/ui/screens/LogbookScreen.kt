package com.astroguide.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.local.AstroDatabase
import com.astroguide.app.data.local.ObservationEntity
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LogbookScreen() {
    val context = LocalContext.current
    val dao = remember { AstroDatabase.get(context).astroDao() }
    val observations by dao.observeObservations().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var telescope by remember { mutableStateOf("") }
    var eyepiece by remember { mutableStateOf("") }
    var magnification by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var rating by remember { mutableFloatStateOf(3f) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Carnet d'observation", style = MaterialTheme.typography.headlineMedium)
        Text("Enregistre tes soirées et retrouve tes observations hors-ligne.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Objet observé *") }, singleLine = true)
        OutlinedTextField(location, { location = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Lieu d'observation") }, singleLine = true)
        OutlinedTextField(telescope, { telescope = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Télescope / instrument") }, singleLine = true)
        OutlinedTextField(eyepiece, { eyepiece = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Oculaire") }, singleLine = true)
        OutlinedTextField(magnification, { magnification = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Grossissement") }, singleLine = true)
        Text("Appréciation : " + rating.roundToInt() + "/5")
        Slider(value = rating, onValueChange = { rating = it }, valueRange = 1f..5f, steps = 3)
        OutlinedTextField(comment, { comment = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Notes et conditions") }, minLines = 3)
        Button(
            onClick = {
                if (name.isBlank()) {
                    message = "Indique au moins le nom de l'objet observé."
                } else {
                    scope.launch {
                        dao.insertObservation(
                            ObservationEntity(
                                objectName = name.trim(),
                                observedAt = LocalDateTime.now().toString(),
                                location = location.trim(),
                                telescope = telescope.trim(),
                                eyepiece = eyepiece.trim(),
                                magnification = magnification.trim(),
                                rating = rating.roundToInt(),
                                comments = comment.trim()
                            )
                        )
                        name = ""
                        location = ""
                        telescope = ""
                        eyepiece = ""
                        magnification = ""
                        comment = ""
                        rating = 3f
                        message = "Observation enregistrée."
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Enregistrer l'observation") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

        HorizontalDivider()
        Text("Historique (" + observations.size + ")", style = MaterialTheme.typography.titleLarge)
        if (observations.isEmpty()) {
            Text("Ton carnet est encore vide.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            observations.forEach { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.objectName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            runCatching {
                                LocalDateTime.parse(item.observedAt).format(DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm", Locale.FRENCH))
                            }.getOrDefault(item.observedAt),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.location.isNotBlank()) Text("Lieu : " + item.location)
                        if (item.telescope.isNotBlank()) Text("Instrument : " + item.telescope)
                        if (item.eyepiece.isNotBlank()) Text("Oculaire : " + item.eyepiece)
                        if (item.magnification.isNotBlank()) Text("Grossissement : " + item.magnification)
                        Text("Note : " + item.rating + "/5")
                        if (item.comments.isNotBlank()) Text(item.comments)
                    }
                }
            }
        }
    }
}