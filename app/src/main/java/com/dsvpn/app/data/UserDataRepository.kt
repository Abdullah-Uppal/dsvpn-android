package com.dsvpn.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dsvpn.app.ui.settings.ThemeOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

interface UserDataRepository {
    val autoReconnectEnabled: Flow<Boolean>
    val killSwitchEnabled: Flow<Boolean>
    val theme: Flow<String>

    suspend fun setAutoReconnectEnabled(enabled: Boolean)
    suspend fun setKillSwitchEnabled(enabled: Boolean)
    suspend fun setTheme(theme: String)
}

@Singleton
class UserDataRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : UserDataRepository {

    private object PreferencesKeys {
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val KILL_SWITCH = booleanPreferencesKey("kill_switch")
        val THEME = stringPreferencesKey("theme")
    }

    override val autoReconnectEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.AUTO_RECONNECT] ?: true
    }

    override val killSwitchEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.KILL_SWITCH] ?: false
    }

    override val theme: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.THEME] ?: ThemeOptions.SYSTEM_DEFAULT
    }

    override suspend fun setAutoReconnectEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_RECONNECT] = enabled
        }
    }

    override suspend fun setKillSwitchEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.KILL_SWITCH] = enabled
        }
    }

    override suspend fun setTheme(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME] = theme
        }
    }
}
