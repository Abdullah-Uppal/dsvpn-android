package com.dsvpn.app.di

import com.dsvpn.app.data.DsvpnRepository
import com.dsvpn.app.data.VpnRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindVpnRepository(impl: DsvpnRepository): VpnRepository
}
