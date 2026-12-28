package com.dsvpn.app.ui

import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.dsvpn.app.data.PskStore
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.ui.editprofile.EditProfileUiState
import com.dsvpn.app.ui.editprofile.EditProfileViewModel
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class EditProfileViewModelTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var repository: VpnRepository

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = ViewModelStore()
    private val oldKey = ByteArray(32) { 1 }
    private val newKey = ByteArray(32) { 2 }

    @Before
    fun setUp() = runBlocking {
        hiltRule.inject()
        repository.upsertProfile(VpnProfile(PROFILE_ID, "test", "example.com"))
        assertTrue(repository.saveKey(PROFILE_ID, oldKey))
    }

    @After
    fun tearDown() = runBlocking { repository.deleteProfile(PROFILE_ID) }

    @Test
    fun importedKeyIsDiscardedWithoutSaving() = runBlocking {
        val viewModel = open()
        onMain { viewModel.importKeyText(newKey.base64()) }
        assertEquals(PskStore.fingerprintOf(newKey), viewModel.uiState.value.keyFingerprint)

        onMain { store.clear() }
        assertEquals(PskStore.fingerprintOf(oldKey), repository.keyFingerprint(PROFILE_ID))
    }

    @Test
    fun saveSurvivesLeavingTheScreen() = runBlocking {
        val viewModel = open()
        onMain {
            viewModel.importKeyText(newKey.base64())
            viewModel.onNameChange("renamed")
            viewModel.save()
            store.clear()
        }
        withTimeout(5_000) {
            repository.profiles.first { list -> list.any { it.id == PROFILE_ID && it.name == "renamed" } }
        }
        assertEquals(PskStore.fingerprintOf(newKey), repository.keyFingerprint(PROFILE_ID))
    }

    @Test
    fun saveReportsWhenItIsDone() = runBlocking {
        val viewModel = open()
        onMain { viewModel.save() }
        withTimeout(5_000) { viewModel.uiState.first { it.isSaved } }
        assertNotNull(repository.getProfile(PROFILE_ID))
    }

    @Test
    fun keyFilesAreAcceptedAndOversizedOnesRejected() = runBlocking {
        val viewModel = open()
        val file = File(context.cacheDir, "test.key")
        try {
            file.writeBytes(newKey)
            onMain { viewModel.importKeyFile(Uri.fromFile(file)) }
            withTimeout(5_000) {
                viewModel.uiState.first { it.keyFingerprint == PskStore.fingerprintOf(newKey) }
            }

            file.writeBytes(ByteArray(5_000_000))
            onMain { viewModel.importKeyFile(Uri.fromFile(file)) }
            withTimeout(5_000) { viewModel.uiState.first { it.keyError != null } }
            assertEquals(PskStore.fingerprintOf(newKey), viewModel.uiState.value.keyFingerprint)
        } finally {
            file.delete()
        }
    }

    @Test
    fun invalidFieldsBlockSaving() {
        val valid = EditProfileUiState(name = "test", serverAddress = "example.com")
        assertTrue(valid.isSaveEnabled)
        assertTrue(valid.copy(port = "", localTunIp = "", remoteTunIp = "", dnsServers = "").isSaveEnabled)
        assertTrue(valid.copy(dnsServers = "1.1.1.1, 2606:4700:4700::1111").isSaveEnabled)

        for (port in listOf("0", "65536", "99999999999")) {
            assertNotNull(port, valid.copy(port = port).portError)
        }
        for (ip in listOf("192.168.192", "192.168.192.256", "127.0.0.1", "0.0.0.0", "example.com", "fe80::1")) {
            assertNotNull(ip, valid.copy(localTunIp = ip).localTunIpError)
            assertNotNull(ip, valid.copy(remoteTunIp = ip).remoteTunIpError)
        }
        for (dns in listOf("9.9.9.9 1.1.1.1", "dns.quad9.net", "127.0.0.1", "9.9.9.9, nope")) {
            assertNotNull(dns, valid.copy(dnsServers = dns).dnsServersError)
            assertFalse(dns, valid.copy(dnsServers = dns).isSaveEnabled)
        }
        assertNull(valid.dnsServersError)
    }

    private suspend fun open(): EditProfileViewModel {
        val viewModel = EditProfileViewModel(context, repository)
        onMain {
            store.put("test", viewModel)
            viewModel.initialize(PROFILE_ID)
        }
        withTimeout(5_000) { viewModel.uiState.first { it.hasKey } }
        return viewModel
    }

    private suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main.immediate) { block() }

    private fun ByteArray.base64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private companion object {
        const val PROFILE_ID = "edit-profile-test"
    }
}
