package com.dsvpn.app.di

import com.dsvpn.app.data.FakeVpnRepository
import com.dsvpn.app.data.VpnRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds [VpnRepository] to [FakeVpnRepository] for this scaffold.
 * Swap the binding for a real implementation without touching any call sites.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindVpnRepository(impl: FakeVpnRepository): VpnRepository
}
