package com.petouha.xilek.storage

import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.startingBudget
import java.io.File
import java.io.FileNotFoundException

/** The budget, in memory for display and in a file on the phone. [language]: that of a first start. [onSaved]: tell the widget. */
class BudgetStore(file: File, private val language: Language, private val onSaved: (Budget) -> Unit) {
    // Written alongside, then swapped: a cut in the middle of writing leaves the old file intact.
    private val file = AtomicFile(file)

    var budget by mutableStateOf(read())
        private set

    /** Saves before showing: what is on screen is always already saved. */
    fun update(change: (Budget) -> Budget) {
        val next = change(budget)
        write(next)
        budget = next
        onSaved(next)
    }

    // An unreadable file crashes the app on purpose. Starting from scratch would overwrite it at
    // the first expense, while an update can still recover it.
    private fun read(): Budget = try {
        BudgetJson.decode(file.readFully().decodeToString())
    } catch (e: FileNotFoundException) {
        startingBudget(language)
    }

    private fun write(budget: Budget) {
        val out = file.startWrite()
        try {
            out.write(BudgetJson.encode(budget).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}
