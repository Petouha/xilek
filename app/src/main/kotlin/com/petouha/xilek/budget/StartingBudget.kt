package com.petouha.xilek.budget

private class StartingCategory(val id: String, val name: Word, val lines: List<Word>)

private const val FIXED_COSTS_ID = "charges"

private val startingCategories = listOf(
    StartingCategory(FIXED_COSTS_ID, Word("Bills", "Charges"), listOf(Word("Rent", "Loyer"), Word("Phone plan", "Forfait mobile"), Word("Transit pass", "Navigo"))),
    StartingCategory("quotidien", Word("Daily", "Quotidien"), listOf(Word("Groceries", "Courses"), Word("Pharmacy", "Pharmacie"), Word("Home", "Maison"))),
    StartingCategory(
        "loisirs",
        Word("Leisure", "Loisirs"),
        listOf(Word("Restaurants", "Restos"), Word("Going out", "Sorties"), Word("Shopping", "Shopping"), Word("Travel", "Voyages"), Word("Subscriptions", "Abonnements")),
    ),
    StartingCategory(
        "imprevus",
        Word("Unexpected", "Imprévus"),
        listOf(Word("Health", "Santé"), Word("Repairs", "Réparation"), Word("Gifts", "Cadeau"), Word("Paperwork", "Administratif")),
    ),
    StartingCategory(SAVINGS_ID, Word("Savings", "Économies"), listOf(Word("Savings account", "Épargne"))),
)

/** What the app holds before the first payday. Habits at zero are still to be filled in. */
fun startingBudget(language: Language) = Budget(
    categories = startingCategories.map { c -> Category(c.id, c.name.speak(language), c.lines.map { it.speak(language) }) },
    habits = startingCategories.filter { it.id == FIXED_COSTS_ID || it.id == SAVINGS_ID }
        .flatMap { c -> c.lines.map { Habit(c.id, it.speak(language), 0) } },
)

/**
 * The lines of a category that still have a name given by the app, with their name in [language].
 * A line stays as it is if its new name is already taken: the two would become one.
 */
private fun Category.newNames(language: Language): Map<String, String> {
    val words = startingCategories.find { it.id == id }?.lines.orEmpty()
    return lines.mapNotNull { line ->
        val name = words.find { it.means(line) }?.speak(language) ?: return@mapNotNull null
        if (lines.any { it.equals(name, ignoreCase = true) }) null else line to name
    }.toMap()
}

private class Renaming(categories: List<Category>, language: Language) {
    private val names = categories.associate { it.id to it.newNames(language) }

    fun line(categoryId: String, line: String): String = names[categoryId]?.get(line) ?: line
    fun habit(habit: Habit) = habit.copy(line = line(habit.categoryId, habit.line))
    fun envelope(envelope: Envelope) = envelope.copy(line = envelope.line?.let { line(envelope.categoryId, it) })
}

/** Puts every name given by the app in [language]. What the user wrote stays as it is. */
fun Budget.translatedTo(language: Language): Budget {
    val renaming = Renaming(categories, language)
    val movement = { m: Movement ->
        val categoryId = m.categoryId
        val note = if (leftoverNote.means(m.note)) leftoverNote.speak(language) else m.note
        m.copy(line = if (categoryId == null) m.line else m.line?.let { renaming.line(categoryId, it) }, note = note)
    }
    val translated = { m: Month -> m.copy(name = translatedMonthName(m.name, language), movements = m.movements.map(movement)) }
    val category = { c: Category ->
        val word = startingCategories.find { it.id == c.id }?.name
        c.copy(
            name = if (word != null && word.means(c.name)) word.speak(language) else c.name,
            lines = c.lines.map { renaming.line(c.id, it) },
            lineEnvelopes = c.lineEnvelopes.mapKeys { (line, _) -> renaming.line(c.id, line) },
        )
    }
    return copy(
        categories = categories.map(category),
        habits = habits.map(renaming::habit),
        month = month?.let(translated),
        closedMonths = closedMonths.map(translated),
        pausedEnvelopes = pausedEnvelopes.map(renaming::envelope),
        lastPayday = lastPayday?.let { LastPayday(it.before.translatedTo(language), it.after.translatedTo(language)) },
    )
}

/** The same for a month being filled in. [categories]: those it was proposed from. */
fun NewMonth.translatedTo(language: Language, categories: List<Category>): NewMonth {
    val renaming = Renaming(categories, language)
    return copy(
        name = translatedMonthName(name, language),
        habits = habits.map { it.copy(habit = renaming.habit(it.habit)) },
        envelopes = envelopes.map { it.copy(envelope = renaming.envelope(it.envelope)) },
    )
}
