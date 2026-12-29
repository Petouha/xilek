package com.petouha.xilek

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.petouha.diode.Diode
import com.petouha.diode.DiodeButton
import com.petouha.diode.DiodeMotion
import com.petouha.diode.DiodeText
import com.petouha.diode.DiodeTheme
import com.petouha.diode.Emphasis
import com.petouha.xilek.bank.Revolut
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.translatedTo
import com.petouha.xilek.storage.BudgetStore
import com.petouha.xilek.ui.AppLanguage
import com.petouha.xilek.ui.CategoryPage
import com.petouha.xilek.ui.Frame
import com.petouha.xilek.ui.HistoryPage
import com.petouha.xilek.ui.MonthPage
import com.petouha.xilek.ui.MovementsPage
import com.petouha.xilek.ui.PaidScreen
import com.petouha.xilek.ui.PastMovementsPage
import com.petouha.xilek.ui.Place
import com.petouha.xilek.ui.Route
import com.petouha.xilek.ui.SettingsPage
import com.petouha.xilek.ui.Sheet
import com.petouha.xilek.ui.Shell
import com.petouha.xilek.ui.Stack
import com.petouha.xilek.ui.ToSortPage
import com.petouha.xilek.ui.jsonSaver
import com.petouha.xilek.ui.rememberRestore
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    // Read again on every return to the app: it may have stayed open since the day before.
    private var today by mutableStateOf(LocalDate.now())
    private var addRequested by mutableStateOf(false)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(AppLanguage.configuration())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // When Android recreates the screen, the original intent is still there: the add sheet is already open.
        if (savedInstanceState == null) readIntent(intent)
        val store = (application as XilekApp).store
        setContent {
            DiodeTheme { Xilek(store, { today }, this@MainActivity::speak, addRequested) { addRequested = false } }
        }
    }

    private fun speak(language: Language) {
        if (language == AppLanguage.current) return
        AppLanguage.choose(this, language)
        // Saving also redraws the widget, in the new language.
        (application as XilekApp).store.update { it.translatedTo(language) }
        recreate()
    }

    override fun onResume() {
        super.onResume()
        today = LocalDate.now()
        Revolut.connect(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        if (intent.action == ACTION_ADD) addRequested = true
    }

    companion object {
        /** The widget's "+". */
        const val ACTION_ADD = "com.petouha.xilek.ADD"
    }
}

@Composable
private fun Xilek(
    store: BudgetStore,
    today: () -> LocalDate,
    onLanguage: (Language) -> Unit,
    addRequested: Boolean,
    onAddHandled: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val stack = rememberSaveable(stateSaver = jsonSaver<Stack>()) { mutableStateOf<Stack?>(Stack()) }
    val sheet = rememberSaveable(stateSaver = jsonSaver<Sheet>()) { mutableStateOf<Sheet?>(null) }
    val sheetOpen = rememberSaveable { mutableStateOf(false) }
    val shell = remember(store) { Shell(store, resources, stack, sheet, sheetOpen, today, onLanguage) }
    val month = shell.budget.month

    LaunchedEffect(addRequested) {
        if (!addRequested) return@LaunchedEffect
        if (shell.budget.month != null) {
            shell.goHome()
            shell.add()
        }
        onAddHandled()
    }
    BackHandler(month != null && shell.canGoBack) { shell.back() }
    // The screen that leaves keeps what it was showing: the budget itself has already changed.
    AnimatedContent(
        Stage(shell.budget, shell.route),
        Modifier.background(Diode.colors.page),
        { DiodeMotion.upwards(rising = targetState.paying) },
        label = "stage",
        contentKey = { it.paying },
    ) { stage ->
        if (stage.paying) {
            val back = if (stage.budget.month == null) null else shell::back
            PaidScreen(stage.budget, shell.today, back, shell::startMonth, onLanguage) { if (stage.budget.month == null) RestoreButton(shell) }
        } else {
            Pages(shell, checkNotNull(stage.budget.month), stage.route)
        }
    }
}

private data class Stage(val budget: Budget, val route: Route) {
    val paying: Boolean get() = budget.month == null || route.place == Place.Paid
}

@Composable
private fun Pages(shell: Shell, month: Month, route: Route) = Frame(shell, route) { page ->
    when (page.place) {
        Place.Month, Place.Paid -> MonthPage(shell, month)
        Place.Movements -> MovementsPage(shell, month)
        Place.Category -> CategoryPage(shell, month, checkNotNull(page.categoryId))
        Place.Settings -> SettingsPage(shell, month)
        Place.History -> HistoryPage(shell)
        Place.PastMovements -> PastMovementsPage(shell)
        Place.ToSort -> ToSortPage(shell, month)
    }
}

/** On a new phone, you get your data back instead of starting a month. */
@Composable
private fun RestoreButton(shell: Shell) {
    var error by remember { mutableStateOf("") }
    val restore = rememberRestore(shell) { error = it }
    DiodeButton(stringResource(R.string.restore), restore, Modifier.fillMaxWidth(), Emphasis.Quiet)
    if (error.isNotEmpty()) DiodeText(error, Diode.type.support, color = Diode.colors.signalText)
}
