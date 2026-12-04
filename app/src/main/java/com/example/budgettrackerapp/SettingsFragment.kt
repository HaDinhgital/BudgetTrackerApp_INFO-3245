package com.example.budgettrackerapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.budgettrackerapp.data.AppSettings
import com.example.budgettrackerapp.data.UserSession
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * The Settings tab: account (or guest), theme, currency, cloud backup, "Reset all data", and About.
 * The work is done by [SettingsViewModel]; this class only connects the buttons to it.
 */
class SettingsFragment : Fragment() {

    private val viewModel: SettingsViewModel by viewModels()

    // The confirmation popup, so we can close it if the screen goes away.
    private var openDialog: AlertDialog? = null

    // Which toggle button goes with which theme / currency.
    private val themeButtons = mapOf(
        R.id.btn_theme_system to AppSettings.THEME_SYSTEM,
        R.id.btn_theme_light to AppSettings.THEME_LIGHT,
        R.id.btn_theme_dark to AppSettings.THEME_DARK,
    )
    private val currencyButtons = mapOf(
        R.id.btn_currency_cad to "CAD",
        R.id.btn_currency_usd to "USD",
        R.id.btn_currency_eur to "EUR",
        R.id.btn_currency_gbp to "GBP",
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // ----- Account -----
        val isGuest = UserSession.isGuest
        val accountButton = view.findViewById<Button>(R.id.btn_log_out)
        if (isGuest) {
            // Guest: "Using as guest" and a button to open the login screen.
            view.findViewById<TextView>(R.id.tv_account_label).setText(R.string.using_as_guest)
            view.findViewById<TextView>(R.id.tv_account_email).setText(R.string.guest_account_help)
            accountButton.setText(R.string.sign_in_or_create)
            accountButton.setOnClickListener {
                startActivity(Intent(requireContext(), LoginActivity::class.java))
            }
        } else {
            view.findViewById<TextView>(R.id.tv_account_email).text = UserSession.email
            accountButton.setOnClickListener { confirmLogOut() }
        }

        // ----- Theme -----
        val themeGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.toggle_theme)
        // Show the saved choice first, THEN start listening (so this doesn't count as a tap).
        themeGroup.check(themeButtons.entries.first { it.value == viewModel.theme }.key)
        themeGroup.addOnButtonCheckedListener { _, buttonId, isChecked ->
            if (isChecked) viewModel.chooseTheme(themeButtons.getValue(buttonId))
        }

        // ----- Currency -----
        val currencyGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.toggle_currency)
        val savedCurrency = currencyButtons.entries.firstOrNull { it.value == viewModel.currency }
        currencyGroup.check(savedCurrency?.key ?: R.id.btn_currency_cad)
        currencyGroup.addOnButtonCheckedListener { _, buttonId, isChecked ->
            if (isChecked) {
                viewModel.chooseCurrency(currencyButtons.getValue(buttonId))
                showCurrencyExample(view)
            }
        }
        showCurrencyExample(view)

        // ----- Cloud backup (needs an account: guests see "Sign in to back up your data") -----
        view.findViewById<View>(R.id.row_cloud_buttons).visibility = if (isGuest) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.tv_cloud_guest).visibility = if (isGuest) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.btn_backup).setOnClickListener { confirmCloud(isBackup = true) }
        view.findViewById<View>(R.id.btn_restore).setOnClickListener { confirmCloud(isBackup = false) }
        // While a backup/restore runs: disable both buttons and show the moving bar.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.cloudBusy.collect { busy ->
                    view.findViewById<View>(R.id.btn_backup).isEnabled = !busy
                    view.findViewById<View>(R.id.btn_restore).isEnabled = !busy
                    view.findViewById<View>(R.id.progress_cloud).visibility =
                        if (busy) View.VISIBLE else View.GONE
                }
            }
        }

        // ----- Reset all data -----
        view.findViewById<View>(R.id.btn_reset).setOnClickListener { confirmReset() }

        // ----- About -----
        view.findViewById<TextView>(R.id.tv_version).text =
            getString(R.string.version_x, appVersion())
    }

    override fun onDestroyView() {
        openDialog?.dismiss()
        openDialog = null
        super.onDestroyView()
    }

    /** Shows how amounts will look, e.g. "Example: $1,234.50". */
    private fun showCurrencyExample(view: View) {
        view.findViewById<TextView>(R.id.tv_currency_example).text =
            getString(R.string.currency_example, formatMoney(1234.50))
    }

    /** Asks "are you sure?" before deleting everything. */
    private fun confirmReset() {
        openDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.reset_title)
            .setMessage(R.string.reset_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.reset) { _, _ ->
                // Use the application context: the toast still works if the user has left this tab.
                val appContext = requireContext().applicationContext
                viewModel.resetAllData {
                    Toast.makeText(appContext, R.string.data_reset, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    /** Asks "are you sure?" before a backup (replaces the cloud copy) or a restore (replaces this phone's data). */
    private fun confirmCloud(isBackup: Boolean) {
        // Application context: the message still shows if the user leaves this tab meanwhile.
        val appContext = requireContext().applicationContext
        val showResult: (String) -> Unit = { message ->
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
        openDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (isBackup) R.string.backup_title else R.string.restore_title)
            .setMessage(if (isBackup) R.string.backup_message else R.string.restore_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(if (isBackup) R.string.back_up else R.string.restore) { _, _ ->
                if (isBackup) viewModel.backUp(showResult) else viewModel.restore(showResult)
            }
            .show()
    }

    /** Asks "Log out?", then logs out and shows the login screen. */
    private fun confirmLogOut() {
        openDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.log_out_title)
            .setMessage(R.string.log_out_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.log_out) { _, _ ->
                UserSession.logOut()
                // Open the login screen and clear the app's screens, so Back can't return here.
                val intent = Intent(requireContext(), LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(intent)
            }
            .show()
    }

    /** The versionName from build.gradle.kts, e.g. "1.0". */
    private fun appVersion(): String {
        val context = requireContext()
        @Suppress("DEPRECATION")  // the newer version of this call needs Android 13+
        return context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }
}
