package space.thefive.hr.foundation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.entry.EntryHome
import space.thefive.hr.ui.attendance.AttendancePreview
import space.thefive.hr.ui.people.PeoplePreview
import space.thefive.hr.ui.theme.TheFiveHrTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        setContent { FoundationScreen() }
    }
}

@Composable
internal fun FoundationScreen() {
    TheFiveHrTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            EntryHome(Modifier.safeDrawingPadding()) { PeoplePreview(); AttendancePreview() }
        }
    }
}
