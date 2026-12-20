package moe.echo.variablefonttest_n

import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.Window
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class WindowInsetsUtil {
    companion object {
        fun safeDrawing(windowInsets: WindowInsetsCompat): Insets {
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val displayCutout = windowInsets.displayCutout
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())

            val maxOfSystemBarsAndIME = Insets.max(systemBars, ime)

            return if (displayCutout == null) {
                maxOfSystemBarsAndIME
            } else {
                val displayCutoutInsets = Insets.of(
                    displayCutout.safeInsetLeft, displayCutout.safeInsetTop,
                    displayCutout.safeInsetRight, displayCutout.safeInsetBottom)

                Insets.max(maxOfSystemBarsAndIME, displayCutoutInsets)
            }
        }

        fun safeGestures(windowInsets: WindowInsetsCompat): Insets {
            val systemGestures = windowInsets.getInsets(WindowInsetsCompat.Type.systemGestures())
            val waterfall = windowInsets.displayCutout?.waterfallInsets
            val tappableElement = windowInsets.getInsets(WindowInsetsCompat.Type.tappableElement())

            val maxOfSystemGesturesAndTappableElement = Insets.max(systemGestures, tappableElement)

            return if (waterfall == null) {
                maxOfSystemGesturesAndTappableElement
            } else {
                Insets.max(maxOfSystemGesturesAndTappableElement, waterfall)
            }
        }

        fun safeContent(windowInsets: WindowInsetsCompat) =
            Insets.max(safeDrawing(windowInsets), safeGestures(windowInsets))

        /** 让状态栏/导航栏透明，并按当前明暗主题设置图标颜色，避免主题色块硬切。 */
        @Suppress("DEPRECATION")
        fun applySystemBarAppearance(window: Window, decorView: View, light: Boolean) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            WindowInsetsControllerCompat(window, decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
}
