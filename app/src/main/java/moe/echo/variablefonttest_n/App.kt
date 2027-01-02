package moe.echo.variablefonttest_n

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppTheme.applyNightMode(this)
        AppTheme.syncLauncherIcon(this)
        val language = PreferenceManager.getDefaultSharedPreferences(this)
            .getString(Constants.PREF_APP_LANGUAGE, "system")
        if (!language.isNullOrEmpty() && language != "system") {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language)
            )
        }
    }
}
