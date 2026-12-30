package com.petouha.xilek.simulator

import com.petouha.xilek.bank.BankMessage
import com.petouha.xilek.bank.REVOLUT
import com.petouha.xilek.bank.readNotification
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.Habit
import com.petouha.xilek.budget.HabitChoice
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.notePayment
import com.petouha.xilek.budget.noteUnread
import com.petouha.xilek.budget.proposeMonth
import com.petouha.xilek.budget.startMonth
import com.petouha.xilek.budget.startingBudget
import com.petouha.xilek.storage.BudgetJson
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

private class Notification(val daysAgo: Long, val time: String, val title: String, val text: String)

// Revolut's own sentences, with made-up shops and amounts. The last three are not expenses.
private val notifications = listOf(
    Notification(2, "09:15", "Fitness Club", "🛍 Vous avez dépensé 29,90\u00A0€\nSolde EUR\u00A0: 412,10\u00A0€"),
    Notification(1, "18:32", "Pharmacie du Centre", "💳 Vous avez payé 11,25\u00A0€ à Pharmacie du Centre"),
    Notification(1, "21:07", "Amazon", "🌍️️ Vous avez payé 47,90\u00A0€ à Amazon"),
    Notification(0, "08:52", "Le Petit Café", "💳 Vous avez payé 5\u00A0€ à Le Petit Café"),
    // Made up: nobody has seen how Revolut writes a withdrawal in French.
    Notification(0, "09:30", "Distributeur", "🏧 Retrait de 20\u00A0€ effectué"),
    Notification(0, "10:20", "London Books", "🛍 Vous avez dépensé 11,40\u00A0£GB"),
    Notification(0, "12:41", "Carrefour", "💳 Vous avez payé 32,40\u00A0€ à Carrefour\n⚠️\u00A0Solde EUR\u00A0: 3,20\u00A0€"),
    Notification(1, "21:06", "Vérifiez un paiement", "Vous êtes en train d’effectuer un paiement par carte en ligne de €47.90 à AMZN. Appuyez ici pour le vérifier."),
    Notification(0, "09:55", "Vous avez reçu 300\u00A0€", "Paiement reçu de Camille. Appuyez pour en savoir plus"),
    Notification(0, "12:41", "Solde inférieur à €30\u00A0👀", "Si vous le pouvez, rechargez dès maintenant."),
)

/** A month under way and payments to sort, for `scripts/preview.sh payments`. Written once: what the user does next is kept. */
internal fun writeFakePayments(data: File) {
    val file = File(data, "files/budget.json")
    if (file.exists()) return
    val today = LocalDate.now()
    val empty = startingBudget(Language.French)
    val month = empty.proposeMonth(today.minusDays(3), Language.French)
        .copy(pay = 200_000, habits = listOf(HabitChoice(Habit("charges", "Loyer", 60_000)), HabitChoice(Habit("charges", "Forfait mobile", 1_200))))
    val budget = notifications.fold(empty.startMonth(month, Language.French)) { budget: Budget, n ->
        when (val message = readNotification(REVOLUT, n.title, n.text)) {
            is BankMessage.Payment -> budget.notePayment(message.amount, message.merchant, today.minusDays(n.daysAgo), LocalTime.parse(n.time))
            is BankMessage.NotUnderstood -> budget.noteUnread(n.title, n.text, today.minusDays(n.daysAgo), LocalTime.parse(n.time))
            null -> budget
        }
    }
    file.parentFile?.mkdirs()
    file.writeText(BudgetJson.encode(budget))
}
