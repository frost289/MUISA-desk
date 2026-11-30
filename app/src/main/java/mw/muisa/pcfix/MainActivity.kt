package mw.muisa.pcfix

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import mw.muisa.pcfix.ui.theme.MuisaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        themeMode.value = getSharedPreferences("muisa", MODE_PRIVATE).getString("theme", "system") ?: "system"
        setContent {
            val dark = when (themeMode.value) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            MuisaTheme(dark) {
                Surface(Modifier.fillMaxSize().systemBarsPadding(), color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }
}
