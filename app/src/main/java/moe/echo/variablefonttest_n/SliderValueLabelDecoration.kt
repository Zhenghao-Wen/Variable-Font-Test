package moe.echo.variablefonttest_n

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import kotlin.math.roundToInt

/**
 * 在 RecyclerView 内部以叠加方式绘制“始终显示”的滑块数值浮标。
 *
 * 不使用 Material Slider 自带的 LABEL_VISIBLE：
 * - LABEL_VISIBLE 会把浮标高度计入 Slider 测量，撑高每个可变轴 / 特性滑块行；
 * - Material 把浮标挂在 Activity 内容视图的 overlay 上，层级高于所有子 View，
 *   滚动时会越过列表边界盖住预览输入框。
 *
 * 这里改为在 ItemDecoration.onDrawOver 中用与 Material Tooltip 相同的配色/等宽数字绘制：
 * - 不参与测量，行高与普通 FLOATING 模式一致；
 * - 绘制范围被 RecyclerView 画布裁剪，只在其列表区域内生效；
 * - 预览输入框容器在布局中保持更高层级。
 */
class SliderValueLabelDecoration(context: Context) : RecyclerView.ItemDecoration() {

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleRect = RectF()

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!prefs.getBoolean(Constants.PREF_SHOW_SLIDER_VALUE_LABEL, true)) return
        if (!prefs.getBoolean(Constants.PREF_SHOW_SLIDER_VALUE_LABEL_ALWAYS, false)) return

        val density = parent.resources.displayMetrics.density
        val labelGap = 4f * density
        val metrics = parent.resources.displayMetrics
        textPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, metrics)
        val padH = 8f * density
        val padV = 4f * density
        val corner = 4f * density
        val bgColor = MaterialColors.getColor(
            parent.context,
            com.google.android.material.R.attr.colorSurfaceInverse,
            0xFF322F35.toInt()
        )
        val fgColor = MaterialColors.getColor(
            parent.context,
            com.google.android.material.R.attr.colorOnSurfaceInverse,
            0xFFF5EFF7.toInt()
        )
        textPaint.color = fgColor
        bubblePaint.color = bgColor
        val fm = textPaint.fontMetrics
        val bubbleHeight = (fm.descent - fm.ascent) + padV * 2

        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child.bottom <= 0 || child.top >= parent.height) continue
            val pref = child.getTag(R.id.slider_preference_tag) as? SliderPreference ?: continue
            val slider = pref.sliderView() ?: continue
            if (!slider.isEnabled || slider.visibility != View.VISIBLE) continue
            val text = pref.currentValueLabelText()
            if (text.isEmpty()) continue

            // Slider 在 RecyclerView 坐标系中的矩形
            val rect = Rect(0, 0, slider.width, slider.height)
            parent.offsetDescendantRectToMyCoords(slider, rect)

            val range = slider.valueTo - slider.valueFrom
            val normalized = if (range > 0f) {
                ((slider.value - slider.valueFrom) / range).coerceIn(0f, 1f)
            } else {
                0f
            }
            val trackPad = slider.trackSidePadding
            val trackWidth = (slider.width - trackPad * 2).coerceAtLeast(0).toFloat()
            val thumbX = if (slider.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                rect.left + slider.width - trackPad - normalized * trackWidth
            } else {
                rect.left + trackPad + normalized * trackWidth
            }

            // 与 Material FLOATING 浮标相同：位于拇指上方，但不占据布局高度
            val trackCenterY = rect.top + slider.height / 2f
            val bottom = trackCenterY - slider.thumbHeight / 2f - labelGap
            val width = textPaint.measureText(text) + padH * 2
            val maxLeft = (parent.width - width).coerceAtLeast(0f).toInt()
            val left = (thumbX - width / 2f).roundToInt().coerceIn(0, maxLeft)
            val top = bottom - bubbleHeight
            val leftF = left.toFloat()
            bubbleRect.set(leftF, top, leftF + width, bottom)
            c.drawRoundRect(bubbleRect, corner, corner, bubblePaint)
            val baseline = top + padV - fm.ascent
            c.drawText(text, bubbleRect.centerX(), baseline, textPaint)
        }
    }
}
