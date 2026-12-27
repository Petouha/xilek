package com.petouha.xilek.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.petouha.xilek.R
import com.petouha.xilek.budget.translatedTo
import com.petouha.xilek.storage.exportBudget
import com.petouha.xilek.storage.importBudget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Returns the action that saves a backup. [onResult] receives what to say. */
@Composable
fun rememberExport(shell: Shell, onResult: (String) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val budget = shell.budget
        scope.launch {
            // The file may be on an online service: waiting for it here would freeze the app.
            val done = withContext(Dispatchers.IO) { exportBudget(resolver, uri, budget) }
            onResult(shell.text(if (done) R.string.exported else R.string.export_failed))
        }
    }
    return { launcher.launch("xilek-${shell.today}.json") }
}

/** Returns the action that reloads a backup. It replaces everything, and can be undone like the rest. */
@Composable
fun rememberRestore(shell: Shell, onError: (String) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val restored = withContext(Dispatchers.IO) { importBudget(resolver, uri)?.translatedTo(AppLanguage.current) }
            if (restored == null) {
                onError(shell.text(R.string.not_a_backup))
            } else {
                shell.goHome()
                shell.change(shell.text(R.string.restored), checked = false) { restored }
            }
        }
    }
    // Every file: depending on the app it comes from, a backup is not recognized as JSON.
    return { launcher.launch(arrayOf("*/*")) }
}
