package com.example.budgettrackerapp.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth

/**
 * Who is using the app right now. Every database query uses [userId].
 *  - Logged in: the Firebase user's uid (a unique id like "a8Kd93..."), so each account has its
 *    own categories, transactions and budgets on this phone.
 *  - Guest ("Continue without an account"): the userId "local". Guest data is only on this phone.
 */
object UserSession {
    /** The userId used by guests. */
    const val LOCAL_USER_ID = "local"

    private const val KEY_GUEST = "guest"

    // Remembers the guest choice, so the login screen isn't shown every time the app opens.
    private lateinit var prefs: SharedPreferences

    /** Called once when the app starts (in BudgetApplication). */
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)
    }

    /** The logged-in user's uid, or "local" for a guest. */
    val userId: String
        get() = FirebaseAuth.getInstance().currentUser?.uid ?: LOCAL_USER_ID

    /** The logged-in user's email, or null if nobody is logged in. */
    val email: String?
        get() = FirebaseAuth.getInstance().currentUser?.email

    val isLoggedIn: Boolean
        get() = FirebaseAuth.getInstance().currentUser != null

    /** True if the user chose "Continue without an account" (and hasn't logged in since). */
    var isGuest: Boolean
        get() = !isLoggedIn && prefs.getBoolean(KEY_GUEST, false)
        set(value) = prefs.edit().putBoolean(KEY_GUEST, value).apply()

    /** Logged in, or using the app as a guest: either way the main app can open. */
    val canUseApp: Boolean get() = isLoggedIn || isGuest

    /** Logs out and forgets the guest choice, so the login screen shows next. */
    fun logOut() {
        FirebaseAuth.getInstance().signOut()
        isGuest = false
    }
}
