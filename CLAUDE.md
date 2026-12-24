# Xilek

A personal Android app for a monthly budget. It answers one question: **how much can I still spend
until the next payday?** Noting an expense must take a few seconds, on the spot or in the evening.

`mockup/` is the reference for the flow. When in doubt about a behavior, look at what it does; if the
app has to differ, say so.

`suivi.md`, if it exists, is the local progress journal, in French. Git ignores it: read it at the
start of a session, keep it up to date, never commit it.

## Vocabulary

The app speaks French; the code and the docs use the English word.

| Word | In the app | Meaning |
| --- | --- | --- |
| **Month** | Mois | the time between two paydays. It starts when the user says "Je suis payé" (I got paid), never on a fixed date |
| **Category** | Classe | a broad group: Charges, Quotidien, Loisirs, Imprévus, Économies. Six at most |
| **Line** (or tag) | Ligne | an item in a category: Loyer, Courses, Restos… |
| **Movement** | Mouvement | an expense, money received, or a withdrawal from savings |
| **Envelope** | Enveloppe | an optional amount reserved for a category or a line. Purchases lower it |
| **Habit** | Habitude | a line that comes back every month, offered on payday |

## Rules

### The month
- "Je suis payé" asks for the amount, the payday, the estimated next payday, the name of the month and
  the habits to keep. The date can be in the past: the user catches up afterwards.
- From the 15th, the name offered is that of the next month: that is when the money will be used.
- The next payday is an estimate, offered on the 27th of the month that bears this name. If it
  changes, nothing breaks: the month lasts until the next "Je suis payé".
- Checked habits are counted right away, on the payday.
- Each month starts from zero. **Only savings add up.** A closed month is kept.
- On payday, **everything left goes to savings**, envelopes and free money alike. The screen shows the
  details before confirming. A month in the red pays nothing in and takes nothing out.
- Envelopes are offered again on payday, checked. Unchecked, an envelope skips a month.

### What is left
- `total = pay + money received + withdrawals from savings`
- `reserved = the sum, for each category, of the larger of: max(0, envelope − spent)`, or the sum of
  what is left in the envelopes of its lines. A line draws from its category: the same money is not
  reserved twice.
- `left = total − expenses − reserved`. Setting money aside counts as an expense of the month.
- Nobody withdraws more than they have set aside: the app refuses and says how much there is.
- What is left can be negative: the app then shows "de trop" (over) and the whole grid turns red.

### Adding
- The order is: amount, category, then line, note and date. **The line and the note are optional.** The
  date is today's, and can be changed.
- A line can be created without leaving the add sheet. The last line used moves to the front.
- The "+" follows the place: from a category, only its lines; from a line, neither the category nor
  the line is asked again.
- "Argent reçu" (money received) is entered from the same button and raises the month's total.

### Editing
- Everything can be edited: a movement, a line (name, amount, habit), an envelope.
- A line with a single expense changes its amount directly. With several, each one opens on its own.
- Deleting a line keeps its expenses in the category, without a name: erasing a name does not give
  money back.
- No confirmation before deleting: the app offers to undo.

### The data
- Everything stays on the phone. No account, no network, no analytics.
- Amounts are **whole cents** (`Long`), never decimal numbers.
- The user can export their data to a file and load it back.

## Starting categories and lines

| Category | Lines |
| --- | --- |
| Charges (fixed costs) | Loyer, Forfait mobile, Navigo |
| Quotidien (daily life) | Courses, Pharmacie, Maison |
| Loisirs (leisure) | Restos, Sorties, Shopping, Voyages, Abonnements |
| Imprévus (unexpected) | Santé, Réparation, Cadeau, Administratif |
| Économies (savings) | Épargne, and one line per project |

## Screens

1. **The month**: what is left in large dots, the grid, the dial of days before payday, savings, the
   categories, the latest movements.
2. **Add**: a sheet in three steps.
3. **A category**: its total, its envelope, its lines.
4. **Savings**: the running total, set aside, withdraw.
5. **I got paid**: reached from the dial and the settings.
6. **Settings**: theme, backup.
7. **Widget**: what is left, and a "+" that opens the add sheet.

Ruled out: "X € per day".

## Design

The interface comes from the **Diode** library (`Petouha/diode`, cloned next to this one in
`../diode`), inspired by Nothing OS. Its doctrine is in `../diode/docs/design-system.md` and has the
final say. In short:

- Geist everywhere; dots for what is left to spend and for small labels.
- The grid has 100 dots: what is left is lit, each expense switches some off.
- The floating "+" is red. Other buttons are black or white.
- Categories have dot pictograms.
- The logo is a wallet in dots. Its content follows the grid: white for what is left, gray for what is
  reserved, red for the latest expense, unlit for what is gone.
- A missing component is added to Diode, not here.

## Technical

- Kotlin and Jetpack Compose, Android 12 (API 31) at least, like Diode.
- **Nothing is compiled on the owner's computer**: GitHub Actions runs the tests and builds the APK.
- The APK is signed with a stable key, so that an update keeps the data. It lives in the GitHub secret
  `KEYSTORE`, **never in the repository**, which is public.
- The computations of what is left and of the change of month are plain Kotlin, without Android, and
  tested.
- Any change to the storage keeps existing data.

## Conventions

- Code, comments, commits, releases and docs are in English. The app's texts are in French.
- The app says "tu" to the user, in the present tense, without jargon.
- A comment says why, not what.
