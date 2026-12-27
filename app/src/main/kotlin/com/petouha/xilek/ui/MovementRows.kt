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
import com.petouha.xilek.budget.latestFirst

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
    MovementKind.Expense -> m.categoryId?.let { budget.category(it).name }.orEmpty()
}

@Composable
fun MovementRow(shell: Shell, m: Movement, withCategory: Boolean = true, editable: Boolean = true, withDate: Boolean = false) {
    val category = m.categoryId?.let { shell.budget.category(it).name }
    val title = m.line ?: shell.nameOf(m)
    val date = when {
        !withDate -> null
        m.date == shell.today -> stringResource(R.string.today)
        m.date == shell.today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> m.date.brief()
    }
    val note = listOfNotNull(date, category.takeIf { withCategory && m.line != null }, m.note.ifEmpty { null }).joinToString(", ")
    // A "+" is money the month gains.
    val gained = m.kind == MovementKind.Income || m.kind == MovementKind.Withdrawal
    ValueRow(title, (if (gained) "+ " else "") + Money.format(m.cents), note, onClick = if (editable) ({ shell.edit(m) }) else null)
}

@Composable
fun MovementsByDay(shell: Shell, movements: List<Movement>, withCategory: Boolean, editable: Boolean = true) {
    movements.latestFirst().groupBy { it.date }.forEach { (day, moves) ->
        GroupLabel(if (day == shell.today) stringResource(R.string.today) else day.spokenWithWeekday())
        DiodeCard { moves.forEach { key(it.id) { MovementRow(shell, it, withCategory, editable) } } }
    }
}
