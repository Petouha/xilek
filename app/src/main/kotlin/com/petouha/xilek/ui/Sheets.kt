package com.petouha.xilek.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Category
import com.petouha.xilek.budget.Movement
import com.petouha.xilek.budget.MovementKind
import com.petouha.xilek.budget.SAVINGS_ID
import com.petouha.xilek.budget.addLine
import com.petouha.xilek.budget.category
import com.petouha.xilek.budget.deleteLine
import com.petouha.xilek.budget.deleteMovement
import com.petouha.xilek.budget.editMonth
import com.petouha.xilek.budget.habit
import com.petouha.xilek.budget.latestFirst
import com.petouha.xilek.budget.movementsOf
import com.petouha.xilek.budget.putMovement
import com.petouha.xilek.budget.saveLine
import com.petouha.xilek.budget.setEnvelope
import com.petouha.xilek.budget.totals
import com.petouha.xilek.budget.usualLines
import java.time.LocalTime
import java.time.temporal.ChronoUnit

internal const val NAME_LENGTH = 24
private const val NOTE_LENGTH = 80
private const val USUAL_LINES = 3

// One sheet for everything: it slides in once and changes its content without reopening.
@Composable
fun BoxScope.Sheets(shell: Shell) {
    val sheet = shell.sheet
    DiodeSheet(shell.sheetOpen, title(shell, sheet), shell::closeSheet, stepBack(shell, sheet)) {
        DiodeSteps(sheet, key = ::stepOf, depth = ::depthOf) { shown ->
            when (shown) {
                is MoveSheet -> when (shown.step) {
                    MoveStep.Amount -> MoveAmount(shell, shown)
                    MoveStep.Category -> MoveCategory(shell, shown)
                    MoveStep.Details -> MoveDetails(shell, shown)
                }
                is LineSheet -> when {
                    shown.changingAmount ->
                        AmountPad(shown.typed, { shell.show(shown.copy(typed = it)) }, stringResource(R.string.next), { shell.show(shown.copy(changingAmount = false)) })
                    shown.changingEnvelope -> AmountPad(
                        shown.typedEnvelope,
                        { shell.show(shown.copy(typedEnvelope = it)) },
                        stringResource(R.string.save_amount),
                        {
                            shell.show(shown.copy(changingEnvelope = false))
                            // Right away, like that of a category: closing the line must not lose it.
                            // Untouched, nothing is written: an envelope skipped this month would be forgotten.
                            val before = shell.budget.category(shown.categoryId).lineEnvelopes[shown.old] ?: 0
                            if (shown.envelope != before) {
                                shell.change(shell.text(R.string.envelope_saved), keepSheet = true) { it.setEnvelope(shown.categoryId, shown.envelope, shown.old) }
                            }
                        },
                        hint = stringResource(R.string.envelope_hint),
                    )
                    else -> LineDetails(shell, shown)
                }
                is NameSheet -> Name(shell, shown)
                is SortSheet -> SortPayment(shell, shown)
                null -> Unit
            }
        }
    }
}

/** What makes a step: as long as it does not change, what is typed updates in place. */
private fun stepOf(sheet: Sheet?): String = when (sheet) {
    is MoveSheet -> "move ${sheet.step}"
    is LineSheet -> "line ${sheet.changingAmount} ${sheet.changingEnvelope}"
    is NameSheet -> "name"
    is SortSheet -> "sort ${depthOf(sheet)}"
    null -> ""
}

private fun depthOf(sheet: Sheet?): Int = when (sheet) {
    is MoveSheet -> when {
        // When editing, we start from the details: the amount is then one step further.
        sheet.id != null -> if (sheet.step == MoveStep.Details) 1 else 2
        else -> sheet.step.ordinal
    }
    is LineSheet -> if (sheet.changingAmount || sheet.changingEnvelope) 1 else 0
    is SortSheet -> if (sheet.typed != null) 0 else if (sheet.categoryId == null) 1 else 2
    else -> 0
}

