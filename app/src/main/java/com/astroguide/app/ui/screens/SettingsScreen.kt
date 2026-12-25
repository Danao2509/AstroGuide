package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import android.content.Context
private val Context.settingsStore by preferencesDataStore(name="astroguide_settings")
private val THEME_KEY=stringPreferencesKey("theme")
@Composable fun SettingsScreen(onThemeChanged:(String)->Unit) {
 val context=LocalContext.current; val scope=rememberCoroutineScope()
 var selected by remember { mutableStateOf("blue") }
 LaunchedEffect(Unit) { selected=context.settingsStore.data.first()[THEME_KEY] ?: "blue"; onThemeChanged(selected) }
 val choices=listOf("blue" to "Bleu nuit","violet" to "Violet spatial","green" to "Vert profond","red" to "Rouge nuit")
 Column(Modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
  Text("Paramètres",style=MaterialTheme.typography.headlineMedium)
  Text("Personnalise l'apparence d'AstroGuide.")
  Text("THÈME DE L'APPLICATION",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.secondary)
  choices.forEach { pair ->
   Card(onClick={ selected=pair.first; onThemeChanged(pair.first); scope.launch { context.settingsStore.edit { it[THEME_KEY]=pair.first } } },colors=CardDefaults.cardColors(containerColor=if(selected==pair.first) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
    Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween) { Text(pair.second); RadioButton(selected==pair.first,onClick={ selected=pair.first; onThemeChanged(pair.first); scope.launch { context.settingsStore.edit { it[THEME_KEY]=pair.first } } }) }
   }
  }
  Text("Le thème est enregistré automatiquement.",style=MaterialTheme.typography.bodySmall)
  Text("Le mode rouge est adapté à l'observation nocturne.",style=MaterialTheme.typography.bodySmall)
 }
}