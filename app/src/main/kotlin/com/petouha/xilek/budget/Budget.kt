@file:UseSerializers(LocalDateSerializer::class, LocalTimeSerializer::class)

package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

// Every amount is in whole cents, always positive: `kind` says which way it goes.

/** The category whose expenses are money set aside. */
const val SAVINGS_ID = "economies"

/** A deposit is money the user already had elsewhere: it goes straight to savings, and the month does not see it. */
@Serializable
enum class MovementKind { Expense, Income, Withdrawal, Deposit }

enum class Currency(val symbol: String) { Euro("€"), Dollar("$"), Pound("£") }

/** What a shop asked for, in its own currency. */
@Serializable
data class Price(val cents: Long, val currency: Currency)

@Serializable
data class Movement(
    val id: Long,
    val kind: MovementKind,
    val cents: Long,
    val date: LocalDate,
    /** Only an expense belongs to a category. Null for the others, and for a payment still to sort. */
    val categoryId: String? = null,
    val line: String? = null,
    val note: String = "",
    /** Null when nobody knows: a habit counted on payday, or an expense noted on another day. */
    val time: LocalTime? = null,
    /** What was paid in another currency. [cents] is in euros, or zero as long as nobody has said how much that is. */
    val foreign: Price? = null,
    /** What the bank wrote, as long as nobody has said what it means. [cents] is then zero. */
    val said: String? = null,
)

@Serializable
data class Category(
    val id: String,
    val name: String,
    val lines: List<String> = emptyList(),
    val envelope: Long? = null,
    /** By line name. They are part of the category's envelope, when there is one. */
    val lineEnvelopes: Map<String, Long> = emptyMap(),
)

/** The envelope of a line, or of the whole category if [line] is null. */
@Serializable
data class Envelope(val categoryId: String, val line: String?, val cents: Long)

@Serializable
data class Habit(val categoryId: String, val line: String, val cents: Long)

@Serializable
data class Month(
    val name: String,
    val paidOn: LocalDate,
    val nextPay: LocalDate,
    val pay: Long,
    val movements: List<Movement> = emptyList(),
    /** The last movement added or changed, highlighted in the grid. */
    val latestId: Long? = null,
)

data class Totals(val total: Long, val spent: Long, val reserved: Long, val latest: Long) {
    /** Negative when too much was spent. */
    val left: Long get() = total - spent - reserved

    /** The money that still exists, reserved or not. Overspending leaves nothing, not a debt. */
    val unspent: Long get() = (total - spent).coerceAtLeast(0)

    /** By how much the envelopes reserve money that is not there. Nothing is overspent for all that. */
    val uncovered: Long get() = if (spent > total) 0 else (-left).coerceAtLeast(0)

    /** By how much too much was spent. */
    val over: Long get() = (spent - total).coerceAtLeast(0)
}

private fun Month.sum(kind: MovementKind) = movements.filter { it.kind == kind }.sumOf { it.cents }

/** What came in: the pay, money received, and what was taken back from savings. */
val Month.received: Long get() = pay + sum(MovementKind.Income) + sum(MovementKind.Withdrawal)

/** What went out, savings included. */
val Month.spent: Long get() = sum(MovementKind.Expense)

fun Month.spentIn(categoryId: String): Long =
    movements.filter { it.kind == MovementKind.Expense && it.categoryId == categoryId }.sumOf { it.cents }

fun Month.spentOn(categoryId: String, line: String): Long = movementsOf(categoryId, line).sumOf { it.cents }

private fun Month.leftIn(envelope: Envelope): Long =
    (envelope.cents - if (envelope.line == null) spentIn(envelope.categoryId) else spentOn(envelope.categoryId, envelope.line)).coerceAtLeast(0)

/**
 * What is left in the envelopes. A category only gives what its lines do not already
 * reserve, so that the same money does not count twice.
 */
fun Month.leftInEnvelopes(categories: List<Category>): List<Envelope> = categories.flatMap { c ->
    val lines = c.lineEnvelopes.map { (line, cents) -> Envelope(c.id, line, cents) }.map { it.copy(cents = leftIn(it)) }
    val whole = leftIn(Envelope(c.id, null, c.envelope ?: 0))
    listOf(Envelope(c.id, null, (whole - lines.sumOf { it.cents }).coerceAtLeast(0))) + lines
}.filter { it.cents > 0 }

fun Month.totals(categories: List<Category>) = Totals(
    total = received,
    spent = spent,
    // An overspent envelope reserves nothing more: the excess is already in the expenses.
    reserved = leftInEnvelopes(categories).sumOf { it.cents },
    latest = movements.find { it.id == latestId && it.kind == MovementKind.Expense }?.cents ?: 0,
)

/** Negative when the pay is late: the date is an estimate, and the month goes on until the pay arrives. */
fun Month.daysLeft(today: LocalDate): Long = ChronoUnit.DAYS.between(today, nextPay)

/** The expected length of the month, in days. */
val Month.length: Int get() = ChronoUnit.DAYS.between(paidOn, nextPay).coerceAtLeast(1).toInt()

/** Today's place in the month, from 1. Stops at the last day when the pay is late. */
fun Month.dayNumber(today: LocalDate): Int = (ChronoUnit.DAYS.between(paidOn, today) + 1).coerceIn(1L, length.toLong()).toInt()

/** What went to savings, from the month or from elsewhere. */
val Month.addedToSavings: Long get() = spentIn(SAVINGS_ID) + sum(MovementKind.Deposit)

/** What the month did to savings. Negative when more was taken back than put in. */
val Month.savedInMonth: Long get() = addedToSavings - sum(MovementKind.Withdrawal)

/** The budget just before the last payday and just after, without the closed months, to go back to the first as long as the second did not change. */
@Serializable
data class LastPayday(val before: Budget, val after: Budget)

@Serializable
data class Budget(
    val categories: List<Category>,
    val habits: List<Habit> = emptyList(),
    /** What was already set aside before the first month. */
    val initialSavings: Long = 0,
    /** Null before the first "I got paid". */
    val month: Month? = null,
    /** From oldest to latest. */
    val closedMonths: List<Month> = emptyList(),
    /** The envelopes skipped this month, to offer again on the next payday. */
    val pausedEnvelopes: List<Envelope> = emptyList(),
    /** Null when the month in progress did not close another one. */
    val lastPayday: LastPayday? = null,
) {
    // Computed again from every movement: a running total saved apart could drift.
    val savingsBeforeMonth: Long get() = initialSavings + closedMonths.sumOf { it.savedInMonth }
    val savings: Long get() = savingsBeforeMonth + (month?.savedInMonth ?: 0)

    /**
     * The largest possible withdrawal. When editing a withdrawal, its old amount becomes
     * available again.
     */
    fun withdrawable(editing: Movement? = null): Long {
        val given = editing?.takeIf { it.kind == MovementKind.Withdrawal }?.cents ?: 0
        return (savings + given).coerceAtLeast(0)
    }

    fun nextMovementId(): Long = (closedMonths + listOfNotNull(month)).flatMap { it.movements }.maxOfOrNull { it.id }?.plus(1) ?: 1
}
