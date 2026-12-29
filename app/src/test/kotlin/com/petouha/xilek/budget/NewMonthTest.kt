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

    private val payday = LocalDate.of(2027, 1, 28)
    private fun Budget.spend(cents: Long, on: LocalDate, kind: MovementKind = MovementKind.Expense) =
        putMovement(Movement(nextMovementId(), kind, cents, on, "charges".takeIf { kind == MovementKind.Expense }))

    @Test fun `what was noted since the payday moves to the new month`() {
        val january = fresh.paid(december).spend(1_000, payday.minusDays(1)).spend(3_000, payday).spend(500, payday.plusDays(2), MovementKind.Income)
        val february = january.paid(payday)
        val closed = february.closedMonths.single()
        assertEquals(listOf(60_000L, 15_000L, 1_000L, 124_000L), closed.movements.map { it.cents })
        assertEquals(listOf(60_000L, 15_000L, 3_000L, 500L), february.month!!.movements.map { it.cents })
        assertEquals(200_500L - 78_000 - 40_000, february.month!!.totals(categories).left)
        assertEquals(january.month!!.latestId.takeIf { february.month!!.movements.any { m -> m.id == it } }, february.month!!.latestId)
        val ids = (closed.movements + february.month!!.movements).map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `a month started again the same day keeps its movements`() {
        val twice = fresh.paid(december).spend(3_000, december).paid(december)
        assertEquals(listOf(60_000L, 15_000L), twice.month!!.movements.map { it.cents })
    }

    @Test fun `a month started too early can be undone, as long as nothing is noted`() {
        val january = fresh.setEnvelope("charges", 7_000, "Loyer").paid(december).spend(3_000, payday)
        val proposal = january.proposeMonth(payday, French)
        val february = january.startMonth(proposal.copy(envelopes = proposal.envelopes.map { it.copy(kept = false) }, habits = emptyList()), French)
        assertEquals(january, february.reopened())
        // Noted, then deleted: nothing is lost by going back.
        val noted = february.spend(100, payday)
        assertNull(noted.reopened())
        assertEquals(january, noted.deleteMovement(noted.month!!.latestId!!).reopened())
        assertNull(february.addLine("charges", "Eau").reopened())
        assertNull(february.setEnvelope("quotidien", 5_000).reopened())
        assertNull(february.editMonth { it.copy(pay = 1) }.reopened())
        assertNull(fresh.paid(december).reopened())
        assertNull(february.reopened()!!.reopened())
    }

    @Test fun `a month can still be reopened after a change of language`() {
        val february = fresh.paid(december).paid(payday)
        assertEquals(february.reopened()!!.translatedTo(Language.English), february.translatedTo(Language.English).reopened())
    }

    @Test fun `a habit already noted since the payday is not counted twice`() {
        val january = fresh.paid(december)
        val noted = january.putMovement(Movement(january.nextMovementId(), MovementKind.Expense, 61_000, payday, "charges", "Loyer"))
        val february = noted.paid(payday)
        assertEquals(listOf(61_000L), february.month!!.movementsOf("charges", "Loyer").map { it.cents })
        assertEquals(listOf(rent, saving), february.habits)
    }

    @Test fun `a second payday within two weeks is worth a warning`() {
        val month = fresh.paid(december).month!!
        assertEquals(0, month.beganJustBefore(december))
        assertEquals(13, month.beganJustBefore(december.plusDays(13)))
        assertNull(month.beganJustBefore(december.plusDays(14)))
    }

    @Test fun `a month where nothing was noted can be deleted, with what it sent to savings`() {
        val once = fresh.paid(december)
        // Touched twice by mistake, then a movement noted: it can no longer be reopened.
        val twice = once.paid(december).spend(1_000, december.plusDays(1))
        val fixed = twice.deleteClosedMonth(0)
        assertEquals(emptyList<Month>(), fixed.closedMonths)
        assertEquals(once.savings, fixed.savings)
        assertEquals(twice.month, fixed.month)
        assertNull(fixed.reopened())
        val old = fresh.copy(closedMonths = listOf(Month("Décembre", december, december, 250_000)))
        assertEquals(fresh, old.deleteClosedMonth(0))
    }

    @Test fun `a month with something noted cannot be deleted`() {
        val real = fresh.paid(december).spend(1_000, december.plusDays(1)).paid(payday)
        assertEquals(real, real.deleteClosedMonth(0))
        assertEquals(real, real.deleteClosedMonth(7))
    }

    @Test fun `deleting an older month leaves the last payday to undo`() {
        val three = fresh.paid(december).paid(december.plusDays(1)).paid(december.plusDays(2))
        val fixed = three.deleteClosedMonth(0)
        assertEquals(1, fixed.closedMonths.size)
        assertEquals(three.reopened()!!.month, fixed.reopened()!!.month)
        assertEquals(0, fixed.reopened()!!.closedMonths.size)
    }
}
