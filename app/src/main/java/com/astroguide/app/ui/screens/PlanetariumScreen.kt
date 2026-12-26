package com.astroguide.app.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.astroguide.app.domain.PlanetCalculator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astroguide.app.data.model.CatalogSeed
import java.time.Instant
import java.util.Locale
import kotlin.math.*

@Composable
fun PlanetariumScreen(onBack:()->Unit) {
 BackHandler(onBack = onBack)
 val context= LocalContext.current
 val prefs=context.getSharedPreferences("astroguide_location",Context.MODE_PRIVATE)
 val lat=prefs.getFloat("latitude",48.99f).toDouble()
 val lon=prefs.getFloat("longitude",2.10f).toDouble()
 val catalog= remember { CatalogSeed.load(context) }
 var azimuth by remember { mutableFloatStateOf(0f) }
 var altitude by remember { mutableFloatStateOf(45f) }
 var sensorReady by remember { mutableStateOf(false) }
 var filter by remember { mutableStateOf("Tout") }
 val planets = remember { PlanetCalculator.positions(Instant.now(),lat,lon) }
 DisposableEffect(context) {
  val manager=context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  val sensor=manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
  val listener=object:SensorEventListener {
   private val matrix=FloatArray(9)
   private val orientation=FloatArray(3)
   override fun onSensorChanged(event:SensorEvent) {
    SensorManager.getRotationMatrixFromVector(matrix,event.values)
    SensorManager.getOrientation(matrix, orientation)
    azimuth=((Math.toDegrees(orientation[0].toDouble())+360.0)%360.0).toFloat()
    altitude=(90.0-abs(Math.toDegrees(orientation[1].toDouble()))).coerceIn(0.0,90.0).toFloat()
    sensorReady=true
   }
   override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
  }
  if(sensor!=null) manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_GAME)
  onDispose { manager.unregisterListener(listener) }
 }
 var zoom by remember { mutableFloatStateOf(1f) }
 val transform= rememberTransformableState { z,_,_->zoom=(zoom*z).coerceIn(1f,4f) }
 BackHandler(onBack=onBack)
 Column(Modifier.fillMaxSize().background(Color(0xFF030817))) {
  Row(Modifier.fillMaxWidth().padding(horizontal=8.dp, vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
   Button(onClick=onBack, contentPadding=PaddingValues(horizontal=18.dp, vertical=8.dp)){Text("← RETOUR")}
   Spacer(Modifier.weight(1f))
   Text("PLANÉTARIUM",style=MaterialTheme.typography.titleMedium,color=Color.White)
   Spacer(Modifier.weight(1f))
   TextButton(onClick={zoom=1f}){Text("Réinit.")}
  }
  Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.SpaceBetween) {
   Text(if(sensorReady) "Boussole active" else "Capteurs indisponibles",color=if(sensorReady) Color(0xFF70E0B0) else Color(0xFFFFB36B),style=MaterialTheme.typography.labelMedium)
   Text("Az. ${azimuth.toInt()}°  •  Haut. ${altitude.toInt()}°",color=Color.LightGray,style=MaterialTheme.typography.labelMedium)
  }
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("Tout","Étoiles","Planètes","Ciel profond").forEach { f -> FilterChip(selected=filter==f,onClick={filter=f},label={Text(f)}) } }
  SkySweepChart(catalog,planets,filter,lat,lon,Instant.now(),azimuth.toDouble(),altitude.toDouble(),zoom,Modifier.weight(1f).fillMaxWidth().transformable(transform))
  Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
   TextButton(onClick={zoom=(zoom/1.3f).coerceAtLeast(1f)}){Text("−")}
   Text("Zoom ${String.format(Locale.FRANCE,"%.1f",zoom)}×",color=Color.White)
   TextButton(onClick={zoom=(zoom*1.3f).coerceAtMost(4f)}){Text("+")}
  }
  Text("Pointe l'écran vers le ciel et déplace doucement le téléphone. La carte suit ton orientation.",Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=12.dp),color=Color.LightGray,style=MaterialTheme.typography.bodySmall)
 }
}

