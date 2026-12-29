package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.LocalTime

// A payment read from the bank counts right away: the money is gone. Only its category is missing, and
// the user picks it: a shop does not say what was bought there.

/** An expense nobody has put in a category yet. */
val Movement.isToSort: Boolean get() = kind == MovementKind.Expense && categoryId == null

val Month.toSort: List<Movement> get() = movements.filter { it.isToSort }.latestFirst()

/** Paid in another currency, and counted for nothing yet: the app stays offline, and knows no exchange rate. */
val Movement.needsEuros: Boolean get() = foreign != null && cents == 0L

/** The shop goes in the note, where it stays once the payment is sorted. */
fun Budget.notePayment(price: Price, shop: String, date: LocalDate, time: LocalTime): Budget {
    if (month == null) return this
    val foreign = price.takeIf { it.currency != Currency.Euro }
    return putMovement(Movement(nextMovementId(), MovementKind.Expense, if (foreign == null) price.cents else 0, date, note = shop, time = time, foreign = foreign))
}

/** Puts payment [id] in a category, and in a line if there is one. [cents]: its amount in euros. It keeps its date, its time and its shop. */
fun Budget.sortPayment(id: Long, categoryId: String, line: String?, cents: Long? = null): Budget {
    val payment = month?.movements?.find { it.id == id } ?: return this
    return putMovement(payment.copy(categoryId = categoryId, line = line, cents = cents ?: payment.cents))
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
