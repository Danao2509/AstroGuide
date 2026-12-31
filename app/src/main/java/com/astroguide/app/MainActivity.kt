package com.astroguide.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.astroguide.app.ui.screens.*
import com.astroguide.app.ui.theme.AstroGuideTheme
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{var theme by remember{mutableStateOf("blue")}; AstroGuideTheme(theme){AstroGuideApp { theme=it }}}}
}
@Composable private fun AstroGuideApp(onThemeChanged:(String)->Unit){
 var selected by remember{mutableIntStateOf(0)}
 BackHandler(enabled=selected==8){selected=1}
 BackHandler(enabled=selected==9){selected=6}
 Scaffold(bottomBar={if(selected!=8) NavigationBar{
  NavigationBarItem(selected==0,{selected=0},{Icon(Icons.Default.Home,null)},label={Text("Accueil")})
  NavigationBarItem(selected==1,{selected=1},{Icon(Icons.Default.Explore,null)},label={Text("Ciel")})
  NavigationBarItem(selected==2,{selected=2},{Icon(Icons.Default.Search,null)},label={Text("Catalogue")})
  NavigationBarItem(selected==3,{selected=3},{Icon(Icons.Default.Explore,null)},label={Text("Conseil")})
  NavigationBarItem(selected==4,{selected=4},{Icon(Icons.Default.Book,null)},label={Text("Carnet")})
  NavigationBarItem(selected==5,{selected=5},{Icon(Icons.Default.Settings,null)},label={Text("Réglages")})
  NavigationBarItem(selected==6,{selected=6},{Icon(Icons.Default.Cloud,null)},label={Text("Météo")})
 }}){padding->Surface(Modifier.padding(padding)){when(selected){
  0->HomeScreen(onStartSession={selected=7})
  1->TonightSkyScreen(onOpenPlanetarium={selected=8})
  2->CatalogScreen()
  3->ObservationAdvisorScreen()
  4->LogbookScreen()
  5->SettingsScreen(onThemeChanged)
  6->WeatherComparisonScreen(onOpenSatellite={selected=9})
  7->SessionPlannerScreen(onBack={selected=0})
  8->PlanetariumScreen(onBack={selected=1})
  9->SatelliteAnimationScreen(onBack={selected=6})
 }}}
}
