package com.petouha.xilek.budget

import com.petouha.xilek.budget.Language.French
import com.petouha.xilek.budget.MovementKind.Deposit
import com.petouha.xilek.budget.MovementKind.Expense
import com.petouha.xilek.budget.MovementKind.Withdrawal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditsTest {
    private val payday = LocalDate.of(2026, 12, 21)
    private val today = LocalDate.of(2026, 12, 24)
    private val rent = Habit("charges", "Loyer", 60_000)
    private val phone = Habit("charges", "Forfait", 1_200)
    private val start = Budget(
        categories = listOf(
            Category("charges", "Charges", listOf("Loyer", "Forfait")),
            Category("loisirs", "Loisirs", listOf("Restos", "Sorties")),
            Category(SAVINGS_ID, "Économies", listOf("Épargne")),
        ),
        habits = listOf(rent, phone),
    ).let { it.startMonth(it.proposeMonth(payday, French).copy(pay = 200_000), French) }

    private fun Budget.spend(cents: Long, line: String?, category: String = "loisirs", date: LocalDate = today) =
        putMovement(Movement(nextMovementId(), Expense, cents, date, category, line))
    private fun Budget.lines(id: String) = category(id).lines
    private fun Budget.left() = month!!.totals(categories).left

    @Test fun `adding an expense highlights it and moves its line to the front`() {
        val after = start.spend(1_450, "Sorties")
        assertEquals(1_450, after.month!!.totals(after.categories).latest)
        assertEquals(listOf("Sorties", "Restos"), after.lines("loisirs"))
        assertEquals(start.left() - 1_450, after.left())
    }

    @Test fun `the line is optional`() {
        val after = start.spend(1_000, "  ")
        assertNull(after.month!!.movements.last().line)
        assertEquals(start.lines("loisirs"), after.lines("loisirs"))
    }

    @Test fun `a new line is created, a known line is found whatever its case`() {
        assertEquals(listOf("Cinéma", "Restos", "Sorties"), start.spend(900, " Cinéma ").lines("loisirs"))
        val known = start.spend(900, "restos")
        assertEquals("Restos", known.month!!.movements.last().line)
        assertEquals(listOf("Restos", "Sorties"), known.lines("loisirs"))
    }

    @Test fun `editing a movement does not add it a second time`() {
        val added = start.spend(1_450, "Restos")
        val move = added.month!!.movements.last()
        val moved = added.putMovement(move.copy(cents = 2_000, categoryId = "charges", line = null))
        assertEquals(added.month!!.movements.size, moved.month!!.movements.size)
        assertEquals(0, moved.month!!.spentIn("loisirs"))
        assertEquals(start.left() - 2_000, moved.left())
    }

    @Test fun `deleting a movement gives the money back`() {
        val added = start.spend(1_450, "Restos")
        assertEquals(start.left(), added.deleteMovement(added.month!!.latestId!!).left())
    }

    @Test fun `adding the same line twice does nothing`() {
        assertEquals(listOf("Restos", "Sorties", "Concerts"), start.addLine("loisirs", " Concerts ").lines("loisirs"))
        assertEquals(start, start.addLine("loisirs", "sorties"))
        assertEquals(start, start.addLine("loisirs", " "))
    }

    @Test fun `an envelope at zero no longer exists`() {
        val with = start.setEnvelope("loisirs", 20_000)
        assertEquals(start.left() - 20_000, with.left())
        assertNull(with.setEnvelope("loisirs", 0).category("loisirs").envelope)
    }

    @Test fun `a line can have an envelope, and lose it`() {
        val with = start.setEnvelope("loisirs", 7_000, "Restos")
        assertEquals(start.left() - 7_000, with.left())
        assertNull(with.category("loisirs").envelope)
        assertEquals(start, with.setEnvelope("loisirs", 0, "Restos"))
    }

    @Test fun `the envelope follows a line that is renamed or deleted`() {
        val with = start.setEnvelope("loisirs", 7_000, "Restos")
        val renamed = with.saveLine("loisirs", "Restos", "Cantine", monthly = false, cents = 0, today)
        assertEquals(mapOf("Cantine" to 7_000L), renamed.category("loisirs").lineEnvelopes)
        assertEquals(emptyMap<String, Long>(), with.deleteLine("loisirs", "Restos").category("loisirs").lineEnvelopes)
    }

    @Test fun `two merged lines add up their envelopes`() {
        val both = start.setEnvelope("loisirs", 7_000, "Restos").setEnvelope("loisirs", 3_000, "Sorties")
        val joined = both.saveLine("loisirs", "Restos", "Sorties", monthly = false, cents = 0, today)
        assertEquals(mapOf("Sorties" to 10_000L), joined.category("loisirs").lineEnvelopes)
        assertEquals(both.left(), joined.left())
    }

    @Test fun `saving a line changes its envelope`() {
        val with = start.saveLine("loisirs", "Restos", "Restos", monthly = false, cents = 0, today, envelope = 7_000)
        assertEquals(start.setEnvelope("loisirs", 7_000, "Restos"), with)
        assertEquals(start, with.saveLine("loisirs", "Restos", "Restos", monthly = false, cents = 0, today, envelope = 0))
    }

    @Test fun `changing a line with one expense changes the expense and the habit`() {
        val after = start.saveLine("charges", "Loyer", "Appartement", monthly = true, cents = 62_000, today)
        assertEquals(63_200, after.month!!.spentIn("charges"))
        assertEquals(listOf(rent.copy(line = "Appartement", cents = 62_000), phone), after.habits)
        assertEquals(listOf("Appartement", "Forfait"), after.lines("charges"))
        assertEquals(payday, after.month!!.movementsOf("charges", "Appartement").single().date)
    }

    @Test fun `filling an empty line adds the expense, emptying it removes it`() {
        val filled = start.saveLine("loisirs", "Restos", "Restos", monthly = false, cents = 3_000, today)
        assertEquals(3_000, filled.month!!.movementsOf("loisirs", "Restos").single().cents)
        assertEquals(start.habits, filled.habits)
        val emptied = filled.saveLine("loisirs", "Restos", "Restos", monthly = false, cents = 0, today)
        assertEquals(start.month!!.movements, emptied.month!!.movements)
    }

    @Test fun `a line with several expenses keeps their amounts`() {
        val two = start.spend(1_000, "Restos").spend(2_500, "Restos")
        val after = two.saveLine("loisirs", "Restos", "Cantine", monthly = true, cents = 99_999, today)
        assertEquals(listOf(1_000L, 2_500L), after.month!!.movementsOf("loisirs", "Cantine").map { it.cents })
        assertEquals(2_500, after.habit("loisirs", "Cantine")!!.cents)
    }

    @Test fun `taking another line's name merges them`() {
        val both = start.spend(1_000, "Restos").spend(2_000, "Sorties")
        val after = both.saveLine("loisirs", "Restos", "sorties", monthly = false, cents = 1_000, today)
        assertEquals(listOf("Sorties"), after.lines("loisirs"))
        assertEquals(2, after.month!!.movementsOf("loisirs", "Sorties").size)
    }

    @Test fun `fixing a capital letter renames the line`() {
        assertEquals(listOf("RESTOS", "Sorties"), start.saveLine("loisirs", "Restos", "RESTOS", false, 0, today).lines("loisirs"))
    }

    @Test fun `deleting a line keeps its expenses`() {
        val after = start.deleteLine("charges", "Loyer")
        assertEquals(start.left(), after.left())
        assertEquals(listOf(phone), after.habits)
        assertEquals(1, after.month!!.movements.count { it.categoryId == "charges" && it.line == null })
    }

    @Test fun `movements are sorted from latest to oldest`() {
        val moves = start.spend(1, null, date = today).spend(2, null, date = payday).spend(3, null, date = today).month!!.movements
        assertEquals(listOf(3L, 1L, 2L), moves.latestFirst().map { it.cents }.take(3))
    }

    @Test fun `a withdrawal raises what is left and lowers savings`() {
        val saved = start.spend(10_000, "Épargne", SAVINGS_ID)
        val taken = saved.putMovement(Movement(saved.nextMovementId(), Withdrawal, 4_000, today))
        assertEquals(6_000, taken.savings)
        assertEquals(saved.left() + 4_000, taken.left())
    }

    @Test fun `a deposit raises savings and leaves the month alone`() {
        val given = start.putMovement(Movement(start.nextMovementId(), Deposit, 200_000, today))
        assertEquals(start.savings + 200_000, given.savings)
        assertEquals(start.month!!.totals(start.categories), given.month!!.totals(given.categories))
        assertEquals(given.savings, given.withdrawable())
        assertEquals(start.month!!.addedToSavings + 200_000, given.month!!.addedToSavings)
        assertEquals(start.savings, given.deleteMovement(given.month!!.movements.last().id).savings)
    }

    @Test fun `a deposit stays in savings once its month is closed`() {
        val given = start.putMovement(Movement(start.nextMovementId(), Deposit, 200_000, today))
        val payday = LocalDate.of(2027, 1, 28)
        val next = { b: Budget -> b.startMonth(b.proposeMonth(payday, French), French) }
        assertEquals(next(start).savingsBeforeMonth + 200_000, next(given).savingsBeforeMonth)
        assertEquals(next(start).left(), next(given).left())
    }

    @Test fun `the day of the month goes from one to the eve of payday`() {
        val month = start.month!!
        assertEquals(37, month.length)
        assertEquals(1, month.dayNumber(payday))
        assertEquals(4, month.dayNumber(today))
        assertEquals(37, month.dayNumber(month.nextPay.plusDays(9)))
    }

    @Test fun `saving a line without an expense keeps the amount of its habit`() {
        val skipped = start.deleteMovement(start.month!!.movementsOf("charges", "Loyer").single().id)
        assertEquals(skipped, skipped.saveLine("charges", "Loyer", "Loyer", monthly = true, cents = 0, today))
        val renamed = skipped.saveLine("charges", "Loyer", "Appartement", monthly = true, cents = 0, today)
        assertEquals(60_000, renamed.habit("charges", "Appartement")!!.cents)
    }

    @Test fun `two merged lines add up their habits`() {
        val joined = start.saveLine("charges", "Forfait", "Loyer", monthly = true, cents = 1_200, today)
        assertEquals(listOf(rent.copy(cents = 61_200)), joined.habits)
        assertEquals(start.left(), joined.left())
    }

    @Test fun `what is taken back from savings counts against what was put in`() {
        val given = start.putMovement(Movement(start.nextMovementId(), Deposit, 5_000, today))
        assertEquals(-2_000, given.putMovement(Movement(given.nextMovementId(), Withdrawal, 7_000, today)).month!!.savedInMonth)
    }

    @Test fun `clearing the month keeps its habits, its lines and its envelopes`() {
        val with = start.setEnvelope("loisirs", 7_000)
        val busy = with.spend(1_000, "Cinéma").spend(500, "Loyer", "charges")
            .let { it.putMovement(Movement(it.nextMovementId(), Withdrawal, 4_000, today)) }
        val cleared = busy.clearMonth()
        assertEquals(with.month, cleared.month)
        assertEquals(busy.categories, cleared.categories)
        assertEquals(start.savings, cleared.savings)
        assertEquals(cleared, cleared.clearMonth())
    }

    @Test fun `clearing a month after correcting its payday keeps the rent`() {
        val day = LocalDate.of(2026, 12, 21)
        val start = startingBudget(Language.French).copy(habits = listOf(Habit("charges", "Loyer", 60_000)))
            .let { it.startMonth(it.proposeMonth(day, Language.French).copy(pay = 200_000), Language.French) }
        val noted = start.putMovement(Movement(start.nextMovementId(), MovementKind.Expense, 1_000, day.plusDays(1), "loisirs"))
        val cleared = noted.movePayday(day.minusDays(1)).clearMonth()
        assertEquals(listOf(60_000L), cleared.month?.movements?.map { it.cents })
        assertEquals(day.minusDays(1), cleared.month?.paidOn)
    }
}
