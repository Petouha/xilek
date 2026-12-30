package com.petouha.xilek.storage

import android.content.ContentResolver
import android.net.Uri
import com.petouha.xilek.budget.Budget
import java.io.IOException

/** Writes the backup to the chosen file. Returns false if the phone could not. */
fun exportBudget(resolver: ContentResolver, to: Uri, budget: Budget): Boolean = try {
    // "wt" empties the file first: otherwise the end of a longer backup would remain.
    val out = resolver.openOutputStream(to, "wt") ?: throw IOException("Fichier inaccessible")
    out.use { it.write(BudgetJson.encode(budget).encodeToByteArray()) }
    true
} catch (e: Exception) {
    false
}

/**
 * Reads a backup, or returns null if it is not one. The file comes from outside: it can hold
 * anything, which is why every error is handled the same way.
 */
fun importBudget(resolver: ContentResolver, from: Uri): Budget? = try {
    resolver.openInputStream(from)?.use { BudgetJson.decodeBackup(it.readBytes().decodeToString()) }
} catch (e: Exception) {
    null
}
