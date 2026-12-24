package com.petouha.xilek.budget

import com.petouha.xilek.budget.Language.French
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewMonthTest {
    private val categories = listOf(
        Category("charges", "Charges", listOf("Loyer")),
        Category("quotidien", "Quotidien", envelope = 40_000),
        Category(SAVINGS_ID, "Économies", listOf("Épargne")),
    )
    private val rent = Habit("charges", "Loyer", 60_000)
    private val saving = Habit(SAVINGS_ID, "Épargne", 15_000)
    private val fresh = Budget(categories, listOf(rent, saving), initialSavings = 109_000)
    private val december = LocalDate.of(2026, 12, 21)

    private fun Budget.paid(on: LocalDate, pay: Long = 200_000) = startMonth(proposeMonth(on, French).copy(pay = pay), French)

    @Test fun `from the 15th, the name is that of the next month`() {
        assertEquals("Décembre", proposedName(LocalDate.of(2026, 12, 14), French))
        assertEquals("Janvier", proposedName(LocalDate.of(2026, 12, 15), French))
        assertEquals("Février", proposedName(LocalDate.of(2027, 1, 31), French))
    }

    @Test fun `the next payday is offered on the 27th of the month the pay will serve`() {
        assertEquals(LocalDate.of(2027, 1, 27), proposedNextPay(december))
        assertEquals(LocalDate.of(2027, 1, 27), proposedNextPay(LocalDate.of(2027, 1, 2)))
        assertEquals(LocalDate.of(2027, 2, 27), proposedNextPay(LocalDate.of(2027, 1, 31)))
    }

    @Test fun `changing the payday changes the name and the next payday`() {
        val moved = fresh.proposeMonth(LocalDate.of(2027, 1, 3), French).paidOn(LocalDate.of(2027, 1, 28), French)
        assertEquals("Février", moved.name)
        assertEquals(LocalDate.of(2027, 2, 27), moved.nextPay)
    }

    @Test fun `changing the payday keeps what the user has chosen`() {
        val chosen = fresh.proposeMonth(LocalDate.of(2027, 1, 3), French).copy(name = "Vacances", nextPay = LocalDate.of(2027, 1, 30))
        assertEquals(chosen.copy(paidOn = december), chosen.paidOn(december, French))
    }

    @Test fun `the first month starts without a known pay and closes nothing`() {
        assertEquals(0, fresh.proposeMonth(december, French).pay)
        val started = fresh.paid(december)
        assertEquals("Janvier", started.month?.name)
        assertEquals(emptyList<Month>(), started.closedMonths)
    }

    @Test fun `checked habits are counted on the payday`() {
        val month = fresh.paid(december).month!!
        assertEquals(listOf("Loyer", "Épargne"), month.movements.map { it.line })
        assertEquals(setOf(december), month.movements.map { it.date }.toSet())
        assertEquals(200_000L - 75_000 - 40_000, month.totals(categories).left)
        assertNull(month.latestId)
    }

    @Test fun `an unchecked habit skips this month but is still offered`() {
        val proposal = fresh.proposeMonth(december, French)
        val started = fresh.startMonth(proposal.copy(habits = proposal.habits.map { it.copy(kept = it.habit != rent) }), French)
        assertEquals(listOf("Épargne"), started.month!!.movements.map { it.line })
        assertEquals(listOf(rent, saving), started.habits)
    }

    @Test fun `a habit amount changed on payday is remembered`() {
        val dearer = rent.copy(cents = 62_000)
        val started = fresh.startMonth(fresh.proposeMonth(december, French).copy(habits = listOf(HabitChoice(dearer))), French)
        assertEquals(62_000, started.month!!.spentIn("charges"))
        assertEquals(listOf(dearer), started.habits)
    }

    @Test fun `a habit at zero adds no expense`() {
        val started = fresh.copy(habits = listOf(rent.copy(cents = 0))).paid(december)
        assertEquals(emptyList<Movement>(), started.month!!.movements)
    }

    @Test fun `each month starts from zero, everything left goes to savings`() {
        val january = fresh.paid(december)
        val february = january.paid(LocalDate.of(2027, 1, 28), pay = 210_000)

        assertEquals(124_000, january.savings)
        // 200,000 of pay minus 75,000 of habits: the untouched envelope and the free money, together.
        assertEquals(124_000L + 125_000, february.savingsBeforeMonth)
        assertEquals(139_000L + 125_000, february.savings)
        assertEquals(210_000, february.month!!.totals(categories).total)
        val closed = february.closedMonths.single()
        assertEquals(january.month!!.movements, closed.movements.dropLast(1))
        assertEquals(0, closed.totals(categories.map { it.copy(envelope = null) }).left)
    }

    @Test fun `a month in the red takes nothing from savings`() {
        val january = fresh.paid(december)
        val over = january.putMovement(Movement(january.nextMovementId(), MovementKind.Expense, 130_000, december, "charges"))
        val february = over.paid(LocalDate.of(2027, 1, 28))
        assertEquals(124_000, february.savingsBeforeMonth)
        assertEquals(over.month, february.closedMonths.single())
    }

    @Test fun `overspending elsewhere eats into what was left in the envelopes`() {
        val january = fresh.paid(december)
        val over = january.putMovement(Movement(january.nextMovementId(), MovementKind.Expense, 100_000, december, "charges"))
        assertEquals(124_000L + 25_000, over.paid(LocalDate.of(2027, 1, 28)).savingsBeforeMonth)
    }

    @Test fun `months closed before this rule keep their savings`() {
        val old = Month("Décembre", LocalDate.of(2026, 11, 27), december, 200_000)
        assertEquals(109_000, fresh.copy(closedMonths = listOf(old)).paid(december).savingsBeforeMonth)
    }

    @Test fun `an unchecked envelope reserves nothing this month but is still offered`() {
        val budget = fresh.setEnvelope("charges", 7_000, "Loyer")
        val proposal = budget.proposeMonth(december, French).copy(pay = 200_000)
        val whole = Envelope("quotidien", null, 40_000)
        assertEquals(setOf(whole, Envelope("charges", "Loyer", 7_000)), proposal.envelopes.map { it.envelope }.toSet())

        val started = budget.startMonth(proposal.copy(envelopes = proposal.envelopes.map { it.copy(kept = false) }), French)
        assertEquals(125_000, started.month!!.totals(started.categories).left)

        val next = started.paid(LocalDate.of(2027, 1, 28))
        assertEquals(40_000L, next.category("quotidien").envelope)
        assertEquals(mapOf("Loyer" to 7_000L), next.category("charges").lineEnvelopes)
        assertEquals(emptyList<Envelope>(), next.pausedEnvelopes)
    }

    @Test fun `an envelope amount changed on payday is remembered`() {
        val proposal = fresh.proposeMonth(december, French)
        val started = fresh.startMonth(proposal.copy(envelopes = listOf(EnvelopeChoice(Envelope("quotidien", null, 30_000)))), French)
        assertEquals(30_000L, started.category("quotidien").envelope)
    }

    @Test fun `last month's pay is offered again`() {
        assertEquals(200_000, fresh.paid(december).proposeMonth(LocalDate.of(2027, 1, 28), French).pay)
    }

    @Test fun `two movements never have the same number`() {
        val february = fresh.paid(december).paid(LocalDate.of(2027, 1, 28))
        val ids = (february.closedMonths + february.month!!).flatMap { it.movements }.map { it.id }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ids)
        assertEquals(6, february.nextMovementId())
    }
}
