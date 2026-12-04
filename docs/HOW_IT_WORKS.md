# How the Budget Tracker App Works

This document explains the app phase by phase, in plain language, for people who are new to
Android development. It doesn't explain every line, only the parts that matter. A new section
is added after every phase.

---

## Before you start: the big picture

### The words you will see everywhere

| Word | What it means in this app |
|---|---|
| **Activity** | A full screen window. We have only two: `MainActivity` (the app) and `LoginActivity`. |
| **Fragment** | A piece of screen that lives inside an Activity. Each bottom tab (Home, Budgets, Transactions, Settings) is one Fragment. |
| **Layout (XML)** | A file in `res/layout/` that describes what a screen looks like (buttons, text, lists). |
| **ViewModel** | A class that holds a screen's data and logic. It survives screen rotation, so nothing is lost when the phone turns. |
| **Room** | Google's library for the local database (a SQLite file on the phone). |
| **Entity** | A Kotlin class that Room turns into a database table. One object = one row. |
| **DAO** | "Data Access Object": an interface listing the database queries. Room writes the SQL code for us. |
| **Repository** | `BudgetRepository`: the one place ViewModels go to read or save data. |
| **Flow / StateFlow** | A value that changes over time and that you can "watch". Room can give us a Flow that sends new data every time a table changes. |
| **Coroutine / `suspend`** | Kotlin's way to run slow work (database, internet) without freezing the screen. A `suspend` function can only be called from a coroutine (e.g. `lifecycleScope.launch { ... }`). |

### How data flows (the same pattern on every screen)

```
 Screen (Fragment)          ViewModel                Repository            DAO          Room database
 ────────────────           ─────────                ──────────            ───          ─────────────
 user taps Save   ──────►   save(...)       ──────►  addTransaction() ──►  insert() ──► new row saved
                                                                                             │
 screen redraws   ◄──────   uiState (StateFlow) ◄──  observe...() Flow ◄── @Query Flow ◄─────┘
                                                                         (Room re-runs the query
                                                                          when the table changes)
```

1. **Going down:** the screen calls a ViewModel function. The ViewModel checks the input
   (rules live here) and calls the repository. The repository adds the current `userId` and
   calls a DAO function, which writes to the database.
2. **Coming back up:** the screen never asks "did it work, please reload". Instead the
   ViewModel watches a Flow from the DAO. When the table changes, Room re-runs the query
   automatically, the ViewModel rebuilds the screen state, and the screen redraws itself.

That is why the Home screen updates by itself after you add a transaction.

### Folder map

```
app/src/main/java/com/example/budgettrackerapp/
├── MainActivity.kt            the app's main window + bottom navigation
├── LoginActivity.kt           log in / create account screen
├── *Fragment.kt               one per tab (Home, Budgets, Transactions, Settings)
├── *ViewModel.kt              one per screen
├── AddTransactionSheet.kt     the "Add" bottom sheet (also used for Edit)
├── TransactionDetailSheet.kt  tap a transaction: see the note, edit, delete
├── Adapters.kt                RecyclerView adapters (they turn lists into rows on screen)
├── Models.kt                  small display classes + limit status rules
├── LimitBar.kt                custom progress bar with stripes
├── Money.kt / DateUtils.kt    shared helpers for money and dates
└── data/                      everything about storing data
    ├── Category, TransactionEntity, MonthlyBudget, CategoryBudget   (tables)
    ├── CategoryDao, TransactionDao, BudgetDao                       (queries)
    ├── AppDatabase.kt          the Room database
    ├── BudgetRepository.kt     the one door to the data
    ├── UserSession.kt          who is logged in (the userId)
    ├── AppSettings.kt          theme + currency (SharedPreferences)
    └── CloudBackup.kt          Firestore backup / restore
```

---

## Phase 1: Home screen and navigation (with sample data)

### What it added
- A bottom navigation bar with 4 tabs: Home, Budgets, Transactions, Settings (the old "Goals"
  tab was renamed). Budgets, Transactions and Settings were empty placeholders at first.
- A pie chart on Home (the **MPAndroidChart** library, downloaded from JitPack).
- A category list where only categories **with a limit** show a progress bar.
- All numbers were fake ("hardcoded sample data") so the design could be checked first.

