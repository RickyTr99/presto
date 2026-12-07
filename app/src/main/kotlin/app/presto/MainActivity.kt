package app.presto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.presto.ui.HomeScreen
import app.presto.ui.theme.PrestoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PrestoTheme {
                // Phase 2 puts the Telegram link (TDLib) before the home screen when not linked yet.
                HomeScreen()
            }
        }
    }
}
