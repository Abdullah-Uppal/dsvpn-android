package com.dsvpn.app.ui.settings

data class SettingsUiState(
    val autoReconnectEnabled: Boolean = true,
    val killSwitchEnabled: Boolean = false,
    val dnsServer: String = "Cloudflare (1.1.1.1)",
    val theme: String = ThemeOptions.SYSTEM_DEFAULT,
    val appVersion: String = "v1.2.4 (Build 1042)"
)

object ThemeOptions {
    const val SYSTEM_DEFAULT = "System default"
    const val LIGHT = "Light"
    const val DARK = "Dark"

    val all = listOf(SYSTEM_DEFAULT, LIGHT, DARK)
}