**Files:** `MainActivity.kt`, `HomeFragment.kt`, placeholder fragments,
`res/layout/activity_main.xml`, `fragment_home.xml`, `res/menu/bottom_nav_menu.xml`,
`values/colors.xml` + `values-night/colors.xml` (light and dark colors), `settings.gradle.kts`
(JitPack).

### Important code

**Switching tabs** (`MainActivity.kt`). When a tab is tapped we replace the fragment shown in
the `fragment_container` box:

```kotlin
nav.setOnItemSelectedListener { item ->
    when (item.itemId) {
        R.id.nav_home -> show(HomeFragment())
        R.id.nav_budgets -> show(BudgetsFragment())
        R.id.nav_transactions -> show(TransactionsFragment())
        R.id.nav_settings -> show(SettingsFragment())
    }
    true
}

private fun show(fragment: Fragment) {
    supportFragmentManager.beginTransaction()
        .replace(R.id.fragment_container, fragment)   // swap what's in the box
        .commit()
}
```

**Light and dark mode** works without code: the theme is a Material 3 *DayNight* theme, and
Android picks colors from `values/colors.xml` (light) or `values-night/colors.xml` (dark).

### Data flow
None yet: the screen read fixed sample values. Phases 2–4 replaced them with a real database.

---

## Phase 2: Room database with default categories

### What it added
- The local database (Room), with two tables: `categories` and `transactions`.
- Every row has a `userId`, so later each account sees only its own data.
- The 5 default categories (Rent, Food, Transport, Fun, Other) are inserted the first time a
  user opens the app.

**Files (all in `data/`):** `Category.kt`, `TransactionEntity.kt`, `CategoryDao.kt`,
`TransactionDao.kt`, `AppDatabase.kt`, `BudgetRepository.kt`, `UserSession.kt`; plus
`MainActivity.kt` and the Room/KSP lines in `app/build.gradle.kts`.

### Important code

**An entity = a table.** `@Entity` tells Room to make a table; each `val` becomes a column.

```kotlin
@Entity(
    tableName = "categories",
    indices = [Index(value = ["userId", "name"], unique = true)]  // no duplicate names per user
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,  // 0 = Room picks the next id
    val userId: String,
    val name: String,
    val emoji: String,
    val isOther: Boolean = false,
)
```

`TransactionEntity` has a **foreign key** to `Category`: a transaction's `categoryId` must
point to a real category (or be `null` for income). It is called `TransactionEntity` because
Room already has something named `@Transaction`.

**A DAO = the list of queries.** You write the SQL; Room writes the Kotlin that runs it.

```kotlin
@Dao
interface CategoryDao {
    // Returns a Flow: it sends a new list every time the categories table changes.
    @Query("SELECT * FROM categories WHERE userId = :userId ORDER BY isOther, id")
    fun observeCategories(userId: String): Flow<List<Category>>

    // IGNORE = skip a row that would break the "unique name" rule instead of crashing.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<Category>)
}
```

- `fun ...: Flow<...>` = "keep me updated" (used to draw screens).
- `suspend fun` = "do it once" (used for saving, or reading one time).

**The database** (`AppDatabase.kt`) lists the tables and creates one shared copy for the whole
app. `fallbackToDestructiveMigration` means: if we change a table and bump `version`, the old
database is wiped and rebuilt (fine while developing, never for a real released app).

**The repository** always adds the current user:

```kotlin
private val userId get() = UserSession.userId

suspend fun ensureDefaultCategories() {
    val uid = userId
    if (categoryDao.countForUser(uid) > 0) return       // already has categories: do nothing
    categoryDao.insertAll(listOf(
        Category(userId = uid, name = "Rent", emoji = "🏠"),
        // ... Food, Transport, Fun ...
        Category(userId = uid, name = "Other", emoji = "📦", isOther = true),
    ))
}
```

**Running it on launch** (`MainActivity.setUpDatabase()`). Database work must not run on the
main (screen) thread, so it runs inside a coroutine:

```kotlin
lifecycleScope.launch {
    repository.ensureDefaultCategories()
}
```

