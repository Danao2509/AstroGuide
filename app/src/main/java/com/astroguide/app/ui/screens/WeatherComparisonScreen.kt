package com.astroguide.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private interface WeatherCompareApi {
 @GET("v1/forecast") suspend fun forecast(@Query("latitude") lat:Double,@Query("longitude") lon:Double,@Query("hourly") hourly:String="cloud_cover,relative_humidity_2m,wind_speed_10m,precipitation_probability",@Query("forecast_days") days:Int=1,@Query("timezone") timezone:String="auto"):JsonObject
 @GET("v1/forecast") suspend fun arome(@Query("latitude") lat:Double,@Query("longitude") lon:Double,@Query("hourly") hourly:String="cloud_cover,relative_humidity_2m,wind_speed_10m,precipitation_probability",@Query("models") model:String="meteofrance_arome_france",@Query("forecast_days") days:Int=1,@Query("timezone") timezone:String="auto"):JsonObject
 companion object { fun create()=Retrofit.Builder().baseUrl("https://api.open-meteo.com/").addConverterFactory(GsonConverterFactory.create()).build().create(WeatherCompareApi::class.java) }
}
private interface MetNorwayApi {
 @GET("weatherapi/locationforecast/2.0/compact") suspend fun forecast(@Query("lat") lat:Double,@Query("lon") lon:Double,@Header("User-Agent") agent:String="AstroGuide/1.0 Android astronomy app"):JsonObject
 companion object { fun create()=Retrofit.Builder().baseUrl("https://api.met.no/").addConverterFactory(GsonConverterFactory.create()).build().create(MetNorwayApi::class.java) }
}
private data class WeatherRow(val name:String,val cloud:Int?,val humidity:Int?,val wind:Double?,val rain:Int?)
private fun JsonObject.valAt(key:String)=runCatching{get(key)?.takeIf{!it.isJsonNull}?.asDouble}.getOrNull()
private fun openRow(json:JsonObject,name:String):WeatherRow {
 val h=runCatching{json.getAsJsonObject("hourly")}.getOrNull()
 fun v(k:String)=runCatching{h?.getAsJsonArray(k)?.firstOrNull()?.asDouble}.getOrNull()
 return WeatherRow(name,v("cloud_cover")?.roundToInt(),v("relative_humidity_2m")?.roundToInt(),v("wind_speed_10m"),v("precipitation_probability")?.roundToInt())
}
private fun metRow(json:JsonObject):WeatherRow {
 val first=runCatching{json.getAsJsonObject("properties").getAsJsonArray("timeseries")[0].asJsonObject}.getOrNull()
 val d=runCatching{first?.getAsJsonObject("data")?.getAsJsonObject("instant")?.getAsJsonObject("details")}.getOrNull()
 val rain=runCatching{first?.getAsJsonObject("data")?.getAsJsonObject("next_1_hours")?.getAsJsonObject("details")}.getOrNull()
 return WeatherRow("MET Norway",d?.get("cloud_area_fraction")?.asDouble?.roundToInt(),d?.get("relative_humidity")?.asDouble?.roundToInt(),d?.get("wind_speed")?.asDouble,rain?.get("probability_of_precipitation")?.asDouble?.roundToInt())
}

@Composable fun WeatherComparisonScreen(onOpenSatellite:()->Unit = {}) {
 val ctx=androidx.compose.ui.platform.LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("astroguide_location",android.content.Context.MODE_PRIVATE)}
 val lat=remember{prefs.getFloat("latitude",48.99f).toDouble()}
 val lon=remember{prefs.getFloat("longitude",2.10f).toDouble()}
 val place=remember{prefs.getString("label","Position enregistrée")?:"Position enregistrée"}
 val scope=rememberCoroutineScope()
 var rows by remember{mutableStateOf<List<WeatherRow>>(emptyList())}
 var grid by remember{mutableStateOf<List<Int?>>(emptyList())}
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
   grid=withContext(Dispatchers.IO){
    val offsets=listOf(-0.06,0.0,0.06)
    offsets.flatMap{dy->offsets.map{dx->async{runCatching{openRow(api.forecast(lat+dy,lon+dx),"").cloud}.getOrNull()}}}.awaitAll()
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
   OutlinedButton(onClick=onOpenSatellite,modifier=Modifier.fillMaxWidth()){Text("🛰 Voir l’animation satellite des nuages")}
   Text(place.removePrefix("Lieu : ")+" • "+String.format("%.3f, %.3f",lat,lon),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
   Text("Prévisions comparées pour la même position.",style=MaterialTheme.typography.bodyMedium)
   Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Actualisation…" else "↻ Actualiser les sources")}
   if(stamp.isNotBlank())Text("Mis à jour à "+stamp,style=MaterialTheme.typography.labelSmall)
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
  }
  items(rows.size){i->val r=rows[i];Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){
   Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(r.name,style=MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
     MetricSmall("Nuages",r.cloud?.let{"$it %"}?:"—")
     MetricSmall("Humidité",r.humidity?.let{"$it %"}?:"—")
     MetricSmall("Vent",r.wind?.let{it.roundToInt().toString()+" km/h"}?:"—")
     MetricSmall("Pluie",r.rain?.let{"$it %"}?:"—")
    }
   }
  }}
  item{
   Text("Carte locale de couverture nuageuse",style=MaterialTheme.typography.titleLarge)
   Text("Prévision Open-Meteo autour de ta position. Ce n'est pas une image satellite en direct.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
   Card{Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Canvas(Modifier.fillMaxWidth().height(220.dp).background(Color(0xFF101A35),RoundedCornerShape(14.dp))){
     val w=size.width/3f;val h=size.height/3f
     grid.forEachIndexed{i,v->
      val x=(i%3)*w;val y=(i/3)*h;val n=v?:50
      val c=when{n<=20->Color(0xFF39B9A5);n<=50->Color(0xFF9BB86A);n<=75->Color(0xFFE0A64A);else->Color(0xFF9A789F)}
      drawRect(c.copy(alpha=.78f),Offset(x+2,y+2),Size(w-4,h-4))
      drawContext.canvas.nativeCanvas.drawText(v?.toString()?.plus("%")?:"—",x+w/2,y+h/2,android.graphics.Paint().apply{textAlign=android.graphics.Paint.Align.CENTER;textSize=30f;color=android.graphics.Color.WHITE;isFakeBoldText=true})
     }
     drawCircle(Color.White,7f,Offset(size.width/2,size.height/2),style=Stroke(2f))
    }
    Text("Centre = position enregistrée • rayon approximatif : 6 km",style=MaterialTheme.typography.labelSmall)
    Text("Vert : ciel plus dégagé • Orange/violet : couverture plus forte",style=MaterialTheme.typography.labelSmall)
   }}
  }
  item{
   Text("À savoir",style=MaterialTheme.typography.titleMedium)
   Text("AROME est demandé via Open-Meteo avec le modèle Météo-France. MET Norway est interrogé directement. Les horaires et méthodes de calcul peuvent différer. La carte est une grille de prévision locale, pas un radar satellite.",style=MaterialTheme.typography.bodySmall)
  }
 }
}
@Composable private fun MetricSmall(label:String,value:String){Column(horizontalAlignment=Alignment.CenterHorizontally){Text(label,style=MaterialTheme.typography.labelSmall);Text(value,style=MaterialTheme.typography.titleSmall)}}
