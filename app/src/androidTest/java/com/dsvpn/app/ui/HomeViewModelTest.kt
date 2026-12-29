package com.dsvpn.app.ui

import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.ui.home.HomeViewModel
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class HomeViewModelTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var repository: VpnRepository

    @Before
    fun setUp() = runBlocking {
        hiltRule.inject()
        repository.upsertProfile(VpnProfile(PROFILE_ID, "test", "example.com"))
        repository.selectActiveProfile(PROFILE_ID)
    }

    @After
    fun tearDown() = runBlocking { repository.deleteProfile(PROFILE_ID) }

    @Test
    fun noticesAKeyAddedToAnExistingProfile() = runBlocking {
        val viewModel = HomeViewModel(repository)
        val home = viewModel.uiState.launchIn(this)
        val before = withTimeout(5_000) { viewModel.uiState.first { it.activeProfile?.id == PROFILE_ID } }
        assertFalse(before.canConnect)

        assertTrue(repository.saveKey(PROFILE_ID, ByteArray(32) { 1 }))
        withTimeout(3_000) { viewModel.uiState.first { it.canConnect } }
        home.cancel()
    }

    @Test
    fun staysLoadingUntilTheStoredProfileAndKeyAreKnown() = runBlocking {
        assertTrue(repository.saveKey(PROFILE_ID, ByteArray(32) { 1 }))
        val first = withTimeout(5_000) { HomeViewModel(repository).uiState.first { !it.isLoading } }
        assertTrue(first.canConnect)
    }

    private companion object {
        const val PROFILE_ID = "home-test"
    }
}