### Data flow
`MainActivity` → `BudgetRepository.ensureDefaultCategories()` → `CategoryDao.countForUser()` /
`insertAll()` → `categories` table. Filter Logcat by `BudgetDB` to see the categories printed.

---

## Phase 3: The Add flow (saving real transactions)

### What it added
- The **Add** button opens a bottom sheet. Step 1: choose Expense or Income. Step 2: the form.
- Expense form: amount (keyboard opens on it), category chips loaded from the database, name,
  date (date picker), optional note. Income has no category.
- A blank name becomes the category name (expenses) or "Income".

**Files:** `AddTransactionSheet.kt`, `AddTransactionViewModel.kt`,
`res/layout/bottom_sheet_add_transaction.xml`, `item_category_chip.xml`, `Money.kt` (`parseAmount`).

### Important code

**Category chips come from the database.** The ViewModel exposes the live category list, and
the sheet creates one chip per category:

```kotlin
// AddTransactionViewModel
val categories: Flow<List<Category>> = repository.observeCategories()
```

**Checking and saving** (`AddTransactionViewModel.save`). The rules live in the ViewModel, not
in the screen. It returns a result so the screen knows what message to show:

```kotlin
suspend fun save(amountText: String, nameText: String, noteText: String): SaveResult {
    val amount = parseAmount(amountText)                       // "12,50" -> 12.5
    if (amount == null || amount <= 0.0) return SaveResult.INVALID_AMOUNT

    val isExpense = type == TransactionType.EXPENSE
    val categoryId = if (isExpense) selectedCategoryId else null
    if (isExpense && categoryId == null) return SaveResult.MISSING_CATEGORY

    // ... blank name -> category name or "Income" ...
    repository.addTransaction(TransactionEntity(/* name, amount, type, categoryId, date, note */))
    return SaveResult.SAVED
}
```

**Dates:** the date picker returns midnight in UTC. `setDateFromPicker()` keeps the chosen day
but uses the current local time, so two entries on the same day stay in the order they were
added.

### Data flow
Sheet's Save button → `AddTransactionViewModel.save()` → `BudgetRepository.addTransaction()`
(fills in `userId`) → `TransactionDao.insert()` → `transactions` table. The sheet waits for the
`suspend` function to finish, then closes.

---

## Phase 4: Home screen connected to the database

### What it added
- Home shows real numbers: this month's spending vs. budget, income and expense totals, the pie
  chart, spending per category, and the 5 most recent transactions.
- Home updates **by itself** after a transaction is added (no refresh button).

**Files:** `HomeViewModel.kt`, `HomeFragment.kt`, `DateUtils.kt`, `Adapters.kt`, `Models.kt`
(sample data removed).

### Important code

**Combining several live sources into one screen state.** `combine` waits for every Flow to
have a value, then runs the block again whenever **any** of them changes:

```kotlin
combine(
    repository.observeCategoryLimits(month),
    repository.observeTransactionsBetween(start, end),
    recentFlow,
    repository.observeMonthlyBudget(month),
) { categoryLimits, monthTransactions, recentTransactions, budget ->
    val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
    HomeUiState(
        budget = budget,
        totalSpent = expenses.sumOf { it.amount },
        // ... income, categories, recent list ...
    )
}
```

`HomeUiState` is a single object holding **everything** Home displays. The fragment just draws
it.

**`stateIn`** turns the Flow into a `StateFlow` that remembers the latest value. It keeps
running while the screen is visible (and 5 seconds after, so rotating the phone doesn't
restart the queries):

```kotlin
.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
```

**Watching it from the fragment** (`HomeFragment`):

```kotlin
viewLifecycleOwner.lifecycleScope.launch {
    viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        viewModel.uiState.collect { state -> if (state != null) render(view, state) }
    }
}
```

`repeatOnLifecycle(STARTED)` means "only listen while the screen is on display", so a hidden
screen does no work. `render()` fills the text, the bars, the pie chart and the lists.

### Data flow
`transactions` table changes → Room re-runs `observeBetween` → `combine` builds a new
`HomeUiState` → `uiState.collect` → `render()` redraws Home.