@Composable
private fun title(shell: Shell, sheet: Sheet?): String = when (sheet) {
    is MoveSheet -> when (sheet.step) {
        MoveStep.Amount -> stringResource(
            when {
                sheet.id != null -> R.string.change_amount
                sheet.kind == MovementKind.Withdrawal -> R.string.withdraw_title
                sheet.kind == MovementKind.Deposit || sheet.categoryId == SAVINGS_ID -> R.string.put_aside
                else -> R.string.add
            },
        )
        MoveStep.Category -> stringResource(R.string.for_what, Money.format(sheet.cents))
        MoveStep.Details -> when (sheet.kind) {
            MovementKind.Expense -> sheet.line.takeIf { sheet.lineFixed } ?: sheet.categoryId?.let { shell.budget.category(it).name }.orEmpty()
            MovementKind.Income -> stringResource(R.string.income)
            MovementKind.Withdrawal -> stringResource(R.string.withdraw_title)
            MovementKind.Deposit -> stringResource(R.string.savings)
        }
    }
    is LineSheet -> when {
        sheet.changingAmount -> sheet.name
        sheet.changingEnvelope -> stringResource(R.string.line_envelope)
        else -> shell.budget.category(sheet.categoryId).name
    }
    is NameSheet -> stringResource(if (sheet.categoryId == null) R.string.month_name else R.string.new_line)
    is SortSheet -> shell.titleOf(sheet.payment)
    null -> ""
}

private fun stepBack(shell: Shell, sheet: Sheet?): (() -> Unit)? {
    val previous = when {
        sheet is LineSheet && (sheet.changingAmount || sheet.changingEnvelope) -> sheet.copy(changingAmount = false, changingEnvelope = false)
        sheet is SortSheet && sheet.categoryId != null -> sheet.copy(categoryId = null, newLine = null)
        sheet is SortSheet && sheet.typed == null && (sheet.payment.foreign != null || sheet.payment.said != null) -> sheet.copy(typed = typedFrom(sheet.payment.cents))
        sheet !is MoveSheet -> null
        sheet.step == MoveStep.Category -> sheet.copy(step = if (sheet.id != null) MoveStep.Details else MoveStep.Amount)
        sheet.step == MoveStep.Details && sheet.id == null ->
            sheet.copy(step = if (sheet.fixed || sheet.kind != MovementKind.Expense) MoveStep.Amount else MoveStep.Category)
        sheet.step == MoveStep.Amount && sheet.id != null -> sheet.copy(step = MoveStep.Details)
        else -> null
    }
    return previous?.let { { shell.show(it) } }
}

@Composable
private fun MoveAmount(shell: Shell, sheet: MoveSheet) {
    if (!sheet.fixed) {
        SegmentedControl(
            listOf(stringResource(R.string.expense), stringResource(R.string.income)),
            if (sheet.kind == MovementKind.Income) 1 else 0,
            { shell.show(sheet.copy(kind = if (it == 1) MovementKind.Income else MovementKind.Expense, categoryId = null, line = null)) },
        )
    }
    val depositing = sheet.kind == MovementKind.Deposit
    // From a line, the money comes from the month: a line only counts what the month gives it.
    val savingSource = sheet.id == null && !sheet.lineFixed && (depositing || (sheet.fixed && sheet.categoryId == SAVINGS_ID))
    if (savingSource) {
        SegmentedControl(
            listOf(stringResource(R.string.from_budget), stringResource(R.string.on_top)),
            if (depositing) 1 else 0,
            { shell.show(if (it == 1) sheet.copy(kind = MovementKind.Deposit, categoryId = null) else sheet.copy(kind = MovementKind.Expense, categoryId = SAVINGS_ID)) },
        )
    }
    // Opened from a category or a line, the place already says it.
    val usual = if (sheet.fixed || sheet.id != null || sheet.kind != MovementKind.Expense) emptyList() else shell.budget.usualLines(shell.today, USUAL_LINES)
    val picked = sheet.line.takeIf { !sheet.fixed && sheet.categoryId != null && (sheet.categoryId to it) in usual }
    val withdrawing = sheet.kind == MovementKind.Withdrawal
    val original = shell.budget.month?.movements?.find { it.id == sheet.id }
    val most = shell.budget.withdrawable(original)
    val tooMuch = withdrawing && sheet.cents > most
    if (usual.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            usual.forEach { (categoryId, line) ->
                val on = picked == line && sheet.categoryId == categoryId
                DiodeChip(line, on, { shell.show(if (on) sheet.copy(categoryId = null, line = null) else sheet.copy(categoryId = categoryId, line = line, newLine = null)) })
            }
        }
    }
    AmountPad(
        sheet.typed,
        { shell.show(sheet.copy(typed = it)) },
        if (picked == null) stringResource(R.string.next) else stringResource(R.string.add_to_line, picked),
        {
            when {
                picked != null -> commit(shell, sheet)
                sheet.kind == MovementKind.Expense && !sheet.fixed && sheet.id == null -> shell.show(sheet.copy(step = MoveStep.Category))
                else -> shell.show(sheet.copy(step = MoveStep.Details))
            }
        },
        enabled = sheet.cents > 0 && !tooMuch,
        hint = when {
            withdrawing -> stringResource(R.string.you_have_aside, Money.format(most))
            depositing -> stringResource(R.string.on_top_hint)
            savingSource -> stringResource(R.string.from_budget_hint)
            else -> ""
        },
        hintIsError = tooMuch,
    )
}

