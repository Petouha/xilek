package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.LocalTime

// A payment read from the bank counts right away: the money is gone. Only its category is missing, and
// the user picks it: a shop does not say what was bought there.

/** An expense nobody has put in a category yet. */
val Movement.isToSort: Boolean get() = kind == MovementKind.Expense && categoryId == null

val Month.toSort: List<Movement> get() = movements.filter { it.isToSort }.latestFirst()

/** The shop goes in the note, where it stays once the payment is sorted. */
fun Budget.notePayment(cents: Long, shop: String, date: LocalDate, time: LocalTime): Budget =
    if (month == null) this else putMovement(Movement(nextMovementId(), MovementKind.Expense, cents, date, note = shop, time = time))

/** Puts payment [id] in a category, and in a line if there is one. It keeps its date, its time and its shop. */
fun Budget.sortPayment(id: Long, categoryId: String, line: String?): Budget {
    val payment = month?.movements?.find { it.id == id } ?: return this
    return putMovement(payment.copy(categoryId = categoryId, line = line))
}
