package com.petouha.xilek.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.petouha.diode.DiodeCard
import com.petouha.diode.ValueRow
import com.petouha.xilek.R
import com.petouha.xilek.update.Release
import com.petouha.xilek.update.UpdateState
import com.petouha.xilek.update.Updater

/** One row that says where the update is, and takes the next step when touched. */
@Composable
fun UpdateRow() {
    val context = LocalContext.current
    val version = Updater.version(context)
    val state = Updater.state
    DiodeCard {
        when (state) {
            is UpdateState.Found -> ValueRow(
                stringResource(R.string.install_version, state.release.version),
                size(state.release),
                stringResource(if (state.failed) R.string.update_failed else R.string.install_note),
            ) { Updater.install(context, state.release) }
            is UpdateState.Downloading -> ValueRow(
                stringResource(R.string.install_version, state.release.version),
                "${state.percent} %",
                stringResource(R.string.downloading),
            ) {}
            else -> ValueRow(
                stringResource(R.string.look_for_update),
                "",
                when (state) {
                    UpdateState.Looking -> stringResource(R.string.looking)
                    UpdateState.UpToDate -> stringResource(R.string.up_to_date, version)
                    UpdateState.Unreachable -> stringResource(R.string.unreachable)
                    else -> stringResource(R.string.update_note, version)
                },
            ) { Updater.look(context) }
        }
    }
}

@Composable
private fun size(release: Release) = stringResource(R.string.megabytes, "%.1f".format(AppLanguage.current.locale, release.bytes / 1e6))
