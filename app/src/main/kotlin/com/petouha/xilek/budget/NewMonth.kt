@file:UseSerializers(LocalDateSerializer::class)

package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val NEXT_MONTH_FROM_DAY = 15
private const val USUAL_PAY_DAY = 27
private const val LEFTOVER_NOTE = "Reste du mois"

@Serializable
data class HabitChoice(val habit: Habit, val kept: Boolean = true)

@Serializable
data class EnvelopeChoice(val envelope: Envelope, val kept: Boolean = true)

/** What the payday screen offers, and the user can change. */
@Serializable
data class NewMonth(
    val name: String,
    val paidOn: LocalDate,
    val nextPay: LocalDate,
    val pay: Long,
    val habits: List<HabitChoice>,
    val envelopes: List<EnvelopeChoice> = emptyList(),
) {
    /** The name and the next payday follow the date, unless the user has already changed them. */
    fun paidOn(date: LocalDate) = copy(
        paidOn = date,
        name = if (name == proposedName(paidOn)) proposedName(date) else name,
        nextPay = if (nextPay == proposedNextPay(paidOn)) proposedNextPay(date) else nextPay,
    )
}

/** The month this pay will serve: paid at the end of a month, you live on it the next. */
private fun servedMonth(paidOn: LocalDate): YearMonth =
    YearMonth.from(paidOn).plusMonths(if (paidOn.dayOfMonth >= NEXT_MONTH_FROM_DAY) 1 else 0)

fun proposedName(paidOn: LocalDate): String =
    servedMonth(paidOn).month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.FRENCH)
        .replaceFirstChar { it.titlecase(Locale.FRENCH) }

fun proposedNextPay(paidOn: LocalDate): LocalDate = servedMonth(paidOn).atDay(USUAL_PAY_DAY)

fun Budget.proposeMonth(paidOn: LocalDate) = NewMonth(
    name = proposedName(paidOn),
    paidOn = paidOn,
    nextPay = proposedNextPay(paidOn),
    pay = month?.pay ?: 0,
    habits = habits.map { HabitChoice(it) },
    envelopes = envelopes().map { EnvelopeChoice(it) },
)

/** An unchecked envelope reserves nothing this month, and is offered again the next. */
private fun Budget.choose(choice: EnvelopeChoice): Budget {
    val (envelope, kept) = choice
    if (kept) return setEnvelope(envelope.categoryId, envelope.cents, envelope.line)
    val without = setEnvelope(envelope.categoryId, 0, envelope.line)
    return if (envelope.cents > 0) without.copy(pausedEnvelopes = without.pausedEnvelopes + envelope) else without
}

/**
 * Sets aside everything left of the month. It is a real movement of the closing month: months
 * closed before this rule have none, so their savings do not move.
 */
private fun Budget.saveWhatIsLeft(on: LocalDate): Budget = editMonth { month ->
    val left = month.totals(categories).unspent
    if (left == 0L) return@editMonth month
    month.copy(movements = month.movements + Movement(nextMovementId(), MovementKind.Expense, left, on, SAVINGS_ID, note = LEFTOVER_NOTE))
}

/**
 * Closes the current month and starts the next. Also used as a preview: what is announced as
 * left before confirming is then exactly what shows after.
 */
fun Budget.startMonth(new: NewMonth): Budget {
    val closed = saveWhatIsLeft(new.paidOn)
    val firstId = closed.nextMovementId()
    val counted = new.habits.filter { it.kept && it.habit.cents > 0 }.mapIndexed { i, (habit) ->
        Movement(firstId + i, MovementKind.Expense, habit.cents, new.paidOn, habit.categoryId, habit.line)
    }
    return new.envelopes.fold(closed) { budget, choice -> budget.choose(choice) }.copy(
        // An unchecked habit skips this month, and is offered again the next.
        habits = new.habits.map { it.habit },
        month = Month(new.name, new.paidOn, new.nextPay, new.pay, counted),
        closedMonths = closedMonths + listOfNotNull(closed.month),
    )
}
