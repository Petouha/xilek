package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.LocalTime

// A payment read from the bank counts right away: the money is gone. Only its category is missing, and
// the user picks it: a shop does not say what was bought there.

/** An expense nobody has put in a category yet. */
val Movement.isToSort: Boolean get() = kind == MovementKind.Expense && categoryId == null

val Month.toSort: List<Movement> get() = movements.filter { it.isToSort }.latestFirst()

/**
 * Counted for nothing until the user says how much, in euros: paid in another currency, and the app knows no
 * exchange rate, or told by the bank in words the app does not know.
 */
val Movement.needsAmount: Boolean get() = isToSort && cents == 0L

/** Those of closed months too: a category changes neither what they spent nor what they sent to savings. */
val Budget.toSort: List<Movement> get() = (closedMonths + listOfNotNull(month)).flatMap { it.toSort }.latestFirst()

/** Notes what the bank [said] and the app could not read. It may be an expense: only the user can tell. */
fun Budget.noteUnread(title: String, said: String, date: LocalDate, time: LocalTime): Budget =
    if (month == null) this else putMovement(Movement(nextMovementId(), MovementKind.Expense, 0, date, note = title, time = time, said = said))

/** The shop goes in the note, where it stays once the payment is sorted. */
fun Budget.notePayment(price: Price, shop: String, date: LocalDate, time: LocalTime): Budget {
    if (month == null) return this
    val foreign = price.takeIf { it.currency != Currency.Euro }
    return putMovement(Movement(nextMovementId(), MovementKind.Expense, if (foreign == null) price.cents else 0, date, note = shop, time = time, foreign = foreign))
}

/** Puts payment [id] in a category, and in a line if there is one. [cents]: its amount in euros. It keeps its date, its time and its shop. */
fun Budget.sortPayment(id: Long, categoryId: String, line: String?, cents: Long? = null): Budget {
    val payment = month?.movements?.find { it.id == id } ?: return sortClosed(id, categoryId, line)
    return putMovement(payment.copy(categoryId = categoryId, line = line, cents = cents ?: payment.cents, said = null))
}

/** In a closed month, only the place changes: the amount is already in the savings. */
private fun Budget.sortClosed(id: Long, categoryId: String, line: String?): Budget {
    val known = if (line == null) this else addLine(categoryId, line)
    val name = line?.trim()?.let { typed -> known.category(categoryId).lines.find { it.equals(typed, ignoreCase = true) } }
    val sorted = { month: Month ->
        month.copy(movements = month.movements.map { if (it.id == id && it.isToSort) it.copy(categoryId = categoryId, line = name) else it })
    }
    return known.copy(
        closedMonths = known.closedMonths.map(sorted),
        // There too, or reopening the month would bring the payment back unsorted.
        lastPayday = known.lastPayday?.let { it.copy(before = it.before.editMonth(sorted)) },
    )
}

/**
 * This budget, plus the payments that came in between [after] and [now]. Undoing puts an older budget back:
 * what the bank announced since then did happen, and nobody asked to take it back.
 */
fun Budget.withArrivals(after: Budget, now: Budget): Budget {
    val known = after.month?.movements.orEmpty().map { it.id }.toSet()
    return now.month?.movements.orEmpty().filter { it.id !in known && it.isToSort }
        .fold(this) { budget, m -> if (budget.month == null) budget else budget.putMovement(m.copy(id = budget.nextMovementId())) }
}
