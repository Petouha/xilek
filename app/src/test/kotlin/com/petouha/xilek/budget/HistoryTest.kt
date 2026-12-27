package com.petouha.xilek.budget

import com.petouha.xilek.budget.Language.French
import com.petouha.xilek.budget.MovementKind.Expense
import com.petouha.xilek.budget.MovementKind.Withdrawal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryTest {
    private val day = LocalDate.of(2026, 8, 3)
    private fun month(vararg movements: Movement, pay: Long = 200_000) = Month("Août", LocalDate.of(2026, 7, 28), LocalDate.of(2026, 8, 27), pay, movements.toList())
    private fun expense(category: String, cents: Long, line: String? = null) = Movement(0, Expense, cents, day, category, line)

    @Test fun `money set aside is not spent`() {
        val month = month(expense("charges", 60_000), expense(SAVINGS_ID, 15_000))
        assertEquals(60_000, month.consumed)
        assertEquals(0, month.overspent)
    }

    @Test fun `a month in the red says by how much, withdrawals counted in`() {
        assertEquals(14_000, month(expense("loisirs", 214_000)).overspent)
        assertEquals(4_000, month(expense("loisirs", 214_000), Movement(0, Withdrawal, 10_000, day)).overspent)
    }

    @Test fun `the lines of a category, largest first`() {
        val month = month(expense("loisirs", 1_000, "Restos"), expense("loisirs", 5_000), expense("loisirs", 6_000, "Restos"), expense("charges", 60_000, "Loyer"))
        assertEquals(listOf("Restos" to 7_000L, null to 5_000L), month.spentByLine("loisirs"))
    }

    @Test fun `a closed month ends when the next pay really came`() {
        val categories = startingBudget(French).categories
        val first = Budget(categories).let { it.startMonth(it.proposeMonth(LocalDate.of(2026, 10, 28), French).copy(pay = 200_000), French) }
        val second = first.startMonth(first.proposeMonth(LocalDate.of(2026, 11, 30), French), French)
        val third = second.startMonth(second.proposeMonth(LocalDate.of(2026, 12, 21), French), French)
        assertEquals(LocalDate.of(2026, 11, 30), third.endOf(0))
        assertEquals(LocalDate.of(2026, 12, 21), third.endOf(1))
    }

    @Test fun `January belongs to its own year, even paid in December`() {
        val budget = startingBudget(French)
        assertEquals(2027, budget.startMonth(budget.proposeMonth(LocalDate.of(2026, 12, 21), French).copy(pay = 200_000), French).month!!.year)
    }

    @Test fun `the usual amount is the average of the other months`() {
        assertEquals(50_000L, listOf(20_000L, 70_000L, 20_000L).gapFromUsual(1))
        assertEquals(-25_000L, listOf(20_000L, 70_000L, 20_000L).gapFromUsual(0))
        assertEquals("a small gap is not worth a word", 0L, listOf(20_000L, 20_900L, 20_000L).gapFromUsual(1))
        assertNull("two months do not make a habit", listOf(20_000L, 70_000L).gapFromUsual(1))
    }

    @Test fun `with many months, only the closest count as usual`() {
        val amounts = List(12) { 900_000L } + 910_000L + List(12) { 20_000L } + 30_000L
        assertEquals(10_000L, amounts.gapFromUsual(amounts.lastIndex))
        assertEquals(0L, amounts.gapFromUsual(0))
    }

    @Test fun `short names stay different`() {
        val names = listOf("Mai", "Juin", "Juillet", "Août", "Juin")
        assertEquals(listOf("Mai", "Juin", "Juil", "Aoû", "Juin"), names.map { shortName(it, names) })
    }
}
