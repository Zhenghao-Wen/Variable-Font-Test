package moe.echo.variablefonttest_n

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.DynamicColors

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DynamicColors.applyToActivityIfAvailable(this)
            if (!DynamicColors.isDynamicColorAvailable()) {
                theme.applyStyle(
                    com.google.android.material.R.style.ThemeOverlay_Material3_DynamicColors_DayNight,
                    true
                )
            }
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        WindowInsetsUtil.applySystemBarAppearance(
            window,
            window.decorView,
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
                Configuration.UI_MODE_NIGHT_YES
        )

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val toolbar = findViewById<MaterialToolbar>(R.id.settings_toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        val root = findViewById<android.view.View>(R.id.settings_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, windowInsets ->
            val insets = WindowInsetsUtil.safeDrawing(windowInsets)
            v.updatePadding(left = insets.left, right = insets.right, bottom = insets.bottom)
            windowInsets
        }

        val appBar = findViewById<AppBarLayout>(R.id.settings_app_bar)
        ViewCompat.setOnApplyWindowInsetsListener(appBar) { v, windowInsets ->
            val insets = WindowInsetsUtil.safeDrawing(windowInsets)
            v.updatePadding(top = insets.top)
            windowInsets
        }
    }
}
