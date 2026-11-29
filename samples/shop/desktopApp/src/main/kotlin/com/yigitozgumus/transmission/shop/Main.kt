package com.yigitozgumus.transmission.shop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.yigitozgumus.transmission.shop.di.initKoin

fun main() {
    initKoin()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Transmission Shop",
            state = rememberWindowState(width = 1200.dp, height = 820.dp),
        ) {
            App()
        }
    }
}
