package moe.echo.variablefonttest_n

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder

/**
 * AndroidX Preference 只提供点击监听，没有长按监听接口。
 * 这个子类在绑定 itemView 时挂上长按回调，供“版本”条目在长按时复制版本号。
 */
class LongPressPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : Preference(context, attrs, defStyleAttr) {

    var onLongClick: (() -> Unit)? = null

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.setOnLongClickListener {
            val handler = onLongClick ?: return@setOnLongClickListener false
            handler()
            true
        }
    }
}
