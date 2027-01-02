package com.astroguide.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.time.Instant
import java.time.LocalDateTime
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import com.astroguide.app.data.remote.MeteoFranceTokenStore
import com.astroguide.app.data.remote.MeteoFranceWmsClient
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

private interface WeatherCompareApi {
 @GET("v1/forecast") suspend fun forecast(@Query("latitude") lat:Double,@Query("longitude") lon:Double,@Query("hourly") hourly:String="cloud_cover,relative_humidity_2m,wind_speed_10m,precipitation_probability",@Query("forecast_days") days:Int=1,@Query("timezone") timezone:String="auto"):JsonObject
 @GET("v1/forecast") suspend fun arome(@Query("latitude") lat:Double,@Query("longitude") lon:Double,@Query("hourly") hourly:String="cloud_cover,relative_humidity_2m,wind_speed_10m,precipitation_probability",@Query("models") model:String="meteofrance_arome_france_hd",@Query("forecast_days") days:Int=1,@Query("timezone") timezone:String="auto"):JsonObject
 companion object { fun create()=Retrofit.Builder().baseUrl("https://api.open-meteo.com/").addConverterFactory(GsonConverterFactory.create()).build().create(WeatherCompareApi::class.java) }
}
private interface MetNorwayApi {
 @GET("weatherapi/locationforecast/2.0/compact") suspend fun forecast(@Query("lat") lat:Double,@Query("lon") lon:Double,@Header("User-Agent") agent:String="AstroGuide/1.0 Android astronomy app"):JsonObject
 companion object { fun create()=Retrofit.Builder().baseUrl("https://api.met.no/").addConverterFactory(GsonConverterFactory.create()).build().create(MetNorwayApi::class.java) }
}
private data class WeatherRow(val name:String,val cloud:Int?,val humidity:Int?,val wind:Double?,val rain:Int?,val forecastTime:String="")
private fun JsonObject.valAt(key:String)=runCatching{get(key)?.takeIf{!it.isJsonNull}?.asDouble}.getOrNull()
private fun openRow(json:JsonObject,name:String):WeatherRow {
 val h=runCatching{json.getAsJsonObject("hourly")}.getOrNull()
 val times=runCatching{h?.getAsJsonArray("time")}.getOrNull()
 val now=LocalDateTime.now()
 val index=times?.mapIndexedNotNull{idx,value->
  runCatching{idx to Duration.between(now,LocalDateTime.parse(value.asString)).abs().seconds}.getOrNull()
 }?.minByOrNull{it.second}?.first ?: 0
 fun v(k:String)=runCatching{h?.getAsJsonArray(k)?.get(index)?.takeUnless{it.isJsonNull}?.asDouble}.getOrNull()
 val time=runCatching{times?.get(index)?.asString?.substringAfter('T')}.getOrNull().orEmpty()
 return WeatherRow(name,v("cloud_cover")?.roundToInt(),v("relative_humidity_2m")?.roundToInt(),v("wind_speed_10m"),v("precipitation_probability")?.roundToInt(),time)
}
private fun metRow(json:JsonObject):WeatherRow {
 val series=runCatching{json.getAsJsonObject("properties").getAsJsonArray("timeseries")}.getOrNull()
 val now=Instant.now()
 val selected=series?.mapNotNull{item->runCatching{
  val row=item.asJsonObject
  row to kotlin.math.abs(Duration.between(now,Instant.parse(row.get("time").asString)).seconds)
 }.getOrNull()}?.minByOrNull{it.second}?.first
 val d=runCatching{selected?.getAsJsonObject("data")?.getAsJsonObject("instant")?.getAsJsonObject("details")}.getOrNull()
 val rain=runCatching{selected?.getAsJsonObject("data")?.getAsJsonObject("next_1_hours")?.getAsJsonObject("details")}.getOrNull()
 val time=runCatching{Instant.parse(selected?.get("time")?.asString ?: "").atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))}.getOrNull().orEmpty()
 return WeatherRow("MET Norway",d?.get("cloud_area_fraction")?.asDouble?.roundToInt(),d?.get("relative_humidity")?.asDouble?.roundToInt(),d?.get("wind_speed")?.asDouble,rain?.get("probability_of_precipitation")?.asDouble?.roundToInt(),time)
}

