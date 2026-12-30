package com.petouha.xilek.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.canDelete
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.consumed
import com.petouha.xilek.budget.deleteClosedMonth
import com.petouha.xilek.budget.endOf
import com.petouha.xilek.budget.gapFromUsual
import com.petouha.xilek.budget.overspent
import com.petouha.xilek.budget.received
import com.petouha.xilek.budget.savedInMonth
import com.petouha.xilek.budget.shortName
import com.petouha.xilek.budget.spentByLine
import com.petouha.xilek.budget.spentIn
import com.petouha.xilek.budget.toSort
import com.petouha.xilek.budget.year

/** The closed months side by side, and what the selected one holds. They are read, not edited: savings depend on them. */
@Composable
fun HistoryPage(shell: Shell) {
    val months = shell.budget.closedMonths
    BackHeader(stringResource(R.string.history), shell::back)
    if (months.isEmpty()) {
        DiodeText(stringResource(R.string.history_empty), color = Diode.colors.textMuted)
        return
    }
    val at = shell.pastMonth(months)
    val month = months[at]
    val category = shell.pastCategory?.let(shell.budget::category)
    val amounts = months.map { if (category == null) it.consumed else it.spentIn(category.id) }

    CategoryChips(shell, category)
    TileGrid {
        Tile(TileSpan.Banner) {
            Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val over = category == null && month.overspent > 0
                    DotText(
                        Money.digits(amounts[at]),
                        maxPitch = 9.dp,
                        color = if (over) Diode.colors.signalText else Diode.colors.text,
                        spokenText = Money.format(amounts[at]),
                    )
                    DiodeText(sentence(month, category, amounts.gapFromUsual(at)))
                }
                // A lone column has nothing to stand against.
                if (months.size > 1) DotColumns(columns(months, amounts, showOver = category == null, stringResource(R.string.over_mark, "%s")), at, shell::showPastMonth)
            }
        }
    }

    val end = shell.budget.endOf(at)
    GroupLabel(stringResource(R.string.period, month.name, month.paidOn.spoken(), end.spokenWithYear(unless = shell.today.year)))
    if (category == null) Categories(shell, months, at) else Lines(month, category)
    if (month.movements.isNotEmpty()) {
        DiodeButton(stringResource(R.string.see_movements), { shell.go(Route(Place.PastMovements)) }, Modifier.fillMaxWidth(), Emphasis.Quiet)
    }
    if (shell.budget.canDelete(month)) {
        val saved = month.savedInMonth
        DiodeText(
            if (saved > 0) stringResource(R.string.empty_month_saved, Money.format(saved)) else stringResource(R.string.empty_month),
            Diode.type.support,
            color = Diode.colors.textMuted,
        )
        DiodeDangerButton(
            stringResource(R.string.delete_month),
            { shell.change(shell.text(R.string.month_deleted, month.name)) { it.deleteClosedMonth(at) } },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CategoryChips(shell: Shell, picked: Category?) {
    // A category can be picked from the list below, while its chip is out of sight.
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(picked?.id) { if (picked != null) inView.bringIntoView() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DiodeChip(stringResource(R.string.all_categories), picked == null, { shell.showPastCategory(null) })
        shell.budget.categories.filter { it.id != SAVINGS_ID }.forEach { c ->
            key(c.id) { DiodeChip(c.name, c.id == picked?.id, { shell.showPastCategory(c.id) }, if (c.id == picked?.id) Modifier.bringIntoViewRequester(inView) else Modifier) }
        }
    }
}

private fun columns(months: List<Month>, amounts: List<Long>, showOver: Boolean, overMark: String): List<DotColumn> {
    val highest = amounts.max().coerceAtLeast(1)
    val names = months.map { it.name }
    // A single year goes without saying.
    val years = months.map { it.year }.takeIf { it.distinct().size > 1 }
    return months.mapIndexed { i, m ->
        DotColumn(
            shortName(m.name, names),
            amounts[i].toFloat() / highest,
            "${m.name} ${m.year}, ${Money.format(amounts[i])}".let { if (showOver && m.overspent > 0) overMark.format(it) else it },
            caption = years?.takeIf { i == 0 || it[i] != it[i - 1] }?.get(i)?.toString().orEmpty(),
            over = showOver && m.overspent > 0,
        )
    }
}

@Composable
private fun sentence(month: Month, category: Category?, gap: Long?): String {
    val name = month.name.inSentence()
    if (category != null) {
        val where = stringResource(R.string.in_month, name)
        return if (gap == null) where else "$where, ${usual(gap).replaceFirstChar { it.lowercase(AppLanguage.current.locale) }}"
    }
    val total = Money.format(month.received)
    return if (month.overspent > 0) {
        stringResource(R.string.over_in_month, Money.format(month.overspent), name, total)
    } else {
        stringResource(R.string.spent_in_month, name, total)
    }
}

@Composable
private fun usual(gap: Long): String = when {
    gap > 0 -> stringResource(R.string.more_than_usual, Money.format(gap))
    gap < 0 -> stringResource(R.string.less_than_usual, Money.format(-gap))
    else -> stringResource(R.string.as_usual)
}

/** Touching a category shows its own columns. */
@Composable
private fun Categories(shell: Shell, months: List<Month>, at: Int) = DiodeCard {
    shell.budget.categories.filter { it.id != SAVINGS_ID }.forEach { c ->
        val gap = months.map { it.spentIn(c.id) }.gapFromUsual(at)
        key(c.id) {
            GroupHeader(c.name, Money.format(months[at].spentIn(c.id)), gap?.let { usual(it) }.orEmpty(), glyph = glyphOf(c.id)) {
                shell.showPastCategory(c.id)
            }
        }
    }
    // Without them, the categories would not add up to the total.
    val unsorted = months[at].toSort.sumOf { it.cents }
    if (unsorted > 0) ValueRow(stringResource(R.string.never_sorted), Money.format(unsorted), onClick = null)
    ValueRow(stringResource(R.string.kept), Money.format(months[at].spentIn(SAVINGS_ID)), onClick = null)
}

@Composable
private fun Lines(month: Month, category: Category) {
    val lines = month.spentByLine(category.id)
    if (lines.isEmpty()) {
        DiodeText(stringResource(R.string.nothing), color = Diode.colors.textMuted)
        return
    }
    DiodeCard { lines.forEach { (line, cents) -> ValueRow(line ?: stringResource(R.string.no_line), Money.format(cents), onClick = null) } }
}

@Composable
fun PastMovementsPage(shell: Shell) {
    val months = shell.budget.closedMonths
    // Undoing the start of a month can empty the history while this page is open.
    if (months.isEmpty()) return
    val at = shell.pastMonth(months)
    // The calendar names the month. A single category has to be said: its days are not those of the month.
    BackHeader(shell.pastCategory?.let { shell.budget.category(it).name } ?: stringResource(R.string.movements), shell::back)
    MonthByDay(
        shell,
        months[at],
        last = shell.budget.endOf(at).minusDays(1),
        editable = false,
        onPrevious = (at - 1).takeIf { it >= 0 }?.let { { shell.showPastMonth(it) } },
        onNext = (at + 1).takeIf { it <= months.lastIndex }?.let { { shell.showPastMonth(it) } },
        categoryId = shell.pastCategory,
    )
}
