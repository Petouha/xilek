package com.petouha.xilek.storage

import com.petouha.xilek.budget.Language.French
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Currency
import com.petouha.xilek.budget.Envelope
import com.petouha.xilek.budget.Habit
import com.petouha.xilek.budget.LastPayday
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.Price
import com.petouha.xilek.budget.notePayment
import com.petouha.xilek.budget.noteUnread
import com.petouha.xilek.budget.proposeMonth
import com.petouha.xilek.budget.putMovement
import com.petouha.xilek.budget.setEnvelope
import com.petouha.xilek.budget.startMonth
import com.petouha.xilek.budget.startingBudget
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BudgetJsonTest {
    private val payday = LocalDate.of(2026, 12, 21)

    @Test fun `what is read back is what was written`() {
        val first = startingBudget(French).let { it.startMonth(it.proposeMonth(payday, French).copy(pay = 200_000), French) }
        val second = first.startMonth(first.proposeMonth(LocalDate.of(2027, 1, 28), French), French)
        val envelopes = first.setEnvelope("loisirs", 7_000, "Shopping").copy(pausedEnvelopes = listOf(Envelope("quotidien", null, 40_000)))
        val deposit = first.putMovement(Movement(first.nextMovementId(), MovementKind.Deposit, 200_000, payday, note = "Livret"))
        val payment = first.notePayment(Price(3_240, Currency.Euro), "Carrefour", payday, LocalTime.of(12, 41))
        val abroad = first.notePayment(Price(1_140, Currency.Pound), "London Books", payday, LocalTime.of(10, 20))
        val unread = first.noteUnread("Distributeur", "Retrait de 20 €", payday, LocalTime.of(9, 30))
        for (budget in listOf(startingBudget(French), first, second, envelopes, deposit, payment, abroad, unread)) {
            assertEquals(budget, BudgetJson.decode(BudgetJson.encode(budget)))
            assertEquals(budget, BudgetJson.decodeBackup(BudgetJson.encode(budget)))
        }
    }

    /**
     * A real version 1 file, frozen. If this test breaks, the app could no longer read the data
     * already on phones: convert the old format, do not correct this text.
     */
    @Test fun `a version 1 file can still be read`() {
        val saved = """{"version":1,"budget":{"categories":[{"id":"charges","name":"Charges","lines":["Loyer"],"envelope":null},{"id":"quotidien","name":"Quotidien","lines":[],"envelope":40000},{"id":"economies","name":"Économies","lines":[],"envelope":null}],"habits":[{"categoryId":"charges","line":"Loyer","cents":60000}],"initialSavings":109000,"month":{"name":"Janvier","paidOn":"2026-12-21","nextPay":"2027-01-27","pay":200000,"movements":[{"id":1,"kind":"Expense","cents":60000,"date":"2026-12-21","categoryId":"charges","line":"Loyer","note":""},{"id":2,"kind":"Income","cents":5000,"date":"2026-12-22","categoryId":null,"line":null,"note":"Remboursement"}],"latestId":2},"closedMonths":[]}}"""
        val expected = Budget(
            categories = listOf(Category("charges", "Charges", listOf("Loyer")), Category("quotidien", "Quotidien", envelope = 40_000), Category("economies", "Économies")),
            habits = listOf(Habit("charges", "Loyer", 60_000)),
            initialSavings = 109_000,
            month = Month(
                "Janvier", payday, LocalDate.of(2027, 1, 27), 200_000,
                listOf(
                    Movement(1, MovementKind.Expense, 60_000, payday, "charges", "Loyer"),
                    Movement(2, MovementKind.Income, 5_000, LocalDate.of(2026, 12, 22), note = "Remboursement"),
                ),
                latestId = 2,
            ),
        )
        assertEquals(expected, BudgetJson.decode(saved))
    }

    @Test fun `a backup with a date or an amount that makes no sense is refused`() {
        val good = startingBudget(French).let { it.startMonth(it.proposeMonth(payday, French).copy(pay = 200_000), French) }
        val month = checkNotNull(good.month)
        val expense = Movement(1, MovementKind.Expense, 1_000, payday, "charges")
        val far = LocalDate.of(8_000_000, 1, 1)
        val broken = listOf(
            good.copy(month = month.copy(nextPay = far)),
            good.copy(month = month.copy(paidOn = LocalDate.of(-5, 1, 1))),
            good.copy(month = month.copy(pay = -1)),
            good.copy(month = month.copy(movements = listOf(expense.copy(date = far)))),
            good.copy(month = month.copy(movements = listOf(expense.copy(cents = Long.MAX_VALUE)))),
            good.copy(month = month.copy(movements = listOf(expense.copy(foreign = Price(-1, Currency.Pound))))),
            good.copy(closedMonths = listOf(month.copy(nextPay = far))),
            good.copy(lastPayday = LastPayday(good.copy(month = month.copy(nextPay = far)), good)),
            good.copy(initialSavings = -1),
            good.copy(habits = listOf(Habit("charges", "Loyer", -1))),
            good.copy(pausedEnvelopes = listOf(Envelope("charges", null, -1))),
            good.setEnvelope("loisirs", Long.MAX_VALUE),
            good.setEnvelope("loisirs", Long.MAX_VALUE, "Shopping"),
        )
        for (budget in broken) {
            val text = BudgetJson.encode(budget)
            assertThrows(IllegalArgumentException::class.java) { BudgetJson.decodeBackup(text) }
            // The app's own file still opens: it is all the user has.
            assertEquals(budget, BudgetJson.decode(text))
        }
    }

    @Test fun `a file with a missing category is refused`() {
        val broken = BudgetJson.encode(startingBudget(French)).replace("\"id\":\"charges\"", "\"id\":\"autre\"")
        assertThrows(IllegalArgumentException::class.java) { BudgetJson.decode(broken) }
    }

    @Test fun `a file of an unknown version is refused`() {
        val future = BudgetJson.encode(startingBudget(French)).replace("\"version\":1", "\"version\":2")
        assertThrows(IllegalArgumentException::class.java) { BudgetJson.decode(future) }
    }
}
