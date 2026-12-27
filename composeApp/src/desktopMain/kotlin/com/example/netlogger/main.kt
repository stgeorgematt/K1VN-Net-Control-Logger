package com.example.netlogger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val platform = remember { DesktopPlatform() }
    val windowState = rememberWindowState(width = 1250.dp, height = 900.dp)

    Window(
        onCloseRequest = {
            platform.speech.cancel()
            exitApplication()
        },
        title = "Net Control Logger",
        state = windowState,
    ) {
        NetLoggerApp(platform)
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // No system back button on the desktop; the on-screen buttons handle navigation.
}
