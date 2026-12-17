package space.thefive.hr.foundation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import space.thefive.hr.ui.entry.EntryHome

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FoundationScreen() }
    }
}

@Composable
internal fun FoundationScreen() {
    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF0011A8),
        background = Color(0xFFF3F6FC),
        onBackground = Color(0xFF0F1733),
        surface = Color.White,
        onSurface = Color(0xFF2B3350)
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            EntryHome(Modifier.safeDrawingPadding())
        }
    }
}