@Composable
private fun MoveCategory(shell: Shell, sheet: MoveSheet) = CategoryButtons(shell.budget.categories) { c ->
    shell.show(sheet.copy(step = MoveStep.Details, categoryId = c.id, line = sheet.line.takeIf { sheet.categoryId == c.id }, newLine = null))
}

@Composable
internal fun CategoryButtons(categories: List<Category>, onPick: (Category) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { c -> GlyphButton(glyphOf(c.id), c.name, { onPick(c) }, Modifier.weight(1f)) }
            }
        }
    }
}

/** What is left in the envelope of [line], or null if it has none. [except]: the movement being edited, whose old amount must not count. */
internal fun Shell.leftOn(category: Category, line: String, except: Long? = null): Long? =
    category.lineEnvelopes[line]?.minus(budget.month?.movementsOf(category.id, line).orEmpty().filter { it.id != except }.sumOf { it.cents })

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveDetails(shell: Shell, sheet: MoveSheet) {
    val context = LocalContext.current
    val category = sheet.categoryId?.let { shell.budget.category(it) }
    val amount = Money.format(sheet.cents)
    DiodeText(
        amount,
        Diode.type.display,
        Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.change_amount)) { shell.show(sheet.copy(step = MoveStep.Amount)) },
    )
    val leftOn = { line: String -> category?.let { shell.leftOn(it, line, except = sheet.id) } }
    sheet.line?.let { line ->
        val after = leftOn(line)?.minus(sheet.cents) ?: return@let
        DiodeText(
            if (after < 0) {
                stringResource(R.string.envelope_after_over, line, Money.format(-after))
            } else {
                stringResource(R.string.envelope_after, Money.format(after), line)
            },
            Diode.type.support,
            color = if (after < 0) Diode.colors.signalText else Diode.colors.textMuted,
        )
    }
    if (category != null && !sheet.lineFixed) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            category.lines.forEach { line ->
                val picked = line == sheet.line
                val left = leftOn(line)?.coerceAtLeast(0)
                DiodeChip(if (left == null) line else "$line · ${Money.format(left)}", picked, { shell.show(sheet.copy(line = line.takeUnless { picked }, newLine = null)) })
            }
            DiodeChip(stringResource(R.string.new_line), sheet.newLine != null, {
                shell.show(sheet.copy(line = null, newLine = if (sheet.newLine == null) "" else null))
            })
        }
        AnimatedVisibility(sheet.newLine != null) {
            DiodeTextField(
                stringResource(R.string.name_in, category.name),
                sheet.newLine.orEmpty(),
                { shell.show(sheet.copy(newLine = it.take(NAME_LENGTH))) },
                autoFocus = true,
            )
        }
    }
    DiodeTextField(stringResource(R.string.optional_note), sheet.note, { shell.show(sheet.copy(note = it.take(NOTE_LENGTH))) })
    DiodeCard {
        if (sheet.id != null && category != null) {
            ValueRow(stringResource(R.string.category), category.name) { shell.show(sheet.copy(step = MoveStep.Category)) }
        }
        ValueRow(stringResource(R.string.date), sheet.date.spoken()) {
            pickDate(context, sheet.date, to = shell.today) { shell.show(sheet.copy(date = it)) }
        }
    }
    val save = when {
        sheet.id != null -> stringResource(R.string.save_changes)
        sheet.kind == MovementKind.Income -> stringResource(R.string.add_income)
        sheet.kind == MovementKind.Withdrawal -> stringResource(R.string.withdraw_amount, amount)
        sheet.kind == MovementKind.Deposit -> stringResource(R.string.deposit_amount, amount)
        sheet.categoryId == SAVINGS_ID -> stringResource(R.string.put_amount_aside, amount)
        else -> stringResource(R.string.add_expense)
    }
    DiodeButton(save, { commit(shell, sheet) }, Modifier.fillMaxWidth(), Emphasis.Primary)
    if (sheet.id != null) {
        DiodeDangerButton(
            stringResource(R.string.delete),
            { shell.save(shell.amountText(R.plurals.amount_deleted, sheet.cents)) { it.deleteMovement(sheet.id) } },
            Modifier.fillMaxWidth(),
        )
    }
}

