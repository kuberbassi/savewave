package com.kuberbassi.savewave

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.kuberbassi.savewave.ui.SavewaveApp
import com.kuberbassi.savewave.ui.theme.SavewaveTheme
import com.kuberbassi.savewave.updater.AppUpdater
import com.kuberbassi.savewave.updater.UpdateCheckWorker

class MainActivity : ComponentActivity() {
    private val incomingSharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppUpdater.cleanupUpdatesDir(this)
        UpdateCheckWorker.schedule(this)
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.parseColor("#171413")),
                navigationBarStyle = SystemBarStyle.dark(
                    Color.parseColor("#08080A"),
                ),
            )
        }
        handleShareIntent(intent)
        setContent {
            SavewaveTheme {
                SavewaveApp(sharedUrl = incomingSharedUrl.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!text.isNullOrEmpty()) {
                val url = Regex("https?://\\S+|spotify:track:[A-Za-z0-9]{22}").find(text)?.value ?: text
                incomingSharedUrl.value = url
            }
        }
    }
}
