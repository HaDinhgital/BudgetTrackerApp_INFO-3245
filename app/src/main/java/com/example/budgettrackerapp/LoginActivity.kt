package com.example.budgettrackerapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * The login screen, shown when nobody is logged in. One screen with two modes:
 * "Log in" and "Create account" (which adds a "Confirm password" box).
 * "Forgot password?" emails a reset link. "Continue without an account" opens the app as a guest.
 * Guests can also open this screen later from Settings to sign in.
 * The work is done in [LoginViewModel].
 */
class LoginActivity : AppCompatActivity() {

    private val viewModel: LoginViewModel by viewModels()

    // The "Move your existing data?" popup while it's open (so it isn't shown twice).
    private var moveDataDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        // Keep the content clear of the status bar, navigation bar and keyboard.
        val root = findViewById<View>(R.id.login_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        val email = findViewById<TextInputEditText>(R.id.et_email)
        val password = findViewById<TextInputEditText>(R.id.et_password)
        val confirm = findViewById<TextInputEditText>(R.id.et_confirm_password)

        // Main button: "Log in" or "Create account" depending on the mode.
        findViewById<Button>(R.id.btn_submit).setOnClickListener {
            val e = email.text.toString()
            val p = password.text.toString()
            if (viewModel.uiState.value.isSignUp) viewModel.signUp(e, p, confirm.text.toString())
            else viewModel.logIn(e, p)
        }
        findViewById<View>(R.id.btn_toggle_mode).setOnClickListener { viewModel.toggleMode() }
        findViewById<View>(R.id.btn_forgot).setOnClickListener {
            viewModel.resetPassword(email.text.toString())
        }
        findViewById<View>(R.id.btn_guest).setOnClickListener { viewModel.continueAsGuest() }

        // Redraw whenever the state changes.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    override fun onDestroy() {
        moveDataDialog?.dismiss()  // avoid a leaked window on rotation (it's shown again from the state)
        super.onDestroy()
    }

    private fun render(state: LoginUiState) {
        // Logged in (or guest): open the main app. CLEAR_TASK also closes any old main screen
        // (e.g. a guest who came here from Settings), so Back doesn't return to it.
        if (state.loggedIn) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
            return
        }

        // Guest data found after logging in: ask whether to move it to this account.
        if (state.askMoveData && moveDataDialog == null) {
            moveDataDialog = MaterialAlertDialogBuilder(this)
                .setTitle(R.string.move_data_title)
                .setMessage(R.string.move_data_message)
                .setCancelable(false)  // the user must choose one of the two buttons
                .setPositiveButton(R.string.move_data_yes) { _, _ -> viewModel.answerMoveData(true) }
                .setNegativeButton(R.string.move_data_no) { _, _ -> viewModel.answerMoveData(false) }
                .setOnDismissListener { moveDataDialog = null }
                .show()
        }

        findViewById<TextView>(R.id.tv_login_title).setText(
            if (state.isSignUp) R.string.create_account else R.string.welcome_back
        )
        findViewById<Button>(R.id.btn_submit).apply {
            setText(if (state.isSignUp) R.string.create_account else R.string.log_in)
            isEnabled = !state.isLoading
        }
        findViewById<Button>(R.id.btn_toggle_mode).apply {
            setText(if (state.isSignUp) R.string.have_account else R.string.no_account)
            isEnabled = !state.isLoading
        }
        // Confirm password is only for new accounts; "Forgot password?" only for logging in.
        findViewById<View>(R.id.til_confirm_password).visibility =
            if (state.isSignUp) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btn_forgot).apply {
            visibility = if (state.isSignUp) View.GONE else View.VISIBLE
            isEnabled = !state.isLoading
        }
        findViewById<View>(R.id.btn_guest).isEnabled = !state.isLoading
        findViewById<LinearProgressIndicator>(R.id.progress_login).visibility =
            if (state.isLoading) View.VISIBLE else View.INVISIBLE

        findViewById<TextView>(R.id.tv_login_error).apply {
            text = state.error
            visibility = if (state.error == null) View.GONE else View.VISIBLE
        }
        findViewById<TextView>(R.id.tv_login_info).apply {
            text = state.info
            visibility = if (state.info == null) View.GONE else View.VISIBLE
        }
    }
}
