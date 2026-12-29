package com.dsvpn.app.ui.home

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val hasKey = combine(
        repository.activeProfileId,
        repository.connectionState
    ) { id, state -> state.activeProfileId ?: id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(false) else repository.hasKey(id) }

    private val loadedState = combine(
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
    }

    val uiState: StateFlow<HomeUiState> = flow {
        repository.awaitProfilesLoaded()
        emitAll(loadedState)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(connectionState = repository.connectionState.value, isLoading = true)
    )

    fun consentIntent(): Intent? = repository.consentIntent()

    fun onConsentGranted() = repository.connect()

    fun toggleConnection() {
        viewModelScope.launch { repository.toggleConnection() }
    }
}
