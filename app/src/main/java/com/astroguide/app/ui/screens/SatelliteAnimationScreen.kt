package com.astroguide.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SatelliteAnimationScreen(onBack:()->Unit) {
 val context= LocalContext.current
 val prefs=remember{context.getSharedPreferences("astroguide_location",android.content.Context.MODE_PRIVATE)}
 val place=remember{prefs.getString("label","Position enregistrée")?:"Position enregistrée"}
 var reload by remember{mutableIntStateOf(0)}
 Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
   TextButton(onClick=onBack){Text("← Météo")}
   TextButton(onClick={reload++}){Text("↻ Recharger")}
  }
  Text("Satellite nuageux animé",style=MaterialTheme.typography.headlineSmall)
  Text(place,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.secondary)
  Text("Animation satellite Meteosat – Europe. Elle montre l’évolution réelle des nuages sur la région, et non une prévision.",style=MaterialTheme.typography.bodySmall)
  key(reload) {
   AndroidView(
    modifier=Modifier.fillMaxWidth().weight(1f),
    factory={ctx->
     WebView(ctx).apply {
      settings.javaScriptEnabled=true
      settings.domStorageEnabled=true
      settings.mediaPlaybackRequiresUserGesture=false
      settings.userAgentString=settings.userAgentString+" AstroGuide/1.0 (Android)"
      webChromeClient=WebChromeClient()
      webViewClient=WebViewClient()
      setBackgroundColor(android.graphics.Color.rgb(8,16,36))
      val html="""<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1"><style>html,body{margin:0;width:100%;height:100%;background:#081024;color:#fff;font-family:Arial}body{display:flex;flex-direction:column;justify-content:center}video{width:100%;height:auto;max-height:88vh;object-fit:contain;background:#081024}p{text-align:center;font-size:13px;padding:8px}</style></head><body><video controls autoplay muted loop playsinline><source src="https://api.met.no/weatherapi/geosatellite/1.4/europe.mp4" type="video/mp4">Lecture vidéo non prise en charge.</video><p>Si la lecture ne démarre pas, appuie sur ▶.</p></body></html>"""
      loadDataWithBaseURL("https://api.met.no/",html,"text/html","UTF-8",null)
     }
    },
    update={ }
   )
  }
  Text("Source : MET Norway / EUMETSAT • Données satellite sous licence CC BY 4.0. Vue Europe : la position enregistrée est indiquée ci-dessus, mais l’image n’est pas recadrée sur la commune.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary)
 }
}
