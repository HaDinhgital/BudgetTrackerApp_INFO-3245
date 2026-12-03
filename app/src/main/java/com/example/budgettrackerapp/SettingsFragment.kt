package com.example.budgettrackerapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.budgettrackerapp.data.AppSettings
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The Settings tab: theme (System/Light/Dark), currency, "Reset all data", and About.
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

    /** The versionName from build.gradle.kts, e.g. "1.0". */
    private fun appVersion(): String {
        val context = requireContext()
        @Suppress("DEPRECATION")  // the newer version of this call needs Android 13+
        return context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }
}
