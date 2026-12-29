package com.petouha.xilek.budget

import java.time.DayOfWeek
import java.time.LocalDate

// What each day cost. Money set aside is not spent.

/** [habits] is the part counted on payday: the rent would make every other day look empty. */
data class DaySpent(val total: Long, val habits: Long = 0) {
    val counted: Long get() = total - habits
}

/** The days something was spent, for the whole month or a single category. */
fun Month.spentByDay(habits: List<Habit>, categoryId: String? = null): Map<LocalDate, DaySpent> =
    movements
        .filter { it.kind == MovementKind.Expense && it.categoryId != SAVINGS_ID && (categoryId == null || it.categoryId == categoryId) }
        .groupBy { it.date }
        .mapValues { (day, spent) ->
            // Nothing in a movement says it came from a habit: its line and the payday do.
            val usual = if (day == paidOn) spent.filter { m -> habits.any { it.categoryId == m.categoryId && it.line == m.line } } else emptyList()
            DaySpent(spent.sumOf { it.cents }, usual.sumOf { it.cents })
        }

// An expense can be dated before the payday. A mistake of a year must not draw a year.
private const val MOST_DAYS_BEFORE = 31L

/** The days to show, up to [last]. They start on payday, or a little before if something was noted there. */
fun Month.days(last: LocalDate): List<LocalDate> {
    val earliest = paidOn.minusDays(MOST_DAYS_BEFORE)
    val first = movements.map { it.date }.filter { it in earliest..paidOn }.minOrNull() ?: paidOn
    return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= maxOf(last, paidOn) }.toList()
}

/** The last day of the month in progress: the eve of the next pay, or today when it is late. */
fun Month.lastDay(today: LocalDate): LocalDate = maxOf(nextPay.minusDays(1), today)

/** How many days from this one to [day] in a week, from 0 to 6: the empty places before the first day of a calendar. */
fun DayOfWeek.daysUntil(day: DayOfWeek): Int = (day.value - value).mod(DayOfWeek.entries.size)

/** From there, a day stands out more. */
const val MEDIUM_DAY = 2_000L
const val LARGE_DAY = 6_000L
