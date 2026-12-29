package com.dsvpn.app.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    private val _isSelectionMode = MutableStateFlow(false)
    private val _selectedProfileIds = MutableStateFlow<Set<String>>(emptySet())

    val uiState: StateFlow<ProfilesUiState> = combine(
        repository.profiles,
        repository.activeProfileId,
        repository.connectionState,
        _isSelectionMode,
        _selectedProfileIds
    ) { profiles, activeProfileId, connectionState, isSelectionMode, selectedProfileIds ->
        ProfilesUiState(
            profiles = profiles,
            activeProfileId = activeProfileId,
            tunnelProfileId = connectionState.activeProfileId,
            isConnected = connectionState is ConnectionState.Connected,
            isEngaged = connectionState.isEngaged,
            isSelectionMode = isSelectionMode,
            selectedProfileIds = selectedProfileIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfilesUiState()
    )

    fun selectProfile(id: String) {
        viewModelScope.launch { repository.selectActiveProfile(id) }
    }

    fun reconnect() {
        viewModelScope.launch { repository.reconnect() }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch { repository.deleteProfile(id) }
    }

    fun toggleSelectionMode(enabled: Boolean) {
        _isSelectionMode.value = enabled
        if (!enabled) _selectedProfileIds.value = emptySet()
    }

    fun toggleProfileSelected(id: String) {
        val current = _selectedProfileIds.value
        val updated = if (current.contains(id)) current - id else current + id
        _selectedProfileIds.value = updated
        if (updated.isEmpty()) {
            _isSelectionMode.value = false
        }
    }

    fun clearSelection() {
        _selectedProfileIds.value = emptySet()
        _isSelectionMode.value = false
    }

    fun deleteSelectedProfiles() {
        val ids = _selectedProfileIds.value
        viewModelScope.launch {
            for (id in ids) {
                repository.deleteProfile(id)
            }
            clearSelection()
        }
    }
}
