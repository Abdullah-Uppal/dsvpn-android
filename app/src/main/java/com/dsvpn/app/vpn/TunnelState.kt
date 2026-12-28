package com.dsvpn.app.vpn

import com.dsvpn.app.data.model.ConnectionState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class TunnelState @Inject constructor() {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _lastDisconnect = MutableStateFlow<DisconnectInfo?>(null)
    val lastDisconnect: StateFlow<DisconnectInfo?> = _lastDisconnect.asStateFlow()

    fun update(state: ConnectionState) {
        _connectionState.value = state
    }

    fun recordStopped(info: DisconnectInfo) {
        _lastDisconnect.value = info
        _connectionState.value = ConnectionState.Disconnected
    }

    fun clearDisconnect() {
        _lastDisconnect.value = null
    }
}
