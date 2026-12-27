package com.example.netlogger

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

class MainActivity : ComponentActivity() {

    private var micCallback: ((Boolean) -> Unit)? = null

    // Must be registered before the activity starts, so it's a field, not created on demand.
    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            micCallback?.invoke(granted)
            micCallback = null
        }

    private lateinit var platform: AndroidPlatform

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        platform = AndroidPlatform(this) { callback ->
            micCallback = callback
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        setContent { NetLoggerApp(platform) }
    }

    override fun onDestroy() {
        platform.speech.cancel()
        super.onDestroy()
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
