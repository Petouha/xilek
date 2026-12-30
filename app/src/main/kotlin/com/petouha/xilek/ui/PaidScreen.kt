package com.petouha.xilek.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.petouha.diode.Diode
import com.petouha.diode.DiodeBottomBar
import com.petouha.diode.DiodeButton
import com.petouha.diode.DiodeCard
import com.petouha.diode.DiodeCheckRow
import com.petouha.diode.DiodeScaffold
import com.petouha.diode.DiodeText
import com.petouha.diode.DiodeTextField
import com.petouha.diode.DiodeValue
import com.petouha.diode.Emphasis
import com.petouha.diode.ValueRow
import com.petouha.diode.money.Money
import com.petouha.xilek.R
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Envelope
import com.petouha.xilek.budget.EnvelopeChoice
import com.petouha.xilek.budget.HabitChoice
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.NewMonth
import com.petouha.xilek.budget.beganJustBefore
import com.petouha.xilek.budget.isIn
import com.petouha.xilek.budget.leftInEnvelopes
import com.petouha.xilek.budget.needsAmount
import com.petouha.xilek.budget.notedSince
import com.petouha.xilek.budget.proposeMonth
import com.petouha.xilek.budget.startMonth
import com.petouha.xilek.budget.toSort
import com.petouha.xilek.budget.totals
import com.petouha.xilek.budget.translatedTo
import com.petouha.xilek.budget.without
import java.time.LocalDate
import kotlinx.serialization.json.Json

// Keeps the input when Android recreates the screen: rotation, theme, a trip to another app.
private val newMonthSaver = Saver<NewMonth, String>(
    save = { Json.encodeToString(NewMonth.serializer(), it) },
    restore = { Json.decodeFromString(NewMonth.serializer(), it) },
)

