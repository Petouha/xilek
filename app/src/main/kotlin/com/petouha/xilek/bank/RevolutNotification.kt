package com.petouha.xilek.bank

import com.petouha.xilek.budget.Currency
import com.petouha.xilek.budget.Price

const val REVOLUT = "com.revolut.revolut"

/** What a notification says, once read. */
sealed interface BankMessage {
    data class Payment(val amount: Price, val merchant: String) : BankMessage

    /** Revolut speaks of money in words we do not know yet. To show to the user, and never to count. */
    data class NotUnderstood(val text: String) : BankMessage
}

// Revolut separates an amount from its symbol, and thousands, with spaces that do not break.
private const val SPACE = "[\\s\\u00A0\\u202F]"

// Revolut writes in its own language, whatever that of Xilek: both are read. The shop is the title, and
// only some sentences repeat it.
private val french = Regex("Vous avez (?:payé|dépensé)$SPACE+(\\d[\\d\\s\\u00A0\\u202F]*)(?:,(\\d{2}))?$SPACE*(€|£|[$]|EUR|GBP|USD)(?:US|GB)?(?![A-Za-z$])(?:$SPACE+à$SPACE+(.+))?")
private val english = Regex("You(?:'ve|’ve)? (?:paid|spent)$SPACE+(?:US(?=[$]))?(€|£|[$]|EUR|GBP|USD)$SPACE*(\\d[\\d,]*)(?:\\.(\\d{2}))?(?!\\d)(?:$SPACE+(?:at|to)$SPACE+(.+))?")

// "$CA" and "A$" are other dollars: they are not understood, rather than taken for American ones.
private val currencies = mapOf(
    "€" to Currency.Euro, "EUR" to Currency.Euro,
    "$" to Currency.Dollar, "USD" to Currency.Dollar,
    "£" to Currency.Pound, "GBP" to Currency.Pound,
)

private fun payment(line: String, title: String): BankMessage.Payment? {
    val (whole, rest, symbol, shop) = french.find(line)?.destructured?.toList()
        ?: english.find(line)?.destructured?.let { (symbol, whole, rest, shop) -> listOf(whole, rest, symbol, shop) }
        ?: return null
    return BankMessage.Payment(Price(cents(whole, rest), currencies.getValue(symbol)), title.ifBlank { shop }.trim())
}

private val anyAmount = Regex("\\d$SPACE*(?:€|[A-Z]{3}\\b|[$£])|(?:[$£€]|\\b[A-Z]{3})$SPACE*\\d")

// They hold an amount and are not expenses. An online payment to confirm is announced again once it is made.
private val ignoredTitles = listOf(
    "Vérifiez un paiement", "Vous avez reçu", "Solde inférieur",
    "Verify a payment", "You received", "Balance is below",
)

private fun cents(whole: String, rest: String) = whole.filter(Char::isDigit).toLong() * 100 + rest.ifEmpty { "0" }.toLong()

/**
 * Reads a notification from the app [sender]. Null if there is nothing to do with it: Android hands
 * over those of every app, and only Revolut's are looked at.
 */
fun readNotification(sender: String, title: String, text: String): BankMessage? {
    if (sender != REVOLUT) return null
    if (ignoredTitles.any { title.startsWith(it) }) return null
    // The balance can follow, on its own line: it is an amount too, and not an expense.
    text.lines().firstNotNullOfOrNull { payment(it, title) }?.let { return it }
    val all = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n")
    return if (anyAmount.containsMatchIn(all)) BankMessage.NotUnderstood(all) else null
}
