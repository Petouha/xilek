package com.petouha.xilek.storage

import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The file format. The backup the user exports uses it too. */
object BudgetJson {
    private const val VERSION = 1

    // Those of Android's calendar, where the user picks every date.
    private val years = 1900..2100

    // Ten billion euros: far above what can be typed, and low enough for sums to stay right.
    private val amounts = 0L..1_000_000_000_000

    /** [version] will let us recognize and convert an old file. */
    @Serializable
    private data class SavedFile(val version: Int, val budget: Budget)

    // Default values are written too: changing a default in the code must not
    // change data that is already saved.
    private val json = Json { encodeDefaults = true }

    fun encode(budget: Budget): String = json.encodeToString(SavedFile(VERSION, budget))

    fun decode(text: String): Budget {
        val saved = json.decodeFromString<SavedFile>(text)
        require(saved.version == VERSION) { "Unknown file version: ${saved.version}" }
        // A file edited by hand can name a category that is not there: no screen would cope.
        require(saved.budget.isWhole()) { "A category is missing from the file" }
        return saved.budget
    }

    /**
     * Reads a file from outside. A date or an amount that makes no sense would crash the app at every
     * start, once saved. [decode] does not check them: refusing the app's own file would lock the user out.
     */
    fun decodeBackup(text: String): Budget = decode(text).also {
        require(it.isPlausible()) { "A date or an amount makes no sense" }
    }

    private fun Budget.isPlausible(): Boolean {
        val cents = habits.map { it.cents } + pausedEnvelopes.map { it.cents } + initialSavings +
            categories.flatMap { listOfNotNull(it.envelope) + it.lineEnvelopes.values }
        return cents.all { it in amounts } &&
            (closedMonths + listOfNotNull(month)).all { it.isPlausible() } &&
            (lastPayday == null || (lastPayday.before.isPlausible() && lastPayday.after.isPlausible()))
    }

    private fun Month.isPlausible(): Boolean = pay in amounts && paidOn.isPlausible() && nextPay.isPlausible() &&
        movements.all { it.cents in amounts && it.date.isPlausible() && (it.foreign == null || it.foreign.cents in amounts) }

    private fun LocalDate.isPlausible() = year in years

    private fun Budget.isWhole(): Boolean {
        val known = categories.map { it.id }.toSet()
        val movements = (closedMonths + listOfNotNull(month)).flatMap { it.movements }
        return SAVINGS_ID in known &&
            (lastPayday == null || (lastPayday.before.isWhole() && lastPayday.after.isWhole())) &&
            habits.all { it.categoryId in known } &&
            pausedEnvelopes.all { it.categoryId in known } &&
            movements.all { it.categoryId == null || (it.kind == MovementKind.Expense && it.categoryId in known) }
    }
}
