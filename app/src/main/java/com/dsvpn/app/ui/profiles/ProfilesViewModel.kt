package com.dsvpn.app.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    val uiState: StateFlow<ProfilesUiState> = combine(
        repository.profiles,
        repository.activeProfileId,
        repository.connectionState
    ) { profiles, activeProfileId, connectionState ->
        ProfilesUiState(
            profiles = profiles,
            activeProfileId = activeProfileId,
            isConnected = connectionState is ConnectionState.Connected
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfilesUiState()
    )

    fun selectProfile(id: String) {
        viewModelScope.launch { repository.selectActiveProfile(id) }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch { repository.deleteProfile(id) }
    }
}
