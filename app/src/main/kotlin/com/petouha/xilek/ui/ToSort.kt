package com.petouha.xilek.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.deleteMovement
import com.petouha.xilek.budget.needsAmount
import com.petouha.xilek.budget.sortPayment
import com.petouha.xilek.budget.toSort

/** On the month screen, the way to the payments that have no category yet. Nothing when there are none. */
@Composable
fun ToSortCard(shell: Shell) {
    val waiting = shell.budget.toSort
    if (waiting.isEmpty()) return
    DiodeCard {
        val counted = waiting.sumOf { it.cents }.takeIf { it > 0 }?.let { shell.amountText(R.plurals.already_counted, it) }
        // Said here: until then, what is left is too high.
        val abroad = waiting.count { it.needsAmount }.takeIf { it > 0 }?.let { stringResource(R.string.without_amount, it) }
        ValueRow(stringResource(R.string.count_to_sort, waiting.size), "", listOfNotNull(counted, abroad).joinToString(", ")) {
            shell.go(Route(Place.ToSort))
        }
    }
}

@Composable
fun ToSortPage(shell: Shell) {
    BackHeader(stringResource(R.string.to_sort), shell::back)
    val waiting = shell.budget.toSort
    if (waiting.isEmpty()) {
        DiodeText(stringResource(R.string.all_sorted), color = Diode.colors.textMuted)
        DiodeButton(stringResource(R.string.see_month), shell::goHome, Modifier.fillMaxWidth())
    } else {
        MovementsByDay(shell, waiting, withCategory = false)
    }
}

/** The category, then the line. Touching a line is enough: the amount and the date are already known. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SortPayment(shell: Shell, sheet: SortSheet) {
    if (sheet.typed != null) return AmountInEuros(shell, sheet, sheet.typed)
    val payment = sheet.payment
    val category = sheet.categoryId?.let { shell.budget.category(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DiodeText(Money.format(payment.cents), Diode.type.display)
        DiodeText(listOfNotNull(shell.dayOf(payment.date), payment.time?.spoken(), payment.foreign?.spoken()).joinToString(", "), Diode.type.support, color = Diode.colors.textMuted)
    }
    if (category == null) {
        // Money set aside is not a payment in a shop.
        CategoryButtons(shell.budget.categories.filter { it.id != SAVINGS_ID }) { shell.show(sheet.copy(categoryId = it.id)) }
        DoNotCount(shell, sheet)
        return
    }
    val sort = { line: String? ->
        shell.save(shell.text(R.string.sorted, shell.titleOf(payment), line ?: category.name)) { it.sortPayment(payment.id, category.id, line, payment.cents) }
    }
    DiodeText(stringResource(R.string.which_line, category.name), Diode.type.support, color = Diode.colors.textMuted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        category.lines.forEach { line ->
            val left = shell.leftOn(category, line)?.coerceAtLeast(0)
            DiodeChip(if (left == null) line else "$line · ${Money.format(left)}", false, { sort(line) })
        }
        DiodeChip(stringResource(R.string.new_line), sheet.newLine != null, { shell.show(sheet.copy(newLine = if (sheet.newLine == null) "" else null)) })
    }
    val name = sheet.newLine
    AnimatedVisibility(name != null) {
        DiodeTextField(stringResource(R.string.name_in, category.name), name.orEmpty(), { shell.show(sheet.copy(newLine = it.take(NAME_LENGTH))) }, autoFocus = true)
    }
    if (name.isNullOrBlank()) {
        DiodeButton(stringResource(R.string.no_line), { sort(null) }, Modifier.fillMaxWidth(), Emphasis.Quiet)
    } else {
        DiodeButton(stringResource(R.string.add_to_line, name.trim()), { sort(name.trim()) }, Modifier.fillMaxWidth(), Emphasis.Primary)
    }
}

/** Only the user can tell: what left the account in euros is in the Revolut app. */
@Composable
private fun AmountInEuros(shell: Shell, sheet: SortSheet, typed: String) {
    val cents = Money.parse(typed) ?: 0
    AmountPad(
        typed,
        { shell.show(sheet.copy(typed = it)) },
        stringResource(R.string.next),
        { shell.show(sheet.copy(payment = sheet.payment.copy(cents = cents), typed = null)) },
        enabled = cents > 0,
        hint = sheet.payment.foreign?.let { stringResource(R.string.how_much_in_euros, it.spoken()) }
            ?: stringResource(R.string.how_much_said, sheet.payment.said.orEmpty()),
    )
    DoNotCount(shell, sheet)
}

@Composable
private fun DoNotCount(shell: Shell, sheet: SortSheet) {
    val payment = sheet.payment
    // A closed month keeps its amounts: savings depend on them.
    if (shell.budget.closedMonths.any { month -> month.movements.any { it.id == payment.id } }) return
    val done = when {
        payment.foreign != null -> shell.text(R.string.will_not_count, payment.foreign.spoken())
        payment.said != null -> shell.text(R.string.will_not_count, shell.titleOf(payment))
        else -> shell.amountText(R.plurals.not_counted, payment.cents)
    }
    DiodeButton(stringResource(R.string.do_not_count), { shell.save(done) { it.deleteMovement(payment.id) } }, Modifier.fillMaxWidth(), Emphasis.Quiet)
}
