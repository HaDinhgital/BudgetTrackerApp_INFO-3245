package com.example.budgettrackerapp.data

import com.google.firebase.auth.FirebaseAuth

/**
 * Who is using the app right now. Every database query uses [userId].
 * Since Phase 8 this is the logged-in Firebase user's uid (a unique id like "a8Kd93...").
 * Each account therefore has its own categories, transactions and budgets on this phone.
 */
object UserSession {
    /** Only used if nobody is logged in (which shouldn't happen: MainActivity requires a login). */
    const val LOCAL_USER_ID = "local"

    /** The logged-in user's uid. */
    val userId: String
        get() = FirebaseAuth.getInstance().currentUser?.uid ?: LOCAL_USER_ID

    /** The logged-in user's email, or null if nobody is logged in. */
    val email: String?
        get() = FirebaseAuth.getInstance().currentUser?.email

    val isLoggedIn: Boolean
        get() = FirebaseAuth.getInstance().currentUser != null

    fun logOut() = FirebaseAuth.getInstance().signOut()
}
