package com.petouha.xilek

import android.app.Application
import com.petouha.diode.money.Money
import com.petouha.diode.money.MoneyStyle
import com.petouha.xilek.storage.BudgetStore
import com.petouha.xilek.widget.BudgetWidget
import java.io.File
import kotlin.concurrent.thread

class XilekApp : Application() {
    // One for the whole app: two copies in memory would overwrite each other.
    val store by lazy { BudgetStore(File(filesDir, "budget.json")) { BudgetWidget.refresh(this, it) } }

    override fun onCreate() {
        super.onCreate()
        // Before everything else: the widget writes an amount as soon as the file is read.
        Money.style = MoneyStyle(prefix = "", suffix = "\u00A0€", group = "\u00A0", decimal = ',')
        // The file is read while Android prepares the screen, which waits for it if it is ready first.
        thread { store }
    }
}
