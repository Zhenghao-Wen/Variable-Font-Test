package moe.echo.variablefonttest_n

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.google.android.material.color.MaterialColorUtilitiesHelper
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.SchemeContent

/**
 * 应用主题：日夜模式、Material 3 动态色、自定义 seed color。
 *
 * 自定义 seed 通过 Material 的 ColorResourcesOverride 生成 SchemeContent，
 * 同时覆盖 Material 的 personalized 颜色与应用的 md3_secondary 颜色资源。
 */
object AppTheme {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"

    fun applyNightMode(context: Context) {
        val mode = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(Constants.PREF_THEME_MODE, MODE_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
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

        val seed = prefs.getString(Constants.PREF_SEED_COLOR, "").orEmpty().trim()
        if (seed.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            applySeed(activity, seed)
        } else {
            // API 29 及以下没有 ResourcesLoader；预设色使用静态生成的 ThemeOverlay，
            // 任意自定义 hex 在这些版本不可用。
            ThemePresets.find(seed)?.let { preset ->
                activity.theme.applyStyle(preset.styleRes, true)
            }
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

    private fun applySeed(activity: Activity, seed: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val color = parseColor(seed) ?: return false
        val isNight = (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val scheme = SchemeContent(Hct.fromInt(color), isNight, 0.0)
        val mapping = HashMap(
            MaterialColorUtilitiesHelper.createColorResourcesIdsToColorValues(scheme)
        )
        // 让应用自己的图标/资源颜色也跟随 seed color。
        mapping[R.color.md3_secondary] = scheme.secondary
        mapping[R.color.md3_secondary_container] = scheme.secondaryContainer

        // ColorResourcesOverride 的 getInstance() 是库内部 API，使用反射兼容 API 30/31+；
        // R8 规则中保留了相关类，保证 r8 构建同样可用。
        return try {
            val clazz = Class.forName("com.google.android.material.color.ColorResourcesOverride")
            val getInstance = clazz.getDeclaredMethod("getInstance").apply { isAccessible = true }
            val resourcesOverride = getInstance.invoke(null) ?: return false
            val apply = clazz.getMethod(
                "applyIfPossible",
                Context::class.java,
                Map::class.java
            )
            apply.invoke(resourcesOverride, activity, mapping) as? Boolean == true
        } catch (_: Throwable) {
            // API 31+ 至少可以用公开的 DynamicColors content-based 接口。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                DynamicColors.applyToActivityIfAvailable(
                    activity,
                    DynamicColorsOptions.Builder()
                        .setContentBasedSource(color)
                        .build()
                )
                return true
            }
            false
        }
    }

    fun parseColor(input: String): Int? = try {
        Color.parseColor(input)
    } catch (_: Exception) {
        null
    }

    /**
     * 允许 #RGB / #RRGGBB / #AARRGGBB（# 可省略）；空字符串表示恢复默认种子色。
     * 返回 null 表示格式非法。
     */
    fun normalizeSeedColor(input: String): String? {
        var hex = input.trim().removePrefix("#")
        if (hex.isEmpty()) return ""
        if (hex.length == 3) {
            hex = hex.map { "$it$it" }.joinToString("")
        }
        if (hex.length != 6 && hex.length != 8) return null
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return "#" + hex.uppercase()
    }
}
