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
private const val EUROS = "(\\d[\\d\\s\\u00A0\\u202F]*)(?:,(\\d{2}))?$SPACE*€"
private val paid = Regex("Vous avez payé$SPACE+$EUROS$SPACE+à$SPACE+(.+)")

// This one leaves the shop to the title.
private val spent = Regex("Vous avez dépensé$SPACE+$EUROS")
private val anyAmount = Regex("\\d$SPACE*(?:€|[A-Z]{3}\\b|[$£])|(?:[$£€]|\\b[A-Z]{3})$SPACE*\\d")

// They hold an amount and are not expenses. An online payment to confirm is announced again once it is made.
private val ignoredTitles = listOf("Vérifiez un paiement", "Vous avez reçu", "Solde inférieur")

private fun cents(whole: String, rest: String) = whole.filter(Char::isDigit).toLong() * 100 + rest.ifEmpty { "0" }.toLong()

/**
 * Reads a notification from the app [sender]. Null if there is nothing to do with it: Android hands
 * over those of every app, and only Revolut's are looked at.
 */
fun readNotification(sender: String, title: String, text: String): BankMessage? {
    if (sender != REVOLUT) return null
    if (ignoredTitles.any { title.startsWith(it) }) return null
    // The balance can follow, on its own line: it is an amount too, and not an expense.
    for (line in text.lines()) {
        paid.find(line)?.destructured?.let { (whole, rest, shop) -> return BankMessage.Payment(cents(whole, rest), shop.trim()) }
        spent.find(line)?.destructured?.let { (whole, rest) -> return BankMessage.Payment(cents(whole, rest), title.trim()) }
    }
    val all = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n")
    return if (anyAmount.containsMatchIn(all)) BankMessage.NotUnderstood(all) else null
}
