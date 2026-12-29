package com.petouha.xilek.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.petouha.diode.Diode
import com.petouha.diode.DiodeCard
import com.petouha.diode.DiodeShapes
import com.petouha.diode.DiodeSpace
import com.petouha.diode.DiodeSwitchRow
import com.petouha.diode.DiodeText
import com.petouha.diode.ValueRow
import com.petouha.xilek.R
import com.petouha.xilek.bank.Revolut

/** Reading Revolut payments: on or off, and what Android still asks for. */
@Composable
fun RevolutRow() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Revolut.isOn(context)) }
    var allowed by remember { mutableStateOf(Revolut.allowed(context)) }
    // The answer is given in the phone settings: read again on the way back.
    LifecycleResumeEffect(Unit) {
        allowed = Revolut.allowed(context)
        onPauseOrDispose {}
    }
    DiodeCard {
        DiodeSwitchRow(
            stringResource(R.string.note_revolut),
            on,
            {
                Revolut.turn(context, it)
                on = it
                if (it && !allowed) askForAccess(context)
            },
            Modifier.clip(DiodeShapes.inner).background(Diode.colors.card).padding(horizontal = DiodeSpace.insideCard),
        )
        if (on && !allowed) {
            ValueRow(stringResource(R.string.access_missing), "", stringResource(R.string.access_missing_note)) { askForAccess(context) }
            ValueRow(stringResource(R.string.access_refused), "", stringResource(R.string.access_refused_note)) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
    }
    DiodeText(stringResource(R.string.revolut_privacy), Diode.type.support, color = Diode.colors.textMuted)
}

private fun askForAccess(context: Context) = try {
    context.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Revolut.component(context).flattenToString()),
    )
} catch (e: ActivityNotFoundException) {
    // Some phones only have the list of every app.
    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
}