@Composable
private fun SkySweepChart(catalog:List<com.astroguide.app.data.model.CelestialObject>,planets:List<com.astroguide.app.domain.PlanetPosition>,filter:String,lat:Double,lon:Double,instant:Instant,centerAz:Double,centerAlt:Double,zoom:Float,modifier:Modifier) {
 Canvas(modifier) {
  val canvas=drawContext.canvas.nativeCanvas
  val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
  paint.color=android.graphics.Color.rgb(3,8,23);canvas.drawColor(paint.color)
  val cx=size.width/2f;val cy=size.height/2f
  val fovAz=55.0/zoom;val fovAlt=40.0/zoom
  val jd=instant.epochSecond/86400.0+2440587.5;val d=jd-2451545.0
  val gmst=(18.697374558+24.06570982441908*d)%24.0
  val lst=(gmst+lon/15.0+24.0)%24.0
  fun horizontal(ra:Double,dec:Double):Pair<Double,Double>? {
   val ha=Math.toRadians((lst-ra)*15.0);val de=Math.toRadians(dec);val la=Math.toRadians(lat)
   val alt=asin((sin(de)*sin(la)+cos(de)*cos(la)*cos(ha)).coerceIn(-1.0,1.0))
   if(Math.toDegrees(alt)<0)return null
   val az=(Math.toDegrees(atan2(-sin(ha)*cos(de),sin(de)*cos(la)-cos(de)*sin(la)*cos(ha)))+360)%360
   return az to Math.toDegrees(alt)
  }
  fun project(ra:Double,dec:Double):Offset? {
   val h=horizontal(ra,dec)?:return null
   val da=((h.first-centerAz+540.0)%360.0)-180.0
   val dx=da*cos(Math.toRadians(centerAlt))
   val dy=h.second-centerAlt
   if(abs(dx)>fovAz||abs(dy)>fovAlt)return null
   return Offset(cx+(dx/fovAz*size.width*.48).toFloat(),cy-(dy/fovAlt*size.height*.46).toFloat())
  }
  paint.style=android.graphics.Paint.Style.STROKE;paint.strokeWidth=1f;paint.color=android.graphics.Color.rgb(45,65,105)
  canvas.drawLine(0f,cy,size.width,cy,paint);canvas.drawLine(cx,0f,cx,size.height,paint)
  paint.style=android.graphics.Paint.Style.FILL
  val stars=listOf(
   Triple("Polaris",2.53,89.26),Triple("Dubhe",11.06,61.75),Triple("Merak",11.03,56.38),Triple("Phecda",11.90,53.69),Triple("Megrez",12.26,57.03),Triple("Alioth",12.90,55.96),Triple("Mizar",13.40,54.93),Triple("Alkaid",13.79,49.31),
   Triple("Schedar",0.68,56.54),Triple("Caph",0.15,59.15),Triple("Gamma Cas",0.95,60.72),Triple("Ruchbah",1.43,60.24),Triple("Segin",1.91,63.67),
   Triple("Betelgeuse",5.92,7.41),Triple("Bellatrix",5.42,6.35),Triple("Alnitak",5.68,-1.94),Triple("Alnilam",5.60,-1.20),Triple("Mintaka",5.53,-0.30),Triple("Saiph",5.80,-9.67),Triple("Rigel",5.24,-8.20),
   Triple("Vega",18.62,38.78),Triple("Deneb",20.69,45.28),Triple("Albireo",19.51,27.96),Triple("Altair",19.85,8.87))
  if(filter=="Tout" || filter=="Étoiles") stars.forEach { star->project(star.second,star.third)?.let { p->
   paint.color=android.graphics.Color.WHITE;canvas.drawCircle(p.x,p.y,if(star.first=="Polaris")5f else 3.5f,paint)
   paint.textSize=if(size.width<500)22f else 28f;paint.color=android.graphics.Color.LTGRAY;canvas.drawText(star.first,p.x+7,p.y-6,paint)
  }}
  if(filter=="Tout" || filter=="Ciel profond") catalog.forEach { obj->project(obj.rightAscensionHours,obj.declinationDegrees)?.let { p->
   paint.color=android.graphics.Color.rgb(80,230,180);canvas.drawCircle(p.x,p.y,5f,paint)
   paint.textSize=24f;canvas.drawText(obj.id,p.x+7,p.y+5,paint)
  }}
  // Boussole : les points cardinaux tournent selon le cap réel du téléphone.
  val compassCx=size.width-76f;val compassCy=86f;val compassR=48f
  paint.style=android.graphics.Paint.Style.STROKE;paint.strokeWidth=2f
  paint.color=android.graphics.Color.rgb(90,125,185)
  canvas.drawCircle(compassCx,compassCy,compassR,paint)
  paint.style=android.graphics.Paint.Style.FILL
  val cardinals=listOf("N" to 0.0,"E" to 90.0,"S" to 180.0,"O" to 270.0)
  cardinals.forEach { (label,bearing)->
   val relative=Math.toRadians(bearing-centerAz)
   val x=compassCx+(sin(relative)*compassR).toFloat()
   val y=compassCy-(cos(relative)*compassR).toFloat()
   paint.textSize=if(label=="N") 25f else 21f
   paint.textAlign=android.graphics.Paint.Align.CENTER
   paint.color=if(label=="N") android.graphics.Color.rgb(255,190,100) else android.graphics.Color.rgb(205,220,250)
   canvas.drawText(label,x,y+8f,paint)
  }
  paint.textAlign=android.graphics.Paint.Align.LEFT
  paint.color=android.graphics.Color.rgb(255,190,100)
  canvas.drawCircle(compassCx,compassCy,3f,paint)
  paint.color=android.graphics.Color.rgb(170,195,245);paint.textSize=22f
  canvas.drawText("Az. ${centerAz.toInt()}°",compassCx-45f,compassCy+compassR+25f,paint)
 }
}