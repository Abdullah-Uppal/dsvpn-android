package com.dsvpn.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.UserDataRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userDataRepository: UserDataRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        userDataRepository.autoReconnectEnabled,
        userDataRepository.killSwitchEnabled,
        userDataRepository.theme
    ) { autoReconnect, killSwitch, theme ->
        SettingsUiState(
            autoReconnectEnabled = autoReconnect,
            killSwitchEnabled = killSwitch,
            theme = theme
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun onAutoReconnectChange(enabled: Boolean) {
        viewModelScope.launch {
            userDataRepository.setAutoReconnectEnabled(enabled)
        }
    }

    fun onKillSwitchChange(enabled: Boolean) {
        viewModelScope.launch {
            userDataRepository.setKillSwitchEnabled(enabled)
        }
    }

    fun onThemeChange(theme: String) {
        viewModelScope.launch {
            userDataRepository.setTheme(theme)
        }
    }
}
