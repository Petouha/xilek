package com.petouha.xilek.budget

import com.petouha.xilek.budget.Language.English
import com.petouha.xilek.budget.Language.French
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageTest {
    private val payday = LocalDate.of(2026, 12, 21)

    private fun Budget.paid(on: LocalDate, language: Language) = startMonth(proposeMonth(on, language).copy(pay = 200_000), language)

    /** Two months, with an expense, an envelope on a line and another one skipped. */
    private fun used(language: Language): Budget {
        val start = startingBudget(language)
        val rent = start.category("charges").lines.first()
        val restaurants = start.category("loisirs").lines.first()
        val first = start.copy(habits = start.habits.map { it.copy(cents = 1_000) }).setEnvelope("loisirs", 7_000, restaurants).paid(payday, language)
        return first.putMovement(Movement(first.nextMovementId(), MovementKind.Expense, 2_000, payday, "loisirs", restaurants))
            .paid(LocalDate.of(2027, 1, 28), language)
            .copy(pausedEnvelopes = listOf(Envelope("charges", rent, 500)))
    }

    @Test fun `the starting names exist in both languages`() {
        assertEquals(listOf("Rent", "Phone plan", "Transit pass"), startingBudget(English).category("charges").lines)
        assertEquals(listOf("Loyer", "Forfait mobile", "Navigo"), startingBudget(French).category("charges").lines)
        assertEquals("January", proposedName(payday, English))
    }

    @Test fun `changing language renames everything the app named, and back`() {
        assertEquals(used(English), used(French).translatedTo(English))
        assertEquals(used(French), used(French).translatedTo(English).translatedTo(French))
        assertEquals(used(French), used(French).translatedTo(French))
    }

    @Test fun `changing language keeps what the user wrote`() {
        val french = startingBudget(French).addLine("loisirs", "Cinéma").paid(payday, French).editMonth { it.copy(name = "Vacances") }
        val english = french.translatedTo(English)
        assertEquals("Cinéma", english.category("loisirs").lines.single { it !in startingBudget(English).category("loisirs").lines })
        assertEquals("Vacances", english.month?.name)
    }

    @Test fun `two lines never become one`() {
        val french = startingBudget(French).addLine("charges", "Rent")
        assertEquals(french.category("charges").lines.toSet(), setOf("Loyer", "Forfait mobile", "Navigo", "Rent"))
        assertEquals(setOf("Loyer", "Phone plan", "Transit pass", "Rent"), french.translatedTo(English).category("charges").lines.toSet())
    }

    @Test fun `a month being filled in changes language too`() {
        val french = startingBudget(French)
        val english = startingBudget(English)
        val filled = french.proposeMonth(payday, French).copy(pay = 200_000)
        assertEquals(english.proposeMonth(payday, English).copy(pay = 200_000), filled.translatedTo(English, french.categories))
    }
}
