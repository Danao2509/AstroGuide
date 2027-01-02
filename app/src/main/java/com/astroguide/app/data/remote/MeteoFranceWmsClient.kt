package com.astroguide.app.data.remote

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

object MeteoFranceWmsClient {
 private const val BASE="https://public-api.meteofrance.fr/public/aromepi/1.0/wms/MF-NWP-HIGHRES-AROMEPI-001-FRANCE-WMS/"
 private fun get(path:String,params:List<Pair<String,String>>,token:String):ByteArray {
  val query=(params+("apikey" to token)).joinToString("&"){(k,v)->"${k}=${URLEncoder.encode(v,"UTF-8")}"}
  val connection=(URL(BASE+path+"?"+query).openConnection() as HttpURLConnection).apply{
   requestMethod="GET";connectTimeout=20000;readTimeout=30000
   setRequestProperty("Accept","application/xml,image/png")
  }
  try{
   val code=connection.responseCode
   val stream=if(code in 200..299)connection.inputStream else connection.errorStream
   val bytes=stream?.use{it.readBytes()}?:ByteArray(0)
   if(code !in 200..299)throw IllegalStateException("HTTP $code")
   val type=connection.contentType.orEmpty()
   if(path=="GetMap"&&!type.contains("image",true))throw IllegalStateException("Réponse WMS inattendue : "+bytes.toString(Charsets.UTF_8).take(180))
   return bytes
  }finally{connection.disconnect()}
 }
 data class Capabilities(val layer:String,val reference:String,val times:List<String>)
 fun catalog(token:String):Triple<String,String,List<String>> {
  val xml=get("GetCapabilities",listOf("service" to "WMS","version" to "1.3.0","language" to "fre"),token).toString(Charsets.UTF_8)
  val layerNames=Regex("<Name[^>]*>([^<]+)</Name>",RegexOption.IGNORE_CASE).findAll(xml).map{it.groupValues[1].trim()}.toList()
  val layer=layerNames.firstOrNull{it.contains("TOTAL_CLOUD_COVER",true)}
   ?:layerNames.firstOrNull{it.contains("CLOUD_COVER",true)}
   ?:throw IllegalStateException("Aucune couche de nébulosité trouvée dans GetCapabilities.")
  val dimensions=Regex("<Dimension\\b([^>]*)>(.*?)</Dimension>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL)).findAll(xml)
  var timeText:String?=null
  var referenceText:String?=null
  for(match in dimensions){
   val name=Regex("name=[\"']([^\"']+)[\"']",RegexOption.IGNORE_CASE).find(match.groupValues[1])?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()
   val value=match.groupValues[2].trim()
   if(name=="time")timeText=value
   if(name.contains("reference_time")||name.contains("dim_reference_time"))referenceText=value
  }
  if(referenceText.isNullOrBlank()){
   val tag=Regex("<Dimension\\b([^>]*)>(.*?)</Dimension>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL)).findAll(xml).firstOrNull{
    it.groupValues[1].contains("reference",true)
   }
   referenceText=tag?.groupValues?.get(2)?.trim()
  }
  val references=referenceText?.let{expandTimes(it)}.orEmpty()
  val reference=references.maxOrNull()
   ?:throw IllegalStateException("Date de référence AROME PI absente des capacités WMS.")
  val raw=timeText?:throw IllegalStateException("Échéances AROME PI absentes des capacités WMS.")
  val start=Instant.parse(reference)
  val end=start.plus(Duration.ofMinutes(360))
  val times=expandTimes(raw).filter{value->
   runCatching{val instant=Instant.parse(value);!instant.isBefore(start)&&!instant.isAfter(end)}.getOrDefault(false)
  }.distinct().sorted()
  if(times.isEmpty())throw IllegalStateException("Aucune échéance entre le lancement du modèle et +6 h. Référence : $reference")
  return Triple(layer,reference,times)
 }
 private fun expandTimes(raw:String):List<String>{
  val values=raw.split(',').map{it.trim()}.filter{it.isNotBlank()}
  val result=mutableListOf<String>()
  for(value in values){
   val parts=value.split('/')
   if(parts.size==3){
    runCatching{
     var t=Instant.parse(parts[0]);val end=Instant.parse(parts[1]);val step=Duration.parse(parts[2])
     var count=0
     while(!t.isAfter(end)&&count<80){result+=DateTimeFormatter.ISO_INSTANT.format(t);t=t.plus(step);count++}
    }
   }else if(runCatching{Instant.parse(value)}.isSuccess)result+=value
  }
  return result.distinct().sorted()
 }
 fun map(token:String,layer:String,reference:String,time:String,lat:Double,lon:Double):ByteArray{
  val latSpan=1.0;val lonSpan=1.4
  val bbox=listOf(lat-latSpan,lon-lonSpan,lat+latSpan,lon+lonSpan).joinToString(","){String.format(Locale.US,"%.5f",it)}
  return get("GetMap",listOf(
   "service" to "WMS","version" to "1.3.0","layers" to layer,
   "crs" to "EPSG:4326","format" to "image/png","bbox" to bbox,
   "height" to "700","width" to "900","transparent" to "true",
   "time" to time,"dim_reference_time" to reference
  ),token)
 }
}
