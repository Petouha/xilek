package com.petouha.xilek.budget

import com.petouha.xilek.budget.MovementKind.Expense
import com.petouha.xilek.budget.MovementKind.Income
import com.petouha.xilek.budget.MovementKind.Withdrawal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetTest {
    private val payday = LocalDate.of(2026, 12, 21)
    private val nextPay = LocalDate.of(2027, 1, 27)
    private var lastId = 0L

    private fun expense(category: String, cents: Long, line: String? = null) =
        Movement(++lastId, Expense, cents, payday, category, line)
    private fun income(cents: Long) = Movement(++lastId, Income, cents, payday)
    private fun withdrawal(cents: Long) = Movement(++lastId, Withdrawal, cents, payday)
    private fun month(vararg movements: Movement, pay: Long = 200_000) =
        Month("Janvier", payday, nextPay, pay, movements.toList(), movements.lastOrNull()?.id)

    private val plain = listOf(Category("charges", "Charges"), Category("loisirs", "Loisirs"), Category(SAVINGS_ID, "Économies"))
    private val withEnvelope = plain.map { if (it.id == "loisirs") it.copy(envelope = 20_000) else it }

    @Test fun `what is left is the pay minus the expenses`() {
        assertEquals(120_000, month(expense("charges", 80_000)).totals(plain).left)
    }

    @Test fun `money received and withdrawals raise the total`() {
        val totals = month(income(5_000), withdrawal(3_000)).totals(plain)
        assertEquals(208_000, totals.total)
        assertEquals(208_000, totals.left)
        assertEquals(0, totals.spent)
    }

    @Test fun `setting money aside lowers what is left`() {
        assertEquals(185_000, month(expense(SAVINGS_ID, 15_000)).totals(plain).left)
    }

    @Test fun `what is left goes negative when overspending`() {
        assertEquals(-1_050, month(expense("loisirs", 11_050), pay = 10_000).totals(plain).left)
    }

    @Test fun `spending within an envelope does not change what is left, exceeding it does`() {
        val rent = expense("charges", 80_000)
        fun left(leisure: Long) = month(rent, expense("loisirs", leisure)).totals(withEnvelope).left
        assertEquals(100_000, month(rent).totals(withEnvelope).left)
        assertEquals(100_000, left(5_000))
        assertEquals(100_000, left(20_000))
        assertEquals(95_000, left(25_000))
    }

    @Test fun `an overspent envelope does not take from the others`() {
        val both = withEnvelope.map { if (it.id == "charges") it.copy(envelope = 60_000) else it }
        assertEquals(60_000, month(expense("loisirs", 25_000)).totals(both).reserved)
    }

    private fun withLine(whole: Long?) =
        plain.map { if (it.id == "loisirs") it.copy(envelope = whole, lineEnvelopes = mapOf("Vêtements" to 7_000L)) else it }

    @Test fun `buying from a line's envelope lowers it without touching what is left`() {
        val categories = withLine(null)
        val bought = month(expense("loisirs", 2_000, "Vêtements"), expense("loisirs", 1_500, "Vêtements"))
        assertEquals(193_000, month().totals(categories).left)
        assertEquals(193_000, bought.totals(categories).left)
        assertEquals(listOf(Envelope("loisirs", "Vêtements", 3_500)), bought.leftInEnvelopes(categories))
        assertEquals(191_500, month(expense("loisirs", 8_500, "Vêtements")).totals(categories).left)
    }

    @Test fun `an expense without a line, or of another line, does not take from the envelope`() {
        val month = month(expense("loisirs", 1_000), expense("loisirs", 1_000, "Restos"))
        assertEquals(7_000, month.totals(withLine(null)).reserved)
    }

    @Test fun `a line's envelope is part of its category's`() {
        val categories = withLine(20_000)
        assertEquals(20_000, month().totals(categories).reserved)
        assertEquals(listOf(Envelope("loisirs", null, 13_000), Envelope("loisirs", "Vêtements", 7_000)), month().leftInEnvelopes(categories))
        // Restaurants emptied the category: what is promised to the line stays reserved.
        assertEquals(7_000, month(expense("loisirs", 20_000, "Restos")).totals(categories).reserved)
    }

    @Test fun `the last addition only counts if it is an expense that is still there`() {
        assertEquals(700, month(expense("loisirs", 700)).totals(plain).latest)
        assertEquals(0, month(expense("loisirs", 700), income(900)).totals(plain).latest)
        assertEquals(0, month(expense("loisirs", 700)).copy(latestId = 999).totals(plain).latest)
    }

    @Test fun `the mockup's example gives the same numbers`() {
        val categories = plain + Category("quotidien", "Quotidien", envelope = 40_000) + Category("imprevus", "Imprévus")
        val month = month(
            expense("charges", 60_000), expense("charges", 1_200), expense("charges", 9_000), expense(SAVINGS_ID, 15_000),
            expense("quotidien", 6_180), expense("imprevus", 4_500), expense("loisirs", 1_450),
        )
        assertEquals(Totals(total = 200_000, spent = 97_330, reserved = 33_820, latest = 1_450), month.totals(categories))
        assertEquals(68_850, month.totals(categories).left)
        assertEquals(124_000, Budget(categories, initialSavings = 109_000, month = month).savings)
        assertEquals(36, month.daysLeft(LocalDate.of(2026, 12, 22)))
    }

    @Test fun `a late pay leaves one day on the counter`() {
        assertEquals(0, month().daysLeft(nextPay))
        assertEquals(-5, month().daysLeft(nextPay.plusDays(5)))
    }

    @Test fun `you cannot withdraw more than your savings`() {
        val taken = withdrawal(10_000)
        val budget = Budget(plain, initialSavings = 30_000, month = month(taken))
        assertEquals(20_000, budget.withdrawable())
        assertEquals(30_000, budget.withdrawable(editing = taken))
    }

    @Test fun `editing anything but a withdrawal gives nothing more to withdraw`() {
        val saved = expense(SAVINGS_ID, 10_000)
        assertEquals(10_000, Budget(plain, month = month(saved)).withdrawable(editing = saved))
    }

    @Test fun `without savings, nothing to withdraw`() {
        val budget = Budget(plain, month = month(withdrawal(5_000)))
        assertEquals(-5_000, budget.savings)
        assertEquals(0, budget.withdrawable())
    }

    @Test fun `envelopes that reserve too much are not an overspending`() {
        val greedy = plain.map { if (it.id == "loisirs") it.copy(envelope = 300_000) else it }
        val totals = month(expense("loisirs", 10_000)).totals(greedy)
        assertEquals(-100_000, totals.left)
        assertEquals(100_000, totals.uncovered)
        assertEquals(190_000, totals.unspent)
        assertEquals(0, totals.over)
    }

    @Test fun `an overspending does not count what the envelopes reserve`() {
        val totals = month(expense("charges", 210_000)).totals(withEnvelope)
        assertEquals(10_000, totals.over)
        assertEquals(0, totals.uncovered)
    }
}
