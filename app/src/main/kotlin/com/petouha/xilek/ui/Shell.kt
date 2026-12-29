@file:UseSerializers(LocalDateSerializer::class)

package com.petouha.xilek.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.petouha.diode.money.Money
import com.petouha.xilek.R
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.LocalDateSerializer
import com.petouha.xilek.budget.Month
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.habit
import com.petouha.xilek.budget.isToSort
import com.petouha.xilek.budget.needsAmount
import com.petouha.xilek.budget.spentOn
import com.petouha.xilek.budget.withArrivals
import com.petouha.xilek.storage.BudgetStore
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

enum class Place { Month, Movements, Category, Settings, Paid, History, PastMovements, ToSort }

@Serializable
data class Route(val place: Place, val categoryId: String? = null)

enum class MoveStep { Amount, Category, Details }

/** What a sheet is taking in. Nothing is saved before its last button. */
@Serializable
sealed interface Sheet

@Serializable
data class MoveSheet(
    val date: LocalDate,
    val step: MoveStep = MoveStep.Amount,
    val kind: MovementKind = MovementKind.Expense,
    val typed: String = "",
    val categoryId: String? = null,
    val line: String? = null,
    /** Null as long as the new line field is closed. */
    val newLine: String? = null,
    val note: String = "",
    /** The movement being edited, or null for a new one. */
    val id: Long? = null,
    /** The kind and the category are already decided: they are not asked again. */
    val fixed: Boolean = false,
    /** Opened from a line: that is not asked again either. */
    val lineFixed: Boolean = false,
) : Sheet {
    val cents: Long get() = Money.parse(typed) ?: 0
}

@Serializable
data class LineSheet(
    val categoryId: String,
    val old: String,
    val name: String,
    val monthly: Boolean,
    val typed: String,
    val changingAmount: Boolean = false,
    val typedEnvelope: String = "",
    val changingEnvelope: Boolean = false,
) : Sheet {
    val cents: Long get() = Money.parse(typed) ?: 0
    val envelope: Long get() = Money.parse(typedEnvelope) ?: 0
}

/** A name to write: a new line of [categoryId], or the current month if it is null. */
@Serializable
data class NameSheet(val categoryId: String?, val name: String = "") : Sheet

/** A payment waiting for its category. The payment is a copy: the sheet still shows it while it closes. */
@Serializable
data class SortSheet(
    val payment: Movement,
    /** The amount in euros being typed, for a payment in another currency. Null once it is known. */
    val typed: String? = null,
    val categoryId: String? = null,
    /** Null as long as the new line field is closed. */
    val newLine: String? = null,
) : Sheet

/** Keeps a state when Android recreates the screen: rotation, theme, a trip to another app. */
inline fun <reified T : Any> jsonSaver() = Saver<T?, String>(
    save = { value -> value?.let { Json.encodeToString(serializer<T>(), it) } },
    restore = { Json.decodeFromString(serializer<T>(), it) },
)

@Serializable
data class Stack(val routes: List<Route> = listOf(Route(Place.Month)))

/** What the bar at the bottom says. [before] is null when there is nothing to undo: the action was refused. */
class Undo(val message: String, val before: Budget?, val after: Budget? = null)

