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
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.deleteMovement
import com.petouha.xilek.budget.sortPayment
import com.petouha.xilek.budget.toSort

/** On the month screen, the way to the payments that have no category yet. Nothing when there are none. */
@Composable
fun ToSortCard(shell: Shell, month: Month) {
    val waiting = month.toSort
    if (waiting.isEmpty()) return
    DiodeCard {
        ValueRow(stringResource(R.string.count_to_sort, waiting.size), "", shell.amountText(R.plurals.already_counted, waiting.sumOf { it.cents })) {
            shell.go(Route(Place.ToSort))
        }
    }
}

@Composable
fun ToSortPage(shell: Shell, month: Month) {
    BackHeader(stringResource(R.string.to_sort), shell::back)
    val waiting = month.toSort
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
    val payment = sheet.payment
    val category = sheet.categoryId?.let { shell.budget.category(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DiodeText(Money.format(payment.cents), Diode.type.display)
        DiodeText(listOfNotNull(shell.dayOf(payment.date), payment.time?.spoken()).joinToString(", "), Diode.type.support, color = Diode.colors.textMuted)
    }
    if (category == null) {
        // Money set aside is not a payment in a shop.
        CategoryButtons(shell.budget.categories.filter { it.id != SAVINGS_ID }) { shell.show(sheet.copy(categoryId = it.id)) }
        DiodeButton(
            stringResource(R.string.do_not_count),
            { shell.save(shell.amountText(R.plurals.not_counted, payment.cents)) { it.deleteMovement(payment.id) } },
            Modifier.fillMaxWidth(),
            Emphasis.Quiet,
        )
        return
    }
    val sort = { line: String? ->
        shell.save(shell.text(R.string.sorted, shell.titleOf(payment), line ?: category.name)) { it.sortPayment(payment.id, category.id, line) }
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
