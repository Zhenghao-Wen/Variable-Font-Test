package moe.echo.variablefonttest_n

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.google.android.material.color.DynamicColors

/**
 * 应用主题：日夜模式、Material 3 动态色、预设主题色和启动器图标 alias。
 *
 * 预设主题色全部通过静态 ThemeOverlay 应用，因此所有 API 行为一致，
 * 不依赖 ResourcesLoader，也不支持任意自定义 hex。
 */
object AppTheme {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"

    fun applyNightMode(context: Context) {
        val mode = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(Constants.PREF_THEME_MODE, MODE_SYSTEM)
        applyNightModeValue(mode.orEmpty())
    }

    fun applyNightModeValue(value: String) {
        AppCompatDelegate.setDefaultNightMode(
            when (value) {
                MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    /** 必须在 Activity.onCreate 的 super.onCreate 之前调用。 */
    fun applyToActivity(activity: Activity) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val dynamicEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            prefs.getBoolean(Constants.PREF_DYNAMIC_COLOR, true)
        if (dynamicEnabled) {
            DynamicColors.applyToActivityIfAvailable(activity)
            // 部分 AOSP 衍生系统（如 HarmonyOS）会被 Material 白名单误判，但系统实际提供动态色资源。
            if (!DynamicColors.isDynamicColorAvailable()) {
                activity.theme.applyStyle(
                    com.google.android.material.R.style.ThemeOverlay_Material3_DynamicColors_DayNight,
                    true
                )
            }
            return
        }

        val seed = prefs.getString(Constants.PREF_SEED_COLOR, "").orEmpty()
        ThemePresets.find(seed)?.let { preset ->
            activity.theme.applyStyle(preset.styleRes, true)
        }
    }

    /** 主题相关偏好快照，用于 Activity 返回前台时判断是否需要重建。 */
    fun stateSignature(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return listOf(
            prefs.getString(Constants.PREF_THEME_MODE, MODE_SYSTEM),
            prefs.getBoolean(Constants.PREF_DYNAMIC_COLOR, true),
            prefs.getString(Constants.PREF_SEED_COLOR, "")
        ).joinToString("|")
    }

    /**
     * 启动器图标通过预置 activity-alias 切换；自定义 hex 已移除，所以每个预设色都有静态图标。
     * 使用浅色/深色资源级别由图标内引用的 values / values-night 颜色决定。
     */
    fun syncLauncherIcon(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val dynamicEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            prefs.getBoolean(Constants.PREF_DYNAMIC_COLOR, true)
        val preset = if (dynamicEnabled) {
            null
        } else {
            ThemePresets.find(prefs.getString(Constants.PREF_SEED_COLOR, ""))
        }
        val night = when (prefs.getString(Constants.PREF_THEME_MODE, MODE_SYSTEM)) {
            MODE_DARK -> true
            MODE_LIGHT -> false
            else -> (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val target = if (preset == null) {
            "default"
        } else if (night) {
            preset.id + "_dark"
        } else {
            preset.id
        }

        val packageManager = context.packageManager
        val packageName = context.packageName
        val aliases = buildList {
            add("default" to "MainActivityDefault")
            ThemePresets.all.forEach { preset ->
                val cap = preset.id.replaceFirstChar { c -> c.uppercaseChar() }
                add(preset.id to "MainActivityPreset$cap")
                add(preset.id + "_dark" to "MainActivityPreset${cap}Dark")
            }
        }
        aliases.forEach { (id, aliasName) ->
            val component = ComponentName(packageName, "$packageName.$aliasName")
            val current = packageManager.getComponentEnabledSetting(component)
            val currentEnabled = current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && id == "default")
            val desiredEnabled = id == target
            if (currentEnabled != desiredEnabled) {
                packageManager.setComponentEnabledSetting(
                    component,
                    if (desiredEnabled) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
