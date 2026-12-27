package com.petouha.xilek.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.petouha.diode.Diode
import com.petouha.diode.DiodeCard
import com.petouha.diode.DiodeText
import com.petouha.diode.money.Money
import com.petouha.xilek.R
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.search
import com.petouha.xilek.budget.year

// Beyond that, one more letter finds it faster than scrolling.
private const val MOST_SHOWN = 60

/** The movements of every month that match, by month. Those of closed months are read, not edited. */
@Composable
fun SearchResults(shell: Shell, query: String) {
    val budget = shell.budget
    val found = remember(budget, query) { budget.search(query, shell::nameOf) }
    if (found.isEmpty()) {
        DiodeText(stringResource(R.string.nothing_found), color = Diode.colors.textMuted)
        return
    }
    // Money set aside is not spent.
    val spent = found.filter { it.movement.kind == MovementKind.Expense && it.movement.categoryId != SAVINGS_ID }.sumOf { it.movement.cents }
    val count = pluralStringResource(R.plurals.found, found.size, found.size)
    DiodeText(if (spent > 0) stringResource(R.string.found_spent, count, Money.format(spent)) else count)
    found.take(MOST_SHOWN).groupBy { it.month }.forEach { (closed, rows) ->
        val month = closed ?: budget.month ?: return@forEach
        GroupLabel(if (month.year == shell.today.year || closed == null) month.name else "${month.name} ${month.year}")
        DiodeCard { rows.forEach { (m) -> key(m.id) { MovementRow(shell, m, editable = closed == null, withDate = true) } } }
    }
    if (found.size > MOST_SHOWN) DiodeText(stringResource(R.string.found_more, MOST_SHOWN), Diode.type.support, color = Diode.colors.textMuted)
}
