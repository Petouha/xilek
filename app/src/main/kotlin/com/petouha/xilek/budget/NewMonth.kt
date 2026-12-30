@file:UseSerializers(LocalDateSerializer::class)

package com.petouha.xilek.budget

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val NEXT_MONTH_FROM_DAY = 15
private const val USUAL_PAY_DAY = 27

internal val leftoverNote = Word("Left from the month", "Reste du mois")

/** What the app itself moved to savings when the month closed. */
internal fun Movement.isLeftover(): Boolean = categoryId == SAVINGS_ID && line == null && leftoverNote.means(note)

// Paydays are weeks apart: sooner, it is more likely a touch by mistake.
private const val SOON_DAYS = 14L

/** How many days ago the month in progress began, or null when another payday is no surprise. */
fun Month.beganJustBefore(paidOn: LocalDate): Int? =
    ChronoUnit.DAYS.between(this.paidOn, paidOn).takeIf { it < SOON_DAYS }?.coerceAtLeast(0)?.toInt()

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
    fun paidOn(date: LocalDate, language: Language) = copy(
        paidOn = date,
        name = if (name == proposedName(paidOn, language)) proposedName(date, language) else name,
        nextPay = if (nextPay == proposedNextPay(paidOn)) proposedNextPay(date) else nextPay,
    )
}

/** The month this pay will serve: paid at the end of a month, you live on it the next. */
private fun servedMonth(paidOn: LocalDate): YearMonth =
    YearMonth.from(paidOn).plusMonths(if (paidOn.dayOfMonth >= NEXT_MONTH_FROM_DAY) 1 else 0)

private fun nameOf(month: java.time.Month, language: Language): String =
    month.getDisplayName(TextStyle.FULL, language.locale).replaceFirstChar { it.titlecase(language.locale) }

fun proposedName(paidOn: LocalDate, language: Language): String = nameOf(servedMonth(paidOn).month, language)

private fun monthNamed(name: String) = java.time.Month.values().find { m -> Language.entries.any { nameOf(m, it) == name } }

/** False for a name the user made up, such as "Holidays". */
fun isMonthOfTheYear(name: String): Boolean = monthNamed(name) != null

/** A name the user made up, such as "Holidays", stays as it is. */
internal fun translatedMonthName(name: String, language: Language): String {
    val month = monthNamed(name)
    return if (month == null) name else nameOf(month, language)
}

fun proposedNextPay(paidOn: LocalDate): LocalDate = servedMonth(paidOn).atDay(USUAL_PAY_DAY)

fun Budget.proposeMonth(paidOn: LocalDate, language: Language) = NewMonth(
    name = proposedName(paidOn, language),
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
private fun Budget.saveWhatIsLeft(id: Long, on: LocalDate, language: Language): Budget = editMonth { month ->
    val left = month.totals(categories).unspent
    if (left == 0L) return@editMonth month
    val saved = Movement(id, MovementKind.Expense, left, on, SAVINGS_ID, note = leftoverNote.speak(language))
    month.copy(movements = month.movements + saved)
}

/**
 * What was noted since the pay came, when the user only says so afterwards: it belongs to the month
 * that starts. A month started again on its own payday keeps everything, habits included.
 */
fun Month.notedSince(paidOn: LocalDate): List<Movement> =
    if (paidOn > this.paidOn) movements.filter { it.date >= paidOn } else emptyList()

/** A rent paid and noted before saying "I got paid" is not counted a second time. */
fun Habit.isIn(moved: List<Movement>): Boolean = moved.any { it.categoryId == categoryId && it.line == line }

fun Month.without(moved: List<Movement>): Month = copy(movements = movements - moved.toSet())

/**
 * Closes the current month and starts the next. Also used as a preview: what is announced as
 * left before confirming is then exactly what shows after.
 */
fun Budget.startMonth(new: NewMonth, language: Language): Budget {
    val since = month?.notedSince(new.paidOn).orEmpty()
    // A payment without its amount follows too: known later, it could no longer change a closed month.
    val moved = since + month?.movements.orEmpty().filter { it.needsAmount && it !in since }
    val closed = editMonth { it.without(moved) }.saveWhatIsLeft(nextMovementId(), new.paidOn, language)
    // Numbers are never given twice, not even those of the movements that change month.
    val firstId = maxOf(nextMovementId(), closed.nextMovementId())
    val counted = new.habits.filter { it.kept && it.habit.cents > 0 && !it.habit.isIn(moved) }.mapIndexed { i, (habit) ->
        Movement(firstId + i, MovementKind.Expense, habit.cents, new.paidOn, habit.categoryId, habit.line)
    }
    val started = new.envelopes.fold(closed) { budget, choice -> budget.choose(choice) }.copy(
        // An unchecked habit skips this month, and is offered again the next.
        habits = new.habits.map { it.habit },
        month = Month(new.name, new.paidOn, new.nextPay, new.pay, counted + moved, month?.latestId.takeIf { id -> moved.any { it.id == id } }),
        closedMonths = closedMonths + listOfNotNull(closed.month),
        lastPayday = null,
    )
    return if (month == null) started else started.copy(lastPayday = LastPayday(before = alone(), after = started.alone()))
}

private fun Budget.alone() = copy(closedMonths = emptyList(), lastPayday = null)

/** What the user decided or noted. The order of the lines and the highlighted movement follow from it. */
private fun Budget.decisions() = alone().copy(
    initialSavings = 0,
    categories = categories.map { it.copy(lines = it.lines.sorted()) },
    month = month?.copy(latestId = null),
)

/**
 * Goes back to before the last payday, for a month started too early. Null as soon as something was
 * noted or changed since: going back would lose it.
 */
fun Budget.reopened(): Budget? {
    val last = lastPayday?.takeIf { decisions() == it.after.decisions() } ?: return null
    return last.before.copy(closedMonths = closedMonths.dropLast(1), initialSavings = initialSavings)
}
