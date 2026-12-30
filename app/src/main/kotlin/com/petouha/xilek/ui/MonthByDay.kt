package com.petouha.xilek.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.Money
import com.petouha.xilek.R
import com.petouha.xilek.budget.DaySpent
import com.petouha.xilek.budget.LARGE_DAY
import com.petouha.xilek.budget.MEDIUM_DAY
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.days
import com.petouha.xilek.budget.daysUntil
import com.petouha.xilek.budget.latestFirst
import com.petouha.xilek.budget.needsAmount
import com.petouha.xilek.budget.spentByDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** What the calendar draws. Kept together: a month that slides out still shows its own days. */
private data class Page(val name: String, val paidOn: LocalDate, val days: List<LocalDate>, val spent: Map<LocalDate, DaySpent>)

/**
 * A month in a calendar, and its movements below: all of them, or those of the day touched.
 * [last]: its last day. [onPrevious] and [onNext] are null when there is no month on that side.
 */
@Composable
fun MonthByDay(
    shell: Shell,
    month: Month,
    last: LocalDate,
    editable: Boolean,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    categoryId: String? = null,
) {
    var picked by rememberSaveable(month.paidOn.toString()) { mutableStateOf<String?>(null) }
    val page = Page(month.name, month.paidOn, month.days(last), month.spentByDay(shell.budget.habits, categoryId))
    // The day can disappear with the only expense that made the month start before payday.
    val day = picked?.let(LocalDate::parse)?.takeIf { it in page.days }
    val movements = month.movements.filter { categoryId == null || it.categoryId == categoryId }

    TileGrid {
        Tile(TileSpan.Banner) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Header(page, onPrevious, onNext)
                AnimatedContent(
                    page,
                    transitionSpec = { DiodeMotion.sideways(targetState.paidOn >= initialState.paidOn, DiodeMotion.STEP) },
                    label = "month",
                    contentKey = { it.paidOn },
                ) { shown -> Days(shown, shell.today, day) { picked = it.takeIf { it != day }?.toString() } }
                DotLegend(
                    listOf(
                        DotTone.Unlit to stringResource(R.string.day_under, Money.format(MEDIUM_DAY)),
                        DotTone.Dim to stringResource(R.string.day_under, Money.format(LARGE_DAY)),
                        DotTone.Lit to stringResource(R.string.day_from, Money.format(LARGE_DAY)),
                    ) + listOfNotNull((DotTone.Signal to stringResource(R.string.today)).takeIf { shell.today in page.days }),
                    Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
    if (day == null) {
        if (movements.isEmpty()) DiodeText(stringResource(R.string.nothing), color = Diode.colors.textMuted)
        MovementsByDay(shell, movements, withCategory = true, editable = editable)
    } else {
        OneDay(shell, day, page.spent[day], movements.filter { it.date == day }, editable)
        DiodeButton(stringResource(R.string.whole_month), { picked = null }, Modifier.fillMaxWidth(), Emphasis.Quiet)
    }
}

@Composable
private fun Header(page: Page, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?) {
    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            DiodeText(page.name, Diode.type.heading)
            DiodeText(stringResource(R.string.day_range, page.days.first().brief(), page.days.last().brief()), Diode.type.support, color = Diode.colors.textMuted)
        }
        if (onPrevious != null || onNext != null) {
            Turn(DiodeGlyph.ChevronLeft, stringResource(R.string.previous_month), onPrevious)
            Turn(DiodeGlyph.ChevronRight, stringResource(R.string.next_month), onNext)
        }
    }
}

/** Without a month on that side, its place stays: the other arrow must not move under the finger. */
@Composable
private fun Turn(glyph: DiodeGlyph, label: String, onClick: (() -> Unit)?) {
    if (onClick == null) Spacer(Modifier.size(DiodeSpace.touch)) else DiodeIconButton(glyph, label, onClick, quiet = true)
}

@Composable
private fun Days(page: Page, today: LocalDate, picked: LocalDate?, onPick: (LocalDate) -> Unit) {
    val nothing = stringResource(R.string.nothing)
    val locale = AppLanguage.current.locale
    // The phone's region decides, as in the calendar that picks a date.
    val weekStart = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    DiodeCalendar(
        page.days.map { day ->
            val cents = page.spent[day]?.counted ?: 0
            CalendarDay(
                day.dayOfMonth.toString(),
                // Of a day to come, "Nothing" would say too much.
                if (day > today) day.spokenWithWeekday() else "${day.spokenWithWeekday()}, ${if (cents > 0) Money.format(cents) else nothing}",
                when {
                    cents <= 0 -> null
                    cents < MEDIUM_DAY -> DotTone.Unlit
                    cents < LARGE_DAY -> DotTone.Dim
                    else -> DotTone.Lit
                },
                now = day == today,
                enabled = day <= today,
            )
        },
        lead = weekStart.daysUntil(page.days.first().dayOfWeek),
        week = List(DayOfWeek.entries.size) { weekStart.plus(it.toLong()).getDisplayName(TextStyle.NARROW, locale) },
        selected = picked?.let(page.days::indexOf)?.takeIf { it >= 0 },
        onSelect = { onPick(page.days[it]) },
    )
}

@Composable
private fun OneDay(shell: Shell, day: LocalDate, spent: DaySpent?, movements: List<Movement>, editable: Boolean) {
    val total = spent?.total ?: 0
    val (unknown, known) = movements.filter { it.kind == MovementKind.Expense && it.categoryId != SAVINGS_ID }.partition { it.needsAmount }
    val count = known.size
    TileGrid {
        Tile(TileSpan.Banner) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DotText(Money.digits(total), maxPitch = 9.dp, spokenText = Money.format(total))
                val name = day.spokenWithWeekday()
                DiodeText(if (count == 0) stringResource(R.string.day_without_expense, name) else pluralStringResource(R.plurals.day_expenses, count, name, count))
                // Its amount is not in the total: the day may have cost more.
                if (unknown.isNotEmpty()) DiodeText(stringResource(R.string.without_amount, unknown.size), Diode.type.support, color = Diode.colors.textMuted)
                if (spent != null && spent.habits > 0) {
                    DiodeText(stringResource(R.string.day_habits, Money.format(spent.habits)), Diode.type.support, color = Diode.colors.textMuted)
                }
            }
        }
    }
    if (movements.isNotEmpty()) DiodeCard { movements.latestFirst().forEach { key(it.id) { MovementRow(shell, it, editable = editable) } } }
}