private fun commit(shell: Shell, sheet: MoveSheet) {
    // The button still responds while the sheet closes: the expense would count twice.
    if (!shell.sheetOpen) return
    val amount = Money.format(sheet.cents)
    val done = when {
        sheet.id != null -> shell.text(R.string.change_saved)
        sheet.kind == MovementKind.Withdrawal -> shell.amountText(R.plurals.amount_withdrawn, sheet.cents)
        sheet.kind == MovementKind.Deposit -> shell.amountText(R.plurals.amount_deposited, sheet.cents)
        sheet.categoryId == SAVINGS_ID -> shell.text(R.string.amount_put_aside, amount)
        else -> shell.amountText(R.plurals.amount_added, sheet.cents)
    }
    // The answer to the question of the app, wherever the expense was added from.
    val message = { after: Budget -> if (sheet.id == null && sheet.kind != MovementKind.Deposit) withWhatIsLeft(shell, done, after) else done }
    shell.change(message) {
        val line = sheet.newLine?.trim()?.ifEmpty { null } ?: sheet.line
        val old = it.month?.movements?.find { m -> m.id == sheet.id }
        // The time is only known for what is noted on the day itself. Moved to another day, it would be wrong.
        val time = if (old == null) LocalTime.now().truncatedTo(ChronoUnit.MINUTES).takeIf { sheet.date == shell.today } else old.time.takeIf { sheet.date == old.date }
        it.putMovement(Movement(sheet.id ?: it.nextMovementId(), sheet.kind, sheet.cents, sheet.date, sheet.categoryId, line, sheet.note, time, old?.foreign))
    }
}

private fun withWhatIsLeft(shell: Shell, done: String, budget: Budget): String {
    val totals = budget.month?.totals(budget.categories) ?: return done
    return when {
        totals.left >= 0 -> shell.text(R.string.and_left, done, Money.format(totals.left))
        totals.over > 0 -> shell.text(R.string.and_over, done, Money.format(totals.over))
        else -> done
    }
}

