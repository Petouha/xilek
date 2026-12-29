package com.petouha.xilek.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.petouha.diode.Diode
import com.petouha.diode.DiodeCard
import com.petouha.diode.DiodeShapes
import com.petouha.diode.DiodeSpace
import com.petouha.diode.DiodeSwitchRow
import com.petouha.diode.DiodeText
import com.petouha.diode.ValueRow
import com.petouha.xilek.R
import com.petouha.xilek.reminder.Reminder
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The evening reminder: on or off, and its hour. Android is only asked for its permission once it is turned on. */
@Composable
fun ReminderRow() {
    val context = LocalContext.current
    var hour by remember { mutableStateOf(Reminder.hour(context)) }
    var refused by remember { mutableStateOf(false) }
    val choose = { chosen: LocalTime? ->
        Reminder.choose(context, chosen)
        hour = chosen
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        refused = !granted
        if (granted) choose(Reminder.Usual)
    }
    val turn = { on: Boolean ->
        when {
            !on -> choose(null)
            Reminder.mustAsk(context) -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            // Android 12 does not ask, but the user may have silenced the app.
            !Reminder.allowed(context) -> refused = true
            else -> choose(Reminder.Usual)
        }
    }
    DiodeCard {
        DiodeSwitchRow(
            stringResource(R.string.remind_me),
            hour != null,
            turn,
            Modifier.clip(DiodeShapes.inner).background(Diode.colors.card).padding(horizontal = DiodeSpace.insideCard),
        )
        hour?.let { at ->
            ValueRow(stringResource(R.string.reminder_hour), at.spoken(context), stringResource(R.string.reminder_note)) {
                TimePickerDialog(context, { _, h, m -> choose(LocalTime.of(h, m)) }, at.hour, at.minute, DateFormat.is24HourFormat(context)).show()
            }
        }
        // Silenced since: the switch says on, and nothing would come.
        if (refused || (hour != null && !Reminder.allowed(context))) {
            ValueRow(stringResource(R.string.notifications_off), "", stringResource(R.string.notifications_off_note)) {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        }
    }
}

private fun LocalTime.spoken(context: Context): String =
    format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", AppLanguage.current.locale))
