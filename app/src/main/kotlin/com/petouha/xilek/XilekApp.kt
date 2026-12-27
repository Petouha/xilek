package com.petouha.xilek

import android.app.Application
import com.petouha.xilek.reminder.Reminder
import com.petouha.xilek.storage.BudgetStore
import com.petouha.xilek.ui.AppLanguage
import com.petouha.xilek.widget.BudgetWidget
import java.io.File
import kotlin.concurrent.thread

class XilekApp : Application() {
    private val file by lazy { File(filesDir, "budget.json") }

    // One for the whole app: two copies in memory would overwrite each other.
    val store by lazy {
        BudgetStore(file, AppLanguage.current) {
            BudgetWidget.refresh(this, it)
            Reminder.update(this, it)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Before everything else: the widget writes an amount as soon as the file is read.
        AppLanguage.start(this, alreadyUsed = file.exists())
        // The file is read while Android prepares the screen, which waits for it if it is ready first.
        thread { store }
    }
}
