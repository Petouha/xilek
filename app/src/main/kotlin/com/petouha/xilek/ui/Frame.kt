package com.petouha.xilek.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.xilek.R

/** What every page shares: the bar, the sheets and undo. Only the page slides. */
@Composable
fun Frame(shell: Shell, page: Route, content: @Composable ColumnScope.(Route) -> Unit) {
    DiodePages(
        page,
        depth = {
            when (it.place) {
                Place.Month -> 0
                Place.PastMovements -> 2
                else -> 1
            }
        },
        bottomBar = {
            FloatingBar(
                listOf(
                    BarItem(DiodeGlyph.Home, stringResource(R.string.the_month), page.place == Place.Month) { shell.goHome() },
                    BarItem(DiodeGlyph.Chart, stringResource(R.string.history), page.place == Place.History || page.place == Place.PastMovements) { shell.goToHistory() },
                    BarItem(DiodeGlyph.Settings, stringResource(R.string.settings), page.place == Place.Settings) { shell.goToSettings() },
                ),
                DiodeGlyph.Plus,
                stringResource(R.string.add),
            ) { shell.add() }
        },
        overlay = {
            UndoLast(shell)
            Sheets(shell)
            with(shell.editor) { Host() }
        },
        content = content,
    )
}

@Composable
private fun BoxScope.UndoLast(shell: Shell) {
    // The text stays while the bar fades out.
    val shown = remember { arrayOfNulls<Undo>(1) }
    shell.undo?.let { shown[0] = it }
    val action = stringResource(R.string.undo).takeIf { shown[0]?.before != null }
    UndoBar(shell.undo != null, shown[0]?.message.orEmpty(), action) { shell.undoLast() }
}

@Composable
fun BackHeader(title: String, onBack: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) DiodeIconButton(DiodeGlyph.ChevronLeft, stringResource(R.string.back), onBack)
        DiodeText(title, Diode.type.title, Modifier.weight(1f))
    }
}

/** The name of a group of rows, above it. */
@Composable
fun GroupLabel(text: String) = DiodeText(text, Diode.type.support, Modifier.padding(top = 12.dp), Diode.colors.textMuted)
