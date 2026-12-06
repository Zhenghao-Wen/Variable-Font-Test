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
 * 宽屏左右分栏之间的竖直分隔线：中间一条 1dp 线，右侧带向下（向右）的渐变阴影。
 * 视图本身宽 24dp，既作为可见分隔线，也提供长按拖动的触控区域。
 */
class SplitDividerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MaterialColors.getColor(
            this@SplitDividerView,
            com.google.android.material.R.attr.colorOutlineVariant
        )
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val center = w / 2f
        // 右侧阴影：从分隔线向右快速淡出。
        shadowPaint.shader = LinearGradient(
            center,
            0f,
            w.toFloat(),
            0f,
            0x33000000.toInt(),
            0x00000000,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val center = width / 2f
        canvas.drawRect(center, 0f, width.toFloat(), height.toFloat(), shadowPaint)
        val halfLine = 0.5f * density
        canvas.drawRect(center - halfLine, 0f, center + halfLine, height.toFloat(), linePaint)
    }
}