@Composable
private fun LineDetails(shell: Shell, sheet: LineSheet) {
    val moves = shell.budget.month?.movementsOf(sheet.categoryId, sheet.old).orEmpty().latestFirst()
    val spent = if (moves.size > 1) moves.sumOf { it.cents } else sheet.cents
    if (sheet.envelope > 0) {
        // With an envelope, you come to see what is left in it, not what was spent.
        val left = sheet.envelope - spent
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DiodeText(Money.format(if (left < 0) -left else left), Diode.type.display, color = if (left < 0) Diode.colors.signalText else Diode.colors.text)
            DiodeText(envelopeState(sheet.envelope, spent), Diode.type.support, color = if (left < 0) Diode.colors.signalText else Diode.colors.textMuted)
        }
        if (moves.isNotEmpty()) MovesOfLine(shell, moves)
    } else if (moves.size > 1) {
        DiodeText(Money.format(spent), Diode.type.display)
        MovesOfLine(shell, moves)
    } else {
        Column(
            Modifier.clickable(role = Role.Button) { shell.show(sheet.copy(changingAmount = true)) },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DiodeText(Money.format(sheet.cents), Diode.type.display, color = if (sheet.cents == 0L) Diode.colors.outline else Diode.colors.text)
            DiodeText(stringResource(R.string.change_pay), Diode.type.support, color = Diode.colors.textMuted)
        }
    }
    val habit = shell.budget.habit(sheet.categoryId, sheet.old)?.cents ?: 0
    if (moves.isEmpty() && sheet.cents == 0L && sheet.monthly && habit > 0) {
        DiodeText(stringResource(R.string.habit_skipped, Money.format(habit)), Diode.type.support, color = Diode.colors.textMuted)
    }
    DiodeTextField(stringResource(R.string.name), sheet.name, { shell.show(sheet.copy(name = it.take(NAME_LENGTH))) })
    if (sheet.categoryId != SAVINGS_ID) {
        DiodeCard {
            ValueRow(stringResource(R.string.line_envelope), if (sheet.envelope > 0) Money.format(sheet.envelope) else stringResource(R.string.none)) {
                shell.show(sheet.copy(changingEnvelope = true))
            }
        }
    }
    DiodeSwitchRow(stringResource(R.string.comes_back), sheet.monthly, { shell.show(sheet.copy(monthly = it)) })
    DiodeButton(
        stringResource(R.string.save_line),
        {
            shell.save(shell.text(R.string.named_saved, sheet.name.trim().ifEmpty { sheet.old })) {
                it.saveLine(sheet.categoryId, sheet.old, sheet.name, sheet.monthly, sheet.cents, shell.today, sheet.envelope)
            }
        },
        Modifier.fillMaxWidth(),
        Emphasis.Primary,
    )
    DiodeButton(
        stringResource(if (sheet.categoryId == SAVINGS_ID) R.string.put_aside else R.string.add_an_expense),
        { shell.show(MoveSheet(shell.today, categoryId = sheet.categoryId, line = sheet.old, fixed = true, lineFixed = true)) },
        Modifier.fillMaxWidth(),
    )
    DiodeDangerButton(
        stringResource(R.string.delete_line),
        { shell.save(shell.text(R.string.line_deleted, sheet.old)) { it.deleteLine(sheet.categoryId, sheet.old) } },
        Modifier.fillMaxWidth(),
    )
}

@Composable
private fun MovesOfLine(shell: Shell, moves: List<Movement>) {
    DiodeCard { moves.forEach { m -> ValueRow(m.date.spoken(), Money.format(m.cents), m.note) { shell.edit(m) } } }
}

@Composable
private fun Name(shell: Shell, sheet: NameSheet) {
    val label = if (sheet.categoryId == null) stringResource(R.string.name) else stringResource(R.string.name_in, shell.budget.category(sheet.categoryId).name)
    val clean = sheet.name.trim()
    DiodeTextField(label, sheet.name, { shell.show(sheet.copy(name = it.take(NAME_LENGTH))) }, autoFocus = true)
    DiodeButton(
        stringResource(if (sheet.categoryId == null) R.string.save_name else R.string.add_line),
        {
            if (sheet.categoryId == null) {
                shell.save(shell.text(R.string.change_saved)) { b -> b.editMonth { it.copy(name = clean) } }
            } else {
                shell.save(shell.text(R.string.line_added, clean)) { it.addLine(sheet.categoryId, clean) }
            }
        },
        Modifier.fillMaxWidth(),
        Emphasis.Primary,
        enabled = clean.isNotEmpty(),
    )
}
