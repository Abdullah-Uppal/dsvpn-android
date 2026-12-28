package com.dsvpn.app.ui.settings

import com.dsvpn.app.BuildConfig

data class SettingsUiState(
    val autoReconnectEnabled: Boolean = true,
    val theme: String = ThemeOptions.SYSTEM_DEFAULT,
    val appVersion: String = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
)

object ThemeOptions {
    const val SYSTEM_DEFAULT = "System default"
    const val LIGHT = "Light"
    const val DARK = "Dark"

    val all = listOf(SYSTEM_DEFAULT, LIGHT, DARK)
}
