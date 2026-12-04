# BudgetBud (Budget Tracker App) — Project Plan

School team project. The team is new to Android development: keep code simple and add
short comments explaining what each part does. Explain changes briefly after each step.

## Working rules
- All work happens on the `testing_full_app` branch (never create a new branch for it).
- Build ONE phase at a time, then stop so the team can run and test it.
- After each phase builds successfully, commit it, e.g. "Phase 1: update Home and navigation".
- At the end of each phase, give a summary with two parts: "What changed" (short bullets) and
  "Test" (a checkbox list the team can follow on the emulator / Samsung phone).
- Commit each phase locally but do NOT push; the user pushes `testing_full_app` themselves.
- Never add a Co-Authored-By line or any Claude/AI attribution to commit messages or PRs.
- End-of-project plan: squash-merge `testing_full_app` into `main` locally WITHOUT CLAUDE.md
  (`git merge --squash`, then `git rm --cached CLAUDE.md`), push main, then delete
  `testing_full_app` locally and on GitHub. Never open a GitHub pull request from
  `testing_full_app` (GitHub keeps PR commits even after the branch is deleted).
- Before writing code, read the existing files; reuse what matches, change what differs.
- Build from the command line: set `JAVA_HOME` to Android Studio's JBR
  (`C:/Program Files/Android/Android Studio/jbr`) and run `./gradlew assembleDebug`.
- After each phase, add a section to `docs/HOW_IT_WORKS.md` (commit it with the phase) that
  explains in plain language, for someone new to Android development:
  - what the phase added and which files changed;
  - the important code, with short snippets and what each part does (not every line);
  - how data flows from the screen to the ViewModel to the DAO to the database and back.

## Tools
- Android Studio, Kotlin, XML layouts with Material 3 components (NOT Jetpack Compose)
- Single activity (MainActivity) with a BottomNavigationView and one fragment per tab
- ViewModel for each screen to hold its state
- Room for the local database
- SharedPreferences for app settings (theme, currency)
- MPAndroidChart for a pie chart of spending by category
- Firebase Authentication for user accounts (added in a later phase)
- Firestore for cloud backup (stretch goal)
- Testing on a Pixel 9 emulator and a physical Samsung Galaxy phone

## Navigation
Bottom navigation with 4 tabs: Home, Budgets, Transactions, Settings.
Light and dark themes: use a Material 3 DayNight theme with colors in values/colors.xml and
values-night/colors.xml.

## Budget model
- The user sets an overall monthly budget. This is required.
- Category limits are optional. Categories are fixed: Rent, Food, Transport, Fun, Other. Users
  can't add, rename or remove categories.
- "Other" is a normal category with an optional limit. Nothing is automatically allocated to it.
  It cannot be deleted.
- Category limits that are set cannot add up to more than the overall budget. Block it with a
  message like "Only $X left to assign."
