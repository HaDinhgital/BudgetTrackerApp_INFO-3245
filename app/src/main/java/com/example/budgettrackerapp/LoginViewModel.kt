package com.example.budgettrackerapp

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.UserSession
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the login screen shows. */
data class LoginUiState(
    val isSignUp: Boolean = false,   // false = "Log in" mode, true = "Create account" mode
    val isLoading: Boolean = false,  // true while waiting for Firebase (buttons disabled)
    val error: String? = null,       // red message, e.g. "Wrong email or password"
    val info: String? = null,        // neutral message, e.g. "Reset link sent"
    val askMoveData: Boolean = false,// true = ask "Move your existing data to your new account?"
    val loggedIn: Boolean = false,   // true = go to the main app
)

/**
 * Logs in, creates accounts, and sends password reset emails with Firebase Authentication.
 * Firebase works over the internet, so each call finishes later: we pass it a "listener"
 * (addOnCompleteListener) that runs when the answer comes back, and then update the state.
 */
class LoginViewModel(app: Application) : AndroidViewModel(app) {

    private val auth = FirebaseAuth.getInstance()
    private val repository = BudgetRepository(app)

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState

    /** Switches between "Log in" and "Create account". */
    fun toggleMode() = _uiState.update { it.copy(isSignUp = !it.isSignUp, error = null, info = null) }

    fun logIn(email: String, password: String) {
        val cleanEmail = email.trim()
        val problem = checkEmail(cleanEmail) ?: if (password.isEmpty()) "Enter your password" else null
        if (problem != null) return showError(problem)

        startLoading()
        auth.signInWithEmailAndPassword(cleanEmail, password).addOnCompleteListener { task ->
            if (task.isSuccessful) afterLogin()
            else showError(friendlyError(task.exception))
        }
    }

    fun signUp(email: String, password: String, confirm: String) {
        val cleanEmail = email.trim()
        val problem = checkEmail(cleanEmail) ?: when {
            password.length < 6 -> "Password must be at least 6 characters"
            password != confirm -> "Passwords don't match"
            else -> null
        }
        if (problem != null) return showError(problem)

        startLoading()
        // Creating an account also logs the new user in.
        auth.createUserWithEmailAndPassword(cleanEmail, password).addOnCompleteListener { task ->
            if (task.isSuccessful) afterLogin()
            else showError(friendlyError(task.exception))
        }
    }

    /** Emails the user a link to choose a new password. */
    fun resetPassword(email: String) {
        val cleanEmail = email.trim()
        checkEmail(cleanEmail)?.let { return showError("$it, then tap \"Forgot password?\" again") }

        startLoading()
        auth.sendPasswordResetEmail(cleanEmail).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                _uiState.update {
                    // Firebase doesn't tell us if the account exists (for privacy), so we don't either.
                    it.copy(isLoading = false, info = "If an account exists for $cleanEmail, " +
                        "we sent it a link to reset the password. Check your inbox (and spam).")
                }
            } else {
                showError(friendlyError(task.exception))
            }
        }
    }

    /** "Continue without an account": remember the choice and open the app as a guest. */
    fun continueAsGuest() {
        UserSession.isGuest = true
        _uiState.update { it.copy(loggedIn = true) }
    }

    /**
     * Runs after a successful log in / sign up. If guest data exists on this phone, ask whether
     * to move it to the account; otherwise go straight to the app.
     */
    private fun afterLogin() {
        UserSession.isGuest = false
        viewModelScope.launch {
            val ask = repository.hasGuestData()
            _uiState.update { it.copy(isLoading = false, askMoveData = ask, loggedIn = !ask) }
        }
    }

    /** The answer to "Move your existing data?". Yes = move it in one database transaction. */
    fun answerMoveData(move: Boolean) {
        if (!move) return _uiState.update { it.copy(askMoveData = false, loggedIn = true) }

        _uiState.update { it.copy(askMoveData = false, isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                repository.moveGuestData(UserSession.userId)  // the account's uid
                _uiState.update { it.copy(isLoading = false, loggedIn = true) }
            } catch (e: Exception) {
                // Nothing was changed (it's one transaction), so the user can simply try again.
                _uiState.update {
                    it.copy(isLoading = false, askMoveData = true, error = "Couldn't move your data: ${e.message}")
                }
            }
        }
    }

    // ----- Helpers -----

    private fun startLoading() = _uiState.update { it.copy(isLoading = true, error = null, info = null) }

    private fun showError(message: String) =
        _uiState.update { it.copy(isLoading = false, error = message, info = null) }

    /** Returns a message if the email is missing or doesn't look like an email, otherwise null. */
    private fun checkEmail(email: String): String? = when {
        email.isEmpty() -> "Enter your email"
        !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Enter a valid email"
        else -> null
    }

    /** Turns a Firebase error into a short message the user understands. */
    private fun friendlyError(e: Exception?): String = when (e) {
        is FirebaseAuthWeakPasswordException -> "Password must be at least 6 characters"
        is FirebaseAuthUserCollisionException -> "An account with this email already exists. Log in instead."
        is FirebaseAuthInvalidUserException -> "No account found with this email"
        is FirebaseAuthInvalidCredentialsException -> "Wrong email or password"
        is FirebaseNetworkException -> "No internet connection. Check your connection and try again."
        is FirebaseTooManyRequestsException -> "Too many attempts. Wait a moment and try again."
        else -> e?.localizedMessage ?: "Something went wrong. Try again."
    }
}