/** Where we are, what is open, and the way to change the budget. */
@Stable
class Shell(
    private val store: BudgetStore,
    private val resources: Resources,
    stack: MutableState<Stack?>,
    sheet: MutableState<Sheet?>,
    sheetOpen: MutableState<Boolean>,
    private val now: () -> LocalDate,
    val onLanguage: (Language) -> Unit,
) {
    private var stack by stack

    /** Stays filled while the sheet closes, otherwise it would empty before your eyes. */
    var sheet by sheet
        private set
    var sheetOpen by sheetOpen
        private set
    var undo by mutableStateOf<Undo?>(null)
        private set

    /** The sheet for amounts that are not movements: envelope, pay. */
    val editor = AmountEditor()

    /** A month has just begun: its screen starts from a full grid, only once. */
    var arriving by mutableStateOf(false)
        private set

    val budget: Budget get() = store.budget
    val today: LocalDate get() = now()
    private val routes: List<Route> get() = stack?.routes ?: Stack().routes
    val route: Route get() = routes.last()
    val canGoBack: Boolean get() = routes.size > 1

    fun text(@StringRes id: Int, vararg args: Any): String = resources.getString(id, *args)

    /** "1 € ajouté", "2 € ajoutés": in French, an amount agrees like a number, and 1.50 is still singular. */
    fun amountText(@PluralsRes id: Int, cents: Long): String = resources.getQuantityString(id, (cents / 100).toInt(), Money.format(cents))

    private fun move(to: List<Route>) {
        stack = Stack(to)
        sheetOpen = false
        undo = null
    }

    fun go(route: Route) = move(routes + route)
    fun back() = move(routes.dropLast(1))
    fun goHome() = move(listOf(Route(Place.Month)))
    /** The closed month on show, or null for the latest. Out of [Route]: changing it must not slide the page. */
    private var pastAt by mutableStateOf<Int?>(null)

    /** The category on show in the history, or null for all of them. */
    var pastCategory by mutableStateOf<String?>(null)
        private set

    fun pastMonth(months: List<Month>): Int = pastAt?.takeIf { it in months.indices } ?: months.lastIndex

    fun showPastMonth(at: Int) {
        pastAt = at
    }

    fun showPastCategory(id: String?) {
        pastCategory = id
    }

    fun goToHistory() {
        pastAt = null
        pastCategory = null
        move(listOf(Route(Place.Month), Route(Place.History)))
    }

    fun goToSettings() = move(listOf(Route(Place.Month), Route(Place.Settings)))

    fun show(next: Sheet) {
        sheet = next
        sheetOpen = true
        undo = null
    }

    fun closeSheet() {
        sheetOpen = false
    }

    fun add() = show(MoveSheet(today, categoryId = route.categoryId, fixed = route.categoryId != null))

    fun edit(m: Movement) = show(
        if (m.isToSort) SortSheet(m, typed = "".takeIf { m.needsAmount }) else MoveSheet(m.date, MoveStep.Details, m.kind, typedFrom(m.cents), m.categoryId, m.line, note = m.note, id = m.id, fixed = true),
    )

    fun openLine(categoryId: String, line: String) {
        val cents = budget.month?.spentOn(categoryId, line) ?: 0
        val envelope = budget.category(categoryId).lineEnvelopes[line] ?: 0
        show(LineSheet(categoryId, line, line, budget.habit(categoryId, line) != null, typedFrom(cents), typedEnvelope = typedFrom(envelope)))
    }

    fun startMonth(started: Budget) {
        arriving = true
        goHome()
        change(text(R.string.month_starts, started.month?.name.orEmpty())) { started }
    }

    fun arrived() {
        arriving = false
    }

    /**
     * Applies [edit] and offers to undo it. An action that changes nothing leaves the previous undo
     * in place: a second tap on delete must not prevent getting the expense back.
     * With [keepSheet], what is being edited goes on: the bar shows once the sheet is closed.
     * [checked] is false for a backup: it is taken as it is.
     */
    fun change(message: String, keepSheet: Boolean = false, checked: Boolean = true, edit: (Budget) -> Budget) =
        change({ message }, keepSheet, checked, edit)

    /** The same, when the message depends on the result. */
    fun change(message: (Budget) -> String, keepSheet: Boolean = false, checked: Boolean = true, edit: (Budget) -> Budget) {
        val before = budget
        val after = edit(before)
        if (!keepSheet) sheetOpen = false
        if (after == before) return
        // Nobody withdraws more than they have set aside, not even by deleting afterwards what they had put in.
        if (checked && after.savings < 0 && after.savings < before.savings) {
            undo = Undo(text(R.string.savings_refused), null)
            return
        }
        store.update { after }
        undo = Undo(message(after), before, after)
    }

    /** [change] from a button of the sheet, which still responds while it closes: it would count twice. */
    fun save(message: String, edit: (Budget) -> Budget) {
        if (sheetOpen) change(message, edit = edit)
    }

    fun undoLast() {
        val last = undo ?: return
        val before = last.before ?: return
        store.update { now -> before.withArrivals(last.after ?: now, now) }
        undo = null
    }
}
