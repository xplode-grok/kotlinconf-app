package org.jetbrains.kotlinconf.di

import com.mmk.kmpnotifier.notification.configuration.NotificationPlatformConfiguration
import com.russhwolf.settings.ObservableSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import org.jetbrains.kotlinconf.EmptyLocalNotificationService
import org.jetbrains.kotlinconf.LocalNotificationService
import org.jetbrains.kotlinconf.storage.createSettings
import org.jetbrains.kotlinconf.storage.jvmFilesDir

@BindingContainer
@ContributesTo(AppScope::class)
object JvmBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideSettings(): ObservableSettings = createSettings()

    @Provides
    @SingleIn(AppScope::class)
    @FileStorageDir
    fun provideFileStorageDir(): String = jvmFilesDir().absolutePath

    @Provides
    @SingleIn(AppScope::class)
    fun provideLocalNotificationService(): LocalNotificationService = EmptyLocalNotificationService()

    @Provides
    @SingleIn(AppScope::class)
    fun provideNotificationPlatformConfiguration(): NotificationPlatformConfiguration =
        NotificationPlatformConfiguration.Desktop(
            showPushNotification = false,
            notificationIconPath = null,
        )
}
