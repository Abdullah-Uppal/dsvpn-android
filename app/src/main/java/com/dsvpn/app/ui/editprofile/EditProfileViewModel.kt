package com.dsvpn.app.ui.editprofile

import androidx.lifecycle.ViewModel
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.VpnProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val repository: VpnRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private var initialized = false

    /** Loads the profile being edited (or resets to a blank form for a new one). Idempotent. */
    fun initialize(profileId: String?) {
        if (initialized) return
        initialized = true
        val existing = profileId?.let { repository.getProfile(it) }
        _uiState.value = if (existing != null) {
            EditProfileUiState(
                profileId = existing.id,
                name = existing.name,
                address = existing.address,
                port = existing.port.toString(),
                tunnelIp = existing.tunnelIp,
                protocol = existing.protocol,
                isNewProfile = false
            )
        } else {
            EditProfileUiState(isNewProfile = true)
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value) }
    fun onAddressChange(value: String) = _uiState.update { it.copy(address = value) }
    fun onPortChange(value: String) = _uiState.update { it.copy(port = value.filter(Char::isDigit)) }
    fun onTunnelIpChange(value: String) = _uiState.update { it.copy(tunnelIp = value) }

    /** Persists the edited profile and returns it so the caller can navigate back. */
    fun save(): VpnProfile {
        val state = _uiState.value
        val profile = VpnProfile(
            id = state.profileId ?: repository.createProfileId(),
            name = state.name.trim(),
            address = state.address.trim(),
            protocol = state.protocol,
            port = state.port.toIntOrNull() ?: 443,
            tunnelIp = state.tunnelIp.trim()
        )
        repository.upsertProfile(profile)
        return profile
    }
}
