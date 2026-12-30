package com.petouha.xilek.simulator

import android.app.Activity
import android.app.UiModeManager
import android.os.Handler
import android.os.Looper
import java.io.File
import javax.annotation.Priority
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.internal.ClassTracker
import org.robolectric.internal.ShadowProvider
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowUIModeManager
import org.robolectric.util.ReflectionHelpers

/** Replaces three behaviors of Robolectric 4.18, made for tests, that get in the way of using the app. */
@Priority(1)
class PhoneShadows : ShadowProvider {
    override fun reset(classTracker: ClassTracker) {}
    override fun getProvidedPackageNames() = emptyArray<String>()
    override fun getShadows(): Collection<Map.Entry<String, String>> = mapOf(
        "android.app.Activity" to "com.petouha.xilek.simulator.PhoneActivity",
        "android.app.UiModeManager" to "com.petouha.xilek.simulator.PhoneTheme",
        "android.app.ContextImpl" to "com.petouha.xilek.simulator.PhoneStorage",
    ).entries
}

/** The app recreates its screen to change language: Robolectric waits there for an image that never comes, and crashes. */
@Implements(Activity::class)
class PhoneActivity : ShadowActivity() {
    @RealObject private lateinit var activity: Activity

    @Implementation
    public override fun recreate() {
        val controller = ReflectionHelpers.getField<ActivityController<*>>(this, "controller")
        Handler(Looper.getMainLooper()).post {
            // The new screen is made from the settings of the old one, which has not heard of a new theme.
            val phone = RuntimeEnvironment.getApplication().resources
            @Suppress("DEPRECATION")
            activity.resources.updateConfiguration(phone.configuration, phone.displayMetrics)
            // The clock of the simulator stands still during this task, and the next image is due later: the
            // new screen waits for it in the message queue, where this one makes the time pass.
            Handler(Looper.getMainLooper()).post { ShadowSystemClock.advanceBy(ShadowChoreographer.getFrameDelay().multipliedBy(2)) }
            controller.recreate()
        }
    }
}

/** Robolectric remembers the theme an app asks for, without applying it. */
@Implements(UiModeManager::class)
class PhoneTheme : ShadowUIModeManager() {
    @Implementation(minSdk = 31)
    public override fun setApplicationNightMode(mode: Int) {
        super.setApplicationNightMode(mode)
        // The simulated phone itself is light: "like the phone" means light too.
        val dark = mode == UiModeManager.MODE_NIGHT_YES
        if (dark == Phone.dark) return
        Phone.dark = dark
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        PhoneScreens.current?.recreate()
    }
}

/** The data of the app would go to a folder that is thrown away. */
@Implements(className = "android.app.ContextImpl")
class PhoneStorage : ShadowContextImpl() {
    @Implementation(minSdk = 24)
    fun getDataDir(): File = Phone.data.also { if (System.getProperty("xilek.payments") != null) writeFakePayments(it) }
}

internal object PhoneScreens {
    /** The screen in front: the app has a single one. */
    val current: Activity?
        get() = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).firstOrNull()
}