- Every expense must have a category. Income has no category.
- Budgets are stored month by month (budget history). Each month has its own overall budget and
  its own category limits. When the app opens in a month with no budget yet, the previous
  month's overall budget and category limits are copied into it. All rules above apply per month
  (a month's category limits can't add up to more than that month's overall budget).

## Home screen (top to bottom)
- Month switcher: previous/next arrows around "November 2026". Starts on the current month; can't
  go into the future. Past months are view-only and show that month's budget, spending, category
  amounts and pie chart, plus a summary line like "Spent $2,180.00 · $120.00 under budget" or
  "$40.00 over budget" (instead of "days left").
- Overall budget card: amount spent vs. overall budget, remaining amount, a progress bar, and
  days left in the month
- Income total and expense total for the month, side by side
- Pie chart (MPAndroidChart) of this month's spending by category
- Category list:
  - A category WITH a limit shows amount spent, its limit, and a bar (`LimitBar`). Status is
    shown as color AND text: under 85% "OK" (green); 85-90% "Near limit" (yellow);
    over 90% and under 100% "Very close to limit" (red); exactly 100% "Limit reached" (red, with
    "!"); over 100% "Over limit" warning (red up to the limit, light red diagonal stripes for the
    overspend). The overall budget bar at the top keeps the simpler OK / Near (85%) / Over.
  - A category WITHOUT a limit shows only the amount spent (e.g. "Food · $340"), no progress bar.
- Recent transactions (both income and expenses): name, category, date and amount. Income shown
  as + in green, expenses as -. Show a small note icon on transactions that have a note. Do not
  show the note text here.
- An "Add" floating action button

## Add flow (opened from the Add button on Home and on Transactions)
- Step 1: the user chooses Expense or Income.
- Expense form: amount (focused first with the keyboard open), category (required, shown as chips
  loaded from the database), name, date (defaults to today, opens a date picker), optional note.
- Income form: amount (focused first), name, date (defaults to today), optional note. No category.
- If the name is left blank, use the category name for expenses or "Income" for income.
- The note is a multi-line text box with a hint like "Add a note (e.g. milk, eggs, bread)".
- Save inserts the transaction into the database and the Home screen updates automatically.

## Budgets screen
Set the overall monthly budget and optionally set each category's limit. Show how much of the
overall budget is assigned to category limits vs. unassigned. Edits only change the current
month; past months keep their own budgets.
At the bottom, a red "Reset all category limits" text button (with confirmation) removes every
limit for the current month only; hidden when no limits are set.

## Transactions screen
Full list grouped by date, a month switcher at the top with that month's income and expense
totals, filters by category and type (Expense/Income), and a search bar that searches names and
notes. The category filter is multi-select (with type All or Expenses): tap several categories
to see them together; "All categories" clears the selection. Tapping a transaction opens it to view the full note, edit, or delete it.

## Settings screen
Theme (System/Light/Dark), currency, reset all data with a confirmation dialog, and an About
section with the app version and team names. Logged-in users see their email and a Log out button. Guests see "Using as
guest" and a "Sign in or create account" button instead, and the Cloud backup card shows
"Sign in to back up your data" (no backup/restore buttons).

## Data (Room)
- Category entity: id, userId (String), name, emoji, isOther (Boolean). No limit here.
- MonthlyBudget: id, userId, month (String "yyyy-MM"), overallBudget (Double). One row per user
  per month.
- CategoryBudget: id, userId, month ("yyyy-MM"), categoryId, limit (nullable Double; column
  `limit_amount`). One row per user per month per category; no row or null = no limit.
- TransactionEntity (named this to avoid clashing with Room's @Transaction annotation): id,
  userId (String), name, amount, type ("EXPENSE" or "INCOME"), categoryId (nullable Int, null for
  income), date (Long timestamp), note (nullable String).
- Guests (no account) use the userId "local"; their data stays only on the phone. Logged-in
  users use their Firebase uid. All queries filter by the current userId.
- Insert the 5 default categories for a user the first time that user opens the app.
- When the app opens in a month with no MonthlyBudget row, copy the overall budget and category
  limits from the most recent earlier month that has one.
- Format amounts as Canadian dollars, right-aligned, with tabular numbers.

## Build phases (one at a time; stop after each so the team can test)
1. Update the existing mockup to match the plan: rename the Goals tab to Settings, add
   placeholder Budgets, Transactions and Settings screens, add the pie chart to Home, and change
   the category list so only categories with a limit show a progress bar. Keep using hardcoded
   sample data.
2. Room database setup (including userId) with the default categories inserted on first launch.
3. The Add flow (Expense/Income choice and both forms) saving real transactions to the database.
4. Connect the Home screen to the database and ViewModel instead of sample data.
5. Budgets screen.
6. Transactions screen, including search, filters, and edit/delete.
7. Settings screen.
8. Firebase Authentication: sign up, log in, log out, and password reset with email and
   password. After login, use the Firebase uid as the userId for all Room data. Show the login
   screen when no user is logged in. Walk the team through connecting the Firebase project and
   adding google-services.json (they haven't done this before).
   Guest mode:
   - The login screen has a "Continue without an account" button. Guests use the userId
     "local" and their data is stored only on the phone in Room.
   - Remember the guest choice so the login screen isn't shown every time the app opens.
   - In Settings, guests see "Using as guest" and a "Sign in or create account" button instead
     of the email and Log out button. Cloud backup is hidden for guests or shows "Sign in to
     back up your data".
   - When a guest creates an account or logs in and "local" data exists, ask "Move your
     existing data to your new account?". If yes, change userId from "local" to the Firebase
     uid in every table in a single Room transaction.
9. Stretch goal: "Back up to cloud" and "Restore from cloud" buttons in Settings that copy the
   current user's Room data to and from Firestore. Use Firestore security rules so each user can
   only read and write their own data.

## Progress
- Phase 1: done (Home uses hardcoded `SampleData` in Models.kt; pie chart via MPAndroidChart
  from JitPack).
- Phase 2: done. Room code lives in the `data/` package (Category, TransactionEntity, DAOs,
  AppDatabase, BudgetRepository, UserSession). `MainActivity` calls
  `ensureDefaultCategories()` on launch. DB version 1 with destructive fallback (bump the version
  when an entity changes). Category's `limit` is stored in column `limit_amount`.
- Phase 3: done. `AddTransactionSheet` (2 steps: choose type, then form) +
  `AddTransactionViewModel` save real rows via `BudgetRepository.addTransaction()`. Category chips
  are built from the DB (`item_category_chip.xml`). Dates are stored as the picked day at the
  current local time of day.
- Phase 4: done. `HomeViewModel` combines categories, this month's transactions, the 5 most recent
  transactions and the budget (`BudgetPrefs`, SharedPreferences, stored in cents per userId) into
  one `HomeUiState`; `HomeFragment` just renders it. SampleData is gone. `DateUtils` holds shared
  date helpers. Home's RecyclerViews are non-focusable on purpose (otherwise a grey focus
  highlight + scroll jump appears after the Add sheet closes).
- Phase 5: done. `BudgetsFragment` + `BudgetsViewModel` (rules live in the ViewModel; each setter
  returns an error string or null). Edits use a popup (`dialog_amount.xml`) that stays open on
  error. `parseAmount()`/`toCents()` in Money.kt are shared; compare money in cents. Back on a
  non-Home tab returns to Home; tab-dependent UI (Add button, Back) is synced in `nav.post {}`
  because the selected tab is restored after onCreate.
- Extra (between Phase 5 and 6): 5-level category limit statuses (`limitStatus()` in Models.kt,
  compared in cents) and the custom `LimitBar` view that draws over-limit stripes.
- Phase 6: done. `TransactionsFragment` + `TransactionsViewModel` (month, search text, type and
  category filters as StateFlows; list grouped by day as `TransactionListItem` headers/rows).
  Search and filters apply within the shown month; month totals ignore filters; can't go past
  the current month. Tapping a row (Transactions or Home) opens `TransactionDetailSheet` (full
  note, Edit, Delete with confirmation). Edit reuses `AddTransactionSheet.newEdit(id)`
  (`AddTransactionViewModel.loadForEdit`, updates instead of inserting). Shared row binding is
  `TransactionRowVH.bind()`; entity -> display mapping is `TransactionEntity.toDisplay()`.
- Phase 7: done. `SettingsFragment` + `SettingsViewModel`. Theme and currency are app-wide (not
  per user) in `AppSettings` (SharedPreferences "app_settings") and applied at startup by
  `BudgetApplication` (registered in the manifest). `formatMoney()` uses the chosen currency
  (`setCurrency()` / `currencySymbol()` in Money.kt). "Reset all data" =
  `BudgetRepository.resetAllData()` (current user's transactions, categories and budget, then the
  default categories again). Team names in About are a placeholder string (`team_names`).
- Extra (after Phase 7): month-by-month budget history. `BudgetPrefs` is gone; budgets live in
  Room tables `monthly_budgets` (`MonthlyBudget`) and `category_budgets` (`CategoryBudget`) via
  `BudgetDao`; Category has no limit any more. DB is version 2 (destructive fallback wiped old
  data once). Month keys are "yyyy-MM" from `DateUtils.monthKey()`. Copy-forward is
  `BudgetRepository.ensureMonthBudget(month)`, called on launch (MainActivity), in the Home and
  Budgets ViewModels, and before every budget edit. `observeCategoryLimits(month)` pairs each
  category with that month's limit (`CategoryLimit`). Budgets edits the current month only.
  `HomeViewModel` has a `monthStart` StateFlow + `flatMapLatest` like Transactions; past months
  are view-only (no days left, summary line instead, recent list = that month's latest 5).
  Budgets also has "Reset all category limits" (`BudgetRepository.clearCategoryLimits(month)`,
  current month only).
- Extra: Transactions category filter is multi-select. `TransactionsViewModel.categoryFilter` is a
  `Set<Int>` (empty = all categories); chips are toggled in each chip's click listener and
  re-ticked with `checkChips()`.
- Phase 8: done (tested: account creation works). Firebase Auth via BoM 34.0.0 + google-services plugin 4.4.3 (versions in
  libs.versions.toml). `UserSession.userId` = Firebase uid (falls back to "local" only when
  logged out). `MainActivity.onCreate` sends logged-out users to `LoginActivity` (one screen,
  Log in / Create account modes, Forgot password) + `LoginViewModel` (Firebase callbacks ->
  `LoginUiState`, friendly error messages). Settings has an Account card (email + Log out with
  confirmation; clears the task and opens LoginActivity). `app/google-services.json` is committed
  (Firebase project `budgettracker-1a36e`, Email/Password provider enabled). Guest mode: done (code).
  `UserSession.isGuest` (SharedPreferences "session", `UserSession.init()` in BudgetApplication);
  `canUseApp` gates MainActivity; guests use userId "local". `LoginViewModel` is an
  AndroidViewModel: after login `afterLogin()` checks `BudgetRepository.hasGuestData()` and sets
  `askMoveData`; `answerMoveData()` runs `moveGuestData(uid)` (one withTransaction; merges
  same-name categories, account keeps its own months' budgets). Settings shows the guest
  variants of the Account and Cloud backup cards.
- Phase 9: code done (needs Firestore created + rules published in the console). `CloudBackup`
  (data/) stores ONE document `backups/{uid}` with lists `categories`, `transactions`,
  `monthlyBudgets`, `categoryBudgets` (+ `backedUpAt` millis); maps are built by hand (no
  reflection). Backup = `set()` (replaces the doc). Restore = `get(Source.SERVER)`, then in one
  Room transaction deletes the user's local data and re-inserts it with NEW category ids (old ->
  new id map), then `ensureDefaultCategories()` + `ensureMonthBudget()`. 20 s timeout on both.
  `kotlinx-coroutines-play-services` provides `.await()`. Settings has a Cloud backup card
  (confirm dialogs, buttons disabled + progress bar via `SettingsViewModel.cloudBusy`, result as
  a Toast). Security rules are in `firestore.rules` at the project root (owner-only access).
- Docs: `docs/HOW_IT_WORKS.md` explains Phases 1-9 (and the extras) for new Android developers.
  Add a section after every phase.
