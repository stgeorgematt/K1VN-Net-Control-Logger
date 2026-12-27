package com.example.netlogger

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun NetLoggerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}

/** The whole app. Desktop and Android each call this with their own Platform. */
@Composable
fun NetLoggerApp(platform: Platform) {
    val controller = remember { NetController(platform) }

    NetLoggerTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                // Keep the content a readable width on big desktop windows.
                // The menus stay narrow; the net screen gets room for the check-in table.
                val maxWidth = if (controller.screen == Screen.NET) 1400.dp else 760.dp
                Box(Modifier.fillMaxHeight().widthIn(max = maxWidth).fillMaxWidth()) {
                    Router(controller)
                }
            }
        }
    }
}

@Composable
private fun Router(c: NetController) {
    PlatformBackHandler(enabled = c.canGoBack) { c.goBack() }

    when (c.screen) {
        Screen.SETUP -> SetupScreen(c)
        Screen.HOME -> HomeScreen(c)
        Screen.START_NET -> StartNetScreen(c)
        Screen.NET -> c.current?.let { NetScreen(c, it) }
        Screen.DONE -> c.current?.let { DoneScreen(c, it) }
    }
}
