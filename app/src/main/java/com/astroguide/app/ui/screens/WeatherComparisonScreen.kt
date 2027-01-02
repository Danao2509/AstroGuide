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
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import com.google.gson.JsonObject
import kotlinx.coroutines.launch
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
   Text("Prévision de la couverture nuageuse centrée sur ta position. Zoom tactile et déplacement de la carte.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
   Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF081024))){
    Column(Modifier.fillMaxWidth().padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
     SatelliteMapPlayer(lat,lon,Modifier.fillMaxWidth().height(340.dp))
     Text("Position : "+place.removePrefix("Lieu : "),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurface)
     Text("Centre : "+String.format("%.4f, %.4f",lat,lon)+" • Source : Windy.com • modèle météo ECMWF.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurface)
    }
   }
  }
  item{
   Text("À savoir",style=MaterialTheme.typography.titleMedium)
   Text("AROME est demandé via Open-Meteo avec le modèle Météo-France. MET Norway est interrogé directement. Les horaires et méthodes de calcul peuvent différer. L’image satellite est une observation, pas une prévision.",style=MaterialTheme.typography.bodySmall)
  }
 }
}
@Composable private fun MetricSmall(label:String,value:String){Column(horizontalAlignment=Alignment.CenterHorizontally){Text(label,style=MaterialTheme.typography.labelSmall);Text(value,style=MaterialTheme.typography.titleSmall)}}



@Composable private fun SatelliteMapPlayer(lat:Double,lon:Double,modifier:Modifier=Modifier) {
 AndroidView(modifier=modifier, factory={ctx->
  WebView(ctx).apply {
   settings.javaScriptEnabled=true
   settings.domStorageEnabled=true
   settings.loadsImagesAutomatically=true
   settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
   settings.mediaPlaybackRequiresUserGesture=false
   settings.useWideViewPort=true
   settings.loadWithOverviewMode=true
   webChromeClient=WebChromeClient()
   webViewClient=object:WebViewClient(){
    override fun onReceivedError(view:WebView,request:android.webkit.WebResourceRequest,error:android.webkit.WebResourceError){
     super.onReceivedError(view,request,error)
    }
   }
   setBackgroundColor(android.graphics.Color.rgb(8,16,36))
   val url="https://embed.windy.com/embed2.html?lat=$lat&lon=$lon&detailLat=$lat&detailLon=$lon&width=900&height=650&zoom=8&level=surface&overlay=clouds&product=ecmwf&menu=&message=&marker=true&calendar=now&pressure=&type=map&location=coordinates&detail=&metricWind=default&metricTemp=default&radarRange=-1"
   loadUrl(url)
  }
 },update={view->
  val url="https://embed.windy.com/embed2.html?lat=$lat&lon=$lon&detailLat=$lat&detailLon=$lon&width=900&height=650&zoom=8&level=surface&overlay=clouds&product=ecmwf&menu=&message=&marker=true&calendar=now&pressure=&type=map&location=coordinates&detail=&metricWind=default&metricTemp=default&radarRange=-1"
  if(view.url!=url)view.loadUrl(url)
 })
}
