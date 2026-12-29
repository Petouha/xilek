package com.petouha.xilek.bank

import com.petouha.xilek.budget.Currency
import com.petouha.xilek.budget.Price

const val REVOLUT = "com.revolut.revolut"

/** What a notification says, once read. */
sealed interface BankMessage {
    data class Payment(val amount: Price, val merchant: String) : BankMessage

    /** Revolut speaks of money in words we do not know yet. The user says whether it is an expense, and of how much. */
    data class NotUnderstood(val text: String) : BankMessage
}

// Revolut separates an amount from its symbol, and thousands, with spaces that do not break.
private const val SPACE = "[\\s\\u00A0\\u202F]"

// Thousands go by three. Anything else that looks like a number is refused rather than cut short.
private const val NUMBER = "(?:\\d{1,3}(?:[\\s\\u00A0\\u202F.,]\\d{3})+|\\d+)(?:[.,]\\d{1,2})?(?![.,]?\\d)"
private const val SYMBOL = "(?:US[$]|[$]US|£GB|[€$£]|EUR|USD|GBP)"

// Revolut mixes both orders, even within French. "$CA" and "A$" are other dollars, and are not understood.
private const val PRICE = "$SYMBOL$SPACE*$NUMBER|$NUMBER$SPACE*$SYMBOL(?![A-Za-z$])"

/**
 * Revolut writes in its own language, whatever that of Xilek. The whole line has to match: "You spent €450
 * this month" is not an expense. The shop is the title, and only some sentences repeat it.
 */
private val sentence = Regex(
    "^[^\\p{L}\\d]*(?:Vous avez (?:payé|dépensé)|You(?:['’]ve)? (?:paid|spent)|Paid)$SPACE+" +
        "($PRICE)(?:$SPACE*\\(($PRICE)\\))?(?:$SPACE+(?:à|at|to)$SPACE+(.+?))?$SPACE*[.]?$",
)

// As many as the user can type. A longer number is no purchase, and would not fit in the budget.
private const val MOST_DIGITS = 7

/** Null when the amount is too large to be real. */
private fun price(text: String): Price? {
    val currency = when {
        '€' in text || "EUR" in text -> Currency.Euro
        '£' in text || "GBP" in text -> Currency.Pound
        else -> Currency.Dollar
    }
    val number = text.filter { it.isDigit() || it == '.' || it == ',' }
    // One or two digits after the last separator are cents; three are thousands.
    val cents = number.takeLastWhile(Char::isDigit).takeIf { it.length < 3 && it.length < number.length }.orEmpty()
    val whole = number.dropLast(cents.length).filter(Char::isDigit)
    if (whole.length > MOST_DIGITS) return null
    return Price(whole.toLong() * 100 + cents.padEnd(2, '0').toLong(), currency)
}

private fun payment(line: String, title: String): BankMessage.Payment? {
    val (first, second, shop) = sentence.find(line)?.destructured ?: return null
    val prices = listOf(first, second).filter { it.isNotEmpty() }.map { price(it) ?: return null }
    // "$5 (€4.60)": the shop asked for dollars, and the account paid in euros.
    val price = prices.find { it.currency == Currency.Euro } ?: prices.first()
    return if (price.cents == 0L) null else BankMessage.Payment(price, title.ifBlank { shop }.trim())
}

private val anyAmount = Regex("\\d$SPACE*(?:€|[A-Z]{3}\\b|[$£])|(?:[$£€]|\\b[A-Z]{3})$SPACE*\\d")

// They hold an amount and are not expenses. An online payment to confirm is announced again once it is made.
private val ignoredTitles = listOf(
    "Vérifiez un paiement", "Vous avez reçu", "Solde inférieur",
    "Verify a payment", "You received", "Balance is below",
)

// Money received from a friend, and offers.
private val ignoredWords = Regex("^[^\\p{L}\\d]*(?:Sent you|Get|Earn|Invite|Refer)\\b|^[A-Z]{3} \\d+ needed")

/**
 * Reads a notification from the app [sender]. Null if there is nothing to do with it: Android hands
 * over those of every app, and only Revolut's are looked at.
 */
fun readNotification(sender: String, title: String, text: String): BankMessage? {
    if (sender != REVOLUT) return null
    // Before looking for a payment: the note a friend adds to a transfer can say "You paid €500".
    if (ignoredTitles.any { title.startsWith(it) } || ignoredWords.containsMatchIn(text)) return null
    // Revolut says it on the first line. The balance can follow, or words that are not Revolut's.
    text.lines().firstOrNull { it.isNotBlank() }?.let { payment(it, title) }?.let { return it }
    // After: a shop can have such a name.
    if (ignoredWords.containsMatchIn(title)) return null
    val all = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n")
    return if (anyAmount.containsMatchIn(all)) BankMessage.NotUnderstood(all) else null
}
