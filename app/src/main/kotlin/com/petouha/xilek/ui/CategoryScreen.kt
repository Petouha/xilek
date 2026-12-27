package com.petouha.xilek.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.habit
import com.petouha.xilek.budget.setEnvelope
import com.petouha.xilek.budget.spentIn
import com.petouha.xilek.budget.spentOn

/** A category: its total, its envelope and its lines. For savings, the sum of every month. */
@Composable
fun CategoryPage(shell: Shell, month: Month, categoryId: String) {
    val category = shell.budget.category(categoryId)
    val savings = categoryId == SAVINGS_ID
    BackHeader(category.name, shell::back)
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DiodeValue(Money.format(if (savings) shell.budget.savings else month.spentIn(categoryId)), Diode.type.display)
        DiodeText(
            if (savings) stringResource(R.string.savings_before, Money.format(shell.budget.savingsBeforeMonth)) else envelopeNote(category, month),
            Diode.type.support,
            color = Diode.colors.textMuted,
        )
    }
    if (savings) {
        SavingsActions(shell)
        if (shell.budget.initialSavings > 0) InitialSavings(shell)
    } else {
        Envelope(shell, category)
    }

    GroupLabel(stringResource(R.string.lines))
    DiodeCard {
        category.lines.forEach { line ->
            val spent = month.spentOn(categoryId, line)
            val shown = if (spent == 0L) stringResource(R.string.nothing) else Money.format(spent)
            val limit = category.lineEnvelopes[line]
            key(line) {
                if (limit != null) {
                    GroupHeader(line, shown, envelopeState(limit, spent), (spent.toDouble() / limit).toFloat()) { shell.openLine(categoryId, line) }
                } else {
                    ValueRow(
                        line,
                        shown,
                        if (shell.budget.habit(categoryId, line) != null) stringResource(R.string.every_month) else "",
                        muted = spent == 0L,
                    ) { shell.openLine(categoryId, line) }
                }
            }
        }
        AddRow(stringResource(R.string.new_line)) { shell.show(NameSheet(categoryId)) }
    }
    // A line's expenses show inside the line. Here, the ones that have none.
    val others = month.movements.filter {
        (savings && (it.kind == MovementKind.Withdrawal || it.kind == MovementKind.Deposit)) ||
            (it.kind == MovementKind.Expense && it.categoryId == categoryId && it.line !in category.lines)
    }
    MovementsByDay(shell, others, withCategory = false)
}

/** "€50 left of €70": the same sentence for a category and for a line. */
@Composable
fun envelopeState(limit: Long, spent: Long): String =
    if (spent > limit) {
        stringResource(R.string.envelope_over_limit, Money.format(spent - limit), Money.format(limit))
    } else {
        stringResource(R.string.envelope_left, Money.format(limit - spent), Money.format(limit))
    }

@Composable
private fun envelopeNote(category: Category, month: Month): String {
    val limit = category.envelope ?: return stringResource(R.string.spent_this_month)
    val left = limit - month.spentIn(category.id)
    return if (left < 0) {
        stringResource(R.string.envelope_over, Money.format(-left))
    } else {
        stringResource(R.string.envelope_left, Money.format(left), Money.format(limit))
    }
}

@Composable
private fun SavingsActions(shell: Shell) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DiodeButton(stringResource(R.string.put_aside), { shell.add() }, Modifier.weight(1f))
        DiodeButton(
            stringResource(R.string.withdraw),
            { shell.show(MoveSheet(shell.today, kind = MovementKind.Withdrawal, fixed = true)) },
            Modifier.weight(1f),
            Emphasis.Quiet,
            enabled = shell.budget.withdrawable() > 0,
        )
    }
}

/** Next to the total it is part of: elsewhere, the same money could be added a second time without noticing. */
@Composable
private fun InitialSavings(shell: Shell) {
    val title = stringResource(R.string.initial_savings)
    val saved = stringResource(R.string.change_saved)
    DiodeCard {
        ValueRow(title, Money.format(shell.budget.initialSavings), stringResource(R.string.before_first_month)) {
            shell.editor.open(AmountEdit(title, shell.budget.initialSavings) { cents -> shell.change(saved) { it.copy(initialSavings = cents) } })
        }
    }
}

@Composable
private fun Envelope(shell: Shell, category: Category) {
    val title = stringResource(R.string.envelope)
    val hint = stringResource(R.string.envelope_hint)
    DiodeCard {
        ValueRow(title, category.envelope?.let(Money::format) ?: stringResource(R.string.none)) {
            shell.editor.open(
                AmountEdit(title, category.envelope ?: 0, hint) { cents ->
                    shell.change(shell.text(R.string.envelope_saved)) { it.setEnvelope(category.id, cents) }
                },
            )
        }
    }
}
