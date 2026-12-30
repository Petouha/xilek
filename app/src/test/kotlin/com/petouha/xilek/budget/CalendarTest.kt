package com.petouha.xilek.budget

import com.petouha.xilek.budget.MovementKind.Expense
import com.petouha.xilek.budget.MovementKind.Income
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarTest {
    private val payday = LocalDate.of(2026, 11, 27)
    private val rent = Habit("charges", "Loyer", 72_000)
    private fun month(vararg movements: Movement) = Month("Décembre", payday, LocalDate.of(2026, 12, 27), 200_000, movements.toList())
    private fun expense(day: LocalDate, cents: Long, category: String = "loisirs", line: String? = null) = Movement(0, Expense, cents, day, category, line)

    @Test fun `a day adds up its expenses, and nothing else`() {
        val day = payday.plusDays(3)
        val month = month(expense(day, 1_000), expense(day, 250), expense(day, 5_000, SAVINGS_ID), Movement(0, Income, 9_000, day))
        assertEquals(mapOf(day to DaySpent(1_250)), month.spentByDay(emptyList()))
    }

    @Test fun `a habit is set apart on payday, and counts on any other day`() {
        val later = payday.plusDays(5)
        val month = month(expense(payday, 72_000, "charges", "Loyer"), expense(payday, 2_640), expense(later, 72_000, "charges", "Loyer"))
        val days = month.spentByDay(listOf(rent))
        assertEquals(DaySpent(74_640, habits = 72_000), days[payday])
        assertEquals(2_640L, days.getValue(payday).counted)
        assertEquals(72_000L, days.getValue(later).counted)
    }

    @Test fun `a single category leaves the others out`() {
        val month = month(expense(payday, 1_000, "loisirs"), expense(payday, 3_000, "quotidien"))
        assertEquals(mapOf(payday to DaySpent(3_000)), month.spentByDay(emptyList(), "quotidien"))
    }

    @Test fun `a payment still to sort counts on its day, and in no category`() {
        val day = payday.plusDays(2)
        val month = month(Movement(1, Expense, 1_125, day), Movement(2, Expense, 0, day, foreign = Price(1_140, Currency.Pound)))
        assertEquals(mapOf(day to DaySpent(1_125)), month.spentByDay(emptyList()))
        assertEquals(emptyMap<LocalDate, DaySpent>(), month.spentByDay(emptyList(), "quotidien"))
    }

    @Test fun `the days go from one payday to the eve of the next`() {
        val days = month().days(month().lastDay(LocalDate.of(2026, 12, 10)))
        assertEquals(payday, days.first())
        assertEquals(LocalDate.of(2026, 12, 26), days.last())
        assertEquals(30, days.size)
    }

    @Test fun `a late pay makes the month longer`() {
        assertEquals(LocalDate.of(2026, 12, 30), month().lastDay(LocalDate.of(2026, 12, 30)))
    }

    @Test fun `an expense dated just before payday has its day, one dated a year before does not`() {
        val eve = payday.minusDays(2)
        assertEquals(eve, month(expense(eve, 500), expense(payday.minusYears(1), 500)).days(payday).first())
        assertEquals(payday, month(expense(payday.minusYears(1), 500)).days(payday).first())
    }

    @Test fun `a month closed on its own payday still has one day`() {
        assertEquals(listOf(payday), month().days(payday.minusDays(1)))
    }

    @Test fun `the first day falls under its own name, whatever day the week starts on`() {
        assertEquals(4, DayOfWeek.MONDAY.daysUntil(DayOfWeek.FRIDAY))
        assertEquals(0, DayOfWeek.SUNDAY.daysUntil(DayOfWeek.SUNDAY))
        assertEquals(1, DayOfWeek.SUNDAY.daysUntil(DayOfWeek.MONDAY))
    }
}