@Composable fun WeatherComparisonScreen(onOpenSatellite:()->Unit = {}) {
 val ctx=androidx.compose.ui.platform.LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("astroguide_location",android.content.Context.MODE_PRIVATE)}
 val lat=remember{prefs.getFloat("latitude",48.99f).toDouble()}
 val lon=remember{prefs.getFloat("longitude",2.10f).toDouble()}
 val place=remember{prefs.getString("label","Position enregistrée")?:"Position enregistrée"}
 val scope=rememberCoroutineScope()
 var rows by remember{mutableStateOf<List<WeatherRow>>(emptyList())}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf<String?>(null)}
 var stamp by remember{mutableStateOf("")}
 fun refresh(){ scope.launch {
  busy=true; error=null
  try {
   val api=WeatherCompareApi.create(); val met=MetNorwayApi.create()
   rows=withContext(Dispatchers.IO){
    listOf(
     async{runCatching{openRow(api.forecast(lat,lon),"Open-Meteo")}.getOrNull()},
     async{runCatching{openRow(api.arome(lat,lon),"Météo-France AROME")}.getOrNull()},
     async{runCatching{val j=met.forecast(lat,lon);metRow(j)}.getOrNull()}
    ).awaitAll().filterNotNull()
   }
   stamp=DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.now())
   if(rows.isEmpty())error="Aucune source météo n'a répondu."
  }catch(e:Exception){error="Chargement impossible : vérifie la connexion et réessaie."}
  finally{busy=false}
 }}
 LaunchedEffect(Unit){refresh()}
 LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{
   Text("Comparateur météo",style=MaterialTheme.typography.headlineMedium)
   Text(place.removePrefix("Lieu : ")+" • "+String.format("%.3f, %.3f",lat,lon),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
   Text("Prévisions pour la même position et l’heure la plus proche de maintenant.",style=MaterialTheme.typography.bodyMedium)
   Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Actualisation…" else "↻ Actualiser les sources")}
   if(stamp.isNotBlank())Text("Mis à jour à "+stamp,style=MaterialTheme.typography.labelSmall)
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
  }
  items(rows.size){i->val r=rows[i];Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){
   Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(r.name,style=MaterialTheme.typography.titleMedium)
    Text("Échéance comparée : "+(r.forecastTime.ifBlank{"heure la plus proche"}),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
     MetricSmall("Nuages",r.cloud?.let{"$it %"}?:"—")
     MetricSmall("Humidité",r.humidity?.let{"$it %"}?:"—")
     MetricSmall("Vent",r.wind?.let{it.roundToInt().toString()+" km/h"}?:"—")
     MetricSmall("Pluie",r.rain?.let{"$it %"}?:"—")
    }
   }
  }}
  item{
   Text("Carte nuageuse animée",style=MaterialTheme.typography.titleLarge)
   Text("Prévision AROME PI officielle de Météo-France, centrée sur ta position. Fais glisser la chronologie ou lance l’animation.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
   MeteoFranceCloudAnimation(lat,lon,place,Modifier.fillMaxWidth().height(390.dp))
  }
  item{
   Text("À savoir",style=MaterialTheme.typography.titleMedium)
   Text("AROME est demandé via Open-Meteo avec le modèle Météo-France. MET Norway est interrogé directement. Les horaires et méthodes de calcul peuvent différer. L’image satellite est une observation, pas une prévision.",style=MaterialTheme.typography.bodySmall)
  }
 }
}
@Composable private fun MetricSmall(label:String,value:String){Column(horizontalAlignment=Alignment.CenterHorizontally){Text(label,style=MaterialTheme.typography.labelSmall);Text(value,style=MaterialTheme.typography.titleSmall)}}


