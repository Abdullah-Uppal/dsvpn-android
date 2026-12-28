package com.dsvpn.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dsvpn.app.vpn.DsvpnConstants
import com.dsvpn.app.vpn.crypto.Charm
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.pskDataStore: DataStore<Preferences> by preferencesDataStore(name = "psk")

@Singleton
class PskStore @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun save(profileId: String, psk: ByteArray): Boolean {
        if (psk.size != DsvpnConstants.KEY_LEN) return false

        return try {
            val blob = encrypt(psk)
            context.pskDataStore.edit { it[key(profileId)] = blob.toBase64() }
            true
        } catch (error: GeneralSecurityException) {
            Log.e(TAG, "couldn't encrypt the key", error)
            false
        } catch (error: ProviderException) {
            Log.e(TAG, "the Android Keystore failed", error)
            false
        } catch (error: IOException) {
            Log.e(TAG, "couldn't write the key", error)
            false
        }
    }

    private fun encrypt(psk: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(psk)

        val blob = ByteArray(1 + iv.size + ciphertext.size)
        blob[0] = iv.size.toByte()
        iv.copyInto(blob, 1)
        ciphertext.copyInto(blob, 1 + iv.size)
        return blob
    }

    suspend fun load(profileId: String): ByteArray? {
        val stored = context.pskDataStore.data.first()[key(profileId)] ?: return null
        return runCatching {
            val blob = stored.fromBase64()
            val ivLength = blob[0].toInt()
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(
                    Cipher.DECRYPT_MODE,
                    wrappingKey(),
                    GCMParameterSpec(TAG_BITS, blob, 1, ivLength)
                )
            }
            cipher.doFinal(blob, 1 + ivLength, blob.size - 1 - ivLength)
        }.getOrNull()?.takeIf { it.size == DsvpnConstants.KEY_LEN }
    }

    fun hasKey(profileId: String): Flow<Boolean> =
        context.pskDataStore.data.map { it.contains(key(profileId)) }.distinctUntilChanged()

    suspend fun delete(profileId: String) {
        context.pskDataStore.edit { it.remove(key(profileId)) }
    }

    suspend fun fingerprint(profileId: String): String? = load(profileId)?.let { psk ->
        fingerprintOf(psk).also { Charm.memzero(psk) }
    }

    private fun wrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                // Background reconnects must read the key while the device is locked.
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKey()
    }

    private fun key(profileId: String) = stringPreferencesKey("psk_$profileId")

    companion object {
        fun fingerprintOf(psk: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(psk)
                .take(8).joinToString(":") { "%02x".format(it) }

        private const val TAG = "PskStore"
        private const val PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "dsvpn_psk_wrapping_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128

        private fun ByteArray.toBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

        private fun String.fromBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)
    }
}
