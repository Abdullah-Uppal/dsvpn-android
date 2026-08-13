package com.dsvpn.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        repository.connectionState,
        repository.profiles,
        repository.activeProfileId
    ) { connectionState, profiles, activeProfileId ->
        HomeUiState(
            connectionState = connectionState,
            activeProfile = profiles.find { it.id == activeProfileId }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun toggleConnection() {
        viewModelScope.launch { repository.toggleConnection() }
    }
}
