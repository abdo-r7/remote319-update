package com.noor.launcher.core.common.di

import com.noor.launcher.core.common.device.AndroidDeviceConditions
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.common.time.SystemTimeSource
import com.noor.launcher.core.common.time.TimeSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface CommonBindingsModule {
    @Binds
    fun timeSource(impl: SystemTimeSource): TimeSource

    @Binds
    fun deviceConditions(impl: AndroidDeviceConditions): DeviceConditions
}
