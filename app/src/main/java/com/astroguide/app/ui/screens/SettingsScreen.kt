package com.astroguide.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import com.astroguide.app.data.remote.MeteoFranceTokenStore
private val Context.settingsStore by preferencesDataStore(name="astroguide_settings")
private val THEME_KEY=stringPreferencesKey("theme")
@Composable fun SettingsScreen(onThemeChanged:(String)->Unit) {
 val context=LocalContext.current; val scope=rememberCoroutineScope()
 var selected by remember { mutableStateOf("blue") }
 var mfToken by remember { mutableStateOf("") }
 var showToken by remember { mutableStateOf(true) }
 var mfStatus by remember { mutableStateOf("Clé non testée") }
 var testingMf by remember { mutableStateOf(false) }
 var notificationsAllowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)) }
 val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  notificationsAllowed = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
 }
 LaunchedEffect(Unit) { selected=context.settingsStore.data.first()[THEME_KEY] ?: "blue"; onThemeChanged(selected); mfToken=MeteoFranceTokenStore.read(context).orEmpty(); if(mfToken.isNotBlank()) mfStatus="Jeton chargé : ${mfToken.length} caractères." }
 val choices=listOf("blue" to "Bleu nuit","violet" to "Violet spatial","green" to "Vert profond","red" to "Rouge nuit")
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
  Text("Paramètres",style=MaterialTheme.typography.headlineMedium)
  Text("Personnalise l'apparence d'AstroGuide.")
  Text("THÈME DE L'APPLICATION",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.secondary)
  choices.forEach { pair ->
   Card(onClick={ selected=pair.first; onThemeChanged(pair.first); scope.launch { context.settingsStore.edit { it[THEME_KEY]=pair.first } } },colors=CardDefaults.cardColors(containerColor=if(selected==pair.first) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
    Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween) { Text(pair.second); RadioButton(selected==pair.first,onClick={ selected=pair.first; onThemeChanged(pair.first); scope.launch { context.settingsStore.edit { it[THEME_KEY]=pair.first } } }) }
   }
  }
  Divider()
  Text("MÉTÉO-FRANCE AROME PI",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.secondary)
  Text("Enregistre ici le jeton API Météo-France. Il sera chiffré localement sur cet appareil et ne sera pas envoyé dans le dépôt GitHub.",style=MaterialTheme.typography.bodySmall)
  OutlinedTextField(
   value=mfToken,
   onValueChange={mfToken=it;mfStatus="Modifications non enregistrées"},
   modifier=Modifier.fillMaxWidth(),
   label={Text("Jeton API Météo-France")},
   placeholder={Text("Colle ici ton jeton API")},
   singleLine=true,
   visualTransformation=if(showToken) VisualTransformation.None else PasswordVisualTransformation(),
   trailingIcon={IconButton(onClick={showToken=!showToken}){Icon(if(showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,contentDescription=if(showToken)"Masquer le jeton" else "Afficher le jeton")}}
  )
  Text("Caractères saisis : ${mfToken.length} · Aucun plafond de longueur n’est défini dans AstroGuide. Le champ défile horizontalement pour les jetons longs.",style=MaterialTheme.typography.bodySmall)
  Button(
   onClick={
    val value=mfToken.trim()
    if(value.isBlank()){mfStatus="Aucun jeton saisi : rien à enregistrer."}
    else {MeteoFranceTokenStore.save(context,value);mfToken=value;mfStatus="Jeton enregistré : ${value.length} caractères. Il reste à vérifier sa validité."}
   },
   enabled=mfToken.isNotBlank(),
   modifier=Modifier.fillMaxWidth()
  ){Text("Enregistrer le jeton")}
  OutlinedButton(
   onClick={
    scope.launch{
     testingMf=true
     val value=mfToken.trim()
     if(value.isNotBlank()) MeteoFranceTokenStore.save(context,value)
     mfStatus="Vérification de la clé API auprès de Météo-France…"
     val token=value.ifBlank { MeteoFranceTokenStore.read(context).orEmpty() }
     mfStatus=withContext(Dispatchers.IO){
      if(token.isBlank()) "Aucun jeton enregistré. Colle ton jeton puis appuie sur Enregistrer."
      else try{
       val encodedKey=java.net.URLEncoder.encode(token,"UTF-8")
       val url=URL("https://public-api.meteofrance.fr/public/aromepi/1.0/wms/MF-NWP-HIGHRES-AROMEPI-001-FRANCE-WMS/GetCapabilities?service=WMS&version=1.3.0&language=fre&apikey=$encodedKey")
       val conn=(url.openConnection() as HttpURLConnection).apply{
        requestMethod="GET";connectTimeout=15000;readTimeout=15000
        setRequestProperty("Accept","application/xml")
       }
       val code=conn.responseCode
       val detail=if(code in 200..299) "Le serveur a accepté le jeton (HTTP $code)." else "Le serveur répond HTTP $code. Vérifie le jeton, les droits et l'adresse du service."
       conn.disconnect()
       detail
      }catch(ex:Exception){"Test impossible : ${ex.javaClass.simpleName}. Vérifie la connexion internet."}
     }
     testingMf=false
    }
   },
   enabled=!testingMf,
   modifier=Modifier.fillMaxWidth()
  ){Text(if(testingMf)"Vérification en cours…" else "Vérifier la validité du jeton")}
  Text(mfStatus,style=MaterialTheme.typography.bodyMedium,color=if(mfStatus.contains("accepté")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
  Divider()
  Text("NOTIFICATIONS ET RAPPELS",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.secondary)
  Text(if(notificationsAllowed) "Les notifications AstroGuide sont autorisées." else "Les notifications AstroGuide ne sont pas encore autorisées.")
  Button(onClick={
   if(Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
   } else {
    val intent=Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName) }
    context.startActivity(intent)
   }
  },modifier=Modifier.fillMaxWidth()) {
   Text(if(notificationsAllowed) "Gérer les notifications" else "Autoriser les notifications / push")
  }
  Text("Autorise cette option pour recevoir les rappels de préparation de tes soirées d'observation.",style=MaterialTheme.typography.bodySmall)
  Text("Le thème est enregistré automatiquement.",style=MaterialTheme.typography.bodySmall)
  Text("Le mode rouge est adapté à l'observation nocturne.",style=MaterialTheme.typography.bodySmall)
 }
}