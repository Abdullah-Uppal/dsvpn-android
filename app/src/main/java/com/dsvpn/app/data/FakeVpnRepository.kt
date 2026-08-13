package com.dsvpn.app.data

import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.data.model.VpnProtocol
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [VpnRepository] used to power the dummy UI until a real VPN backend exists. */
class FakeVpnRepository @Inject constructor() : VpnRepository {

    private val _profiles = MutableStateFlow(sampleProfiles)
    override val profiles: StateFlow<List<VpnProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(sampleProfiles.first().id)
    override val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val nextId = AtomicInteger(sampleProfiles.size + 1)

    override suspend fun toggleConnection() {
        when (_connectionState.value) {
            is ConnectionState.Disconnected -> {
                val profileId = _activeProfileId.value ?: return
                _connectionState.value = ConnectionState.Connecting
                delay(CONNECT_DELAY_MS)
                _connectionState.value = ConnectionState.Connected(profileId)
            }

            is ConnectionState.Connecting -> Unit

            is ConnectionState.Connected -> {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
    }

    override fun selectActiveProfile(id: String) {
        _activeProfileId.value = id
    }

    override fun getProfile(id: String): VpnProfile? = _profiles.value.find { it.id == id }

    override fun upsertProfile(profile: VpnProfile) {
        _profiles.update { current ->
            if (current.any { it.id == profile.id }) {
                current.map { if (it.id == profile.id) profile else it }
            } else {
                current + profile
            }
        }
    }

    override fun deleteProfile(id: String) {
        _profiles.update { current -> current.filterNot { it.id == id } }
        if (_activeProfileId.value == id) {
            _activeProfileId.value = _profiles.value.firstOrNull()?.id
        }
    }

    override fun createProfileId(): String = nextId.getAndIncrement().toString()

    private companion object {
        const val CONNECT_DELAY_MS = 1200L

        val sampleProfiles = listOf(
            VpnProfile(
                id = "1",
                name = "US-East Optimized",
                address = "us-nyc-04.dsvpn.net",
                protocol = VpnProtocol.WIREGUARD
            ),
            VpnProfile(
                id = "2",
                name = "EU-West-Core",
                address = "10.0.0.55",
                protocol = VpnProtocol.OPENVPN
            ),
            VpnProfile(
                id = "3",
                name = "Home Network",
                address = "vpn.mydomain.com",
                protocol = VpnProtocol.IPSEC
            )
        )
    }
}
