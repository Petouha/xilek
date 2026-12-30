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
    private val paid = start.notePayment(Price(3_240, Currency.Euro), "Carrefour", payday.plusDays(2), noon)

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
        assertEquals(empty, empty.notePayment(Price(3_240, Currency.Euro), "Carrefour", payday, noon))
    }

    @Test fun `undoing keeps the payment that arrived in between`() {
        val id = checkNotNull(paid.month).toSort.single().id
        for (after in listOf(paid.sortPayment(id, "quotidien", null), paid.deleteMovement(id))) {
            // Deleting frees the highest number: the new payment takes it, and must not replace the one that comes back.
            val now = after.notePayment(Price(500, Currency.Euro), "Café", payday.plusDays(2), noon)
            val undone = paid.withArrivals(after, now)
            assertEquals(setOf("Carrefour", "Café"), undone.month?.toSort?.map { it.note }?.toSet())
            assertEquals(paid.left() - 500, undone.left())
        }
        assertEquals(paid, paid.withArrivals(paid.deleteMovement(id), paid.deleteMovement(id)))
    }

    @Test fun `paid in pounds, it counts once its amount in euros is known`() {
        val abroad = start.notePayment(Price(1_140, Currency.Pound), "London Books", payday, noon)
        val payment = checkNotNull(abroad.month).toSort.single()
        assertTrue(payment.needsAmount)
        assertEquals(start.left(), abroad.left())
        val sorted = abroad.sortPayment(payment.id, "loisirs", "Shopping", 1_325)
        assertEquals(start.left() - 1_325, sorted.left())
        assertEquals(Price(1_140, Currency.Pound), sorted.month?.movements?.last()?.foreign)
    }

    @Test fun `a payment can still be sorted once its month is closed, and savings do not move`() {
        val next = paid.startMonth(paid.proposeMonth(payday.plusDays(31), Language.French), Language.French)
        val sorted = next.sortPayment(next.toSort.single().id, "quotidien", "bricolage")
        assertTrue(sorted.toSort.isEmpty())
        assertEquals(next.savings, sorted.savings)
        assertEquals(next.left(), sorted.left())
        assertEquals(3_240, sorted.closedMonths.single().spentOn("quotidien", "bricolage"))
        assertTrue("bricolage" in sorted.category("quotidien").lines)
        // A line that exists keeps its own spelling.
        assertEquals("Courses", next.sortPayment(next.toSort.single().id, "quotidien", "courses").closedMonths.single().movements.first { it.note == "Carrefour" }.line)
    }

    @Test fun `reopening a month keeps what was sorted after payday`() {
        val next = paid.startMonth(paid.proposeMonth(payday.plusDays(31), Language.French), Language.French)
        val sorted = next.sortPayment(next.toSort.single().id, "quotidien", "Courses")
        val reopened = checkNotNull(sorted.reopened())
        assertTrue(reopened.toSort.isEmpty())
        assertEquals(3_240L, reopened.month?.spentOn("quotidien", "Courses"))
        assertEquals(paid.left(), reopened.left())
    }

    @Test fun `a payment made on payday is not taken for a habit`() {
        val rent = start.copy(habits = listOf(Habit("charges", "Loyer", 60_000)))
        val noted = rent.notePayment(Price(4_000, Currency.Euro), "Agence", payday, noon)
        val sorted = noted.sortPayment(noted.toSort.single().id, "charges", "Loyer")
        assertEquals(1, sorted.notedThisMonth().size)
        assertEquals(payday, sorted.movePayday(payday.minusDays(1)).month?.movements?.single()?.date)
        assertEquals(false, sorted.canDelete(checkNotNull(sorted.month)))
    }

    @Test fun `what could not be read counts once the user says how much`() {
        val unread = start.noteUnread("Distributeur", "Retrait de 20 €", payday, noon)
        val message = unread.toSort.single()
        assertTrue(message.needsAmount)
        assertEquals(start.left(), unread.left())
        val sorted = unread.sortPayment(message.id, "quotidien", null, 2_000)
        assertEquals(start.left() - 2_000, sorted.left())
        assertEquals(null, checkNotNull(sorted.month).movements.last().said)
    }

    @Test fun `a payment without its amount follows into the new month`() {
        val unread = paid.noteUnread("Distributeur", "Retrait de 20 €", payday, noon)
        val next = unread.startMonth(unread.proposeMonth(payday.plusDays(31), Language.French), Language.French)
        assertEquals(listOf("Distributeur"), next.month?.toSort?.map { it.note })
        assertEquals(listOf("Carrefour"), next.closedMonths.single().toSort.map { it.note })
    }
}
