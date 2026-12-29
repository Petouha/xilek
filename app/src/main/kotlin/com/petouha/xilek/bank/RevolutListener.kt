package com.petouha.xilek.bank

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.petouha.xilek.XilekApp
import com.petouha.xilek.budget.notePayment
import com.petouha.xilek.budget.noteUnread
import com.petouha.xilek.ui.preferences
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Whether the user wants their Revolut payments noted, and whether Android lets the app see them. */
object Revolut {
    private const val SINCE = "revolut_since"
    private const val HANDLED = "revolut_handled"

    fun component(context: Context) = ComponentName(context, RevolutListener::class.java)

    /** When the user turned it on, or null when it is off. What was announced before may already be noted by hand. */
    private fun since(context: Context): Long? = preferences(context).getLong(SINCE, 0).takeIf { it > 0 }

    fun isOn(context: Context): Boolean = since(context) != null

    fun turn(context: Context, on: Boolean) {
        val edit = preferences(context).edit()
        if (on) edit.putLong(SINCE, System.currentTimeMillis()) else edit.remove(SINCE).remove(HANDLED)
        edit.apply()
        // Off, the app no longer receives anything, even if Android still allows it.
        connect(context)
        if (!on) RevolutListener.connected?.requestUnbind()
    }

    /** Android can stop calling the app, and does not always start again by itself. */
    fun connect(context: Context) {
        if (isOn(context) && allowed(context) && RevolutListener.connected == null) NotificationListenerService.requestRebind(component(context))
    }

    /** Only Android's own screen can change this. */
    fun allowed(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(context))

    /** Notes what [posted] says about money, once. */
    internal fun read(context: Context, posted: StatusBarNotification) {
        // First of all: Android hands over those of every app.
        if (posted.packageName != REVOLUT) return
        val since = since(context) ?: return
        if (posted.postTime < since) return
        // The header of a group can repeat what one of its notifications says.
        if (posted.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = posted.notification.extras
        val text = extras.getCharSequence(Notification.EXTRA_TEXT) ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val message = readNotification(posted.packageName, title, text.toString()) ?: return

        val store = (context.applicationContext as XilekApp).store
        // Nowhere to note it: it is read again once a month is under way, if it is still on the phone.
        if (store.budget.month == null) return
        val handled = decodeHandled(preferences(context).getString(HANDLED, "").orEmpty())
        val new = Handled(posted.key.hashCode(), posted.postTime)
        if (handled.holds(new)) return
        val at = Instant.ofEpochMilli(posted.postTime).atZone(ZoneId.systemDefault())
        val time = at.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
        store.update {
            when (message) {
                is BankMessage.Payment -> it.notePayment(message.amount, message.merchant, at.toLocalDate(), time)
                is BankMessage.NotUnderstood -> it.noteUnread(title, text.toString(), at.toLocalDate(), time)
            }
        }
        // Written at once: killed in between, the app would count the payment again.
        preferences(context).edit().putString(HANDLED, handled.with(new).encoded()).commit()
    }
}

/** Android calls it for each notification, once the user has allowed it in the phone settings. */
class RevolutListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = this
        if (!Revolut.isOn(this)) return requestUnbind()
        // What came while the app was not listening, during an update for example, and is still on the phone.
        activeNotifications.orEmpty().filter { it.packageName == REVOLUT }.sortedBy { it.postTime }.forEach { Revolut.read(this, it) }
    }

    override fun onListenerDisconnected() {
        connected = null
        Revolut.connect(this)
    }

    override fun onNotificationPosted(posted: StatusBarNotification) = Revolut.read(this, posted)

    companion object {
        internal var connected: RevolutListener? = null
            private set
    }
}
