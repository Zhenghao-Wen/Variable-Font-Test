package moe.echo.variablefonttest_n

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class SettingsFragment : PreferenceFragmentCompat() {

    private var checkingUpdate = false

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)

        val versionPreference = findPreference<Preference>(Constants.PREF_ABOUT_VERSION)
        versionPreference?.summary = appVersionName()
        versionPreference?.setOnPreferenceClickListener {
            checkForUpdates()
            true
        }

        // 四个界面开关暂无图标，但保留同样的左侧图标占位，避免文字缩进不一致。
        listOf(
            Constants.PREF_SHOW_SLIDER_VALUE_LABEL,
            Constants.PREF_SHOW_SLIDER_VALUE_LABEL_ALWAYS,
            Constants.PREF_SHOW_SLIDER_TICKS,
            Constants.PREF_USE_LEGACY_SLIDER
        ).forEach { key ->
            findPreference<Preference>(key)?.apply {
                icon = ColorDrawable(Color.TRANSPARENT)
                isIconSpaceReserved = true
            }
        }

        findPreference<ListPreference>(Constants.PREF_APP_LANGUAGE)?.setOnPreferenceChangeListener { _, newValue ->
            applyAppLanguage(newValue.toString())
            true
        }

        findPreference<ListPreference>(Constants.PREF_THEME_MODE)?.setOnPreferenceChangeListener { _, newValue ->
            val value = newValue.toString()
            PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                .putString(Constants.PREF_THEME_MODE, value)
                .apply()
            AppTheme.applyNightModeValue(value)
            true
        }

        val dynamicColorPreference = findPreference<SwitchPreferenceCompat>(
            Constants.PREF_DYNAMIC_COLOR
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            dynamicColorPreference?.apply {
                isChecked = false
                isEnabled = false
                summary = getString(R.string.pref_dynamic_color_summary)
            }
        } else {
            dynamicColorPreference?.setOnPreferenceChangeListener { _, newValue ->
                PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                    .putBoolean(Constants.PREF_DYNAMIC_COLOR, newValue as Boolean)
                    .apply()
                requireActivity().recreate()
                true
            }
        }

        findPreference<Preference>(Constants.PREF_SEED_COLOR)?.apply {
            setOnPreferenceClickListener {
                showSeedColorDialog()
                true
            }
        }
        updateSeedColorSummary()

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

    /** 点击“版本”：优先匹配最新发布（允许 RC），否则检查是否有更新的 nightly。 */
    private fun checkForUpdates() {
        if (checkingUpdate) return
        val hostActivity = activity ?: return
        val currentHash = currentCommitHash()
        checkingUpdate = true
        Toast.makeText(requireContext(), R.string.check_update_checking, Toast.LENGTH_SHORT).show()

        Thread {
            val result = try {
                resolveUpdate(currentHash)
            } catch (_: Exception) {
                UpdateResult.Failed
            }

            hostActivity.runOnUiThread {
                checkingUpdate = false
                if (!isAdded) return@runOnUiThread
                when (result) {
                    UpdateResult.Failed -> Toast.makeText(
                        requireContext(), R.string.check_update_failed, Toast.LENGTH_SHORT
                    ).show()
                    UpdateResult.Untraceable -> Toast.makeText(
                        requireContext(), R.string.check_update_untraceable, Toast.LENGTH_SHORT
                    ).show()
                    UpdateResult.NoUpdate -> Toast.makeText(
                        requireContext(), R.string.check_update_no_update, Toast.LENGTH_SHORT
                    ).show()
                    is UpdateResult.Available -> showUpdateDialog(result.release)
                }
            }
        }.start()
    }

    private fun resolveUpdate(currentHash: String?): UpdateResult {
        if (currentHash == null) return UpdateResult.Untraceable
        val currentFull = resolveCommit(currentHash) ?: return UpdateResult.Untraceable
        val releases = fetchReleases()
        val stable = releases.firstOrNull { !it.isNightly }
        val nightly = releases.firstOrNull { it.isNightly }
        val stableSha = stable?.let { resolveCommit(it.tag) }
        val nightlySha = nightly?.let { resolveCommit(it.tag) }

        val currentInDev = compareStatus(currentFull, "dev") in setOf("ahead", "identical")

        // 当前 dev 包体对应的 commit 已被发布为稳定版（允许 RC 版本名）。
        if (stable != null && stableSha != null && currentInDev && stableSha == currentFull) {
            return UpdateResult.Available(stable)
        }
        // 否则若 nightly 指向比当前更新的 commit，则提示 nightly。
        if (nightly != null && nightlySha != null &&
            compareStatus(currentFull, nightlySha) == "ahead"
        ) {
            return UpdateResult.Available(nightly)
        }
        if (!currentInDev) return UpdateResult.Untraceable
        return UpdateResult.NoUpdate
    }

    private fun fetchReleases(): List<GitHubRelease> {
        val body = apiGet("releases?per_page=100") ?: throw IllegalStateException("No release response")
        val array = JSONArray(body)
        val result = mutableListOf<GitHubRelease>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optBoolean("draft")) continue
            val tag = item.optString("tag_name").trim()
            val name = item.optString("name").trim()
            val isNightly = tag.equals("nightly", ignoreCase = true)
            if (!isNightly && item.optBoolean("prerelease")) continue
            val htmlUrl = item.optString("html_url").trim()
            if (tag.isEmpty() || htmlUrl.isEmpty()) continue
            result.add(
                GitHubRelease(
                    name = name,
                    tag = tag,
                    htmlUrl = htmlUrl,
                    publishedAt = item.optString("published_at").trim(),
                    isNightly = isNightly
                )
            )
        }
        return result
    }

    private fun resolveCommit(ref: String): String? {
        val body = apiGet("commits/$ref", allowNotFound = true) ?: return null
        return JSONObject(body).optString("sha").takeIf { it.isNotBlank() }
    }

    private fun compareStatus(base: String, head: String): String? {
        val body = apiGet("compare/$base...$head", allowNotFound = true) ?: return null
        return JSONObject(body).optString("status").takeIf { it.isNotBlank() }
    }

    private fun apiGet(path: String, allowNotFound: Boolean = false): String? {
        val connection = URL(
            "https://api.github.com/repos/Zhenghao-Wen/Variable-Font-Test/$path"
        ).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "VariableFontTest")
            val code = connection.responseCode
            if (code == 404 && allowNotFound) return null
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub API HTTP $code")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun currentCommitHash(): String? {
        val hash = appVersionName()?.substringAfterLast('-', "") ?: return null
        return if (Regex("^[0-9a-fA-F]{7,40}$").matches(hash)) hash.lowercase() else null
    }

    private fun formatPublishedAt(value: String): String {
        if (value.isBlank()) return "—"
        return try {
            val normalized = value.substringBefore('.').trimEnd('Z')
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(normalized) ?: return value
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            value
        }
    }

    override fun onResume() {
        super.onResume()
        updateSeedColorSummary()
    }

    private fun showSeedColorDialog() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_text_md3, null)
        val inputLayout = dialogView.findViewById<TextInputLayout>(R.id.md3_edit_text_layout)
        val editText = dialogView.findViewById<EditText>(R.id.md3_edit_text)
        inputLayout.hint = getString(R.string.pref_seed_color_hint)
        editText.setText(prefs.getString(Constants.PREF_SEED_COLOR, "").orEmpty())
        editText.setSelection(editText.text?.length ?: 0)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.pref_seed_color)
            .setView(dialogView)
            .setPositiveButton(R.string.pref_apply, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val normalized = AppTheme.normalizeSeedColor(editText.text?.toString().orEmpty())
            if (normalized == null) {
                inputLayout.error = getString(R.string.pref_seed_color_invalid)
                return@setOnClickListener
            }
            inputLayout.error = null
            prefs.edit().putString(Constants.PREF_SEED_COLOR, normalized).apply()
            dialog.dismiss()
            updateSeedColorSummary()
            requireActivity().recreate()
        }
    }

    private fun updateSeedColorSummary() {
        val preference = findPreference<Preference>(Constants.PREF_SEED_COLOR) ?: return
        val seed = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getString(Constants.PREF_SEED_COLOR, "").orEmpty()
        val value = if (seed.isBlank()) getString(R.string.pref_seed_color_unset) else seed
        preference.summary = "$value · ${getString(R.string.pref_seed_color_summary)}"
    }

    private fun showUpdateDialog(release: GitHubRelease) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(release.name.ifBlank { release.tag })
            .setMessage(
                getString(
                    R.string.check_update_published_at,
                    formatPublishedAt(release.publishedAt)
                )
            )
            .setPositiveButton(R.string.check_update_confirm, null)
            .setNeutralButton(R.string.check_update_view) { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                } catch (_: Exception) { }
            }
            .show()
    }

    private data class GitHubRelease(
        val name: String,
        val tag: String,
        val htmlUrl: String,
        val publishedAt: String,
        val isNightly: Boolean
    )

    private sealed class UpdateResult {
        object Failed : UpdateResult()
        object Untraceable : UpdateResult()
        object NoUpdate : UpdateResult()
        data class Available(val release: GitHubRelease) : UpdateResult()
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

}
