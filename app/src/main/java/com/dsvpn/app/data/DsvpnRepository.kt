package com.dsvpn.app.data

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DisconnectInfo
import com.dsvpn.app.vpn.DsvpnVpnService
import com.dsvpn.app.vpn.TunnelState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Singleton
class DsvpnRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileRepository: ProfileRepository,
    private val pskStore: PskStore,
    private val tunnelState: TunnelState
) : VpnRepository {

    override val profiles: StateFlow<List<VpnProfile>> = profileRepository.profiles
    override val activeProfileId: StateFlow<String?> = profileRepository.activeProfileId
    override val connectionState: StateFlow<ConnectionState> = tunnelState.connectionState
    override val lastDisconnect: StateFlow<DisconnectInfo?> = tunnelState.lastDisconnect

    override fun consentIntent(): Intent? = VpnService.prepare(context)

    override fun connect() {
        connect(activeProfileId.value ?: return)
    }

    private fun connect(profileId: String) {
        ContextCompat.startForegroundService(
            context,
            DsvpnVpnService.connectIntent(context, profileId)
        )
    }

    override fun disconnect() {
        if (!connectionState.value.isEngaged) return
        context.startService(DsvpnVpnService.disconnectIntent(context))
    }

    // Leaving the screen halfway must not leave the VPN off.
    override suspend fun reconnect() = withContext(NonCancellable) {
        val profileId = connectionState.value.activeProfileId ?: return@withContext
        disconnect()
        connectionState.first { !it.isEngaged }
        connect(profileId)
    }

    override suspend fun toggleConnection() {
        if (connectionState.value.isEngaged) disconnect() else connect()
    }

    override suspend fun awaitProfilesLoaded() = profileRepository.awaitLoaded()

    override suspend fun selectActiveProfile(id: String) = profileRepository.setActive(id)

    override fun getProfile(id: String): VpnProfile? = profileRepository.getProfile(id)

    override suspend fun upsertProfile(profile: VpnProfile) = profileRepository.upsert(profile)

    override suspend fun deleteProfile(id: String) = withContext(NonCancellable) {
        if (connectionState.value.activeProfileId == id) disconnect()
        profileRepository.delete(id)
    }

    override fun createProfileId(): String = profileRepository.createProfileId()

    override suspend fun saveKey(profileId: String, psk: ByteArray): Boolean =
        pskStore.save(profileId, psk)

    override fun hasKey(profileId: String): Flow<Boolean> = pskStore.hasKey(profileId)

    override suspend fun keyFingerprint(profileId: String): String? =
        pskStore.fingerprint(profileId)
}
