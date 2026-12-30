package com.petouha.xilek.budget

import java.time.LocalDate

// Each action returns a new budget and leaves the old one untouched: undoing is putting it back.

/** Latest first. */
fun List<Movement>.latestFirst() = sortedWith(compareByDescending<Movement> { it.date }.thenByDescending { it.id })

fun Month.movementsOf(categoryId: String, line: String) =
    movements.filter { it.kind == MovementKind.Expense && it.categoryId == categoryId && it.line == line }

fun Budget.category(id: String): Category = categories.first { it.id == id }

fun Budget.habit(categoryId: String, line: String) = habits.find { it.categoryId == categoryId && it.line == line }

/** Also used to correct the month: a mistyped pay, a date that changes. */
fun Budget.editMonth(edit: (Month) -> Month): Budget = copy(month = month?.let(edit))

private fun Budget.editCategory(id: String, edit: (Category) -> Category) =
    copy(categories = categories.map { if (it.id == id) edit(it) else it })

/** "loyer" means the line "Loyer" if it already exists. */
private fun Category.known(line: String): String = lines.find { it.equals(line, ignoreCase = true) } ?: line

fun Budget.addLine(categoryId: String, name: String): Budget {
    val clean = name.trim()
    if (clean.isEmpty()) return this
    return editCategory(categoryId) { if (it.known(clean) in it.lines) it else it.copy(lines = it.lines + clean) }
}

/**
 * Adds [movement], or replaces the one with the same number. An unknown line is created, and
 * the line just used moves to the front.
 */
fun Budget.putMovement(movement: Movement): Budget {
    val categoryId = movement.categoryId
    val line = movement.line?.trim()?.ifEmpty { null }
    val named = movement.copy(line = if (categoryId == null || line == null) null else category(categoryId).known(line), note = movement.note.trim())
    val saved = editMonth { month ->
        val known = month.movements.any { it.id == named.id }
        month.copy(
            movements = if (known) month.movements.map { if (it.id == named.id) named else it } else month.movements + named,
            latestId = named.id,
        )
    }
    if (categoryId == null || named.line == null) return saved
    return saved.editCategory(categoryId) { it.copy(lines = listOf(named.line) + (it.lines - named.line)) }
}

fun Budget.deleteMovement(id: Long): Budget = editMonth { month -> month.copy(movements = month.movements.filter { it.id != id }) }

/** What the user noted in [month], besides what the app counts by itself on the two paydays. */
private fun Budget.notedIn(month: Month): List<Movement> = month.movements.filterNot {
    it.isLeftover() || isCountedOnPayday(month, it)
}

// The app gives no time to what it counts by itself: a payment made that day has one.
private fun Budget.isCountedOnPayday(month: Month, m: Movement): Boolean =
    m.time == null && m.date == month.paidOn && m.categoryId != null && m.line != null && habit(m.categoryId, m.line) != null

/** Corrects the payday. The habits counted that day follow it: left behind, they would pass for expenses noted by hand. */
fun Budget.movePayday(to: LocalDate): Budget = editMonth { month ->
    month.copy(paidOn = to, movements = month.movements.map { if (isCountedOnPayday(month, it)) it.copy(date = to) else it })
}

fun Budget.notedThisMonth(): List<Movement> = month?.let(::notedIn).orEmpty()

/** A closed month where nothing was noted: most likely an "I got paid" touched by mistake. */
fun Budget.canDelete(closed: Month): Boolean = notedIn(closed).isEmpty()

/** Removes closed month number [at], and what it had sent to savings with it. */
fun Budget.deleteClosedMonth(at: Int): Budget {
    val closed = closedMonths.getOrNull(at) ?: return this
    if (!canDelete(closed)) return this
    // The last payday can no longer be undone: the month it would bring back is this one.
    return copy(closedMonths = closedMonths.filterIndexed { i, _ -> i != at }, lastPayday = lastPayday.takeIf { at < closedMonths.lastIndex })
}

/** The month as it began: the habits stay counted, what was noted since goes. Lines and envelopes do not change. */
fun Budget.clearMonth(): Budget {
    val noted = notedThisMonth().toSet()
    return editMonth { it.copy(movements = it.movements - noted, latestId = null) }
}

