package com.petouha.xilek.bank

const val REVOLUT = "com.revolut.revolut"

/** What a notification says, once read. */
sealed interface BankMessage {
    data class Payment(val cents: Long, val merchant: String) : BankMessage

    /** Revolut speaks of money in words we do not know yet. To show to the user, and never to count. */
    data class NotUnderstood(val text: String) : BankMessage
}

// Revolut separates an amount from its symbol, and thousands, with spaces that do not break.
private const val SPACE = "[\\s\\u00A0\\u202F]"
private val payment = Regex("Vous avez payé$SPACE+(\\d[\\d\\s\\u00A0\\u202F]*)(?:,(\\d{2}))?$SPACE*€$SPACE+à$SPACE+(.+)")
private val anyAmount = Regex("\\d$SPACE*(?:€|[A-Z]{3}\\b|[$£])|(?:[$£€]|\\b[A-Z]{3})$SPACE*\\d")

/**
 * Reads a notification from the app [sender]. Null if there is nothing to do with it: Android hands
 * over those of every app, and only Revolut's are looked at.
 */
fun readNotification(sender: String, text: String): BankMessage? {
    if (sender != REVOLUT) return null
    // The balance can follow, on its own line: it is an amount too, and not an expense.
    for (line in text.lines()) {
        val (whole, rest, merchant) = payment.find(line)?.destructured ?: continue
        val cents = whole.filter(Char::isDigit).toLong() * 100 + rest.ifEmpty { "0" }.toLong()
        return BankMessage.Payment(cents, merchant.trim())
    }
    return if (anyAmount.containsMatchIn(text)) BankMessage.NotUnderstood(text) else null
}
