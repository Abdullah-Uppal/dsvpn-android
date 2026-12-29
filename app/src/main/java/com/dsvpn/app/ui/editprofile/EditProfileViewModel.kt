package com.dsvpn.app.ui.editprofile

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsvpn.app.data.InstalledApps
import com.dsvpn.app.data.PskStore
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DsvpnConstants
import com.dsvpn.app.vpn.crypto.Charm
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: VpnRepository,
    installedApps: InstalledApps
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private val savedEdits = MutableStateFlow(EditProfileUiState().edits)

    val hasUnsavedChanges: StateFlow<Boolean> = combine(_uiState, savedEdits) { state, saved ->
        !state.isSaving && state.edits != saved
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var initialized = false

    init {
        viewModelScope.launch {
            val apps = installedApps.load()
            _uiState.update { it.copy(installedApps = apps) }
        }
    }

    private lateinit var workingProfileId: String

    /** Stored only on save, so leaving the screen keeps the old key. */
    private var pendingKey: ByteArray? = null

    fun initialize(profileId: String?) {
        if (initialized) return
        initialized = true

        viewModelScope.launch {
            // After process death this screen can be restored before the profiles have loaded.
            repository.awaitProfilesLoaded()

            val existing = profileId?.let { repository.getProfile(it) }
            workingProfileId = existing?.id ?: repository.createProfileId()

            val loaded = if (existing != null) {
                EditProfileUiState(
                    profileId = existing.id,
                    name = existing.name,
                    serverAddress = existing.serverAddress,
                    port = existing.serverPort.toString(),
                    localTunIp = existing.localTunIp,
                    remoteTunIp = existing.remoteTunIp,
                    dnsServers = existing.dnsServers.joinToString(", "),
                    vpnApps = existing.vpnApps,
                    isNewProfile = false
                )
            } else {
                EditProfileUiState(profileId = workingProfileId, isNewProfile = true)
            }
            savedEdits.value = loaded.edits
            _uiState.update { loaded.copy(installedApps = it.installedApps) }

            val fingerprint = repository.keyFingerprint(workingProfileId)
            if (pendingKey == null) _uiState.update { it.copy(keyFingerprint = fingerprint) }
        }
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

    fun onOnlySelectedAppsChange(enabled: Boolean) =
        _uiState.update { it.copy(vpnApps = it.vpnApps.copy(onlySelected = enabled)) }

    fun onAppSelectedChange(packageName: String, selected: Boolean) = _uiState.update {
        val apps = it.vpnApps.selected
        it.copy(vpnApps = it.vpnApps.copy(selected = if (selected) apps + packageName else apps - packageName))
    }

    fun importKeyText(text: String) {
        val psk = parseKey(text)
        if (psk == null) {
            _uiState.update { it.copy(keyError = "Expected a 32-byte key: base64 or 64 hex characters.") }
            return
        }
        holdKey(psk)
    }

    fun importKeyFile(uri: Uri) {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { readKeyFile(uri) }.getOrNull() }
            if (bytes == null) {
                _uiState.update { it.copy(keyError = "Couldn't read that file.") }
                return@launch
            }

            val psk = when {
                bytes.size == DsvpnConstants.KEY_LEN -> bytes
                bytes.size > MAX_KEY_FILE_BYTES -> null
                else -> parseKey(bytes.decodeToString())
            }
            if (psk == null) {
                _uiState.update {
                    it.copy(keyError = "Not a dsvpn key: expected 32 raw bytes, base64, or hex.")
                }
                return@launch
            }
            holdKey(psk)
        }
    }

    /** Reads at most one byte past the limit, because the user can pick a file of any size. */
    private fun readKeyFile(uri: Uri): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(MAX_KEY_FILE_BYTES + 1)
            var length = 0
            while (length < buffer.size) {
                val read = input.read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
            buffer.copyOf(length)
        }

    private fun holdKey(psk: ByteArray) {
        pendingKey?.let(Charm::memzero)
        pendingKey = psk
        _uiState.update { it.copy(keyFingerprint = PskStore.fingerprintOf(psk), hasNewKey = true, keyError = null) }
    }

    /** Sets [EditProfileUiState.isSaved] once everything is on disk. */
    fun save() {
        val state = _uiState.value
        if (!state.isSaveEnabled) return

        val profile = VpnProfile(
            id = workingProfileId,
            name = state.name.trim(),
            serverAddress = state.serverAddress.trim(),
            serverPort = state.port.toIntOrNull() ?: DsvpnConstants.DEFAULT_PORT,
            localTunIp = state.localTunIp.trim().ifBlank { DsvpnConstants.DEFAULT_LOCAL_TUN_IP },
            remoteTunIp = state.remoteTunIp.trim().ifBlank { DsvpnConstants.DEFAULT_REMOTE_TUN_IP },
            dnsServers = EditProfileUiState.parseDnsServers(state.dnsServers)
                .ifEmpty { VpnProfile.DEFAULT_DNS },
            vpnApps = state.vpnApps
        )
        val key = pendingKey?.copyOf()
        val old = repository.getProfile(profile.id)
        val changesTunnel = key != null || old?.copy(name = profile.name) != profile
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            // Leaving the screen must not cancel a half-finished write.
            val saved = withContext(NonCancellable) {
                val keySaved = key == null || repository.saveKey(profile.id, key)
                key?.let(Charm::memzero)
                if (keySaved) repository.upsertProfile(profile)
                keySaved
            }
            _uiState.update {
                if (saved) {
                    val inUse = repository.connectionState.value.activeProfileId == profile.id
                    it.copy(isSaved = true, needsReconnect = inUse && changesTunnel)
                } else {
                    it.copy(isSaving = false, keyError = "Couldn't store the key.")
                }
            }
        }
    }

    override fun onCleared() {
        pendingKey?.let(Charm::memzero)
        pendingKey = null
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

    private companion object {
        const val MAX_KEY_FILE_BYTES = 1024
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
