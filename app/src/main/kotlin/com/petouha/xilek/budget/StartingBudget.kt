package com.petouha.xilek.budget

/** What the app holds before the first payday. Habits at zero are still to be filled in. */
fun startingBudget() = Budget(
    categories = listOf(
        Category("charges", "Charges", listOf("Loyer", "Forfait mobile", "Navigo")),
        Category("quotidien", "Quotidien", listOf("Courses", "Pharmacie", "Maison")),
        Category("loisirs", "Loisirs", listOf("Restos", "Sorties", "Shopping", "Voyages", "Abonnements")),
        Category("imprevus", "Imprévus", listOf("Santé", "Réparation", "Cadeau", "Administratif")),
        Category(SAVINGS_ID, "Économies", listOf("Épargne")),
    ),
    habits = listOf(
        Habit("charges", "Loyer", 0),
        Habit("charges", "Forfait mobile", 0),
        Habit("charges", "Navigo", 0),
        Habit(SAVINGS_ID, "Épargne", 0),
    ),
)
