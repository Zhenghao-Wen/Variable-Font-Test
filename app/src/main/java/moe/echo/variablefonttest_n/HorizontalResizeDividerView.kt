package moe.echo.variablefonttest_n

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors

/**
 * 长屏预览区与配置区之间的水平分隔线：顶部一条 2dp 线，无阴影。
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
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val line = 2f * density
        canvas.drawRect(0f, 0f, width.toFloat(), line, linePaint)
    }
}