---

## Phase 5: Budgets screen

### What it added
- Set the overall monthly budget (required) and optional category limits.
- Shows how much of the budget is assigned to categories and how much is left.
- **Rule:** category limits can't add up to more than the overall budget ("Only $X left to
  assign."). The budget also can't be lowered below what is already assigned.
- Edits happen in a small popup that stays open when there's an error.

**Files:** `BudgetsFragment.kt`, `BudgetsViewModel.kt`, `res/layout/fragment_budgets.xml`,
`dialog_amount.xml`, `Money.kt` (`toCents`).

### Important code

**Rules in the ViewModel.** Each setter returns an error message, or `null` when it worked:

```kotlin
suspend fun setCategoryLimit(item: CategoryLimit, text: String): String? {
    if (text.isBlank()) { repository.setCategoryLimit(month, item.category, null); return null }
    val amount = parseAmount(text)
    if (amount == null || amount <= 0.0) return "Enter an amount greater than $0, ..."

    val max = maxLimitFor(item) ?: return "Set your monthly budget first"
    if (toCents(amount) > toCents(max)) return "Only ${formatMoney(max)} left to assign."

    repository.setCategoryLimit(month, item.category, amount)
    return null
}
```

**Why `toCents`?** Computers store decimals approximately (`0.1 + 0.2` is
`0.30000000000000004`). Comparing whole cents (`Math.round(amount * 100)`) avoids wrong
"over budget" results.

**`maxLimitFor`**: the most a category can get is the unassigned money **plus** what that
category already has (because its old limit is being replaced).

### Data flow
Popup's Save → `BudgetsViewModel.setCategoryLimit()` (rules) → repository → `BudgetDao` →
table changes → the Budgets **and** Home Flows both re-run, so both screens update.

*(In Phase 5 the budget was stored in SharedPreferences. It moved into Room later; see
"Extra: budget history" below.)*

---

## Extra: detailed limit statuses and the striped bar

### What it added
- Each category with a limit shows a status as **color and text**: OK (under 85%), Near limit
  (85–90%), Very close to limit (over 90%), Limit reached (exactly 100%, with "!"), Over limit.
- Over the limit, the bar is red up to the limit and light red diagonal stripes for the
  overspend.

**Files:** `Models.kt` (`limitStatus`), `LimitBar.kt` (new custom view), `Adapters.kt`.

### Important code

```kotlin
fun limitStatus(spent: Double, limit: Double): LimitStatus {
    val spentCents = toCents(spent)
    val limitCents = toCents(limit)
    val ratio = spentCents.toDouble() / limitCents
    return when {                       // checked top to bottom; the first true one wins
        spentCents > limitCents -> LimitStatus.OVER
        spentCents == limitCents -> LimitStatus.REACHED
        ratio > 0.90 -> LimitStatus.VERY_CLOSE
        ratio >= 0.85 -> LimitStatus.NEAR
        else -> LimitStatus.OK
    }
}
```

`LimitBar` is a **custom View**: Android's normal progress bar can't draw stripes, so this
class overrides `onDraw()` and paints the track, the fill and the stripes itself with `Paint`
objects on a `Canvas`.

---

## Phase 6: Transactions screen

