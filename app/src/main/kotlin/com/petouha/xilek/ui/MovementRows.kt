package com.petouha.xilek.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.petouha.diode.DiodeCard
import com.petouha.diode.ValueRow
import com.petouha.diode.money.Money
import com.petouha.xilek.R
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.isToSort
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.Price
import com.petouha.xilek.budget.latestFirst
import com.petouha.xilek.budget.needsAmount
import java.time.LocalDate

/** The dot pictogram of a category. */
fun glyphOf(categoryId: String) = when (categoryId) {
    "charges" -> "⌂"
    "quotidien" -> "◡"
    "loisirs" -> "☼"
    "imprevus" -> "⚡"
    else -> "◈"
}

/** What a movement without a line is called: its category, or what it is. */
fun Shell.nameOf(m: Movement): String = when (m.kind) {
    MovementKind.Income -> text(R.string.income)
    MovementKind.Withdrawal -> text(R.string.withdrawn)
    MovementKind.Deposit -> text(R.string.deposited)
    MovementKind.Expense -> m.categoryId?.let { budget.category(it).name } ?: text(R.string.to_sort)
}

/** The title of a row. A payment still to sort is known by its shop. */
fun Shell.titleOf(m: Movement): String = m.line ?: m.note.takeIf { m.isToSort && it.isNotEmpty() } ?: nameOf(m)

/** An amount in another currency, written the way the app writes euros. */
fun Price.spoken(): String =
    if (AppLanguage.current == Language.French) "${Money.digits(cents)}\u00A0${currency.symbol}" else currency.symbol + Money.digits(cents)

fun Shell.dayOf(date: LocalDate): String = when (date) {
    today -> text(R.string.today)
    today.minusDays(1) -> text(R.string.yesterday)
    else -> date.brief()
}

@Composable
fun MovementRow(shell: Shell, m: Movement, withCategory: Boolean = true, editable: Boolean = true, withDate: Boolean = false) {
    val title = shell.titleOf(m)
    val note = listOfNotNull(
        shell.dayOf(m.date).takeIf { withDate },
        m.time?.spoken(),
        shell.nameOf(m).takeIf { withCategory && it != title },
        m.note.takeIf { it.isNotEmpty() && it != title },
        m.foreign?.takeIf { !m.needsAmount }?.spoken(),
    ).joinToString(", ")
    // A "+" is money the month gains.
    val gained = m.kind == MovementKind.Income || m.kind == MovementKind.Withdrawal
    ValueRow(title, if (m.needsAmount) m.foreign?.spoken() ?: "?" else (if (gained) "+ " else "") + Money.format(m.cents), note, onClick = if (editable) ({ shell.edit(m) }) else null)
}

@Composable
fun MovementsByDay(shell: Shell, movements: List<Movement>, withCategory: Boolean, editable: Boolean = true) {
    movements.latestFirst().groupBy { it.date }.forEach { (day, moves) ->
        GroupLabel(if (day == shell.today) stringResource(R.string.today) else day.spokenWithWeekday())
        DiodeCard { moves.forEach { key(it.id) { MovementRow(shell, it, withCategory, editable) } } }
    }
}
