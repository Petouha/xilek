package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToSortTest {
    private val payday = LocalDate.of(2026, 12, 27)
    private val noon = LocalTime.of(12, 41)
    private val start = startingBudget(Language.French).let { it.startMonth(it.proposeMonth(payday, Language.French).copy(pay = 200_000), Language.French) }
    private val paid = start.notePayment(3_240, "Carrefour", payday.plusDays(2), noon)

    private fun Budget.left() = checkNotNull(month).totals(categories).left

    @Test fun `a payment lowers what is left before being sorted`() {
        assertEquals(start.left() - 3_240, paid.left())
        assertEquals(listOf("Carrefour"), paid.month?.toSort?.map { it.note })
    }

    @Test fun `once sorted, it keeps its date, its time and its shop, and counts once`() {
        val sorted = paid.sortPayment(checkNotNull(paid.month).toSort.single().id, "quotidien", "Courses")
        val month = checkNotNull(sorted.month)
        assertTrue(month.toSort.isEmpty())
        assertEquals(paid.left(), sorted.left())
        assertEquals(3_240, month.spentOn("quotidien", "Courses"))
        val movement = month.movements.last()
        assertEquals(Triple(payday.plusDays(2), noon, "Carrefour"), Triple(movement.date, movement.time, movement.note))
    }

    @Test fun `sorted into an envelope, it uses the money already reserved`() {
        val reserved = paid.setEnvelope("quotidien", 10_000)
        val sorted = reserved.sortPayment(checkNotNull(reserved.month).toSort.single().id, "quotidien", null)
        assertEquals(reserved.left() + 3_240, sorted.left())
    }

    @Test fun `on payday, a payment left to sort stays counted in its month`() {
        val next = paid.startMonth(paid.proposeMonth(payday.plusDays(31), Language.French), Language.French)
        assertEquals(1, next.closedMonths.single().toSort.size)
        assertEquals(paid.left(), next.savings)
    }

    @Test fun `before the first month, there is nowhere to note a payment`() {
        val empty = startingBudget(Language.French)
        assertEquals(empty, empty.notePayment(3_240, "Carrefour", payday, noon))
    }

    @Test fun `undoing keeps the payment that arrived in between`() {
        val id = checkNotNull(paid.month).toSort.single().id
        for (after in listOf(paid.sortPayment(id, "quotidien", null), paid.deleteMovement(id))) {
            // Deleting frees the highest number: the new payment takes it, and must not replace the one that comes back.
            val now = after.notePayment(500, "Café", payday.plusDays(2), noon)
            val undone = paid.withArrivals(after, now)
            assertEquals(setOf("Carrefour", "Café"), undone.month?.toSort?.map { it.note }?.toSet())
            assertEquals(paid.left() - 500, undone.left())
        }
        assertEquals(paid, paid.withArrivals(paid.deleteMovement(id), paid.deleteMovement(id)))
    }
}