@Composable private fun MeteoFranceCloudAnimation(lat:Double,lon:Double,place:String,modifier:Modifier=Modifier){
 val context=LocalContext.current
 val scope=rememberCoroutineScope()
 val token=remember{MeteoFranceTokenStore.read(context).orEmpty()}
 var layer by remember{mutableStateOf<String?>(null)}
 var reference by remember{mutableStateOf<String?>(null)}
 var times by remember{mutableStateOf<List<String>>(emptyList())}
 var index by remember{mutableIntStateOf(0)}
 var bitmap by remember{mutableStateOf<android.graphics.Bitmap?>(null)}
 var loading by remember{mutableStateOf(false)}
 var playing by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf<String?>(null)}
 var scale by remember{mutableFloatStateOf(1f)}
 var panX by remember{mutableFloatStateOf(0f)}
 var panY by remember{mutableFloatStateOf(0f)}
 val transform=rememberTransformableState{zoom,pan,_->
  scale=(scale*zoom).coerceIn(1f,6f);panX+=pan.x;panY+=pan.y
 }
 LaunchedEffect(token){
  if(token.isBlank()){error="Ajoute d’abord ton jeton API dans Réglages > Météo-France.";return@LaunchedEffect}
  loading=true;error=null
  try{
   val catalog=withContext(Dispatchers.IO){MeteoFranceWmsClient.catalog(token)}
   layer=catalog.first;reference=catalog.second;times=catalog.third
   if(times.isEmpty())error="Aucune échéance de prévision n’a été publiée dans GetCapabilities."
  }catch(e:Exception){error="Impossible de lire les couches AROME PI : ${e.message ?: "erreur réseau"}"}
  finally{loading=false}
 }
 LaunchedEffect(layer,reference,index,times){
  val selectedLayer=layer;val selectedRef=reference
  if(selectedLayer!=null&&selectedRef!=null&&times.getOrNull(index)!=null){
   loading=true;error=null
   try{
    val bytes=withContext(Dispatchers.IO){MeteoFranceWmsClient.map(token,selectedLayer,selectedRef,times[index],lat,lon)}
    val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: throw IllegalStateException("Météo-France n’a pas renvoyé une image PNG exploitable.")
    bitmap=decoded
   }catch(e:Exception){error="Carte AROME PI indisponible : ${e.message ?: "erreur réseau"}"}
   finally{loading=false}
  }
 }
 LaunchedEffect(playing,times.size){
  while(playing&&times.isNotEmpty()){delay(1200);index=(index+1)%times.size}
 }
 Card(modifier,colors=CardDefaults.cardColors(containerColor=Color(0xFF081024))){
  Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Box(Modifier.fillMaxWidth().height(255.dp).transformable(transform),contentAlignment=Alignment.Center){
    bitmap?.let{Image(it.asImageBitmap(),contentDescription="Carte de nébulosité AROME PI Météo-France",modifier=Modifier.fillMaxSize().graphicsLayer{scaleX=scale;scaleY=scale;translationX=panX;translationY=panY})}
    if(bitmap==null&&!loading)Text("Carte AROME PI",color=Color.White)
    Text("＋",color=Color.White,modifier=Modifier.align(Alignment.Center))
    if(loading)CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
   }
   if(times.isNotEmpty()){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
     IconButton(onClick={playing=!playing}){Icon(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,contentDescription=if(playing)"Pause" else "Lecture",tint=Color.White)}
     Text("+${index*15} min",color=Color.White,style=MaterialTheme.typography.titleMedium)
     Spacer(Modifier.weight(1f))
     Text("${index+1}/${times.size}",color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
    }
    Slider(value=index.toFloat(),onValueChange={playing=false;index=it.toInt().coerceIn(0,times.lastIndex)},valueRange=0f..times.lastIndex.toFloat(),steps=(times.size-2).coerceAtLeast(0))
   }
   Text("Position : "+place.removePrefix("Lieu : "),color=Color.White,style=MaterialTheme.typography.labelSmall)
   Text("Source : Météo-France · AROME PI 0,01° · nébulosité",color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
   error?.let{Text(it,color=Color(0xFFFFB4AB),style=MaterialTheme.typography.bodySmall)}
   if(times.isEmpty()&&loading)Text("Lecture des échéances et couches disponibles…",color=Color.LightGray,style=MaterialTheme.typography.bodySmall)
   Text("Pince à deux doigts pour zoomer · glisse pour déplacer.",color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
  }
 }
}
