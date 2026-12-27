package com.petouha.xilek.budget

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val today = LocalDate.of(2026, 12, 27)
    private var last = 0L
    private fun expense(line: String?, cents: Long, daysAgo: Long, note: String = "", category: String = "loisirs") =
        Movement(++last, MovementKind.Expense, cents, today.minusDays(daysAgo), category, line, note)
    private fun month(name: String, vararg moves: Movement) = Month(name, today, today.plusDays(30), 200_000, moves.toList())

    private val budget = Budget(
        listOf(Category("loisirs", "Loisirs", listOf("Restos", "Sorties", "Vélo")), Category("charges", "Charges", listOf("Loyer")), Category(SAVINGS_ID, "Économies", listOf("Épargne"))),
        listOf(Habit("charges", "Loyer", 60_000)),
        closedMonths = listOf(
            month("Novembre", expense("Restos", 16_200, 40), expense("Loyer", 60_000, 41, category = "charges")),
            month("Décembre", expense("Vélo", 6_250, 20, "Léa"), expense("Restos", 900, 21), expense("Disparue", 1, 21), expense("Disparue", 1, 21), expense("Disparue", 1, 21)),
        ),
        month = month("Janvier", expense("Restos", 6_200, 1, "Anniversaire de Léa"), expense("Sorties", 4_550, 0), expense("Épargne", 100, 0, category = SAVINGS_ID)),
    )
    private fun search(query: String) = budget.search(query) { m -> budget.category(m.categoryId!!).name }.map { it.movement.cents }

    @Test fun `every month is searched, latest first, whatever the accents and capitals`() {
        assertEquals(listOf(6_200L, 6_250L), search("lea"))
        assertEquals(listOf(6_200L, 900L, 16_200L), search("RESTOS "))
        assertEquals(listOf(6_250L), search("velo"))
        assertEquals(listOf(100L), search("economies"))
    }

    @Test fun `every word has to match`() = assertEquals(listOf(6_200L), search("resto léa"))

    @Test fun `an amount is read from its start, with a dot or a comma`() {
        assertEquals(listOf(6_200L, 6_250L), search("62"))
        assertEquals(listOf(6_250L), search("62,5"))
        assertEquals(listOf(4_550L), search("45.50"))
        assertEquals(emptyList<Long>(), search(","))
    }

    @Test fun `nothing typed finds nothing`() = assertEquals(emptyList<Long>(), search("  "))

    @Test fun `only the month in progress can be edited`() {
        val found = budget.search("lea") { "" }
        assertEquals(listOf(null, "Décembre"), found.map { it.month?.name })
    }

    @Test fun `the usual lines are the most used, without habits, savings or deleted lines`() {
        assertEquals(listOf("loisirs" to "Restos", "loisirs" to "Sorties"), budget.usualLines(today, 2))
        assertEquals(3, budget.usualLines(today, 9).size)
        // Months later, they no longer say anything.
        assertEquals(emptyList<Pair<String, String>>(), budget.usualLines(today.plusDays(200), 3))
    }
}
