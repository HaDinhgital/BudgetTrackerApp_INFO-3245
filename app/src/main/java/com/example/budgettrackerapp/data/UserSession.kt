package com.example.budgettrackerapp.data

/**
 * Who is using the app right now. Every database query uses this id.
 * Until login exists (Phase 8) everyone is the placeholder user "local".
 * Phase 8 will set this to the Firebase uid after login.
 */
object UserSession {
    const val LOCAL_USER_ID = "local"

    var userId: String = LOCAL_USER_ID
}
