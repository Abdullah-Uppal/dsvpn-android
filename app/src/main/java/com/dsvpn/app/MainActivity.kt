package com.dsvpn.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.ui.DsvpnApp
import com.dsvpn.app.ui.MainViewModel
import com.dsvpn.app.ui.theme.DsvpnTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by viewModel.theme.collectAsStateWithLifecycle()

            // Handle theme recreation
            var initialTheme by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(theme) {
                if (initialTheme == null) {
                    initialTheme = theme
                } else if (initialTheme != theme) {
                    recreate()
                }
            }

            DsvpnTheme(themeConfig = theme) {
                DsvpnApp()
            }
        }
    }
}
