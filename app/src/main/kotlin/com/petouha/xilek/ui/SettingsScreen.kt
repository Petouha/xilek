package com.petouha.xilek.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.clearMonth
import com.petouha.xilek.budget.editMonth
import com.petouha.xilek.budget.movePayday
import com.petouha.xilek.budget.notedThisMonth
import com.petouha.xilek.budget.reopened
import com.petouha.xilek.widget.BudgetWidget

@Composable
fun SettingsPage(shell: Shell, month: Month) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(ThemeChoice.current(context)) }
    // Each answer shows on the row that was touched: below the card, it could be out of sight.
    var exported by remember { mutableStateOf("") }
    var restored by remember { mutableStateOf("") }
    val export = rememberExport(shell) { exported = it }
    val restore = rememberRestore(shell) { restored = it }
    val payTitle = stringResource(R.string.pay)
    val saved = stringResource(R.string.change_saved)

    BackHeader(stringResource(R.string.settings), shell::back)
    DiodeCard {
        ValueRow(stringResource(R.string.paid), "", stringResource(R.string.paid_note, month.name.inSentence())) { shell.go(Route(Place.Paid)) }
        val reopened = shell.budget.reopened()
        if (reopened != null) {
            val name = reopened.month?.name.orEmpty()
            ValueRow(stringResource(R.string.reopen, name.inSentence()), "", stringResource(R.string.reopen_note, month.name.inSentence())) {
                shell.goHome()
                shell.change(shell.text(R.string.reopened, name)) { it.reopened() ?: it }
            }
        }
    }

    GroupLabel(stringResource(R.string.correct_month))
    DiodeCard {
        ValueRow(payTitle, Money.format(month.pay)) {
            shell.editor.open(
                AmountEdit(payTitle, month.pay) { cents ->
                    // A pay of zero is a typo, not a month without pay.
                    if (cents > 0) shell.change(saved) { b -> b.editMonth { it.copy(pay = cents) } }
                },
            )
        }
        ValueRow(stringResource(R.string.month_name), month.name) { shell.show(NameSheet(null, month.name)) }
        ValueRow(stringResource(R.string.paid_on), month.paidOn.spoken()) {
            pickDate(context, month.paidOn, to = shell.today) { date -> shell.change(saved) { it.movePayday(date) } }
        }
        ValueRow(stringResource(R.string.next_pay), month.nextPay.spoken()) {
            pickDate(context, month.nextPay, from = month.paidOn.plusDays(1)) { date ->
                shell.change(saved) { b -> b.editMonth { it.copy(nextPay = date) } }
            }
        }
        val noted = shell.budget.notedThisMonth().size
        if (noted > 0) {
            ValueRow(stringResource(R.string.clear_month), "", pluralStringResource(R.plurals.clear_month_note, noted, noted)) {
                // Where the result shows, next to the way back.
                shell.goHome()
                shell.change(shell.text(R.string.month_cleared, month.name)) { it.clearMonth() }
            }
        }
    }

    GroupLabel(stringResource(R.string.theme))
    SegmentedControl(
        listOf(stringResource(R.string.theme_phone), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
        theme.ordinal,
        {
            theme = ThemeChoice.entries[it]
            theme.apply(context)
        },
    )

    GroupLabel(stringResource(R.string.language))
    LanguageControl(shell.onLanguage)

    if (BudgetWidget.canBeAdded(context)) {
        GroupLabel(stringResource(R.string.home_screen))
        DiodeCard { ValueRow(stringResource(R.string.add_widget), "", stringResource(R.string.widget_note)) { BudgetWidget.offer(context) } }
    }

    GroupLabel(stringResource(R.string.revolut_payments))
    RevolutRow()

    GroupLabel(stringResource(R.string.reminder))
    ReminderRow()

    GroupLabel(stringResource(R.string.backup))
    DiodeCard {
        ValueRow(stringResource(R.string.export), "", exported.ifEmpty { stringResource(R.string.export_note) }) { export() }
        ValueRow(stringResource(R.string.restore), "", restored.ifEmpty { stringResource(R.string.restore_note) }) { restore() }
    }

    GroupLabel(stringResource(R.string.updates))
    UpdateRow()
}
