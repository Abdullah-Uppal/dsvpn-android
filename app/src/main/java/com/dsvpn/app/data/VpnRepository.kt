package com.dsvpn.app.data

import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import kotlinx.coroutines.flow.StateFlow

/**
 * Source of truth for VPN profiles and the current connection state.
 * Backed by [FakeVpnRepository] for this scaffold; swap in a real
 * implementation (e.g. talking to a VpnService) without touching UI code.
 */
interface VpnRepository {
    val profiles: StateFlow<List<VpnProfile>>
    val activeProfileId: StateFlow<String?>
    val connectionState: StateFlow<ConnectionState>

    suspend fun toggleConnection()
    fun selectActiveProfile(id: String)
    fun getProfile(id: String): VpnProfile?
    fun upsertProfile(profile: VpnProfile)
    fun deleteProfile(id: String)
    fun createProfileId(): String
}
