package com.dsvpn.app.ui.editprofile

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DsvpnConstants
import com.dsvpn.app.vpn.crypto.Charm
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: VpnRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private var initialized = false

    private lateinit var workingProfileId: String

    fun initialize(profileId: String?) {
        if (initialized) return
        initialized = true

        val existing = profileId?.let { repository.getProfile(it) }
        workingProfileId = existing?.id ?: repository.createProfileId()

        _uiState.value = if (existing != null) {
            EditProfileUiState(
                profileId = existing.id,
                name = existing.name,
                serverAddress = existing.serverAddress,
                port = existing.serverPort.toString(),
                localTunIp = existing.localTunIp,
                remoteTunIp = existing.remoteTunIp,
                dnsServers = existing.dnsServers.joinToString(", "),
                isNewProfile = false
            )
        } else {
            EditProfileUiState(profileId = workingProfileId, isNewProfile = true)
        }

        viewModelScope.launch { refreshFingerprint() }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value) }
    fun onServerAddressChange(value: String) = _uiState.update { it.copy(serverAddress = value) }
    fun onPortChange(value: String) = _uiState.update { it.copy(port = value.filter(Char::isDigit)) }
    fun onLocalTunIpChange(value: String) = _uiState.update { it.copy(localTunIp = value) }
    fun onRemoteTunIpChange(value: String) = _uiState.update { it.copy(remoteTunIp = value) }
    val isInUse: StateFlow<Boolean> = combine(repository.connectionState, _uiState) { connection, state ->
        connection.isEngaged && connection.activeProfileId == state.profileId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun onDnsServersChange(value: String) = _uiState.update { it.copy(dnsServers = value) }

    fun importKeyText(text: String) {
        val psk = parseKey(text)
        if (psk == null) {
            _uiState.update { it.copy(keyError = "Expected a 32-byte key: base64 or 64 hex characters.") }
            return
        }
        storeKey(psk)
    }

    fun importKeyFile(uri: Uri) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()

        if (bytes == null) {
            _uiState.update { it.copy(keyError = "Couldn't read that file.") }
            return
        }

        val psk = bytes.takeIf { it.size == DsvpnConstants.KEY_LEN }
            ?: parseKey(bytes.decodeToString())

        if (psk == null) {
            _uiState.update {
                it.copy(keyError = "Not a dsvpn key: expected 32 raw bytes, base64, or hex.")
            }
            return
        }
        storeKey(psk)
    }

    private fun storeKey(psk: ByteArray) {
        viewModelScope.launch {
            val saved = repository.saveKey(workingProfileId, psk)
            Charm.memzero(psk)
            if (saved) {
                refreshFingerprint()
            } else {
                _uiState.update { it.copy(keyError = "Couldn't store the key.") }
            }
        }
    }

    private suspend fun refreshFingerprint() {
        val fingerprint = repository.keyFingerprint(workingProfileId)
        _uiState.update { it.copy(keyFingerprint = fingerprint, keyError = null) }
    }

    fun save(): VpnProfile {
        val state = _uiState.value
        val profile = VpnProfile(
            id = workingProfileId,
            name = state.name.trim(),
            serverAddress = state.serverAddress.trim(),
            serverPort = state.port.toIntOrNull()?.takeIf { it in 1..65535 }
                ?: DsvpnConstants.DEFAULT_PORT,
            localTunIp = state.localTunIp.trim().ifBlank { DsvpnConstants.DEFAULT_LOCAL_TUN_IP },
            remoteTunIp = state.remoteTunIp.trim().ifBlank { DsvpnConstants.DEFAULT_REMOTE_TUN_IP },
            dnsServers = state.dnsServers.split(",").map(String::trim).filter(String::isNotEmpty)
                .ifEmpty { VpnProfile.DEFAULT_DNS }
        )
        viewModelScope.launch { repository.upsertProfile(profile) }
        return profile
    }

    fun delete() {
        if (!uiState.value.isNewProfile) {
            viewModelScope.launch { repository.deleteProfile(workingProfileId) }
        }
    }

    private fun parseKey(raw: String): ByteArray? {
        val cleaned = raw.filterNot(Char::isWhitespace)
        if (cleaned.isEmpty()) return null

        if (cleaned.length == DsvpnConstants.KEY_LEN * 2 && cleaned.all { it.isHexDigit() }) {
            return ByteArray(DsvpnConstants.KEY_LEN) {
                cleaned.substring(it * 2, it * 2 + 2).toInt(16).toByte()
            }
        }

        return runCatching { Base64.decode(cleaned, Base64.DEFAULT) }
            .getOrNull()
            ?.takeIf { it.size == DsvpnConstants.KEY_LEN }
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
