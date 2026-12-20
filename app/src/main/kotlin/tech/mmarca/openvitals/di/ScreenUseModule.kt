package tech.mmarca.openvitals.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import tech.mmarca.openvitals.features.journal.ScreenUseSource
import tech.mmarca.openvitals.features.journal.UsageStatsScreenUseSource

/** The journal's view of the phone's screen events, behind an interface so tests can fake it. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ScreenUseModule {

    @Binds
    abstract fun bindScreenUseSource(impl: UsageStatsScreenUseSource): ScreenUseSource
}