/** The envelope of [line], or of the whole category if it is null. At zero, there is none. */
fun Budget.setEnvelope(categoryId: String, cents: Long, line: String? = null): Budget =
    editCategory(categoryId) {
        when {
            line == null -> it.copy(envelope = cents.takeIf { c -> c > 0 })
            cents > 0 -> it.copy(lineEnvelopes = it.lineEnvelopes + (line to cents))
            else -> it.copy(lineEnvelopes = it.lineEnvelopes - line)
        }
    }.copy(pausedEnvelopes = pausedEnvelopes.filterNot { it.categoryId == categoryId && it.line == line })

/** Every envelope, the ones set aside last. */
fun Budget.envelopes(): List<Envelope> = categories.flatMap { c ->
    listOfNotNull(c.envelope?.let { Envelope(c.id, null, it) }) + c.lineEnvelopes.map { (line, cents) -> Envelope(c.id, line, cents) }
} + pausedEnvelopes

/**
 * Saves a line: its name, whether it comes back every month, its envelope and its amount for the
 * month. The amount only applies to a line with one expense at most; beyond that, each one is
 * changed on its own and [cents] is ignored. At zero, the line has no expense this month, and its
 * habit keeps the amount it had.
 */
fun Budget.saveLine(
    categoryId: String,
    old: String,
    newName: String,
    monthly: Boolean,
    cents: Long,
    today: LocalDate,
    envelope: Long = category(categoryId).lineEnvelopes[old] ?: 0,
): Budget {
    val month = month ?: return this
    val typed = newName.trim().ifEmpty { old }
    // Taking another line's name merges the two; fixing a capital letter does not.
    val name = category(categoryId).lines.find { it != old && it.equals(typed, ignoreCase = true) } ?: typed
    val moves = month.movementsOf(categoryId, old).latestFirst()
    val known = habit(categoryId, old)?.cents
    val usual = when {
        moves.size > 1 -> known ?: moves.first().cents
        cents > 0 -> cents
        else -> known ?: 0
    }
    // Two merged lines add up their habits, like their expenses and their envelopes.
    val joined = if (name == old) 0 else habit(categoryId, name)?.cents ?: 0

    val renamed = editCategory(categoryId) { c -> c.copy(lines = c.lines.map { if (it == old) name else it }.distinct()) }
        .editMonth { m ->
            m.copy(
                movements = m.movements.mapNotNull {
                    when {
                        it !in moves -> it
                        moves.size > 1 -> it.copy(line = name)
                        cents > 0 -> it.copy(line = name, cents = cents)
                        else -> null
                    }
                },
            )
        }
        .copy(habits = habitsWith(categoryId, old, Habit(categoryId, name, usual + joined).takeIf { monthly }))
        .moveEnvelope(categoryId, old, name, envelope)
    if (moves.isNotEmpty() || cents <= 0) return renamed
    val id = renamed.nextMovementId()
    return renamed.editMonth {
        it.copy(movements = it.movements + Movement(id, MovementKind.Expense, cents, today, categoryId, name), latestId = id)
    }
}

/** The envelope follows its line. Two merged lines add up theirs, like their expenses. */
private fun Budget.moveEnvelope(categoryId: String, old: String, name: String, cents: Long): Budget {
    val joined = if (name == old) 0L else category(categoryId).lineEnvelopes[name] ?: 0L
    val renamed = pausedEnvelopes.map { if (it.categoryId == categoryId && it.line == old) it.copy(line = name) else it }
        .distinctBy { it.categoryId to it.line }
    val moved = copy(pausedEnvelopes = renamed)
        .editCategory(categoryId) { it.copy(lineEnvelopes = it.lineEnvelopes - old) }
    return if (cents + joined > 0) moved.setEnvelope(categoryId, cents + joined, name) else moved
}

/** Replaces the habit of line [old] in place, or removes it if [new] is null. */
private fun Budget.habitsWith(categoryId: String, old: String, new: Habit?): List<Habit> {
    val at = habits.indexOfFirst { it.categoryId == categoryId && it.line == old }
    val others = habits.filterNot { it.categoryId == categoryId && (it.line == old || it.line == new?.line) }
    if (new == null) return others
    val place = if (at < 0) others.size else at.coerceAtMost(others.size)
    return others.take(place) + new + others.drop(place)
}

/** The expenses stay in the category, without a name: erasing a name does not give money back. */
fun Budget.deleteLine(categoryId: String, line: String): Budget =
    editCategory(categoryId) { it.copy(lines = it.lines - line) }
        .editMonth { m ->
            val moves = m.movementsOf(categoryId, line)
            m.copy(movements = m.movements.map { if (it in moves) it.copy(line = null) else it })
        }
        .copy(habits = habitsWith(categoryId, line, null))
        .setEnvelope(categoryId, 0, line)

