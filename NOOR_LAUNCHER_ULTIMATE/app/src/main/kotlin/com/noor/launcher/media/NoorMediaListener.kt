package com.noor.launcher.media

import android.service.notification.NotificationListenerService

/**
 * Holds one thing: the access Android asks of an app that wants to follow other apps' media
 * sessions (what plays, its artwork, play and pause). The Control Center uses that access through
 * MediaSessionManager; this service itself reads no notification.
 *
 * The user turns it on, and off, in Android's notification access settings (NOOR's settings,
 * Control Center, "Show what is playing"). Once Android connects it, it asks to be unbound: the
 * access stays granted, but no notification ever reaches NOOR and nothing stays running for it.
 * Android binds it again after a restart, and it lets go again.
 */
class NoorMediaListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        requestUnbind()
    }
}
