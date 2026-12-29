package com.petouha.xilek.budget

import java.text.Normalizer
import java.time.LocalDate

// Finding a movement again, and guessing the next one.

/** A movement and its month. [month] is null for the month in progress, the only one that can be edited. */
data class Found(val movement: Movement, val month: Month?)

private val accents = Regex("\\p{Mn}+")

private fun plain(text: String) = accents.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

/** 4550 is found with "45", "45.5" or "45,50", but not with "5": an amount is read from its start. */
private fun isAmount(word: String, cents: Long): Boolean {
    val typed = word.replace(',', '.')
    return typed.first().isDigit() && "%d.%02d".format(cents / 100, cents % 100).startsWith(typed)
}

/**
 * The movements of every month that hold each word of [query], latest first. Capitals and accents do
 * not count. [names]: what the screen writes for a movement, such as its category.
 */
fun Budget.search(query: String, names: (Movement) -> String): List<Found> {
    val words = plain(query).split(' ', '\u00A0', '\u202F').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val found = { month: Month, closed: Month? ->
        month.movements.latestFirst().filter { m ->
            val text = plain("${names(m)} ${m.line.orEmpty()} ${m.note}")
            words.all { it in text || isAmount(it, m.cents) }
        }.map { Found(it, closed) }
    }
    return month?.let { found(it, null) }.orEmpty() + closedMonths.reversed().flatMap { found(it, it) }
}

// Far enough to know the user, close enough to follow a change of habits.
private const val RECENT_DAYS = 90L

/**
 * The lines the user adds to most often, as category and line. Those that come back every month are
 * already counted on payday, and setting money aside is not a daily gesture.
 */
fun Budget.usualLines(today: LocalDate, count: Int): List<Pair<String, String>> =
    (closedMonths + listOfNotNull(month)).asSequence().flatMap { it.movements }
        .filter { it.kind == MovementKind.Expense && it.categoryId != SAVINGS_ID && it.date > today.minusDays(RECENT_DAYS) }
        .mapNotNull { m -> m.categoryId?.let { id -> m.line?.let { line -> Triple(id, line, m.date) } } }
        .groupBy({ it.first to it.second }, { it.third })
        .filterKeys { (id, line) -> line in category(id).lines && habit(id, line) == null }
        .entries.sortedWith(compareByDescending<Map.Entry<Pair<String, String>, List<LocalDate>>> { it.value.size }.thenByDescending { it.value.max() })
        .take(count).map { it.key }
