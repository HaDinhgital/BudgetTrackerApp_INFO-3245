package com.example.budgettrackerapp

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.UserSession
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.launch

/**
 * The app's only activity. It hosts one fragment per bottom-nav tab
 * (Home, Budgets, Transactions, Settings) and the "Add" button.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the status bar the same way on every Android version
        // (Android 15+, like the Pixel 9, always does this).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Not logged in and didn't choose guest mode? Show the login screen instead, and close this one.
        if (!UserSession.canUseApp) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_main)

        // Push the screen content down below the status bar so it isn't hidden behind it.
        // (The bottom nav already adds its own space for the system navigation bar.)
        val container = findViewById<View>(R.id.fragment_container)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            container.setPadding(0, bars.top, 0, 0)
            insets
        }

        setUpDatabase()

        val nav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        val fab = findViewById<ExtendedFloatingActionButton>(R.id.fab_add)

        // First launch: start on Home. (After rotation, Android restores the current tab itself.)
        if (savedInstanceState == null) show(HomeFragment())

        // Back button: on another tab, go back to Home first. On Home, Back closes the app as usual.
        val backToHome = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                nav.selectedItemId = R.id.nav_home
            }
        }
        onBackPressedDispatcher.addCallback(this, backToHome)
        nav.setOnItemReselectedListener { }  // tapping the current tab again does nothing

        // Swap the fragment when a tab is tapped, and update the Add button and Back behaviour.
        nav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> show(HomeFragment())
                R.id.nav_budgets -> show(BudgetsFragment())
                R.id.nav_transactions -> show(TransactionsFragment())
                R.id.nav_settings -> show(SettingsFragment())
            }
            updateFab(fab, item.itemId)
            backToHome.isEnabled = item.itemId != R.id.nav_home
            true
        }

        // Match the Add button and Back behaviour to the current tab. This runs in post { } because
        // after a rotation Android restores the selected tab only AFTER onCreate finishes.
        nav.post {
            updateFab(fab, nav.selectedItemId)
            backToHome.isEnabled = nav.selectedItemId != R.id.nav_home
        }

        // The Add button opens the add-transaction bottom sheet.
        fab.setOnClickListener {
            AddTransactionSheet().show(supportFragmentManager, "add_transaction")
        }
    }

    /**
     * Makes sure the current user has the default categories (only inserts them the first time)
     * and that this month has a budget (copied from last month if needed).
     * Database work must run off the main thread, so it runs in a coroutine (lifecycleScope.launch);
     * Room automatically moves the actual query to a background thread.
     */
    private fun setUpDatabase() {
        val repository = BudgetRepository(this)
        lifecycleScope.launch {
            repository.ensureDefaultCategories()
            // New month with no budget yet? Copy last month's budget and category limits into it.
            repository.ensureMonthBudget(DateUtils.monthKey())
            // Handy check while developing: filter Logcat by "BudgetDB" to see the categories.
            val names = repository.getCategories().joinToString { "${it.emoji} ${it.name}" }
            Log.d("BudgetDB", "Categories: $names")
        }
    }

    /** The Add button only appears on the Home and Transactions tabs. */
    private fun updateFab(fab: ExtendedFloatingActionButton, tabId: Int) {
        if (tabId == R.id.nav_home || tabId == R.id.nav_transactions) fab.show() else fab.hide()
    }

    /** Replaces whatever screen is showing with [fragment]. */
    private fun show(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}
