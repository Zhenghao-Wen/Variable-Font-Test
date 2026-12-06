package moe.echo.variablefonttest_n

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors

/**
 * 长屏预览区与配置区之间的水平分隔线：顶部一条 1dp 线，下方带渐变阴影。
 * 视图高度 12dp，提供长按拖动的触控区域。
 */
class HorizontalResizeDividerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MaterialColors.getColor(
            this@HorizontalResizeDividerView,
            com.google.android.material.R.attr.colorOutlineVariant
        )
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        shadowPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            0x33000000.toInt(),
            0x00000000,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadowPaint)
        val line = density
        canvas.drawRect(0f, 0f, width.toFloat(), line, linePaint)
    }
}
