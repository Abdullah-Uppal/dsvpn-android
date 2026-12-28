package com.dsvpn.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dsvpn.app.data.model.VpnProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(name = "profiles")

@Singleton
class ProfileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pskStore: PskStore
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _profiles = MutableStateFlow<List<VpnProfile>>(emptyList())
    val profiles: StateFlow<List<VpnProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val hydration = scope.launch { hydrate() }

    /** Changes made before the stored profiles load would be overwritten by them, or overwrite them. */
    suspend fun awaitLoaded() = hydration.join()

    private suspend fun hydrate() {
        val preferences = context.profileDataStore.data.first()
        _profiles.value = preferences[PROFILES_KEY]
            ?.let { runCatching { json.decodeFromString<List<VpnProfile>>(it) }.getOrNull() }
            .orEmpty()
        _activeProfileId.value = preferences[ACTIVE_KEY]
            ?.takeIf { id -> _profiles.value.any { it.id == id } }
            ?: _profiles.value.firstOrNull()?.id
    }

    fun getProfile(id: String): VpnProfile? = _profiles.value.firstOrNull { it.id == id }

    fun createProfileId(): String = UUID.randomUUID().toString()

    suspend fun upsert(profile: VpnProfile) {
        awaitLoaded()
        val updated = _profiles.value.toMutableList()
        val index = updated.indexOfFirst { it.id == profile.id }
        if (index >= 0) updated[index] = profile else updated += profile
        persist(updated, _activeProfileId.value ?: profile.id)
    }

    suspend fun delete(id: String) {
        awaitLoaded()
        val updated = _profiles.value.filterNot { it.id == id }
        val active = _activeProfileId.value.takeIf { it != id } ?: updated.firstOrNull()?.id
        persist(updated, active)
        pskStore.delete(id)
    }

    suspend fun setActive(id: String) {
        awaitLoaded()
        if (_profiles.value.none { it.id == id }) return
        persist(_profiles.value, id)
    }

    private suspend fun persist(profiles: List<VpnProfile>, activeId: String?) {
        _profiles.value = profiles
        _activeProfileId.value = activeId
        context.profileDataStore.edit { preferences ->
            preferences[PROFILES_KEY] = json.encodeToString(profiles)
            if (activeId == null) {
                preferences.remove(ACTIVE_KEY)
            } else {
                preferences[ACTIVE_KEY] = activeId
            }
        }
    }

    private companion object {
        val PROFILES_KEY = stringPreferencesKey("profiles")
        val ACTIVE_KEY = stringPreferencesKey("active_profile_id")
    }
}
