package com.noor.launcher.core.data.di

import com.noor.launcher.core.data.backup.BackupRepository
import com.noor.launcher.core.data.backup.DefaultBackupRepository
import com.noor.launcher.core.data.islamic.AdhkarRepository
import com.noor.launcher.core.data.islamic.AndroidIslamicAssets
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.islamic.RoomTasbihRepository
import com.noor.launcher.core.data.islamic.TasbihRepository
import com.noor.launcher.core.data.performance.AndroidStartupHistory
import com.noor.launcher.core.data.performance.StartupHistory
import com.noor.launcher.core.data.prayer.AlarmPrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.apps.AndroidIconRepository
import com.noor.launcher.core.data.apps.AppCategoryOverrides
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.apps.LauncherAppsRepository
import com.noor.launcher.core.data.apps.PackageManagerPresence
import com.noor.launcher.core.data.apps.PackagePresence
import com.noor.launcher.core.data.apps.LauncherShortcutsRepository
import com.noor.launcher.core.data.apps.RoomAppCategoryOverrides
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.data.apps.RoomHiddenAppsRepository
import com.noor.launcher.core.data.controls.AndroidDeviceControls
import com.noor.launcher.core.data.controls.AndroidMediaControls
import com.noor.launcher.core.data.controls.AndroidTorch
import com.noor.launcher.core.data.controls.DeviceControls
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.Torch
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.home.RoomHomeLayoutRepository
import com.noor.launcher.core.data.prayer.IcuHijriConverter
import com.noor.launcher.core.data.search.RoomSearchHistoryRepository
import com.noor.launcher.core.data.security.AndroidDeviceAuth
import com.noor.launcher.core.data.security.AndroidNoorPermissions
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.security.DeviceAuth
import com.noor.launcher.core.data.security.ElapsedClock
import com.noor.launcher.core.data.security.KeystorePepper
import com.noor.launcher.core.data.security.NoorAppLock
import com.noor.launcher.core.data.security.NoorPermissions
import com.noor.launcher.core.data.security.PinHasher
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.DataStoreSettingsRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AccessibilityGestureService
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.data.system.DefaultHomeManager
import com.noor.launcher.core.data.system.GestureService
import com.noor.launcher.core.data.system.LauncherAppActions
import com.noor.launcher.core.data.system.PackageManagerDefaultAppsResolver
import com.noor.launcher.core.data.system.RoleDefaultHomeManager
import com.noor.launcher.core.data.usage.RoomUsageRepository
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.data.tasks.RoomTasksRepository
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.data.widgets.AlarmManagerNextAlarm
import com.noor.launcher.core.data.widgets.AndroidBatteryStatus
import com.noor.launcher.core.data.widgets.AndroidWidgetHost
import com.noor.launcher.core.data.widgets.BatteryStatus
import com.noor.launcher.core.data.widgets.NextAlarmSource
import com.noor.launcher.core.data.widgets.RoomSmartToolsRepository
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface DataBindingsModule {
    @Binds fun apps(impl: LauncherAppsRepository): AppsRepository
    @Binds fun icons(impl: AndroidIconRepository): IconRepository
    @Binds fun layout(impl: RoomHomeLayoutRepository): HomeLayoutRepository
    @Binds fun usage(impl: RoomUsageRepository): UsageRepository
    @Binds fun settings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds fun hidden(impl: RoomHiddenAppsRepository): HiddenAppsRepository
    @Binds fun categoryOverrides(impl: RoomAppCategoryOverrides): AppCategoryOverrides
    @Binds fun shortcuts(impl: LauncherShortcutsRepository): ShortcutsRepository
    @Binds fun searchHistory(impl: RoomSearchHistoryRepository): SearchHistoryRepository
    @Binds fun defaultHome(impl: RoleDefaultHomeManager): DefaultHomeManager
    @Binds fun defaultApps(impl: PackageManagerDefaultAppsResolver): DefaultAppsResolver
    @Binds fun appActions(impl: LauncherAppActions): AppActions
    @Binds fun packagePresence(impl: PackageManagerPresence): PackagePresence
    @Binds fun gestureService(impl: AccessibilityGestureService): GestureService
    @Binds fun islamicAssets(impl: AndroidIslamicAssets): IslamicAssets
    @Binds fun quran(impl: AssetQuranRepository): QuranRepository
    @Binds fun adhkar(impl: AssetAdhkarRepository): AdhkarRepository
    @Binds fun tasbih(impl: RoomTasbihRepository): TasbihRepository
    @Binds fun prayerAlerts(impl: AlarmPrayerAlertScheduler): PrayerAlertScheduler
    @Binds fun smartTools(impl: RoomSmartToolsRepository): SmartToolsRepository
    @Binds fun battery(impl: AndroidBatteryStatus): BatteryStatus
    @Binds fun nextAlarm(impl: AlarmManagerNextAlarm): NextAlarmSource
    @Binds fun tasks(impl: RoomTasksRepository): TasksRepository
    @Binds fun deviceControls(impl: AndroidDeviceControls): DeviceControls
    @Binds fun torch(impl: AndroidTorch): Torch
    @Binds fun media(impl: AndroidMediaControls): MediaControls
    @Binds fun appLock(impl: NoorAppLock): AppLock
    @Binds fun deviceAuth(impl: AndroidDeviceAuth): DeviceAuth
    @Binds fun permissions(impl: AndroidNoorPermissions): NoorPermissions
    @Binds fun startupHistory(impl: AndroidStartupHistory): StartupHistory
    @Binds fun backup(impl: DefaultBackupRepository): BackupRepository
}

/** The lock's secrets, on their own so tests can use a hasher without the Android Keystore. */
@Module
@InstallIn(SingletonComponent::class)
object LockModule {
    @Provides
    @Singleton
    fun pinHasher(): PinHasher = PinHasher(KeystorePepper())

    @Provides
    fun elapsedClock(): ElapsedClock = ElapsedClock { android.os.SystemClock.elapsedRealtime() }
}

/** Android's widget hosting, on its own so tests can put a fake host in its place. */
@Module
@InstallIn(SingletonComponent::class)
interface WidgetHostModule {
    @Binds fun widgetHost(impl: AndroidWidgetHost): WidgetHost
}

@Module
@InstallIn(SingletonComponent::class)
object IslamicEngineModule {
    @Provides
    @Singleton
    fun hijriConverter(): HijriConverter = IcuHijriConverter()

    @Provides
    @Singleton
    fun prayerTimesCalculator(hijri: HijriConverter): PrayerTimesCalculator = PrayerTimesCalculator(hijri)
}
