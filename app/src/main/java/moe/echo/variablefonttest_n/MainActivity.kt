package moe.echo.variablefonttest_n

import android.content.Intent
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.constraintlayout.widget.Guideline
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.DynamicColors
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private var wideLayout = false
    private var splitRatio = 0.5f
    private var dividerDragging = false
    private var dividerDownRawX = 0f

    private lateinit var mainLayout: ConstraintLayout
    private lateinit var splitGuideline: Guideline
    private lateinit var splitDivider: View

    private val dividerLongPress = Runnable {
        dividerDragging = true
        splitDivider.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DynamicColors.applyToActivityIfAvailable(this)
            // DynamicColors.isDynamicColorAvailable() 只认 Google/Samsung 等白名单厂商，
            // HarmonyOS 等 AOSP 12 衍生系统会被误判为不支持，导致全应用退回 MD3 Baseline。
            // 这些系统实际提供 system_accent1_* 资源（Switch 的 DynamicColors overlay 已验证），
            // 因此对未被 Material 自动识别的设备直接应用同一个动态色 overlay。
            if (!DynamicColors.isDynamicColorAvailable()) {
                theme.applyStyle(
                    com.google.android.material.R.style.ThemeOverlay_Material3_DynamicColors_DayNight,
                    true
                )
            }
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wideLayout = isWideScreen()
        splitRatio = PreferenceManager.getDefaultSharedPreferences(this)
            .getFloat(Constants.PREF_SPLIT_RATIO, 0.5f)
            .coerceIn(1f / 3f, 2f / 3f)
        mainLayout = findViewById(R.id.main_layout)
        splitGuideline = findViewById(R.id.split_guideline)
        splitDivider = findViewById(R.id.split_divider)
        if (wideLayout) {
            applyWideLayout()
            setupDividerDrag()
        }

        // ── 处理外部文件管理器打开字体文件 Intent ──
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data!!
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            prefs.edit()
                .putString(Constants.PREF_CUSTOM_FONT_URI, uri.toString())
                .putString(Constants.PREF_FONT_FAMILY, Constants.OPTION_CUSTOM_VALUE)
                .putBoolean(Constants.PREF_IS_EXTERNAL_FONT_OPEN, true) // 标记外部打开，保护其他参数不被重置
                .apply()
            
            // 尝试申请持久化权限（ACTION_VIEW 通常不授予，但尝试无妨，忽略异常）
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) { }
            
            // 清除 intent 数据，防止屏幕旋转等配置变更导致重复处理
            intent.data = null
            intent.action = null
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        // https://developer.android.com/about/versions/15/behavior-changes-15#custom-background-protection
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.tappableElement())

            insets.apply {
                val topInsetsBackground: View? = findViewById(R.id.top_insets_background)
                topInsetsBackground?.let {
                    it.layoutParams.height = top
                    it.requestLayout()
                }

                val bottomInsetsBackground: View? = findViewById(R.id.bottom_insets_background)
                bottomInsetsBackground?.let {
                    it.layoutParams.height = bottom
                    it.requestLayout()
                }

                val leftInsetsBackground: View? = findViewById(R.id.left_insets_background)
                leftInsetsBackground?.let {
                    val layoutParams = it.layoutParams as ViewGroup.MarginLayoutParams
                    layoutParams.width = left
                    layoutParams.topMargin = top
                    layoutParams.bottomMargin = bottom
                    it.requestLayout()
                }

                val rightInsetsBackground: View? = findViewById(R.id.right_insets_background)
                rightInsetsBackground?.let {
                    val layoutParams = it.layoutParams as ViewGroup.MarginLayoutParams
                    layoutParams.width = right
                    layoutParams.topMargin = top
                    layoutParams.bottomMargin = bottom
                    it.requestLayout()
                }
            }

            windowInsets
        }

        val appBarLayout: AppBarLayout? = findViewById(R.id.app_bar_layout)
        appBarLayout?.apply {
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, windowInsets ->
                val insets = WindowInsetsUtil.safeDrawing(windowInsets)

                v.updatePadding(top = insets.top)

                windowInsets
            }
        }

        val optionsContainer = findViewById<View>(R.id.options_fragment)
        val previewContainer = findViewById<View>(R.id.preview_container)
        ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { v, windowInsets ->
            val insets = WindowInsetsUtil.safeDrawing(windowInsets)

            v.updatePadding(left = insets.left, right = insets.right)
            // 宽屏右侧配置区与左侧 TitleBar 都从状态栏下方开始；
            // 左侧预览填满剩余高度时，底部也要避开导航栏。
            optionsContainer?.updatePadding(top = if (wideLayout) insets.top else 0)
            previewContainer?.updatePadding(bottom = if (wideLayout) insets.bottom else 0)

            windowInsets
        }

        // ── Toolbar 菜单：仅操作 toolbar.menu，不使用 onCreateOptionsMenu ──
        val toolbar: MaterialToolbar? = findViewById(R.id.toolbar)
        toolbar?.let { tb ->
            // 从 SharedPreferences 同步 checkbox 状态到 Toolbar 的菜单实例
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            val showValueLabel = prefs.getBoolean(Constants.PREF_SHOW_SLIDER_VALUE_LABEL, true)
            tb.menu.findItem(R.id.action_show_slider_value_label)?.isChecked = showValueLabel

            val showTicks = prefs.getBoolean(Constants.PREF_SHOW_SLIDER_TICKS, false)
            tb.menu.findItem(R.id.action_show_slider_ticks)?.isChecked = showTicks

            val useLegacySlider = prefs.getBoolean(Constants.PREF_USE_LEGACY_SLIDER, false)
            tb.menu.findItem(R.id.action_use_legacy_slider)?.isChecked = useLegacySlider

            val keepParams = prefs.getBoolean(Constants.PREF_KEEP_PARAMS, false)
            tb.menu.findItem(R.id.action_keep_params)?.isChecked = keepParams

            tb.setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    R.id.action_show_slider_value_label -> {
                        val newState = !menuItem.isChecked
                        menuItem.isChecked = newState
                        prefs.edit()
                            .putBoolean(Constants.PREF_SHOW_SLIDER_VALUE_LABEL, newState)
                            .apply()
                        recreate()
                        true
                    }
                    R.id.action_show_slider_ticks -> {
                        val newState = !menuItem.isChecked
                        menuItem.isChecked = newState
                        prefs.edit()
                            .putBoolean(Constants.PREF_SHOW_SLIDER_TICKS, newState)
                            .apply()
                        recreate()
                        true
                    }
                    R.id.action_use_legacy_slider -> {
                        val newState = !menuItem.isChecked
                        menuItem.isChecked = newState
                        prefs.edit()
                            .putBoolean(Constants.PREF_USE_LEGACY_SLIDER, newState)
                            .apply()
                        recreate()
                        true
                    }
                    R.id.action_keep_params -> {
                        val newState = !menuItem.isChecked
                        menuItem.isChecked = newState
                        prefs.edit()
                            .putBoolean(Constants.PREF_KEEP_PARAMS, newState)
                            .apply()
                        true
                    }
                    else -> false
                }
            }
        }
    }
    // ── 已删除 onCreateOptionsMenu ──
    // 原因：MaterialToolbar 的 app:menu 由 Toolbar 自行 inflate，
    // onCreateOptionsMenu 会创建第二个独立 Menu 实例，
    // 导致 checkbox 状态写入错误的 Menu 对象。

    private fun isWideScreen(): Boolean {
        val config = resources.configuration
        return config.screenWidthDp >= config.screenHeightDp
    }

    /**
     * 宽屏：左侧 TitleBar + 预览，右侧配置区；中间 guideline 以 splitRatio 分割。
     */
    private fun applyWideLayout() {
        splitGuideline.setGuidelinePercent(splitRatio)
        splitDivider.visibility = View.VISIBLE
        splitDivider.bringToFront()

        val previewInner = findViewById<View>(R.id.preview_inner)
        val previewInput = findViewById<View>(R.id.preview_input_layout)
        val previewEdit = findViewById<View>(R.id.preview_content)

        previewInner.layoutParams = previewInner.layoutParams.apply {
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        previewInput.layoutParams = (previewInput.layoutParams as LinearLayout.LayoutParams).apply {
            height = 0
            weight = 1f
        }
        previewEdit.layoutParams = previewEdit.layoutParams.apply {
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }

        ConstraintSet().apply {
            clone(mainLayout)
            connect(
                R.id.app_bar_layout, ConstraintSet.TOP,
                ConstraintSet.PARENT_ID, ConstraintSet.TOP
            )
            connect(
                R.id.app_bar_layout, ConstraintSet.START,
                ConstraintSet.PARENT_ID, ConstraintSet.START
            )
            connect(
                R.id.app_bar_layout, ConstraintSet.END,
                R.id.split_guideline, ConstraintSet.START
            )

            connect(
                R.id.preview_container, ConstraintSet.TOP,
                R.id.app_bar_layout, ConstraintSet.BOTTOM
            )
            connect(
                R.id.preview_container, ConstraintSet.START,
                ConstraintSet.PARENT_ID, ConstraintSet.START
            )
            connect(
                R.id.preview_container, ConstraintSet.END,
                R.id.split_guideline, ConstraintSet.START
            )
            connect(
                R.id.preview_container, ConstraintSet.BOTTOM,
                ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM
            )
            constrainHeight(R.id.preview_container, 0)

            connect(
                R.id.split_divider, ConstraintSet.TOP,
                ConstraintSet.PARENT_ID, ConstraintSet.TOP
            )
            connect(
                R.id.split_divider, ConstraintSet.BOTTOM,
                ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM
            )
            connect(
                R.id.split_divider, ConstraintSet.START,
                R.id.split_guideline, ConstraintSet.START
            )
            connect(
                R.id.split_divider, ConstraintSet.END,
                R.id.split_guideline, ConstraintSet.END
            )
            constrainWidth(R.id.split_divider, dp(24))

            connect(
                R.id.options_fragment, ConstraintSet.TOP,
                ConstraintSet.PARENT_ID, ConstraintSet.TOP
            )
            connect(
                R.id.options_fragment, ConstraintSet.BOTTOM,
                ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM
            )
            connect(
                R.id.options_fragment, ConstraintSet.START,
                R.id.split_guideline, ConstraintSet.START
            )
            connect(
                R.id.options_fragment, ConstraintSet.END,
                ConstraintSet.PARENT_ID, ConstraintSet.END
            )
            constrainHeight(R.id.options_fragment, 0)
            applyTo(mainLayout)
        }
    }

    /**
     * 宽屏分隔线：长按后进入拖动，左右移动到 1/3~2/3，松手持久化比例。
     */
    private fun setupDividerDrag() {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        splitDivider.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dividerDownRawX = event.rawX
                    dividerDragging = false
                    v.isPressed = true
                    v.postDelayed(dividerLongPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dividerDragging) {
                        updateSplitFromRawX(event.rawX)
                    } else if (abs(event.rawX - dividerDownRawX) > touchSlop) {
                        v.removeCallbacks(dividerLongPress)
                        v.isPressed = false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(dividerLongPress)
                    v.isPressed = false
                    if (dividerDragging) {
                        dividerDragging = false
                        PreferenceManager.getDefaultSharedPreferences(this).edit()
                            .putFloat(Constants.PREF_SPLIT_RATIO, splitRatio)
                            .apply()
                    }
                }
            }
            true
        }
    }

    private fun updateSplitFromRawX(rawX: Float) {
        val location = IntArray(2)
        mainLayout.getLocationOnScreen(location)
        val contentWidth = mainLayout.width - mainLayout.paddingLeft - mainLayout.paddingRight
        if (contentWidth <= 0) return
        val x = rawX - location[0] - mainLayout.paddingLeft
        splitRatio = (x / contentWidth).coerceIn(1f / 3f, 2f / 3f)
        splitGuideline.setGuidelinePercent(splitRatio)
        mainLayout.requestLayout()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
