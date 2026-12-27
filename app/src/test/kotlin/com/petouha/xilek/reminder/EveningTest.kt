package com.petouha.xilek.reminder

import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EveningTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val nine = LocalTime.of(21, 0)

    @Test fun `the reminder is for tonight, or tomorrow once its hour has passed`() {
        assertEquals(today.atTime(nine), nextEvening(today.atTime(20, 59), nine))
        assertEquals(today.plusDays(1).atTime(nine), nextEvening(today.atTime(nine), nine))
        assertEquals(today.plusDays(1).atTime(nine), nextEvening(today.atTime(23, 0), nine))
    }

    @Test fun `it only asks when the day is empty and a month is under way`() {
        val empty = Budget(emptyList(), month = Month("Janvier", today, today.plusDays(27), 200_000))
        fun noted(on: LocalDate) = empty.copy(month = empty.month!!.copy(movements = listOf(Movement(1, MovementKind.Income, 100, on))))
        assertTrue(empty.nothingNotedOn(today))
        assertTrue(noted(today.minusDays(1)).nothingNotedOn(today))
        assertFalse(noted(today).nothingNotedOn(today))
        assertFalse(Budget(emptyList()).nothingNotedOn(today))
    }
}
