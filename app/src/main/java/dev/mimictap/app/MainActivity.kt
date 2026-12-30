package dev.mimictap.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.mimictap.app.nci.NciSnapshotStore
import dev.mimictap.app.ui.MimicTapApp
import dev.mimictap.app.ui.theme.MimicTapTheme

class MainActivity : ComponentActivity() {

    private var incomingBackupUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingBackupUri = extractBackupUri(intent)

        val snapshotStore = NciSnapshotStore(applicationContext)
        val initialDarkMode = snapshotStore.getDarkModePreference()
        val initialGlassStyle = snapshotStore.getGlassStyle()
        val initialGlassBlur = snapshotStore.getGlassBlur()
        setContent {
            var darkModePref by remember { mutableIntStateOf(initialDarkMode) }
            var glassStyle by remember { mutableStateOf(initialGlassStyle) }
            var glassBlur by remember { mutableIntStateOf(initialGlassBlur) }
            val useDarkTheme = when (darkModePref) {
                1 -> true
                2 -> false
                else -> isSystemInDarkTheme()
            }
            MimicTapTheme(
                darkTheme = useDarkTheme,
                glassStyle = glassStyle,
                glassBlur = glassBlur,
            ) {
                MimicTapApp(
                    darkModePref = darkModePref,
                    onDarkModeChange = { darkModePref = it },
                    glassStyle = glassStyle,
                    onGlassStyleChange = {
                        glassStyle = it
                        snapshotStore.setGlassStyle(it)
                    },
                    glassBlur = glassBlur,
                    onGlassBlurChange = {
                        glassBlur = it
                        snapshotStore.setGlassBlur(it)
                    },
                    incomingBackupUri = incomingBackupUri,
                    onIncomingBackupHandled = { incomingBackupUri = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractBackupUri(intent)?.let { incomingBackupUri = it }
    }

    private fun extractBackupUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
    }
}