/** Payday. Also the first screen: [onBack] is then null, there is nothing behind it. */
@Composable
fun PaidScreen(
    budget: Budget,
    today: LocalDate,
    onBack: (() -> Unit)?,
    onStart: (Budget) -> Unit,
    onLanguage: (Language) -> Unit,
    footer: @Composable () -> Unit = {},
) {
    var new by rememberSaveable(stateSaver = newMonthSaver) { mutableStateOf(budget.proposeMonth(today, AppLanguage.current)) }
    var initialSavings by rememberSaveable { mutableLongStateOf(budget.initialSavings) }
    val editor = remember { AmountEditor() }
    val open = { title: String, cents: Long, onSave: (Long) -> Unit -> editor.open(AmountEdit(title, cents, onSave = onSave)) }

    val context = LocalContext.current
    // The real computation, not a copy: what is announced as left here will be the month's.
    val started = budget.copy(initialSavings = initialSavings).startMonth(new, AppLanguage.current)
    val totals = started.month?.totals(started.categories)
    val left = totals?.left ?: 0
    val payTitle = stringResource(R.string.pay_amount)
    val savingsTitle = stringResource(R.string.initial_savings)

    DiodeScaffold(
        bottomBar = {
            DiodeBottomBar {
                DiodeButton(
                    stringResource(R.string.start_month, new.name.trim().inSentence()),
                    { onStart(started) },
                    Modifier.fillMaxWidth(),
                    Emphasis.Primary,
                    enabled = new.pay > 0 && new.name.isNotBlank(),
                )
            }
        },
        overlay = { with(editor) { Host() } },
    ) {
        // The very first choice: everything below is written in that language.
        if (budget.month == null) {
            LanguageControl { language ->
                new = new.translatedTo(language, budget.categories)
                onLanguage(language)
            }
        }
        BackHeader(stringResource(R.string.paid), onBack)
        budget.month?.let { month ->
            val days = month.beganJustBefore(new.paidOn) ?: return@let
            DiodeText(
                if (days == 0) stringResource(R.string.began_same_day, month.name) else pluralStringResource(R.plurals.began_days_before, days, month.name, days),
                color = Diode.colors.signalText,
            )
        }
        Column(
            Modifier.clickable(role = Role.Button) { open(payTitle, new.pay) { new = new.copy(pay = it) } }.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DiodeText(Money.format(new.pay), Diode.type.display, color = if (new.pay == 0L) Diode.colors.outline else Diode.colors.text)
            DiodeText(stringResource(if (new.pay == 0L) R.string.set_pay else R.string.change_pay), Diode.type.support, color = Diode.colors.textMuted)
        }
        // At the top, to see it move while filling in what comes back every month.
        if (new.pay > 0) {
            DiodeValue(
                when {
                    left >= 0 -> stringResource(R.string.will_be_left, Money.format(left))
                    totals != null && totals.uncovered > 0 -> stringResource(R.string.will_be_uncovered, Money.format(totals.uncovered))
                    else -> stringResource(R.string.will_be_missing, Money.format(totals?.over ?: 0))
                },
                modifier = Modifier.padding(bottom = 8.dp),
                color = if (left >= 0) Diode.colors.text else Diode.colors.signalText,
            )
        }
        DiodeTextField(stringResource(R.string.month_name), new.name, { new = new.copy(name = it.take(NAME_LENGTH)) })
        DiodeCard {
            ValueRow(stringResource(R.string.paid_on), new.paidOn.spoken()) {
                pickDate(context, new.paidOn, from = budget.month?.paidOn, to = today) { new = new.paidOn(it, AppLanguage.current) }
            }
            ValueRow(stringResource(R.string.next_pay), new.nextPay.spoken()) {
                pickDate(context, new.nextPay, from = new.paidOn.plusDays(1)) { new = new.copy(nextPay = it) }
            }
            if (budget.month == null) {
                ValueRow(savingsTitle, Money.format(initialSavings)) { open(savingsTitle, initialSavings) { initialSavings = it } }
            }
        }
        budget.month?.let { month ->
            val moved = month.notedSince(new.paidOn)
            WhatIsLeft(month.without(moved), budget.categories)
            val waiting = month.without(moved).toSort.count { !it.needsAmount }
            if (waiting > 0) {
                DiodeText(
                    pluralStringResource(R.plurals.sort_before, waiting, waiting),
                    Diode.type.support,
                    Modifier.padding(horizontal = 4.dp),
                    Diode.colors.textMuted,
                )
            }
            if (moved.isNotEmpty()) {
                DiodeText(
                    pluralStringResource(R.plurals.moved_to_new_month, moved.size, moved.size, new.paidOn.spoken(), new.name.trim().inSentence()),
                    Diode.type.support,
                    Modifier.padding(horizontal = 4.dp),
                    Diode.colors.textMuted,
                )
            }
        }
        val moved = budget.month?.notedSince(new.paidOn).orEmpty()
        if (new.habits.isNotEmpty()) {
            GroupLabel(stringResource(R.string.habits))
            DiodeCard {
                new.habits.forEachIndexed { i, choice ->
                    val change = { changed: HabitChoice -> new = new.copy(habits = new.habits.toMutableList().also { it[i] = changed }) }
                    if (choice.habit.isIn(moved)) {
                        ValueRow(choice.habit.line, stringResource(R.string.already_noted), muted = true, onClick = null)
                        return@forEachIndexed
                    }
                    DiodeCheckRow(
                        choice.habit.line,
                        choice.kept,
                        { change(choice.copy(kept = it)) },
                        trailing = if (choice.habit.cents == 0L) stringResource(R.string.to_fill) else Money.format(choice.habit.cents),
                        onTrailingClick = {
                            open(choice.habit.line, choice.habit.cents) { change(choice.copy(habit = choice.habit.copy(cents = it))) }
                        },
                    )
                }
            }
        }
        if (new.envelopes.isNotEmpty()) {
            GroupLabel(stringResource(R.string.envelopes_to_keep))
            DiodeCard {
                new.envelopes.forEachIndexed { i, choice ->
                    val change = { changed: EnvelopeChoice -> new = new.copy(envelopes = new.envelopes.toMutableList().also { it[i] = changed }) }
                    val name = choice.envelope.nameIn(budget.categories)
                    DiodeCheckRow(
                        name,
                        choice.kept,
                        { change(choice.copy(kept = it)) },
                        trailing = Money.format(choice.envelope.cents),
                        onTrailingClick = {
                            open(name, choice.envelope.cents) { change(choice.copy(envelope = choice.envelope.copy(cents = it))) }
                        },
                    )
                }
            }
        }
        footer()
    }
}

private fun Envelope.nameIn(categories: List<Category>) = line ?: categories.first { it.id == categoryId }.name

/** What the closing month pays into savings, and where it comes from. */
@Composable
private fun WhatIsLeft(month: Month, categories: List<Category>) {
    val totals = month.totals(categories)
    // Once too much is spent, there is no money left behind the envelopes either.
    val envelopes = if (totals.over > 0) emptyList() else month.leftInEnvelopes(categories)
    if (envelopes.isEmpty() && totals.left == 0L) return
    GroupLabel(stringResource(R.string.left_goes_to_savings))
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        envelopes.forEach { LeftRow(it.nameIn(categories), Money.format(it.cents)) }
        if (totals.left > 0) LeftRow(stringResource(R.string.left_free), Money.format(totals.left))
        if (totals.uncovered > 0) LeftRow(stringResource(R.string.left_uncovered), Money.format(-totals.uncovered))
        if (totals.over > 0) LeftRow(stringResource(R.string.left_overspent), Money.format(-totals.over))
        LeftRow(stringResource(R.string.to_savings), "+ " + Money.format(totals.unspent), Diode.type.heading)
    }
}

@Composable
private fun LeftRow(name: String, value: String, style: TextStyle = Diode.type.body) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DiodeText(name, style, Modifier.weight(1f))
        DiodeText(value, style)
    }
}
