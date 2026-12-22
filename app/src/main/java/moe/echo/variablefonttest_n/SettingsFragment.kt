package moe.echo.variablefonttest_n

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class SettingsFragment : PreferenceFragmentCompat() {

    private var checkingUpdate = false

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)

        val versionPreference = findPreference<LongPressPreference>(Constants.PREF_ABOUT_VERSION)
        versionPreference?.summary = appVersionName()
        versionPreference?.onLongClick = { copyAppVersionName() }
        versionPreference?.setOnPreferenceClickListener {
            checkForUpdates()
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

    /** 点击“版本”：用 GitHub REST API 检查最新的稳定版（排除 nightly / RC 等预发布版本）。 */
    private fun checkForUpdates() {
        if (checkingUpdate) return
        val hostActivity = activity ?: return
        val currentVersion = appVersionName()?.substringBefore('-')?.trim().orEmpty()
        checkingUpdate = true
        Toast.makeText(requireContext(), R.string.check_update_checking, Toast.LENGTH_SHORT).show()

        Thread {
            var best: StableRelease? = null
            var failed = false
            try {
                for (release in fetchStableReleases()) {
                    if (best == null || compareVersions(release.version, best.version) > 0) {
                        best = release
                    }
                }
            } catch (_: Exception) {
                failed = true
            }

            val result = best
            hostActivity.runOnUiThread {
                checkingUpdate = false
                if (!isAdded) return@runOnUiThread
                when {
                    failed -> Toast.makeText(
                        requireContext(), R.string.check_update_failed, Toast.LENGTH_SHORT
                    ).show()
                    result == null || compareVersions(result.version, currentVersion) <= 0 ->
                        Toast.makeText(
                            requireContext(), R.string.check_update_latest, Toast.LENGTH_SHORT
                        ).show()
                    else -> showUpdateDialog(result)
                }
            }
        }.start()
    }

    private fun fetchStableReleases(): List<StableRelease> {
        val connection = URL(
            "https://api.github.com/repos/Zhenghao-Wen/Variable-Font-Test/releases?per_page=100"
        ).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "VariableFontTest")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub API HTTP ${connection.responseCode}")
            }

            val array = JSONArray(
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            )
            val result = mutableListOf<StableRelease>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (item.optBoolean("draft") || item.optBoolean("prerelease")) continue
                val tag = item.optString("tag_name").trim()
                val name = item.optString("name").trim()
                if ("nightly" in "$tag $name".lowercase()) continue
                val version = normalizeStableVersion(tag) ?: continue
                val htmlUrl = item.optString("html_url").trim()
                if (htmlUrl.isNotEmpty()) {
                    result.add(StableRelease(version, tag, htmlUrl))
                }
            }
            return result
        } finally {
            connection.disconnect()
        }
    }

    /** 只接受纯数字版本（如 v4.3 / 4.3.0）；带 -rc1、-beta 等后缀的预发布版本会被丢弃。 */
    private fun normalizeStableVersion(tag: String): String? {
        val match = Regex("^[vV]?(\\d+(?:\\.\\d+)*)$").matchEntire(tag) ?: return null
        return match.groupValues[1]
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun showUpdateDialog(release: StableRelease) {
        val current = appVersionName().orEmpty()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.check_update_available_title)
            .setMessage(
                getString(R.string.check_update_available_message, release.tag, current)
            )
            .setPositiveButton(R.string.check_update_view_release) { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                } catch (_: Exception) { }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private data class StableRelease(
        val version: String,
        val tag: String,
        val htmlUrl: String
    )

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
    private fun appVersionName(): String? {
        val context = context ?: return null
        return try {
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
    }

    private fun copyAppVersionName() {
        val context = context ?: return
        val versionName = appVersionName()
        if (versionName.isNullOrBlank()) return

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.pref_version), versionName))
        Toast.makeText(context, R.string.font_metadata_copied, Toast.LENGTH_SHORT).show()
    }
}
