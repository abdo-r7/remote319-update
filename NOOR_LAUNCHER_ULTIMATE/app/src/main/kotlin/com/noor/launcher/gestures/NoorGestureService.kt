package com.noor.launcher.gestures

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.noor.launcher.core.data.system.AccessibilityGestureService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * NOOR's optional gesture service ([com.noor.launcher.core.data.system.GestureService]).
 *
 * Android runs it only while the user has it switched on in the accessibility settings. Its
 * configuration (res/xml/noor_gesture_service.xml) asks for no accessibility events and no
 * access to window content, so Android sends it nothing about the screen: all it does is perform
 * the global action a home gesture asks for — open the notification shade or Quick Settings, or
 * lock the screen.
 */
@AndroidEntryPoint
class NoorGestureService : AccessibilityService(), AccessibilityGestureService.Connection {

    @Inject
    lateinit var gestures: AccessibilityGestureService

    public override fun onServiceConnected() {
        super.onServiceConnected()
        gestures.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        gestures.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        gestures.detach(this)
        super.onDestroy()
    }

    override fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    override fun stop() = disableSelf()

    /** Never called: the service asks for no event types. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
