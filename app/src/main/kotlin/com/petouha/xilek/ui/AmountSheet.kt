package com.petouha.xilek.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.petouha.diode.*
import com.petouha.diode.money.*
import com.petouha.xilek.R

/** An amount to change: its name, its current value, and what to do with the new one. */
class AmountEdit(val title: String, val cents: Long, val hint: String = "", val onSave: (Long) -> Unit)

/** What the user would have typed for this amount: the keypad has no key to separate thousands. */
fun typedFrom(cents: Long) = if (cents == 0L) "" else Money.digits(cents).replace(Money.style.group, "")

/** The keypad, the amount being typed and a button: the same input everywhere. */
@Composable
fun AmountPad(
    typed: String,
    onTyped: (String) -> Unit,
    button: String,
    onDone: () -> Unit,
    enabled: Boolean = true,
    hint: String = "",
    hintIsError: Boolean = false,
) {
    DiodeText(
        Money.withSymbol(typed.ifEmpty { "0" }),
        Diode.type.display,
        color = if (typed.isEmpty()) Diode.colors.outline else Diode.colors.text,
    )
    if (hint.isNotEmpty()) DiodeText(hint, Diode.type.support, color = if (hintIsError) Diode.colors.signalText else Diode.colors.textMuted)
    AmountKeypad({ onTyped(typeAmount(typed, it)) }, { onTyped("") })
    DiodeButton(button, onDone, Modifier.fillMaxWidth(), Emphasis.Primary, enabled)
}

/** The sheet keeps the last [edit] while it closes, otherwise it would empty before your eyes. */
@Composable
fun BoxScope.AmountSheet(edit: AmountEdit?, visible: Boolean, onDismiss: () -> Unit) {
    DiodeSheet(visible, edit?.title.orEmpty(), onDismiss) {
        if (edit == null) return@DiodeSheet
        var typed by remember(edit) { mutableStateOf(typedFrom(edit.cents)) }
        AmountPad(
            typed,
            { typed = it },
            stringResource(R.string.save_amount),
            {
                onDismiss()
                edit.onSave(Money.parse(typed) ?: 0)
            },
            hint = edit.hint,
        )
    }
}

/** Opens an [AmountSheet]: to place in the screen's `overlay` with [Host]. */
class AmountEditor {
    private var edit by mutableStateOf<AmountEdit?>(null)
    private var open by mutableStateOf(false)

    fun open(next: AmountEdit) {
        edit = next
        open = true
    }

    @Composable
    fun BoxScope.Host() = AmountSheet(edit, open) { open = false }
}
