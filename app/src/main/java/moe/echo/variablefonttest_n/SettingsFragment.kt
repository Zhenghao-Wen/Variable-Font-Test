package moe.echo.variablefonttest_n

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)

        findPreference<Preference>(Constants.PREF_ABOUT_VERSION)?.setOnPreferenceClickListener {
            copyAppVersionName()
            true
        }

        findPreference<ListPreference>(Constants.PREF_APP_LANGUAGE)?.setOnPreferenceChangeListener { _, newValue ->
            applyAppLanguage(newValue.toString())
            true
        }

        val showValueLabel = findPreference<SwitchPreferenceCompat>(
            Constants.PREF_SHOW_SLIDER_VALUE_LABEL
        )
        val alwaysShowValueLabel = findPreference<SwitchPreferenceCompat>(
            Constants.PREF_SHOW_SLIDER_VALUE_LABEL_ALWAYS
        )
        fun syncAlwaysLabelVisibility() {
            alwaysShowValueLabel?.isVisible = showValueLabel?.isChecked == true
        }
        showValueLabel?.setOnPreferenceChangeListener { _, newValue ->
            alwaysShowValueLabel?.isVisible = newValue as? Boolean == true
            true
        }
        syncAlwaysLabelVisibility()
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference is ListPreference) {
            showLanguageDialog(preference)
        } else {
            super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun showLanguageDialog(preference: ListPreference) {
        val entries = preference.entries ?: return
        val entryValues = preference.entryValues ?: return
        val currentIndex = entryValues.indexOf(preference.value).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(preference.title)
            .setSingleChoiceItems(entries, currentIndex) { dialog, which ->
                val newValue = entryValues[which].toString()
                if (preference.callChangeListener(newValue)) {
                    preference.value = newValue
                }
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun applyAppLanguage(value: String) {
        PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
            .putString(Constants.PREF_APP_LANGUAGE, value)
            .apply()
        val locales = if (value.isEmpty() || value == "system") {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(value)
        }
        AppCompatDelegate.setApplicationLocales(locales)
        // AppCompat 在 API < 33 依赖当前 Activity delegate 重新应用配置；
        // 主动 recreate 一次，保证切换后界面立即刷新。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            requireActivity().recreate()
        }
    }

    @Suppress("DEPRECATION")
    private fun copyAppVersionName() {
        val context = requireContext()
        val versionName = try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        } catch (_: Exception) {
            null
        }
        if (versionName.isNullOrBlank()) return

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.pref_version), versionName))
        Toast.makeText(context, R.string.font_metadata_copied, Toast.LENGTH_SHORT).show()
    }
}
