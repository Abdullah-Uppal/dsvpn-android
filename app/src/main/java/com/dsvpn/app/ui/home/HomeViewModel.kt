package com.dsvpn.app.ui.home

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    private val hasKey = combine(
        repository.activeProfileId,
        repository.profiles,
        repository.connectionState
    ) { id, _, state -> state.activeProfileId ?: id }
        .map { id -> id != null && repository.hasKey(id) }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.connectionState,
        repository.profiles,
        repository.activeProfileId,
        repository.lastDisconnect,
        hasKey
    ) { connectionState, profiles, activeProfileId, lastDisconnect, hasKey ->
        HomeUiState(
            connectionState = connectionState,
            activeProfile = profiles.find { it.id == (connectionState.activeProfileId ?: activeProfileId) },
            lastDisconnect = lastDisconnect,
            hasKey = hasKey
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun consentIntent(): Intent? = repository.consentIntent()

    fun onConsentGranted() = repository.connect()

    fun toggleConnection() {
        viewModelScope.launch { repository.toggleConnection() }
    }
}
