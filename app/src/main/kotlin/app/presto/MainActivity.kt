package app.presto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.telegram.Telegram
import app.presto.ui.HomeScreen
import app.presto.ui.LinkScreen
import app.presto.ui.theme.PrestoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PrestoTheme {
                val state by Telegram.state.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    // Until Telegram is linked, the link steps; then the app.
                    Crossfade(state == Telegram.State.Ready, label = "link") { ready ->
                        if (ready) HomeScreen() else LinkScreen(state)
                    }
                }
            }
        }
    }
}
