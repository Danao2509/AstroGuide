package com.astroguide.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Telescope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.astroguide.app.ui.screens.*
import com.astroguide.app.ui.theme.AstroGuideTheme
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AstroGuideTheme { AstroGuideApp() } } }
}
@Composable private fun AstroGuideApp() {
 var selected by remember { mutableIntStateOf(0) }
 Scaffold(bottomBar = { NavigationBar {
  NavigationBarItem(selected == 0, { selected = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Accueil") })
  NavigationBarItem(selected == 1, { selected = 1 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Ciel") })
  NavigationBarItem(selected == 2, { selected = 2 }, icon = { Icon(Icons.Default.Search, null) }, label = { Text("Catalogue") })
  NavigationBarItem(selected == 3, { selected = 3 }, icon = { Icon(Icons.Default.Telescope, null) }, label = { Text("Conseil") })
  NavigationBarItem(selected == 4, { selected = 4 }, icon = { Icon(Icons.Default.Book, null) }, label = { Text("Carnet") })
 } }) { padding ->
  Surface(Modifier.padding(padding)) { when (selected) { 0 -> HomeScreen(); 1 -> TonightSkyScreen(); 2 -> CatalogScreen(); 3 -> ObservationAdvisorScreen(); else -> LogbookScreen() } }
 }
}