### What it added
- The full list of a month's transactions, grouped by day with date headers.
- A month switcher (can't go into the future) with that month's income and expense totals.
- Filters by type (All / Expenses / Income) and category, and a search bar (names and notes).
- Tapping a transaction (here or on Home) opens a detail sheet: full note, **Edit**, **Delete**.
  Edit reuses the Add sheet.

**Files:** `TransactionsFragment.kt`, `TransactionsViewModel.kt`, `TransactionDetailSheet.kt`,
`AddTransactionSheet.kt` / `AddTransactionViewModel.kt` (edit mode), `Adapters.kt`,
`TransactionDao.kt` (`observeById`, `update`, `delete`).

### Important code

**The user's choices are StateFlows**, so changing any of them rebuilds the list:

```kotlin
private val monthStart = MutableStateFlow(DateUtils.monthRange().first)
private val searchText = MutableStateFlow("")
private val typeFilter = MutableStateFlow<String?>(null)
```

**`flatMapLatest`: switching months.** When `monthStart` changes, stop watching the old month's
query and start watching the new one:

```kotlin
private val monthTransactions = monthStart.flatMapLatest { start ->
    val end = DateUtils.monthRange(start).second
    repository.observeTransactionsBetween(start, end).map { list -> start to list }
}
```

**Filtering and grouping by day** happens in Kotlin, inside `combine`:

```kotlin
val shown = transactions.filter { t ->
    (f.type == null || t.type == f.type) &&
    (f.categoryIds.isEmpty() || t.categoryId in f.categoryIds) &&
    (query.isEmpty() || t.name.contains(query, ignoreCase = true) ||
        t.note?.contains(query, ignoreCase = true) == true)
}
// Then: whenever the day changes, add a Header item before the rows of that day.
```

The list is a `RecyclerView` with two kinds of items (`TransactionListItem.Header` and
`.Row`), so the adapter can draw headers and rows differently.

**Edit mode** (`AddTransactionViewModel.loadForEdit(id)`): loads the transaction, fills the
form, and on Save calls `updateTransaction` instead of `addTransaction` (same `id` = same row).

### Data flow
Typing in search → `setSearchText()` → `searchText` changes → `combine` re-runs → new list →
screen redraws. Delete → `TransactionDao.delete()` → table changes → Transactions **and** Home
update automatically; the detail sheet's `observeById` Flow emits `null` and the sheet closes.

---

## Phase 7: Settings screen

### What it added
- Theme (System / Light / Dark), currency (CAD / USD / EUR / GBP), **Reset all data** (with a
  confirmation), and an About section (version and team names).

**Files:** `SettingsFragment.kt`, `SettingsViewModel.kt`, `data/AppSettings.kt`,
`BudgetApplication.kt` (new, registered in `AndroidManifest.xml`), `Money.kt`,
`res/layout/fragment_settings.xml`.

### Important code

**SharedPreferences** is a small key-value file for simple settings (not tables):

```kotlin
class AppSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    var theme: String
        get() = prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()
}
```

**Applying settings at startup.** An `Application` class runs once, before any screen:

```kotlin
class BudgetApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = AppSettings(this)
        AppSettings.applyTheme(settings.theme)   // AppCompatDelegate.setDefaultNightMode(...)
        setCurrency(settings.currency)           // the shared money formatter
    }
}
```

**One money formatter for the whole app** (`Money.kt`). Every screen calls `formatMoney()`, so
changing the currency changes every amount:

```kotlin
private val formatter = NumberFormat.getCurrencyInstance(Locale.CANADA)
fun setCurrency(code: String) { formatter.currency = Currency.getInstance(code) }
fun formatMoney(amount: Double): String = formatter.format(amount)
```

**Reset all data** uses `withTransaction`: all the delete steps happen together, or none do.
Children (transactions, limits) are deleted before the categories they point to.

### Data flow
Tap "Dark" → `SettingsViewModel.chooseTheme()` → saved in SharedPreferences → `applyTheme()`
redraws the app. Reset → `BudgetRepository.resetAllData()` → DAOs delete → every screen's Flow
re-runs and shows empty data.

---

## Extra: month-by-month budget history

### What it added
- Each month has its **own** budget and category limits, stored in Room (no more
  SharedPreferences budget, and `Category` no longer has a limit).
- When the app opens in a new month with no budget, last month's budget and limits are
  **copied** into it.
- Home got a month switcher. Past months are view-only and show a summary line
  ("Spent $X · $Y under budget").
- Budgets edits only the current month, and has a red **Reset all category limits** button.

**Files:** `data/MonthlyBudget.kt`, `data/CategoryBudget.kt`, `data/BudgetDao.kt` (new);
`Category.kt`, `AppDatabase.kt` (version 2), `BudgetRepository.kt`, `HomeViewModel.kt`,
`HomeFragment.kt`, `BudgetsViewModel.kt`, `BudgetsFragment.kt`, `DateUtils.kt` (`monthKey`).

### Important code

**Two new tables.** A month is stored as text like `"2026-12"` (`DateUtils.monthKey()`). Text
in this format sorts in date order, which makes "the latest earlier month" an easy query.

```kotlin
@Entity(tableName = "monthly_budgets",
        indices = [Index(value = ["userId", "month"], unique = true)])  // one per user per month
data class MonthlyBudget(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: String,
    val month: String,          // "yyyy-MM"
    val overallBudget: Double,
)
```

`CategoryBudget` is one category's limit for one month (`limit` is `null` = no limit). Its
column is named `limit_amount` because `LIMIT` is a reserved word in SQL.

**Copying a budget into a new month** (`BudgetRepository.ensureMonthBudget`):

```kotlin
suspend fun ensureMonthBudget(month: String) {
    db.withTransaction {
        if (budgetDao.getMonthlyBudget(uid, month) != null) return@withTransaction  // already set
        val previous = budgetDao.getLatestBudgetBefore(uid, month) ?: return@withTransaction

        budgetDao.insertMonthlyBudget(MonthlyBudget(userId = uid, month = month,
                                                    overallBudget = previous.overallBudget))
        val copiedLimits = budgetDao.getCategoryBudgets(uid, previous.month)
            .map { it.copy(id = 0, month = month) }      // id = 0 -> Room makes new rows
        budgetDao.insertCategoryBudgets(copiedLimits)
    }
}
```

It uses "the most recent earlier month", not "last month", so it still works if the app
wasn't opened for a few months.

**Pairing categories with their limits** for a month (`observeCategoryLimits`) combines the
categories Flow with that month's limits and returns `CategoryLimit(category, limit)` objects.

### Data flow
Home's ◀ arrow → `HomeViewModel.previousMonth()` → `monthStart` changes → `flatMapLatest`
switches every query to that month (`observeMonthlyBudget("2026-11")`, etc.) → new
`HomeUiState` with `isCurrentMonth = false` → the fragment hides "days left" and shows the
summary line.

---

## Extra: multi-select category filter

The Transactions category filter can now select several categories at once.
`TransactionsViewModel.categoryFilter` changed from one id to a **`Set<Int>`** (an empty set
means "All categories"). Each chip's click adds or removes its id:

```kotlin
chip.setOnClickListener {
    val current = viewModel.uiState.value?.categoryFilter ?: emptySet()
    val newSelection = when {
        categoryId == null -> emptySet()                 // "All categories"
        categoryId in current -> current - categoryId    // untick
        else -> current + categoryId                     // tick
    }
    viewModel.setCategoryFilter(newSelection)
}
```

The filter check became `t.categoryId in f.categoryIds`.

---

## Phase 8: Firebase Authentication (accounts)

### What it added
- A login screen: **Log in**, **Create account** (password at least 6 characters, typed twice)
  and **Forgot password?** (Firebase emails a reset link).
- If nobody is logged in, the app opens the login screen instead of the main screen.
- Each account's data is separate: the Firebase **uid** (a unique id like `a8Kd93...`) is used
  as the `userId` in every table.
- Settings shows the logged-in email and a **Log out** button.

**Files:** `LoginActivity.kt`, `LoginViewModel.kt`, `res/layout/activity_login.xml`,
`data/UserSession.kt`, `MainActivity.kt`, `SettingsFragment.kt`, `AndroidManifest.xml`
(INTERNET permission, LoginActivity), Gradle files (Firebase BoM, google-services plugin),
`app/google-services.json` (connects the app to our Firebase project).

### Important code

**Who is the user?** Everything in the app asks `UserSession.userId`:

```kotlin
object UserSession {
    val userId: String
        get() = FirebaseAuth.getInstance().currentUser?.uid ?: LOCAL_USER_ID   // "local"
    val isLoggedIn: Boolean
        get() = FirebaseAuth.getInstance().currentUser != null
    fun logOut() = FirebaseAuth.getInstance().signOut()
}
```

Firebase remembers the login on the phone, so users stay logged in after closing the app.

**The gate in `MainActivity.onCreate`:**

```kotlin
if (!UserSession.isLoggedIn) {
    startActivity(Intent(this, LoginActivity::class.java))
    finish()       // close MainActivity so Back doesn't return to it
    return
}
```

**Talking to Firebase** (`LoginViewModel`). Firebase answers later over the internet, so we
pass a *listener* that runs when the answer arrives, then update the screen state:

```kotlin
auth.signInWithEmailAndPassword(cleanEmail, password).addOnCompleteListener { task ->
    if (task.isSuccessful) _uiState.update { it.copy(isLoading = false, loggedIn = true) }
    else showError(friendlyError(task.exception))   // e.g. "Wrong email or password"
}
```

`friendlyError()` turns Firebase's technical exceptions into short messages.
`LoginActivity` watches `uiState`: it shows the error, disables buttons while loading, and
opens `MainActivity` when `loggedIn` becomes true.

### Data flow
Log in button → `LoginViewModel.logIn()` → Firebase Authentication (internet) → listener →
`uiState` (`loggedIn = true`) → `LoginActivity` opens `MainActivity` → from now on every
repository call uses the new uid, so the user sees only their own rows in Room.

*(Guest mode, "Continue without an account", was added later: see "Phase 8 (addition): Guest mode" at the end.)*

---

## Phase 9: Cloud backup and restore (Firestore)

### What it added
- In Settings, a **Cloud backup** card with **Back up to cloud** and **Restore from cloud**
  (each asks for confirmation).
- Backup uploads this account's categories, transactions, monthly budgets and category limits.
  Restore replaces this account's data on the phone with the backup.
- **Security rules** so each user can read and write only their own backup.

**Files:** `data/CloudBackup.kt` (new), `SettingsViewModel.kt`, `SettingsFragment.kt`,
`fragment_settings.xml`, `firestore.rules` (project root), DAO "get all" queries, Gradle
(`firebase-firestore`, `kotlinx-coroutines-play-services`).

**One-time setup on the Firebase website:** create the Firestore database and publish the rules
from `firestore.rules`. Without it, backup fails.

### Important code

**One document per user:** `backups/{uid}`. A Firestore document is like a JSON object; we put
four lists in it.

```kotlin
private fun backupDocument() =
    FirebaseFirestore.getInstance().collection("backups").document(UserSession.userId)
```

**Backing up** (`CloudBackup.backUp`): read Room, turn each row into a simple map, upload.

```kotlin
val document = mapOf(
    "backedUpAt" to now,
    "categories" to categories.map { mapOf("id" to it.id, "name" to it.name, ...) },
    "transactions" to transactions.map { mapOf("name" to it.name, "amount" to it.amount, ...) },
    // ... monthlyBudgets, categoryBudgets ...
)
withTimeout(TIMEOUT_MS) { backupDocument().set(document).await() }   // set() replaces the doc
```

- `.await()` (from `kotlinx-coroutines-play-services`) lets a coroutine wait for Firebase
  instead of using a listener.
- `withTimeout(20 s)`: offline, Firestore would wait forever, so we give up and show a message.

**Restoring** (`CloudBackup.restore`): download, then replace the local data in **one Room
transaction** (if anything fails, nothing changes):

```kotlin
db.withTransaction {
    // 1. delete this user's rows (children first)
    // 2. insert categories; Room gives NEW ids, so remember old id -> new id
    newCategoryId[c.long("id")] = newId.toInt()
    // 3. insert transactions and limits, translating their categoryId with that map
}
```

New ids are needed because another account on the same phone may already use the old ids.

**The security rules** (`firestore.rules`):

```
match /backups/{userId} {
  allow read, write: if request.auth != null && request.auth.uid == userId;
}
```

"You may read or write `backups/X` only if you are logged in **and** your uid is X."

**Errors become messages** (`SettingsViewModel.runCloudTask`): timeout → "Couldn't reach the
cloud...", `PERMISSION_DENIED` → rules problem, etc. A `cloudBusy` StateFlow disables the
buttons and shows a progress bar while it runs.

### Data flow
- **Backup:** button → `SettingsViewModel.backUp()` → `CloudBackup.backUp()` → DAOs read Room →
  Firestore `set()` → Toast "Backed up N transactions".
- **Restore:** button → `SettingsViewModel.restore()` → Firestore `get()` → Room transaction
  (delete + insert) → every screen's Flow re-runs, so Home, Budgets and Transactions show the
  restored data immediately.

---

## Phase 8 (addition): Guest mode

### What it added
- The login screen has a **Continue without an account** button. Guests use the userId
  `"local"`, so their data is stored only on this phone, in Room.
- The guest choice is remembered: the app opens straight to Home next time.
- In Settings, guests see **Using as guest** and a **Sign in or create account** button instead
  of the email and Log out. The Cloud backup card says **Sign in to back up your data** (no
  buttons), because the backup is saved under an account.
- When a guest logs in or creates an account and has guest data (transactions or a budget), the
  app asks **"Move your existing data to your new account?"**. *Move data* changes the userId
  from `"local"` to the account's uid in every table, in one Room transaction. *Not now* leaves
  the guest data where it is.

**Files:** `data/UserSession.kt`, `BudgetApplication.kt`, `MainActivity.kt`,
`LoginActivity.kt`, `LoginViewModel.kt`, `SettingsFragment.kt`, `SettingsViewModel.kt`,
`data/BudgetRepository.kt` (`hasGuestData`, `moveGuestData`), `CategoryDao.kt`,
`TransactionDao.kt`, `BudgetDao.kt` (new UPDATE queries), `activity_login.xml`,
`fragment_settings.xml`, `strings.xml`.

### Important code

**Remembering the guest choice** (`UserSession`). A small SharedPreferences file named
`"session"` stores one true/false value. `init()` is called once in `BudgetApplication`.

```kotlin
var isGuest: Boolean
    get() = !isLoggedIn && prefs.getBoolean(KEY_GUEST, false)
    set(value) = prefs.edit().putBoolean(KEY_GUEST, value).apply()

val canUseApp: Boolean get() = isLoggedIn || isGuest     // MainActivity checks this

fun logOut() {
    FirebaseAuth.getInstance().signOut()
    isGuest = false                                      // next launch shows the login screen
}
```

`userId` didn't change: it is the Firebase uid, or `"local"` when nobody is logged in. That is
exactly what a guest is, so every screen already works for guests.

**After a successful login** (`LoginViewModel.afterLogin`): check for guest data first.

```kotlin
private fun afterLogin() {
    UserSession.isGuest = false
    viewModelScope.launch {
        val ask = repository.hasGuestData()      // any "local" transactions or budgets?
        _uiState.update { it.copy(isLoading = false, askMoveData = ask, loggedIn = !ask) }
    }
}
```

`LoginActivity.render()` sees `askMoveData = true` and shows the question. The answer goes to
`answerMoveData(move)`, which moves the data (or not) and then sets `loggedIn = true`. Because
the question lives in the state, it comes back after a screen rotation.

**Moving the data** (`BudgetRepository.moveGuestData`). The simple case is just SQL `UPDATE`
statements that re-label rows:

```kotlin
@Query("UPDATE transactions SET userId = :toUserId WHERE userId = :fromUserId")
suspend fun moveToUser(fromUserId: String, toUserId: String)
```

It is a bit more careful because the account might already have data on this phone (for
example, it was used here before). Two accounts can't both own a category called "Food", so
it **merges**:
1. **Categories:** if the account already has "Food", the guest's Food transactions and limits
   are pointed at the account's Food (`changeCategory`), then the guest's copy is deleted.
2. **Budgets:** for a month where both have a budget, the account keeps its own; the guest's
   other months are moved.
3. **Transactions:** all moved to the account.

All of it runs inside `db.withTransaction { ... }`. If any step fails, nothing changes, and
the user can try again.

### Data flow
- **Guest:** *Continue without an account* → `LoginViewModel.continueAsGuest()` saves
  `isGuest = true` → `MainActivity` opens → every repository call uses `"local"`.
- **Guest signs in:** Settings → *Sign in or create account* → `LoginActivity` → Firebase login
  → `hasGuestData()` (DAO `COUNT(*)` queries) → question → `moveGuestData(uid)` (DAO `UPDATE`
  queries in one transaction) → `MainActivity` opens fresh. Home's Flows now query the uid and
  show the moved data.
