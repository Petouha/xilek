package com.petouha.xilek.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.Totals
import com.petouha.xilek.budget.dayNumber
import com.petouha.xilek.budget.daysLeft
import com.petouha.xilek.budget.endOf
import com.petouha.xilek.budget.lastDay
import com.petouha.xilek.budget.latestFirst
import com.petouha.xilek.budget.length
import com.petouha.xilek.budget.savedInMonth
import com.petouha.xilek.budget.spentIn
import com.petouha.xilek.budget.totals
import kotlinx.coroutines.delay

private const val LATEST_SHOWN = 4

// Time to see the full grid before the fixed costs switch it off.
private const val FULL_GRID_MILLIS = 450L

// Time for the sheet to clear the grid: a change behind it would be over before being seen.
private const val SHEET_LEAVES_MILLIS = 260L

@Composable
fun MonthPage(shell: Shell, month: Month) {
    val budget = shell.budget
    val totals = month.totals(budget.categories)
    var shown by remember { mutableStateOf(if (shell.arriving) Totals(totals.total, 0, 0, 0) else totals) }
    val scroll = LocalPageScroll.current
    LaunchedEffect(totals) {
        val arriving = shell.arriving
        shell.arrived()
        if (shown == totals) return@LaunchedEffect
        // Whatever cuts this short, a finger on the screen included, the right amount shows.
        try {
            if (arriving) {
                delay(FULL_GRID_MILLIS)
            } else {
                delay(SHEET_LEAVES_MILLIS)
                scroll?.animateScrollTo(0, tween(DiodeMotion.PAGE, easing = DiodeMotion.Out))
            }
        } finally {
            shown = totals
        }
    }
    Column(Modifier.padding(top = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DiodeText(month.name, Diode.type.title)
        DiodeText(stringResource(R.string.paid_on_date, month.paidOn.spoken()), Diode.type.support, color = Diode.colors.textMuted)
    }
    TileGrid {
        Tile(TileSpan.Banner, now = shown.over == 0L) { Left(shown) }
        val days = month.daysLeft(shell.today).toInt()
        Tile(TileSpan.Square, shape = DiodeShapes.round, onClick = { shell.go(Route(Place.Paid)) }) {
            val late = -days
            Dial(
                month.dayNumber(shell.today),
                month.length,
                if (late > 0) stringResource(R.string.late_word) else pluralStringResource(R.plurals.day_word, days),
                when {
                    late > 0 -> pluralStringResource(R.plurals.late_description, late, late, month.nextPay.spoken())
                    late == 0 -> stringResource(R.string.due_today)
                    else -> pluralStringResource(R.plurals.dial_description, days, days, month.nextPay.spoken())
                },
                figure = if (late > 0) "+$late" else days.toString(),
            )
        }
        FigureTile(
            stringResource(R.string.savings),
            Money.format(budget.savings),
            month.savedInMonth.let { if (it == 0L) "" else stringResource(R.string.saved_this_month, (if (it > 0) "+ " else "") + Money.format(it)) },
        ) { shell.go(Route(Place.Category, SAVINGS_ID)) }
    }
    ToSortCard(shell)
    DiodeCard {
        budget.categories.filter { it.id != SAVINGS_ID }.forEach { c ->
            CategoryHeader(c, month.spentIn(c.id)) { shell.go(Route(Place.Category, c.id)) }
        }
    }
    DiodeText(stringResource(R.string.latest_movements), Diode.type.heading, Modifier.padding(top = 12.dp))
    if (month.movements.isEmpty()) {
        DiodeText(stringResource(R.string.nothing_yet), color = Diode.colors.textMuted)
    } else {
        DiodeCard { month.movements.latestFirst().take(LATEST_SHOWN).forEach { key(it.id) { MovementRow(shell, it, withDate = true) } } }
    }
    // Past months can be searched from there, even before the first expense of this one.
    if (month.movements.isNotEmpty() || budget.closedMonths.isNotEmpty()) {
        DiodeButton(stringResource(R.string.see_all), { shell.go(Route(Place.Movements)) }, Modifier.fillMaxWidth(), Emphasis.Quiet)
    }
}

/** A category on the month screen. The meter only exists with an envelope. */
@Composable
private fun CategoryHeader(category: Category, spent: Long, onClick: () -> Unit) {
    val limit = category.envelope?.takeIf { it > 0 }
    GroupHeader(
        category.name,
        Money.format(spent),
        note = if (limit == null) "" else envelopeState(limit, spent),
        progress = limit?.let { (spent.toDouble() / it).toFloat() },
        glyph = glyphOf(category.id),
        onClick = onClick,
    )
}

/** What is left to spend, and the month in a hundred dots. */
@Composable
private fun Left(totals: Totals) {
    val over = totals.over > 0
    // Envelopes that promise too much are not an overspending: the money is still there.
    val uncovered = totals.uncovered > 0
    val shown = if (over) totals.over else if (uncovered) totals.unspent else totals.left
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DotText(
                Money.digits(shown),
                // Room for the red dot, in the corner.
                Modifier.padding(end = 16.dp),
                maxPitch = 9.dp,
                color = if (over) Diode.colors.signalText else Diode.colors.text,
                spokenText = Money.format(shown),
            )
            DiodeText(
                if (uncovered) {
                    stringResource(R.string.uncovered_total, Money.format(totals.reserved))
                } else {
                    stringResource(if (over) R.string.over_total else R.string.left_of_total, Money.format(totals.total))
                },
            )
        }
        DotGrid(
            listOf(
                DotPart(DotTone.Unlit, totals.spent - totals.latest),
                DotPart(DotTone.Signal, totals.latest),
                DotPart(DotTone.Dim, if (over) totals.reserved else totals.reserved.coerceAtMost(totals.unspent)),
            ),
            totals.total,
            stringResource(R.string.grid_description, Money.format(totals.spent), Money.format(totals.reserved)),
        )
        if (!over) {
            DotLegend(
                listOf(
                    DotTone.Lit to stringResource(R.string.free),
                    DotTone.Dim to stringResource(R.string.reserved),
                    DotTone.Signal to stringResource(R.string.latest),
                    DotTone.Unlit to stringResource(R.string.spent),
                ),
            )
        }
    }
}

@Composable
fun MovementsPage(shell: Shell, month: Month) {
    BackHeader(stringResource(R.string.movements), shell::back)
    var query by rememberSaveable { mutableStateOf("") }
    // Null for the month in progress.
    var pastAt by rememberSaveable { mutableStateOf<Int?>(null) }
    DiodeTextField(stringResource(R.string.search), query, { query = it }, placeholder = stringResource(R.string.search_example))
    if (query.isNotBlank()) return SearchResults(shell, query)
    val closed = shell.budget.closedMonths
    val at = pastAt?.takeIf { it in closed.indices }
    MonthByDay(
        shell,
        at?.let(closed::get) ?: month,
        last = at?.let { shell.budget.endOf(it).minusDays(1) } ?: month.lastDay(shell.today),
        editable = at == null,
        onPrevious = ((at ?: closed.size) - 1).takeIf { it >= 0 }?.let { { pastAt = it } },
        onNext = at?.let { { pastAt = (it + 1).takeIf(closed.indices::contains) } },
    )
}
