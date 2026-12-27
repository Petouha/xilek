package com.petouha.xilek.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import com.petouha.diode.LightColors
import com.petouha.xilek.MainActivity
import com.petouha.xilek.R
import com.petouha.xilek.XilekApp
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.ui.AppLanguage
import com.petouha.xilek.ui.preferences
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * "Nothing noted today?", in the evening, for the user who asked for it. The phone does it alone, offline.
 * It never shows an amount: a notification can be read on a locked screen.
 */
object Reminder {
    private const val KEY = "reminder"
    private const val CHANNEL = "reminder"
    private const val ID = 1
    val Usual: LocalTime = LocalTime.of(21, 0)

    /** The hour the user picked, or null when the reminder is off. */
    fun hour(context: Context): LocalTime? = preferences(context).getString(KEY, null)?.let(LocalTime::parse)

    fun choose(context: Context, hour: LocalTime?) {
        preferences(context).edit().putString(KEY, hour?.toString()).apply()
        if (hour == null) hide(context)
        plan(context)
    }

    /** False when Android would keep the notification to itself. */
    fun allowed(context: Context): Boolean = notifications(context).areNotificationsEnabled()

    /** Whether Android has to ask the user first. Before Android 13, it does not. */
    fun mustAsk(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Sets the next alarm. A few minutes late is fine, which spares asking for exact alarms. */
    fun plan(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val alarm = evening(context)
        val hour = hour(context) ?: return alarms.cancel(alarm)
        val next = nextEvening(LocalDateTime.now(), hour).atZone(ZoneId.systemDefault()).toInstant()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarm)
    }

    /** An expense was just noted: the question no longer stands. */
    fun update(context: Context, budget: Budget) {
        if (hour(context) != null && !budget.nothingNotedOn(LocalDate.now())) hide(context)
    }

    fun hide(context: Context) = notifications(context).cancel(ID)

    internal fun show(context: Context) {
        if (!allowed(context)) return
        val texts = context.createConfigurationContext(AppLanguage.configuration())
        // No sound: it is there when the user looks, and does not call.
        val channel = NotificationChannel(CHANNEL, texts.getString(R.string.reminder), NotificationManager.IMPORTANCE_LOW)
        notifications(context).createNotificationChannel(channel)
        val add = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_ADD).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val midnight = LocalDate.now().plusDays(1).atStartOfDay()
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(LightColors.signal.toArgb())
            .setContentTitle(texts.getString(R.string.reminder_title))
            .setContentText(texts.getString(R.string.reminder_text))
            .setContentIntent(add)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_REMINDER)
            // Tomorrow, "today" would be wrong.
            .setTimeoutAfter(Duration.between(LocalDateTime.now(), midnight).toMillis())
            .build()
        notifications(context).notify(ID, notification)
    }

    private fun notifications(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun evening(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_EVENING),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** The evening alarm, and what makes Android forget the alarm or the clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminder.plan(context)
        val budget = (context.applicationContext as XilekApp).store.budget
        if (intent.action == ACTION_EVENING && Reminder.hour(context) != null && budget.nothingNotedOn(LocalDate.now())) Reminder.show(context)
    }

    companion object {
        const val ACTION_EVENING = "com.petouha.xilek.EVENING"
    }
}
