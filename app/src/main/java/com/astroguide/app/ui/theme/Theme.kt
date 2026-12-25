package com.astroguide.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
@Composable fun AstroGuideTheme(theme:String="blue",content: @Composable () -> Unit){
 val colors=when(theme){
 "violet"->darkColorScheme(primary=Color(0xFFC09BFF),secondary=Color(0xFFDEB8FF),background=Color(0xFF130D20),surface=Color(0xFF211638),onPrimary=Color(0xFF160D25),onBackground=Color(0xFFF5EEFF),onSurface=Color(0xFFF5EEFF))
 "green"->darkColorScheme(primary=Color(0xFF80D9B6),secondary=Color(0xFFA8E6CB),background=Color(0xFF081B18),surface=Color(0xFF102B27),onPrimary=Color(0xFF092019),onBackground=Color(0xFFE7FFF5),onSurface=Color(0xFFE7FFF5))
 "red"->darkColorScheme(primary=Color(0xFFFF7777),secondary=Color(0xFFFFA0A0),background=Color(0xFF180909),surface=Color(0xFF301719),onPrimary=Color(0xFF280B0B),onBackground=Color(0xFFFFEEEE),onSurface=Color(0xFFFFEEEE))
 else->darkColorScheme(primary=Color(0xFF9B7BFF),secondary=Color(0xFF65D7F2),background=Color(0xFF080B18),surface=Color(0xFF12182B),onPrimary=Color(0xFF080B18),onBackground=Color(0xFFF2F3FF),onSurface=Color(0xFFF2F3FF))
 }
 MaterialTheme(colorScheme=colors,content=content)
}