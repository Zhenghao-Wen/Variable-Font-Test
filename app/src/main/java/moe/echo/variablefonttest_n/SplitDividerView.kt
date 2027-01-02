package moe.echo.variablefonttest_n

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors

/**
 * 宽屏左右分栏之间的竖直分隔线：中间一条 2dp 线，无阴影。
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
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val center = width / 2f
        val halfLine = density
        canvas.drawRect(center - halfLine, 0f, center + halfLine, height.toFloat(), linePaint)
    }
}
