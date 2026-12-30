# Xilek

A personal Android app for a monthly budget. It answers one question: **how much can I still spend
until the next payday?** Noting an expense must take a few seconds, on the spot or in the evening.

`mockup/` is the reference for the flow. When in doubt about a behavior, look at what it does; if the
app has to differ, say so.

`suivi.md`, if it exists, is the local progress journal, in French. Git ignores it: read it at the
start of a session, keep it up to date, never commit it.

## Vocabulary

| Word | In French | Meaning |
| --- | --- | --- |
| **Month** | Mois | the time between two paydays. It starts when the user says "I got paid", never on a fixed date |
| **Category** | Classe | a broad group: Bills, Daily, Leisure, Unexpected, Savings. Six at most |
| **Line** (or tag) | Ligne | an item in a category: Rent, Groceries, Restaurants… |
| **Movement** | Mouvement | an expense, money received, a withdrawal from savings, or a deposit into them |
| **Envelope** | Enveloppe | an optional amount reserved for a category or a line. Purchases lower it |
| **Habit** | Habitude | a line that comes back every month, offered on payday |

## Rules

### The month
- "I got paid" asks for the amount, the payday, the estimated next payday, the name of the month and
  the habits to keep. The date can be in the past: the user catches up afterwards. What was noted since
  that date moves to the new month, and a habit already noted there is not counted twice.
- From the 15th, the name offered is that of the next month: that is when the money will be used.
- The next payday is an estimate, offered on the 27th of the month that bears this name. If it
  changes, nothing breaks: the month lasts until the next "I got paid".
- Checked habits are counted right away, on the payday.
- Each month starts from zero. **Only savings add up.** A closed month is kept, and can be read but not
  edited: savings depend on it. Only an empty one can go, see below.
- On payday, **everything left goes to savings**, envelopes and free money alike. The screen shows the
  details before confirming. A month in the red pays nothing in and takes nothing out.
- A month started too early can be reopened from the settings, as long as nothing was noted or changed since.
- The month in progress can be cleared from the settings: what was noted goes, the habits counted on payday
  stay, and so do lines and envelopes.
- Two paydays less than two weeks apart: the app says so before starting the month, and does not forbid it.
- A closed month where nothing was noted can be deleted, with what it had sent to savings.
- Envelopes are offered again on payday, checked. Unchecked, an envelope skips a month.

### What is left
- `total = pay + money received + withdrawals from savings`
- `reserved = the sum, for each category, of the larger of: max(0, envelope − spent)`, or the sum of
  what is left in the envelopes of its lines. A line draws from its category: the same money is not
  reserved twice.
- `left = total − expenses − reserved`. Setting money aside counts as an expense of the month.
- Money the user already had can go straight to savings ("On top"): savings rise, the month does not change.
- Nobody withdraws more than they have set aside: the app refuses and says how much there is. Nor can an
  edit or a deletion take savings below zero.
- When more is spent than the total, the app shows "over your €2,000" and the whole grid turns red.
- When only the envelopes go over, nothing is overspent: the app shows the money still there, all in gray, and
  how much the envelopes reserve.

### Adding
- Under the amount, the three lines used most in the last 90 days: one tap fills in category and line. Habits
  and savings are left out.
- The order is: amount, category, then line, note and date. **The line and the note are optional.** The
  date is today's, and can be changed.
- A line can be created without leaving the add sheet. The last line used moves to the front.
- The "+" follows the place: from a category, only its lines; from a line, neither the category nor
  the line is asked again.
- Once added, the undo bar says what is left, and the month scrolls back up to show the dots go out.
- "Money received" is entered from the same button and raises the month's total.

### The calendar
- It goes from one payday to the eve of the next, one round per day: the more a day cost, the more it stands out. The
  steps are €20 and €60.
- Touching a day shows its total and its movements. Touching it again shows the whole month.
- The habits counted on payday are left out of the rounds, or the rent would dwarf every other day. The total of the day
  has them, and says so. Money set aside is not an expense.
- A payment still to sort counts on its day. Without its amount yet, it is left out of the total, and the day says so.

### Payments to sort
- Off until the user turns it on in the settings: Xilek then reads the notifications of Revolut, and drops those of
  every other app unread. Only payments are noted, never money received.
