package com.petouha.xilek.budget

import java.time.LocalDate
import kotlin.math.abs

// What closed months say. Money set aside is not spent: it is counted apart.

/** What the month used up, savings aside. */
val Month.consumed: Long get() = spent - spentIn(SAVINGS_ID)

/** By how much the month went into the red, or zero. */
val Month.overspent: Long get() = (spent - received).coerceAtLeast(0)

/** The lines of a category in this month, the largest first, with what has no line under null. */
fun Month.spentByLine(categoryId: String): List<Pair<String?, Long>> =
    movements.filter { it.kind == MovementKind.Expense && it.categoryId == categoryId }
        .groupBy { it.line }
        .map { (line, moves) -> line to moves.sumOf { it.cents } }
        .sortedByDescending { it.second }

/** The day closed month number [at] really ended: when the next pay came, and not the date expected for it. */
fun Budget.endOf(at: Int): LocalDate = closedMonths.getOrNull(at + 1)?.paidOn ?: month?.paidOn ?: closedMonths[at].nextPay

/** The year a month belongs to. January is often paid in December: its expected end tells better. */
val Month.year: Int get() = nextPay.year

// Under three months there is no habit to speak of. With many, only the closest count: life changes.
private const val FEWEST_MONTHS = 3
private const val COMPARED_MONTHS = 12
private const val NOTICEABLE_CENTS = 1_000L

/**
 * How far amount number [at] is from the usual one, in whole euros: the average of the months around it.
 * Zero when the gap is too small to matter, null when there are too few months to compare.
 */
fun List<Long>.gapFromUsual(at: Int): Long? {
    if (size < FEWEST_MONTHS) return null
    val usual = indices.filter { it != at }.sortedBy { abs(it - at) }.take(COMPARED_MONTHS).map { this[it] }.average()
    val gap = this[at] - usual
    return if (abs(gap) < maxOf(NOTICEABLE_CENTS.toDouble(), usual / 20)) 0 else Math.round(gap / 100) * 100
}

/** Three letters, or four when three are not enough to tell two months apart, like juin and juillet. */
fun shortName(name: String, all: List<String>): String {
    val short = name.take(3)
    val shared = all.any { !it.equals(name, ignoreCase = true) && it.take(3).equals(short, ignoreCase = true) }
    return if (shared) name.take(4) else short
}
