package com.mrdineshpathro.fileforge.di

import com.mrdineshpathro.fileforge.core.updater.PackageInstallerUpdateInstaller
import com.mrdineshpathro.fileforge.core.updater.UpdateInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object InstallerModule {

    @Provides
    @Singleton
    fun provideInstaller(impl: PackageInstallerUpdateInstaller): UpdateInstaller = impl
}
