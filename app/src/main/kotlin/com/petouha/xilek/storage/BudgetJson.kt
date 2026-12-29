package com.petouha.xilek.storage

import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The file format. The backup the user exports uses it too. */
object BudgetJson {
    private const val VERSION = 1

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

    private fun Budget.isWhole(): Boolean {
        val known = categories.map { it.id }.toSet()
        val movements = (closedMonths + listOfNotNull(month)).flatMap { it.movements }
        return SAVINGS_ID in known &&
            (lastPayday == null || (lastPayday.before.isWhole() && lastPayday.after.isWhole())) &&
            habits.all { it.categoryId in known } &&
            pausedEnvelopes.all { it.categoryId in known } &&
            movements.all { if (it.kind == MovementKind.Expense) it.categoryId in known else it.categoryId == null }
    }
}
