package moe.echo.variablefonttest_n

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)

        findPreference<Preference>(Constants.PREF_ABOUT_VERSION)?.setOnPreferenceClickListener {
            copyAppVersionName()
            true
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