- A payment lowers what is left as soon as it arrives. The month shows how many are "to sort", and the user picks
  the category and the line **by hand**: a shop does not say what was bought there.
- Paid in dollars or in pounds, it counts for nothing until the user types its amount in euros: the app is offline and
  knows no exchange rate. The month says how many are in that case.
- A sentence from Revolut that speaks of money and that Xilek does not know waits there too, as it was written, and
  counts for nothing until the user says how much it was.
- After payday, what was left to sort can still be sorted: savings do not move. It can no longer be left out. What has
  no amount yet follows into the new month.
- "Do not count" removes a payment already noted, such as a subscription counted on payday.
- The shop goes in the note. A movement shows its time, when it was noted on the day itself.
- Undoing never loses a payment that arrived in between.

### Editing
- Everything can be edited: a movement and its category, a line (name, amount, habit), an envelope.
- Two merged lines add up their expenses, their habits and their envelopes.
- A line with a single expense changes its amount directly. With several, each one opens on its own.
- Deleting a line keeps its expenses in the category, without a name: erasing a name does not give
  money back.
- No confirmation before deleting: the app offers to undo.

### The data
- Everything stays on the phone. No account, no analytics.
- The app goes online for one thing: updating itself from the GitHub releases, and only when the user
  touches "Look for an update". A release needs a higher `versionName`, a tag `v` + that name, and one APK.
- The evening reminder is off until the user turns it on, and only then does Android ask for its permission. It
  comes when nothing is dated today, or only payments without their amount, without sound, and **never shows an amount**.
- Amounts are **whole cents** (`Long`), never decimal numbers.
- The user can export their data to a file and load it back.

### The language
- The app speaks English and French. The choice is at the top of the very first screen, then in the
  settings. It starts in the phone's language, or in English if it is neither.
- Changing it renames what the app named itself: categories, starting lines, months. What the user wrote
  stays as it is, and two lines never become one.
- Amounts are in euros either way: `€1,300.50` in English, `1 300,50 €` in French.
- An app used before this choice existed stays in French.

## Starting categories and lines

| Category | Lines | In French |
| --- | --- | --- |
| Bills | Rent, Phone plan, Transit pass | Charges: Loyer, Forfait mobile, Navigo |
| Daily | Groceries, Pharmacy, Home | Quotidien: Courses, Pharmacie, Maison |
| Leisure | Restaurants, Going out, Shopping, Travel, Subscriptions | Loisirs: Restos, Sorties, Shopping, Voyages, Abonnements |
| Unexpected | Health, Repairs, Gifts, Paperwork | Imprévus: Santé, Réparation, Cadeau, Administratif |
| Savings | Savings account, and one line per project | Économies: Épargne |

## Screens

1. **The month**: what is left in large dots, the grid, the dial of days before payday, savings, the
   categories, the latest movements with their day. "See all" shows the month in a calendar, lists it and searches every month.
2. **Add**: a sheet in three steps.
3. **A category**: its total, its envelope, its lines.
4. **Savings**: the running total, set aside, withdraw, and what was there before the first month.
5. **I got paid**: reached from the dial and the settings.
6. **Settings**: theme, language, reminder, backup, updates.
7. **Past months**: from the bottom bar. A column of dots per month, scrolling back in time, for the whole
   month or a single category. Below, what the selected month holds, against the usual amount.
8. **Widget**: what is left, and a "+" that opens the add sheet.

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
- **No APK and no emulator on the owner's computer**: GitHub Actions runs the tests and builds the APK.
- `scripts/preview.sh` shows the real app in a window on the computer, in seconds, with Robolectric. Look
  there before asking for a GitHub build. `app/src/simulator/` corrects what Robolectric does not do for
  an app in use: changing language, the dark theme, keeping the data. It has no widget and no file picker.
- The APK is signed with a stable key, so that an update keeps the data. It lives in the GitHub secret
  `KEYSTORE`, **never in the repository**, which is public.
- The computations of what is left and of the change of month are plain Kotlin, without Android, and
  tested.
- Any change to the storage keeps existing data.

## Conventions

- Code, comments, commits, releases, screenshots and docs are in English.
- Every text of the app exists in English (`values/`) and in French (`values-fr/`).
- In French, the app says "tu" to the user. In both, it speaks in the present tense, without jargon.
- A comment says why, not what.
