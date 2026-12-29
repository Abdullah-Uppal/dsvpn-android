package com.dsvpn.app.data

import android.content.Intent
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DisconnectInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface VpnRepository {
    val profiles: StateFlow<List<VpnProfile>>
    val activeProfileId: StateFlow<String?>
    val connectionState: StateFlow<ConnectionState>

    val lastDisconnect: StateFlow<DisconnectInfo?>

    fun consentIntent(): Intent?

    fun connect()
    fun disconnect()

    /** Restarts the running tunnel so that it picks up changes to its profile. */
    suspend fun reconnect()

    suspend fun toggleConnection()

    suspend fun awaitProfilesLoaded()
    suspend fun selectActiveProfile(id: String)
    fun getProfile(id: String): VpnProfile?
    suspend fun upsertProfile(profile: VpnProfile)
    suspend fun deleteProfile(id: String)
    fun createProfileId(): String

    suspend fun saveKey(profileId: String, psk: ByteArray): Boolean
    fun hasKey(profileId: String): Flow<Boolean>

    suspend fun keyFingerprint(profileId: String): String?
}
