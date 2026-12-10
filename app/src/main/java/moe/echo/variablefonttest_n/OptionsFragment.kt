package moe.echo.variablefonttest_n

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import androidx.preference.forEach
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.io.File
import java.io.FileOutputStream
import kotlin.collections.MutableMap
import kotlin.collections.contains
import kotlin.collections.filter
import kotlin.collections.get
import kotlin.collections.joinToString
import kotlin.collections.mutableMapOf
import kotlin.collections.set
import kotlin.collections.toList
import kotlin.collections.toMap
import kotlin.collections.zip

private const val TAG = "OptionsFragment"


class OptionsFragment : PreferenceFragmentCompat() {

    private companion object {
        const val PREF_VARIATION_STATE = "pref_variation_state"
        const val PREF_FEATURE_STATE = "pref_feature_state"

        /**
         * 进程级冷启动标志。
         * - 进程首次创建时为 true（冷启动）
         * - 配置变更（小窗/分屏/旋转）时进程存活，此值保持 false
         * - 进程被杀后重新打开时，JVM 重置此值为 true
         */
        private var sIsColdStart = true
    }

    private var fontMetadataPref: Preference? = null

    /** 当前自定义字体 fvar 轴 tag → 字体自带轴名（系统字体 / 加载失败时为空）。 */
    private var fontAxisNames: Map<String, String> = emptyMap()

    /** 当前自定义字体 ssXX / cvXX 的 FeatureParams 自带名称（系统字体 / 加载失败时为空）。 */
    private var fontFeatureNames: Map<String, String> = emptyMap()

    /** 当前自定义字体支持的 fvar 轴 tag（小写；系统字体 / 解析失败时为空）。 */
    private var fontAxisTags: Set<String> = emptySet()

    /** 当前自定义字体支持的 GSUB/GPOS 特性 tag（小写；系统字体 / 解析失败时为空）。 */
    private var fontFeatureTags: Set<String> = emptySet()

    /** 当前是否正在使用自定义外部字体（系统字体为 false）。 */
    private var customFontActive: Boolean = false
    private val fontVariationSettings = mutableMapOf<String, String>()
    private val fontFeatureSettings = mutableMapOf<String, String>()

    private val getFont =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) changeFontFromUri(uri)
        }

    private fun createAddPreferenceDialog(
        context: Context,
        preferences: PreferenceCategory,
        setSetting: (tagName: String, value: String) -> Unit,
        prefillName: String? = null,
        prefillType: String? = null,
        prefillMin: Float? = null,
        prefillMax: Float? = null,
        prefillStep: Float? = null
    ): androidx.appcompat.app.AlertDialog {
        val builder = MaterialAlertDialogBuilder(context)
        val dialogLayout = View.inflate(context, R.layout.add_preference_dialog, null)

        val autoCompleteTextView = dialogLayout.findViewById<AutoCompleteTextView>(R.id.tagType)
        val typeValues = resources.getStringArray(R.array.font_feature_type_values)

        val seekBarMinLayout = dialogLayout.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tagSeekBarMinLayout)
        val seekBarMaxLayout = dialogLayout.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tagSeekBarMaxLayout)
        val seekBarStepLayout = dialogLayout.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tagSeekBarStepLayout)
        
        val seekBarMin = dialogLayout.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tagSeekBarMin)
        val seekBarMax = dialogLayout.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tagSeekBarMax)
        val seekBarStep = dialogLayout.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tagSeekBarStep)

        val adapter = ArrayAdapter.createFromResource(
            context,
            R.array.font_feature_types,
            android.R.layout.simple_dropdown_item_1line
        )

        autoCompleteTextView.setAdapter(adapter)
        if (autoCompleteTextView.text.toString().isEmpty()) {
            autoCompleteTextView.setText(adapter.getItem(0), false)
        }
        
        fun updateSeekBarFieldsVisibility(selectedPosition: Int) {
            when (typeValues[selectedPosition]) {
                Constants.ADD_FEATURE_TYPE_SEEK_BAR -> {
                    seekBarMinLayout.isVisible = true
                    seekBarMaxLayout.isVisible = true
                    seekBarStepLayout.isVisible = true
                }
                else -> {
                    seekBarMinLayout.isVisible = false
                    seekBarMaxLayout.isVisible = false
                    seekBarStepLayout.isVisible = false
                }
            }
        }
        
        autoCompleteTextView.setOnItemClickListener { _, _, position, _ ->
            updateSeekBarFieldsVisibility(position)
        }
        
        val currentPosition = adapter.getPosition(autoCompleteTextView.text.toString())
        if (currentPosition >= 0) {
            updateSeekBarFieldsVisibility(currentPosition)
        }

        // ── 步进值实时校验（Material 3 Error 状态）──
        seekBarStep.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val stepVal = s?.toString()?.toFloatOrNull() ?: 0f
                if (stepVal > 0 && stepVal < 0.001f) {
                    seekBarStepLayout.isErrorEnabled = true
                    seekBarStepLayout.error = getString(R.string.step_value_too_small)
                } else {
                    seekBarStepLayout.isErrorEnabled = false
                    seekBarStepLayout.error = null
                }
            }
        })

        // ── 预填数据（用于长按快捷创建）──
        if (prefillName != null) {
            dialogLayout.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tagName)
                .setText(prefillName)
        }
        if (prefillType != null) {
            // 核心修复：通过底层 value (如 "seekBar") 反查当前语言的显示文本 (如 "滑块" / "Slider")
            val index = typeValues.indexOf(prefillType)
            if (index >= 0) {
                val displayText = adapter.getItem(index).toString()
                autoCompleteTextView.setText(displayText, false)
                updateSeekBarFieldsVisibility(index)
            }
        }
        if (prefillMin != null) seekBarMin.setText(prefillMin.toString())
        if (prefillMax != null) seekBarMax.setText(prefillMax.toString())
        if (prefillStep != null) seekBarStep.setText(prefillStep.toString())

        builder.setView(dialogLayout)
        builder.setPositiveButton(android.R.string.ok, null)
        builder.setNegativeButton(android.R.string.cancel) { _, _ -> /* 默认 dismiss */ }

        val dialog = builder.create()

        // ── 拦截 Positive Button 点击事件 ──
        dialog.setOnShowListener {
            val positiveButton = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            positiveButton.setOnClickListener {
                val tagNameEditText = dialogLayout.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tagName)
                val tagName = tagNameEditText.text.toString()

                // ── 1. 校验步进值，非法则拦截并阻止 Dialog 关闭 ──
                val rawStepCheck = seekBarStep.text.toString()
                val stepCheck = rawStepCheck.toFloatOrNull() ?: 0F
                if (stepCheck > 0 && stepCheck < 0.001f) {
                    Toast.makeText(context, R.string.step_value_too_small, Toast.LENGTH_SHORT).show()
                    seekBarStepLayout.isErrorEnabled = true
                    seekBarStepLayout.error = getString(R.string.step_value_too_small)
                    return@setOnClickListener // 拦截，不 dismiss
                }

                // ── 2. 重新解析原始浮点值（用于 MD3 Slider，避免整数缩放）──
                val rawMinFinal = seekBarMin.text.toString()
                val rawMaxFinal = seekBarMax.text.toString()
                val rawStepFinal = seekBarStep.text.toString()
                val minSettingFinal = rawMinFinal.toFloatOrNull() ?: 0F
                val maxSettingFinal = rawMaxFinal.toFloatOrNull() ?: 0F
                val minimumFinal = minSettingFinal.coerceAtMost(maxSettingFinal)
                val maximumFinal = minSettingFinal.coerceAtLeast(maxSettingFinal)
                val stepFinal = rawStepFinal.toFloatOrNull() ?: 0F

                val selectedItemPosition = adapter.getPosition(autoCompleteTextView.text.toString())
                if (selectedItemPosition < 0 || selectedItemPosition >= typeValues.size) {
                    Toast.makeText(context, R.string.invalid_tag_type, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                // ── 3. 创建底层 Preference（Slider/Switch/EditText）──
                val preference = when (typeValues[selectedItemPosition]) {
                    Constants.ADD_FEATURE_TYPE_SWITCH ->
                        SwitchPreferenceCompat(preferenceScreen.context).apply {

                            setOnPreferenceChangeListener { _, _ ->
                                setSetting(tagName, if (!isChecked) "1" else "0")
                                true
                            }
                        }
                    Constants.ADD_FEATURE_TYPE_SEEK_BAR -> {
                        SliderPreference(preferenceScreen.context).apply {
                            valueFrom = minimumFinal
                            valueTo = maximumFinal
                            stepSize = stepFinal.coerceAtLeast(0.001f)
                            sliderValue = minimumFinal
                            showLabel = false
                            valueScale = 1f
                            valueOffset = 0f
                            val isIntegerStep = (stepFinal == stepFinal.toLong().toFloat())
                            decimalPlaces = if (isIntegerStep) 0 else 1
                            isPersistent = false
                            setOnPreferenceChangeListener { _, newValue ->
                                val value = newValue.toString().toFloatOrNull()
                                if (value != null) {
                                    setSetting(tagName, value.toString())
                                    persistSettings()
                                    true
                                } else false
                            }
                        }
                    }
                    Constants.ADD_FEATURE_TYPE_EDIT_TEXT ->
                        EditTextPreference(preferenceScreen.context).apply {
                            dialogTitle = tagName

                            setOnPreferenceChangeListener { _, newValue ->
                                try {
                                    summary = newValue.toString()
                                    setSetting(tagName, newValue.toString())
                                    return@setOnPreferenceChangeListener true
                                } catch (e: IllegalArgumentException) {
                                    Toast.makeText(
                                        context,
                                        e.message.toString(),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                false
                            }
                        }
                    else -> null
                } ?: return@setOnClickListener

                preference.apply {
                    key = tagName
                    title = tagName
                    if (typeValues[selectedItemPosition] == Constants.ADD_FEATURE_TYPE_SEEK_BAR &&
                        preferences.key == Constants.PREF_CATEGORY_VARIATIONS
                    ) {
                        summary = fontAxisNames[tagName] ?: ""
                    } else if (preferences.key == Constants.PREF_CATEGORY_FONT_FEATURES) {
                        featureDisplayName(tagName)?.let { summary = it }
                    }

                    isPersistent = false
                }

                val duplicateKeyPreference = findPreference<Preference>(tagName)
                if (duplicateKeyPreference != null) {
                    preferences.removePreference(duplicateKeyPreference)
                }

                preferences.addPreference(preference)

                // ── 5. 保存元数据 & 重排序 ──
                val isSlider = typeValues[selectedItemPosition] == Constants.ADD_FEATURE_TYPE_SEEK_BAR
                saveCustomPrefMeta(
                    context = context,
                    key = tagName,
                    type = typeValues[selectedItemPosition],
                    category = if (preferences.key == Constants.PREF_CATEGORY_VARIATIONS) "variations" else "fontFeatures",
                    min = if (isSlider) minimumFinal.toDouble() else 0.0,
                    max = if (isSlider) maximumFinal.toDouble() else 100.0,
                    step = if (isSlider) stepFinal.toDouble() else 1.0
                )

                preferences.forEach {
                    when (it.key) {
                        preference.key -> it.order = preferences.preferenceCount - 3
                        Constants.PREF_ADD_FONT_VARIATION, Constants.PREF_ADD_FONT_FEATURE ->
                            it.order = preferences.preferenceCount - 2
                        Constants.PREF_EDIT_VARIATION, Constants.PREF_EDIT_FEATURE ->
                            it.order = preferences.preferenceCount - 1
                    }
                }
                
                // ── 6. 按当前字体支持情况更新显隐，然后关闭 Dialog ──
                applyFontSupportVisibility()
                dialog.dismiss()
            }
        }

        return dialog
    }


    // ═══ MD3 EditTextPreference 对话框接管 ═══
    override fun onDisplayPreferenceDialog(preference: Preference) {
        when (preference) {
            is EditTextPreference -> showMd3EditTextDialog(preference)
            is ListPreference -> showMd3ListDialog(preference)
            else -> super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun showMd3EditTextDialog(preference: EditTextPreference) {
        val context = requireContext()
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_text_md3, null)
        val textInputLayout = dialogView.findViewById<TextInputLayout>(R.id.md3_edit_text_layout)
        val textInputEditText = dialogView.findViewById<TextInputEditText>(R.id.md3_edit_text)

        // Hint: 使用 Preference 的 title（天然 i18n）
        textInputLayout.hint = preference.title

        // 预设值回显
        val currentValue = preference.text
        if (!currentValue.isNullOrEmpty()) {
            textInputEditText.setText(currentValue)
            textInputEditText.setSelection(currentValue.length)
        }

        // 根据 Preference key 设置 InputType
        when (preference.key) {
            Constants.PREF_TTC_INDEX, Constants.PREF_TEXT_SIZE -> {
                textInputEditText.inputType = InputType.TYPE_CLASS_NUMBER
            }
            else -> {
                textInputEditText.inputType = InputType.TYPE_CLASS_TEXT
            }
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(preference.dialogTitle ?: preference.title)
            .setView(dialogView)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val newValue = textInputEditText.text?.toString() ?: ""
                if (preference.callChangeListener(newValue)) {
                    preference.text = newValue
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .apply {
                window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            }
    }

    private fun showMd3ListDialog(preference: ListPreference) {
        val entries = preference.entries ?: return
        val entryValues = preference.entryValues ?: return
        val currentIndex = entryValues.indexOf(preference.value).coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(preference.title)
            .setSingleChoiceItems(entries, currentIndex) { dialog, which ->
                val newValue = entryValues[which].toString()
                if (preference.callChangeListener(newValue)) {
                    preference.value = newValue
                }
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
    // ═══ MD3 EditTextPreference 对话框接管结束 ═══

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        // Slider 样式：默认 MD3 Expressive（Widget.Material3.Slider），
        // 可在工具栏切换为 MD3 Legacy（Widget.Material3.Slider.Legacy）。
        // 在 inflate 偏好之前应用 overlay，确保 Slider 以目标 style 创建。
        val useLegacySlider = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getBoolean(Constants.PREF_USE_LEGACY_SLIDER, false)
        requireContext().theme.applyStyle(
            if (useLegacySlider) R.style.ThemeOverlay_App_Slider_Legacy
            else R.style.ThemeOverlay_App_Slider_Expressive,
            true
        )
        setPreferencesFromResource(R.xml.options, rootKey)
    }

    override fun onPause() {
        super.onPause()
        persistSettings()
    }

    private fun persistSettings() {
        val variationJson = org.json.JSONObject()
        fontVariationSettings.forEach { (k, v) -> variationJson.put(k, v) }
        val featureJson = org.json.JSONObject()
        fontFeatureSettings.forEach { (k, v) -> featureJson.put(k, v) }
        PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
            .putString(PREF_VARIATION_STATE, variationJson.toString())
            .putString(PREF_FEATURE_STATE, featureJson.toString())
            .apply()
    }

    private fun restoreSettings() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())

        val isExternalOpen = prefs.getBoolean(Constants.PREF_IS_EXTERNAL_FONT_OPEN, false)
        if (isExternalOpen) {
            prefs.edit().remove(Constants.PREF_IS_EXTERNAL_FONT_OPEN).apply()
        }

        // 应用启动：仅在用户开启"下次启动不重置参数"时恢复
        val keepParams = prefs.getBoolean(Constants.PREF_KEEP_PARAMS, false)

        // ── 核心修复：区分冷启动与进程内重建（配置变更）──
        val isColdStart = sIsColdStart
        if (isColdStart) {
            sIsColdStart = false // 标记进程已启动，后续配置变更不再视为冷启动
        }

        // 仅在以下条件同时满足时重置：
        // 1. 冷启动（进程被杀后重新打开）
        // 2. 未开启"保持现状"
        // 3. 非外部字体打开
        // 配置变更（小窗/分屏/旋转）时 isColdStart=false，永不重置
        // 如果是外部打开字体，强制保留其他参数（即使 keepParams 为 false）
        if (isColdStart && !keepParams && !isExternalOpen) {
            // 释放可能残留的自定义字体权限
            releaseCustomFontPermission()
            prefs.edit()
                .remove(PREF_VARIATION_STATE)
                .remove(PREF_FEATURE_STATE)
                .remove(Constants.PREF_CUSTOM_PREFS_META)
                .remove(Constants.PREF_FONT_FAMILY)       // 清除字族选择
                .remove(Constants.PREF_CUSTOM_FONT_URI)   // 清除自定义字体 URI
                .remove(Constants.PREF_PREVIEW_TEXT)      // 清除预览文本
                .remove(Constants.PREF_SAVED_TEXT_SIZE)   // 清除字号记录
                .remove(Constants.PREF_SAVED_TTC_INDEX)   // 清除 TTC 索引记录
                .apply()
            return
        }

        // ── 恢复逻辑（不变）──
        prefs.getString(PREF_VARIATION_STATE, null)?.let { raw ->
            try {
                val json = org.json.JSONObject(raw)
                json.keys().forEach { key ->
                    fontVariationSettings[key] = json.getString(key)
                }
            } catch (_: Exception) { }
        }
        prefs.getString(PREF_FEATURE_STATE, null)?.let { raw ->
            try {
                val json = org.json.JSONObject(raw)
                json.keys().forEach { key ->
                    fontFeatureSettings[key] = json.getString(key)
                }
            } catch (_: Exception) { }
        }
    }

    /** 保存自定义参数元数据到 SharedPreferences */
    private fun saveCustomPrefMeta(
        context: Context, key: String, type: String, category: String,
        min: Double, max: Double, step: Double
    ) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val raw = prefs.getString(Constants.PREF_CUSTOM_PREFS_META, "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(raw)
            // 移除同 key 旧条目
            val filtered = org.json.JSONArray()
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optString("key") != key) {
                    filtered.put(arr.getJSONObject(i))
                }
            }
            // 添加新条目
            filtered.put(org.json.JSONObject().apply {
                put("key", key)
                put("type", type)
                put("category", category)
                put("min", min)
                put("max", max)
                put("step", step)
            })
            prefs.edit().putString(Constants.PREF_CUSTOM_PREFS_META, filtered.toString()).apply()
        } catch (_: Exception) { }
    }

    /**
     * 将 Preference 列表分隔线改为 MD3 ?attr/colorOutlineVariant：
     * Android 12+ 随壁纸动态取色；Android 11- 为 MD3 Baseline 紫灰调。
     * 移除库默认 DividerDecoration（中性灰）后替换为自定义装饰，避免双重分隔线。
     */
    private fun applyMd3DividerColor() {
        val recyclerView = listView
        val dividerColor = MaterialColors.getColor(
            recyclerView.context,
            com.google.android.material.R.attr.colorOutlineVariant,
            android.graphics.Color.GRAY
        )
        val heightPx = (1 * resources.displayMetrics.density).toInt()  // 1dp，与库默认一致

        // 不能按类名识别库默认 DividerDecoration：R8 会重命名该类，
        // r8 包里名字匹配失败，默认分隔线未移除，最终与自定义 MD3 分隔线叠加成两条。
        // PreferenceFragmentCompat 只挂载分隔线装饰，直接清空后再加入自己的即可。
        while (recyclerView.itemDecorationCount > 0) {
            recyclerView.removeItemDecorationAt(0)
        }
        recyclerView.addItemDecoration(Md3DividerDecoration(dividerColor, heightPx))
    }

    /**
     * 用指定颜色绘制 Preference 分隔线，沿用库判定逻辑：
     * 仅当「上一项允许下方分隔线」且「下一项允许上方分隔线」时绘制，
     * 从而保持 SliderPreference(setDividerAllowedAbove/Below=false) 周围无分隔线。
     */
    private class Md3DividerDecoration(
        private val dividerColor: Int,
        private val dividerHeightPx: Int
    ) : RecyclerView.ItemDecoration() {

        private val paint = Paint().apply {
            color = dividerColor
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val childCount = parent.childCount
            if (childCount < 2) return
            for (i in 0 until childCount - 1) {
                val child = parent.getChildAt(i)
                val nextChild = parent.getChildAt(i + 1)
                val holder = parent.getChildViewHolder(child) as? PreferenceViewHolder ?: continue
                val nextHolder = parent.getChildViewHolder(nextChild) as? PreferenceViewHolder ?: continue

                if (holder.isDividerAllowedBelow() && nextHolder.isDividerAllowedAbove()) {
                    val lp = child.layoutParams as? RecyclerView.LayoutParams ?: continue
                    val bottom = child.bottom + lp.bottomMargin
                    val top = bottom - dividerHeightPx
                    c.drawRect(
                        child.left.toFloat(), top.toFloat(),
                        child.right.toFloat(), bottom.toFloat(), paint
                    )
                }
            }
        }
    }

    /**
     * 把当前字体 fvar 表里的轴名（如 ROND → Roundness）同步到自定义可变轴条目的描述上。
     * 字体没有对应轴时清空描述；系统字体没有 fvar 轴名，因此不显示描述。
     */
    private fun updateCustomAxisDescriptions() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val raw = prefs.getString(Constants.PREF_CUSTOM_PREFS_META, "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val meta = arr.getJSONObject(i)
                if (meta.optString("category") != "variations") continue
                if (meta.optString("type") != Constants.ADD_FEATURE_TYPE_SEEK_BAR) continue
                val key = meta.optString("key")
                if (key.isEmpty()) continue
                findPreference<Preference>(key)?.summary = fontAxisNames[key] ?: ""
            }
        } catch (_: Exception) { }
    }

    /** 特性友好名：优先字体自带（ssXX/cvXX FeatureParams），否则用内置对照表。 */
    private fun featureDisplayName(key: String): String? =
        fontFeatureNames[key] ?: OtFeatureNames.friendlyName(requireContext(), key)

    /** 预览输入框现在与配置区同属 Activity，直接按 id 查找。 */
    private fun previewEditText(): EditText? = activity?.findViewById(R.id.preview_content)


    /** 字体切换后刷新自定义特性条目的描述（ssXX / cvXX 可能需要改用字体自带名称）。 */
    private fun updateCustomFeatureDescriptions() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val raw = prefs.getString(Constants.PREF_CUSTOM_PREFS_META, "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val meta = arr.getJSONObject(i)
                if (meta.optString("category") == "variations") continue
                val key = meta.optString("key")
                if (key.isEmpty()) continue
                findPreference<Preference>(key)?.summary = featureDisplayName(key) ?: ""
            }
        } catch (_: Exception) { }
    }

    /** 读取自定义参数记录：key → (category, type)。 */
    private fun customPrefMetaEntries(): Map<String, Pair<String, String>> {
        val result = mutableMapOf<String, Pair<String, String>>()
        val raw = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getString(Constants.PREF_CUSTOM_PREFS_META, "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val meta = arr.getJSONObject(i)
                val key = meta.optString("key")
                if (key.isEmpty()) continue
                result[key] = meta.optString("category") to meta.optString("type")
            }
        } catch (_: Exception) { }
        return result
    }

    /**
     * 使用自定义外部字体时，隐藏当前字体不支持的滑块/开关（仅 isVisible，不删除记录）；
     * 切换字体时重新判断；改用系统字体时恢复显示全部。
     * 文本编辑模式下整组条目本来就隐藏，这里保持隐藏。
     */
    private fun applyFontSupportVisibility() {
        val variationTextMode = findPreference<Preference>(Constants.PREF_VARIATION_EDITOR)?.isVisible == true
        val featureTextMode = findPreference<Preference>(Constants.PREF_FEATURE_EDITOR)?.isVisible == true

        fun applyVisibility(pref: Preference?, supported: Boolean, textMode: Boolean) {
            pref ?: return
            pref.isVisible = when {
                textMode -> false
                !customFontActive -> true
                else -> supported
            }
        }

        val builtinAxes = mapOf(
            Constants.PREF_VARIATION_ITALIC to Constants.VARIATION_AXIS_ITALIC,
            Constants.PREF_VARIATION_OPTICAL_SIZE to Constants.VARIATION_AXIS_OPTICAL_SIZE,
            Constants.PREF_VARIATION_SLANT to Constants.VARIATION_AXIS_SLANT,
            Constants.PREF_VARIATION_WIDTH to Constants.VARIATION_AXIS_WIDTH,
            Constants.PREF_VARIATION_WEIGHT to Constants.VARIATION_AXIS_WEIGHT
        )
        builtinAxes.forEach { (prefKey, tag) ->
            applyVisibility(
                findPreference<Preference>(prefKey),
                tag.lowercase() in fontAxisTags,
                variationTextMode
            )
        }

        val builtinFeatures = mapOf(
            Constants.PREF_FEATURE_CHWS to Constants.FEATURE_CHWS,
            Constants.PREF_FEATURE_HALT to Constants.FEATURE_HALT,
            Constants.PREF_FEATURE_FRAC to Constants.FEATURE_FRAC
        )
        builtinFeatures.forEach { (prefKey, tag) ->
            applyVisibility(
                findPreference<Preference>(prefKey),
                tag.lowercase() in fontFeatureTags,
                featureTextMode
            )
        }

        customPrefMetaEntries().forEach { (key, meta) ->
            val category = meta.first
            val type = meta.second
            if (type != Constants.ADD_FEATURE_TYPE_SEEK_BAR &&
                type != Constants.ADD_FEATURE_TYPE_SWITCH
            ) {
                return@forEach
            }
            applyVisibility(
                findPreference<Preference>(key),
                key.lowercase() in (if (category == "variations") fontAxisTags else fontFeatureTags),
                if (category == "variations") variationTextMode else featureTextMode
            )
        }
    }

    /** 从 SharedPreferences 恢复自定义参数 UI 控件 */
    private fun restoreCustomPrefs(applyVariation: (String) -> Unit) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val raw = prefs.getString(Constants.PREF_CUSTOM_PREFS_META, "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val meta = arr.getJSONObject(i)
                val key = meta.getString("key")
                val type = meta.getString("type")
                val categoryKey = meta.getString("category")
                val category: PreferenceCategory = when (categoryKey) {
                    "variations" -> findPreference(Constants.PREF_CATEGORY_VARIATIONS) ?: continue
                    else -> findPreference(Constants.PREF_CATEGORY_FONT_FEATURES) ?: continue
                }
                // 跳过已存在的（避免重复）
                if (findPreference<Preference>(key) != null) continue
                val setSetting: (String, String) -> Unit = if (categoryKey == "variations") {
                    { tagName, value ->
                        fontVariationSettings[tagName] = value
                        applyVariation(fontVariationSettings.toFeatures())
                    }
                } else {
                    { tagName, value ->
                        fontFeatureSettings[tagName] = value
                    }
                }
                when (type) {
                    Constants.ADD_FEATURE_TYPE_SWITCH -> {
                        SwitchPreferenceCompat(requireContext()).apply {
                            this.key = key
                            title = key
                            if (categoryKey != "variations") {
                                featureDisplayName(key)?.let { summary = it }
                            }
                            isPersistent = false
                            isChecked = fontFeatureSettings[key] == "1"
                            setOnPreferenceChangeListener { _, _ ->
                                setSetting(key, if (!isChecked) "1" else "0")
                                persistSettings()
                                true
                            }
                        }.also { category.addPreference(it) }
                    }
                    Constants.ADD_FEATURE_TYPE_SEEK_BAR -> {
                        val min = meta.optDouble("min", 0.0).toFloat()
                        val max = meta.optDouble("max", 100.0).toFloat()
                        val step = meta.optDouble("step", 1.0).toFloat()
                        val savedValue = (fontVariationSettings[key] ?: fontFeatureSettings[key])
                            ?.toFloatOrNull()
                        val isIntegerStep = (step == step.toLong().toFloat())
                        SliderPreference(requireContext()).apply {
                            this.key = key
                            title = key
                            valueFrom = min
                            valueTo = max
                            stepSize = step.coerceAtLeast(0.001f)
                            sliderValue = (savedValue ?: min).coerceIn(min, max)
                            showLabel = false
                            valueScale = 1f
                            valueOffset = 0f
                            decimalPlaces = if (isIntegerStep) 0 else 1
                            if (categoryKey == "variations") {
                                summary = fontAxisNames[key] ?: ""
                            } else {
                                featureDisplayName(key)?.let { summary = it }
                            }
                            isPersistent = false
                            setOnPreferenceChangeListener { _, newValue ->
                                val v = newValue.toString().toFloatOrNull()
                                if (v != null) {
                                    setSetting(key, v.toString())
                                    persistSettings()
                                    true
                                } else false
                            }
                        }.also { category.addPreference(it) }
                    }
                    Constants.ADD_FEATURE_TYPE_EDIT_TEXT -> {
                        EditTextPreference(requireContext()).apply {
                            this.key = key
                            title = key
                            dialogTitle = key
                            if (categoryKey != "variations") {
                                featureDisplayName(key)?.let { summary = it }
                            }
                            isPersistent = false
                            text = fontVariationSettings[key] ?: fontFeatureSettings[key]
                            setOnPreferenceChangeListener { _, newValue ->
                                setSetting(key, newValue.toString())
                                persistSettings()
                                true
                            }
                        }.also { category.addPreference(it) }
                    }
                }
            }
            // ── 重排序：确保自定义参数在预设滑块之后、"添加/文本模式"按钮之前 ──
            listOf(
                findPreference<PreferenceCategory>(Constants.PREF_CATEGORY_VARIATIONS),
                findPreference<PreferenceCategory>(Constants.PREF_CATEGORY_FONT_FEATURES)
            ).forEach { cat ->
                cat ?: return@forEach
                var idx = 0
                cat.forEach { pref ->
                    when (pref.key) {
                        Constants.PREF_ADD_FONT_VARIATION,
                        Constants.PREF_ADD_FONT_FEATURE ->
                            pref.order = Int.MAX_VALUE - 1
                        Constants.PREF_EDIT_VARIATION,
                        Constants.PREF_EDIT_FEATURE ->
                            pref.order = Int.MAX_VALUE
                        else ->
                            pref.order = idx++
                    }
                }
            }
        } catch (_: Exception) { }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // ── 从 SharedPreferences 恢复参数状态 ──
        restoreSettings()

        val fontFamilyOptions = resources.getStringArray(R.array.font_family_values)
        // Drop custom font option
        val fontFamilyValues = fontFamilyOptions.filter { s -> s != Constants.OPTION_CUSTOM_VALUE }
        val fontFamilyList = arrayOf(
            Typeface.DEFAULT, Typeface.DEFAULT_BOLD, Typeface.MONOSPACE,
            Typeface.SANS_SERIF, Typeface.SERIF
        )
        // Pair options and typefaces
        val valueToTypeface = fontFamilyValues.zip(fontFamilyList).toMap()

        val previewContent: EditText? = previewEditText()

        // ── 监听预览文本变化并持久化 ──
        previewContent?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val text = s?.toString()
                val editor = PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                // 若用户清空文本，则移除 Key（重启后显示默认提示文本）；否则保存
                if (text.isNullOrEmpty()) {
                    editor.remove(Constants.PREF_PREVIEW_TEXT)
                } else {
                    editor.putString(Constants.PREF_PREVIEW_TEXT, text)
                }
                editor.apply()
            }
        })

        val textSize: EditTextPreference? = findPreference(Constants.PREF_TEXT_SIZE)
        val fontFamilies: ListPreference? = findPreference(Constants.PREF_FONT_FAMILIES)
        val ttcIndex: EditTextPreference? = findPreference(Constants.PREF_TTC_INDEX)
        val customFont: Preference? = findPreference(Constants.PREF_CUSTOM_FONT)

        val variations: PreferenceCategory? = findPreference(Constants.PREF_CATEGORY_VARIATIONS)
        val ital: SliderPreference? = findPreference(Constants.PREF_VARIATION_ITALIC)
        val opsz: SliderPreference? = findPreference(Constants.PREF_VARIATION_OPTICAL_SIZE)
        val slnt: SliderPreference? = findPreference(Constants.PREF_VARIATION_SLANT)
        val wdth: SliderPreference? = findPreference(Constants.PREF_VARIATION_WIDTH)
        val wght: SliderPreference? = findPreference(Constants.PREF_VARIATION_WEIGHT)
        val variationEditor: EditTextPreference? = findPreference(Constants.PREF_VARIATION_EDITOR)
        val addVariation: Preference? = findPreference(Constants.PREF_ADD_FONT_VARIATION)
        val editVariation: Preference? = findPreference(Constants.PREF_EDIT_VARIATION)

        val fontFeatures: PreferenceCategory? = findPreference(Constants.PREF_CATEGORY_FONT_FEATURES)
        val chws: SwitchPreferenceCompat? = findPreference(Constants.PREF_FEATURE_CHWS)
        val halt: SwitchPreferenceCompat? = findPreference(Constants.PREF_FEATURE_HALT)
        val frac: SwitchPreferenceCompat? = findPreference(Constants.PREF_FEATURE_FRAC)
        val featureEditor: EditTextPreference? = findPreference(Constants.PREF_FEATURE_EDITOR)
        val addFeature: Preference? = findPreference(Constants.PREF_ADD_FONT_FEATURE)
        val editFeatures: Preference? = findPreference(Constants.PREF_EDIT_FEATURE)

        // https://developer.android.com/develop/ui/views/layout/edge-to-edge
        // https://medium.com/androiddevelopers/gesture-navigation-handling-gesture-conflicts-8ee9c2665c69#eaaa
        listView.clipToPadding = false
        applyMd3DividerColor()
        ViewCompat.setOnApplyWindowInsetsListener(listView) { v, windowInsets ->
            val insets = WindowInsetsUtil.safeDrawing(windowInsets)

            // Apply the insets as a margin to the view. This solution sets
            // only the bottom, left, and right dimensions, but you can apply whichever
            // insets are appropriate to your layout. You can also update the view padding
            // if that's more appropriate.
            v.updatePadding(bottom = insets.bottom)

            // Return CONSUMED if you don't want want the window insets to keep passing
            // down to descendant views.
            WindowInsetsCompat.CONSUMED
        }

        fun setVariation(settings: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                previewContent?.fontVariationSettings = settings
            }
        }

        Log.d(TAG, "onViewCreated: prviewContent == null? " + (previewContent == null))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            variations?.isEnabled = true

            val unsupportedAndroid = findPreference<Preference>(Constants.PREF_UNSUPPORTED_ANDROID)
            unsupportedAndroid?.isVisible = false
        }
        textSize?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                if (newValue.toString().toFloatOrNull() != null) {
                    previewContent?.textSize = newValue.toString().toFloat()
                    // 持久化字号
                    PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                        .putString(Constants.PREF_SAVED_TEXT_SIZE, newValue.toString())
                        .apply()
                    true
                } else false
            }
        }

        // ── TTC 索引持久化 + 变更时重载字体 ──
        ttcIndex?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                // 持久化 TTC 索引
                PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                    .putString(Constants.PREF_SAVED_TTC_INDEX, newValue.toString())
                    .apply()
                // 若当前已加载自定义字体，立即用新 TTC 索引重载
                val savedUri = PreferenceManager.getDefaultSharedPreferences(requireContext())
                    .getString(Constants.PREF_CUSTOM_FONT_URI, null)
                if (savedUri != null) {
                    changeFontFromUri(Uri.parse(savedUri))
                }
                true
            }
        }

        fontFamilies?.setOnPreferenceChangeListener { _, newValue ->
            // 持久化字体选择
            PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                .putString(Constants.PREF_FONT_FAMILY, newValue.toString())
                .apply()
            when {
                valueToTypeface.contains(newValue) -> {
                    customFont?.isVisible = false
                    ttcIndex?.isVisible = false
                    previewContent?.typeface = valueToTypeface[newValue]
                    setVariation(fontVariationSettings.toFeatures())
                    // 系统字体没有 fvar 轴名 / FeatureParams 名称
                    fontAxisNames = emptyMap()
                    fontFeatureNames = emptyMap()
                    fontAxisTags = emptySet()
                    fontFeatureTags = emptySet()
                    customFontActive = false
                    updateCustomAxisDescriptions()
                    updateCustomFeatureDescriptions()
                    applyFontSupportVisibility()
                    // 释放旧的自定义字体持久化权限
                    releaseCustomFontPermission()
                    updateMetadataVisibility(newValue.toString())
                    true
                }
                newValue == Constants.OPTION_CUSTOM_VALUE -> {
                    customFont?.isVisible = true
                    ttcIndex?.isVisible = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ttcIndex?.isEnabled = true
                    }
                    updateMetadataVisibility(newValue.toString())
                    true
                }
                else -> false
            }
        }

        customFont?.setOnPreferenceClickListener {
            // OpenDocument 需要 MIME 类型数组；包含常见字体类型及 */* 兜底（部分 ROM 对字体 MIME 识别不全）
            getFont.launch(arrayOf(
                "font/ttf", "font/otf", "font/ttc",
                "application/x-font-ttf", "application/x-font-otf",
                "application/vnd.ms-opentype", "application/octet-stream",
                "*/*"
            ))
            true
        }

        // ── 查看字体元数据 ──
        fontMetadataPref = findPreference(Constants.PREF_FONT_METADATA)
        fontMetadataPref?.setOnPreferenceClickListener {
            showFontMetadataDialog()
            true
        }

        // 点击“版本”复制完整 versionName（含 git 短哈希）
        findPreference<Preference>(Constants.PREF_ABOUT_VERSION)?.setOnPreferenceClickListener {
            copyAppVersionName()
            true
        }

        updateMetadataVisibility()

        // ── 恢复字号和 TTC 索引（必须在字体加载前，确保 TTC 索引生效）──
        val prefsForRestore = PreferenceManager.getDefaultSharedPreferences(requireContext())
        
        // 恢复字号
        val savedTextSize = prefsForRestore.getString(Constants.PREF_SAVED_TEXT_SIZE, null)
        if (savedTextSize != null) {
            textSize?.text = savedTextSize
            previewContent?.textSize = savedTextSize.toFloatOrNull() ?: 20f
        }
        
        // 恢复 TTC 索引（必须在 changeFontFromUri 之前）
        val savedTtcIndex = prefsForRestore.getString(Constants.PREF_SAVED_TTC_INDEX, null)
        if (savedTtcIndex != null) {
            ttcIndex?.text = savedTtcIndex
        }

        // ── 恢复字体选择（模式切换 / 启动时均适用）──
        val savedFontFamily = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getString(Constants.PREF_FONT_FAMILY, null)
        if (savedFontFamily != null && savedFontFamily != "default") {
            fontFamilies?.value = savedFontFamily
            when {
                valueToTypeface.contains(savedFontFamily) -> {
                    customFont?.isVisible = false
                    ttcIndex?.isVisible = false
                    previewContent?.typeface = valueToTypeface[savedFontFamily]
                }
                savedFontFamily == Constants.OPTION_CUSTOM_VALUE -> {
                    customFont?.isVisible = true
                    ttcIndex?.isVisible = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ttcIndex?.isEnabled = true
                    }
                    val savedUri = PreferenceManager.getDefaultSharedPreferences(requireContext())
                        .getString(Constants.PREF_CUSTOM_FONT_URI, null)
                    if (savedUri != null) {
                        try {
                            changeFontFromUri(Uri.parse(savedUri))
                        } catch (_: Exception) { }
                    }
                }
            }
            setVariation(fontVariationSettings.toFeatures())
        }

        // ── Variation axis change handlers (shared by all sliders) ──
        val italHandler: (Any?) -> Boolean = { newValue ->
            val value = newValue.toString().toFloatOrNull()

            if (value != null) {
                fontVariationSettings[Constants.VARIATION_AXIS_ITALIC] = (value / 10).toString()
                setVariation(fontVariationSettings.toFeatures())
                persistSettings()
                true
            } else false
        }

        val opszHandler: (Any?) -> Boolean = { newValue ->
            val value = newValue.toString().toFloatOrNull()

            if (value != null) {
                fontVariationSettings[Constants.VARIATION_AXIS_OPTICAL_SIZE] = (value / 10).toString()
                setVariation(fontVariationSettings.toFeatures())
                persistSettings()
                true
            } else false
        }

        val slntHandler: (Any?) -> Boolean = { newValue ->
            val value = newValue.toString().toFloatOrNull()

            if (value != null) {
                fontVariationSettings[Constants.VARIATION_AXIS_SLANT] = (value - 90).toString()
                setVariation(fontVariationSettings.toFeatures())
                persistSettings()
                true
            } else false
        }

        val wdthHandler: (Any?) -> Boolean = { newValue ->
            val value = newValue.toString().toFloatOrNull()

            if (value != null) {
                fontVariationSettings[Constants.VARIATION_AXIS_WIDTH] = (value / 10).toString()
                setVariation(fontVariationSettings.toFeatures())
                persistSettings()
                true
            } else false
        }

        val wghtHandler: (Any?) -> Boolean = { newValue ->
            val value = newValue.toString().toFloatOrNull()

            if (value != null) {
                fontVariationSettings[Constants.VARIATION_AXIS_WEIGHT] = value.toString()
                setVariation(fontVariationSettings.toFeatures())
                persistSettings()
                true
            } else false
        }

        // ── 内置可变轴：一律使用 Material 3 Slider ──
        fun bindAxis(
            pref: SliderPreference?,
            axisKey: String,
            from: Float,
            to: Float,
            defaultValue: Float,
            uiScale: Float,
            uiOffset: Float,
            labelScale: Float,
            labelOffset: Float,
            decimals: Int,
            showValue: Boolean,
            step: Float = 1f,
            handler: (Any?) -> Boolean
        ) {
            pref ?: return
            pref.valueFrom = from
            pref.valueTo = to
            pref.stepSize = step
            val uiValue = fontVariationSettings[axisKey]?.toFloatOrNull()
                ?.let { it * uiScale + uiOffset } ?: defaultValue
            pref.sliderValue = uiValue.coerceIn(from, to)
            pref.showLabel = showValue
            pref.valueScale = labelScale
            pref.valueOffset = labelOffset
            pref.decimalPlaces = decimals
            pref.isPersistent = false
            pref.setOnPreferenceChangeListener { _, newValue -> handler(newValue) }
            pref.refresh()
        }

        bindAxis(
            ital, Constants.VARIATION_AXIS_ITALIC,
            from = 0f, to = 10f, defaultValue = 0f,
            uiScale = 10f, uiOffset = 0f,
            labelScale = 0.1f, labelOffset = 0f,
            // ital 轴步进 0.01（UI 数值 ×10，故 step=0.1；显示保留两位小数）
            decimals = 2, showValue = false, step = 0.1f, handler = italHandler
        )
        bindAxis(
            opsz, Constants.VARIATION_AXIS_OPTICAL_SIZE,
            from = 1f, to = 1440f, defaultValue = 1f,
            uiScale = 10f, uiOffset = 0f,
            labelScale = 0.1f, labelOffset = 0f,
            decimals = 1, showValue = false, handler = opszHandler
        )
        bindAxis(
            slnt, Constants.VARIATION_AXIS_SLANT,
            from = 0f, to = 180f, defaultValue = 90f,
            uiScale = 1f, uiOffset = 90f,
            labelScale = 1f, labelOffset = -90f,
            decimals = 0, showValue = false, handler = slntHandler
        )
        bindAxis(
            wdth, Constants.VARIATION_AXIS_WIDTH,
            from = 0f, to = 2000f, defaultValue = 1000f,
            uiScale = 10f, uiOffset = 0f,
            labelScale = 0.1f, labelOffset = 0f,
            decimals = 1, showValue = false, handler = wdthHandler
        )
        bindAxis(
            wght, Constants.VARIATION_AXIS_WEIGHT,
            from = 1f, to = 1000f, defaultValue = 400f,
            uiScale = 1f, uiOffset = 0f,
            labelScale = 1f, labelOffset = 0f,
            decimals = 0, showValue = true, handler = wghtHandler
        )

        // ── 恢复 Feature 开关状态（必须在 listener 设置前）──
        fontFeatureSettings[Constants.FEATURE_CHWS]?.let {
            chws?.isChecked = (it == "1")
        }
        fontFeatureSettings[Constants.FEATURE_HALT]?.let {
            halt?.isChecked = (it == "1")
        }
        fontFeatureSettings[Constants.FEATURE_FRAC]?.let {
            frac?.isChecked = (it == "1")
        }

        // ── 恢复自定义参数 UI 控件 ──
        restoreCustomPrefs { settings -> setVariation(settings) }
        applyFontSupportVisibility()

        variationEditor?.setOnPreferenceChangeListener { _, newValue ->
            try {
                setVariation(newValue.toString())
                return@setOnPreferenceChangeListener true
            } catch (e: IllegalArgumentException) {
                Toast.makeText(context, e.message.toString(), Toast.LENGTH_LONG).show()
            }
            false
        }

        addVariation?.setOnPreferenceClickListener {
            if (variations != null) {
                createAddPreferenceDialog(
                    context = view.context,
                    preferences = variations,
                    setSetting = { tagName, value ->
                        fontVariationSettings[tagName] = value
                        setVariation(fontVariationSettings.toFeatures())
                    }
                ).apply {
                    setTitle(R.string.add_font_variation)
                    show()
                }
                true
            } else false
        }

        editVariation?.setOnPreferenceClickListener {
            variationEditor?.apply {
                text = fontVariationSettings.toFeatures()

                if (isVisible) {
                    variations?.forEach {
                        if (
                            it.key !in setOf(
                                Constants.PREF_ADD_FONT_VARIATION,
                                Constants.PREF_EDIT_VARIATION,
                                Constants.PREF_UNSUPPORTED_ANDROID
                            )
                        ) {
                            it.isVisible = true
                        }
                    }

                    editVariation.icon =
                        ContextCompat.getDrawable(context, R.drawable.ic_baseline_edit_24)
                    editVariation.title = getString(R.string.edit_variation_text)
                } else {
                    variations?.forEach {
                        if (
                            it.key !in setOf(
                                Constants.PREF_ADD_FONT_VARIATION,
                                Constants.PREF_EDIT_VARIATION,
                                Constants.PREF_UNSUPPORTED_ANDROID
                            )
                        ) {
                            it.isVisible = false
                        }
                    }

                    editVariation.icon =
                        ContextCompat.getDrawable(context, R.drawable.ic_baseline_build_24)
                    editVariation.title = getString(R.string.edit_variation_ui)
                }

                isVisible = !isVisible
            }
            applyFontSupportVisibility()
            true
        }

        chws?.apply {
            // `chws` 在 SDK < 33 时默认关闭，但仅当用户从未手动设定过时才生效
            // （若 SP 中已有保存状态，说明用户曾主动设定，不应覆盖）
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val hasSavedState = fontFeatureSettings.containsKey(Constants.FEATURE_CHWS)
                if (!hasSavedState) {
                    isChecked = false
                }
            }

            setOnPreferenceChangeListener { _, _ ->
                fontFeatureSettings[Constants.FEATURE_CHWS] = if (!isChecked) "1" else "0"
                previewContent?.fontFeatureSettings = fontFeatureSettings.toFeatures()
                persistSettings()
                true
            }
        }

        halt?.apply {
            setOnPreferenceChangeListener { _, _ ->
                fontFeatureSettings[Constants.FEATURE_HALT] = if (!isChecked) "1" else "0"
                previewContent?.fontFeatureSettings = fontFeatureSettings.toFeatures()
                persistSettings()
                true
            }
        }

        frac?.apply {
            setOnPreferenceChangeListener { _, _ ->
                fontFeatureSettings[Constants.FEATURE_FRAC] = if (!isChecked) "1" else "0"
                previewContent?.fontFeatureSettings = fontFeatureSettings.toFeatures()
                persistSettings()
                true
            }
        }

        featureEditor?.setOnPreferenceChangeListener { _, newValue ->
            try {
                previewContent?.fontFeatureSettings = newValue.toString()
                return@setOnPreferenceChangeListener true
            } catch (e: IllegalArgumentException) {
                Toast.makeText(context, e.message.toString(), Toast.LENGTH_LONG).show()
            }
            false
        }

        addFeature?.setOnPreferenceClickListener {
            if (fontFeatures != null) {
                createAddPreferenceDialog(
                    context = view.context,
                    preferences = fontFeatures,
                    setSetting = { tagName, value ->
                        fontFeatureSettings[tagName] = value
                        previewContent?.fontFeatureSettings = fontFeatureSettings.toFeatures()
                    }
                ).apply {
                    setTitle(R.string.add_font_feature)
                    show()
                }
                true
            } else false
        }

        editFeatures?.setOnPreferenceClickListener {
            featureEditor?.apply {
                text = fontFeatureSettings.toFeatures()

                if (isVisible) {
                    fontFeatures?.forEach {
                        if (
                            it.key !in setOf(
                                Constants.PREF_ADD_FONT_FEATURE,
                                Constants.PREF_EDIT_FEATURE
                            )
                        ) {
                            it.isVisible = true
                        }
                    }

                    editFeatures.icon =
                        ContextCompat.getDrawable(context, R.drawable.ic_baseline_edit_24)
                    editFeatures.title = getString(R.string.edit_feature_text)
                } else {
                    fontFeatures?.forEach {
                        if (
                            it.key !in setOf(
                                Constants.PREF_ADD_FONT_FEATURE,
                                Constants.PREF_EDIT_FEATURE
                            )
                        ) {
                            it.isVisible = false
                        }
                    }

                    editFeatures.icon =
                        ContextCompat.getDrawable(context, R.drawable.ic_baseline_build_24)
                    editFeatures.title = getString(R.string.edit_feature_ui)
                }

                isVisible = !isVisible
            }
            applyFontSupportVisibility()

            true
        }

        // ── 恢复预览文本的字体可变/特性设置 ──
        if (fontVariationSettings.isNotEmpty()) {
            setVariation(fontVariationSettings.toFeatures())
            persistSettings()
        }
        if (fontFeatureSettings.isNotEmpty()) {
            previewContent?.fontFeatureSettings = fontFeatureSettings.toFeatures()
            persistSettings()
        }

        // ── 恢复预览文本内容 ──
        // 若 SP 中存在记录（说明 keepParams 为 true 或处于模式切换中），则覆盖默认文本
        val savedPreviewText = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getString(Constants.PREF_PREVIEW_TEXT, null)
        if (savedPreviewText != null) {
            previewContent?.setText(savedPreviewText)
            // 将光标移至文本末尾，方便用户继续编辑
            previewContent?.setSelection(savedPreviewText.length)
        }
    }

    private fun MutableMap<String, String>.toFeatures(): String =
        this.toList().joinToString { "'${it.first}' ${it.second}" }

    /** 自定义字体的持久缓存目录（files 目录，不会被系统当缓存清理，也不参与备份）。 */
    private fun fontCacheDir(): File? {
        val base = context?.noBackupFilesDir ?: return null
        val dir = File(base, "fonts")
        if (!dir.isDirectory && !dir.mkdirs()) return null
        return dir
    }

    private fun fontCacheFile(): File? = fontCacheDir()?.let { File(it, "imported_font.bin") }

    /**
     * 把 content:// 或 file:// URI 的内容复制到应用私有目录的普通文件。
     *
     * 部分应用提供的 ContentProvider 只支持 openInputStream，或返回不可 seek 的管道，
     * 直接调用 openFileDescriptor + Typeface.Builder / FileInputStream 会失败，
     * 表现为从这些应用打开的字体内容无法解析。统一先缓存为普通文件，
     * 后续设置 Typeface 与解析元数据均基于该文件。
     *
     * 缓存写在 noBackupFilesDir 而不是 cacheDir：初始临时授权失效、进程重启后仍然
     * 可以继续加载，也不会被系统的缓存清理回收。
     */
    private fun cacheFontFromUri(uri: Uri): File? {
        val dir = fontCacheDir() ?: return null
        val target = File(dir, "imported_font.bin")
        val temp = File(dir, "imported_font.tmp")
        return try {
            val inputStream = context?.contentResolver?.openInputStream(uri) ?: return null
            inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    input.copyTo(output, 8 * 1024)
                }
            }
            if (temp.length() == 0L) {
                temp.delete()
                null
            } else {
                // 原子替换：只在完整复制成功后覆盖旧缓存，
                // 避免授权中途失效 / 读取异常时损坏已有的可用缓存。
                if (target.exists() && !target.delete()) {
                    temp.delete()
                    return null
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                    .putString(Constants.PREF_CACHED_FONT_URI, uri.toString())
                    .apply()
                target
            }
        } catch (e: SecurityException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            Log.w(TAG, "cacheFontFromUri: failed to read $uri", e)
            null
        }
    }

    /** 若持久缓存正是该 URI 的内容，返回它，供 URI 读取失败时兜底。 */
    private fun cachedFontFile(uri: Uri): File? {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        if (prefs.getString(Constants.PREF_CACHED_FONT_URI, null) != uri.toString()) return null
        val file = fontCacheFile() ?: return null
        return if (file.isFile && file.length() > 0L) file else null
    }

    private fun changeFontFromUri(uri: Uri) {
        // 持久化自定义字体 URI
        PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
            .putString(Constants.PREF_CUSTOM_FONT_URI, uri.toString())
            .apply()

        // ── 核心修复：获取持久化读取权限（跨重启/重启设备保留访问权）──
        try {
            requireContext().contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: Exception) {
            Log.w(TAG, "changeFontFromUri: Failed to take persistable URI permission", e)
        }

        activity?.runOnUiThread {
            val previewContent: EditText? = previewEditText()

            var permissionLost = false
            val fontFile = try {
                // 优先按 URI 重新读取（保证拿到最新内容）；
                // 读取失败但缓存文件就是该 URI 的内容时，用缓存兜底。
                cacheFontFromUri(uri) ?: cachedFontFile(uri)
            } catch (e: SecurityException) {
                permissionLost = true
                cachedFontFile(uri)
            }

            if (fontFile == null) {
                if (permissionLost) {
                    // 外部打开的字体权限过期且没有可用缓存，回退到默认字体
                    val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
                    prefs.edit()
                        .remove(Constants.PREF_CUSTOM_FONT_URI)
                        .putString(Constants.PREF_FONT_FAMILY, "default")
                        .apply()

                    // 重新获取 UI 元素并更新
                    findPreference<ListPreference>(Constants.PREF_FONT_FAMILIES)?.value = "default"
                    findPreference<Preference>(Constants.PREF_CUSTOM_FONT)?.isVisible = false
                    findPreference<EditTextPreference>(Constants.PREF_TTC_INDEX)?.isVisible = false

                    val preview = previewEditText()
                    preview?.typeface = Typeface.DEFAULT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        preview?.fontVariationSettings = fontVariationSettings.toFeatures()
                    }

                    fontAxisNames = emptyMap()
                    fontFeatureNames = emptyMap()
                    fontAxisTags = emptySet()
                    fontFeatureTags = emptySet()
                    customFontActive = false
                    updateCustomAxisDescriptions()
                    updateCustomFeatureDescriptions()
                    applyFontSupportVisibility()
                    updateMetadataVisibility()
                    Toast.makeText(context, R.string.external_font_permission_expired, Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
            }

            if (fontFile == null) {
                Log.w(TAG, "changeFontFromUri: Failed to read font content.")
                Log.w(TAG, "changeFontFromUri: Uri: $uri")
                Log.w(TAG, "changeFontFromUri: Uri?.path: ${uri.path}")
                Toast.makeText(context, R.string.font_import_failed, Toast.LENGTH_LONG).show()
                return@runOnUiThread
            }

            val ttcIndexValue = findPreference<EditTextPreference>(Constants.PREF_TTC_INDEX)
                ?.text?.toIntOrNull() ?: 0

            // 解析该字体的 fvar 轴名与 ssXX/cvXX 自带名称，用于自定义参数描述
            val fontMetadata = try {
                java.io.FileInputStream(fontFile).use { fis ->
                    FontMetadataParser.parse(fis, ttcIndexValue)
                }
            } catch (e: Exception) {
                Log.w(TAG, "changeFontFromUri: failed to parse font metadata", e)
                null
            }
            fontAxisNames = fontMetadata?.axes
                ?.filter { it.name.isNotBlank() && it.name != it.tag }
                ?.associate { it.tag to it.name }
                ?: emptyMap()
            fontFeatureNames = fontMetadata?.featureNames ?: emptyMap()
            fontAxisTags = fontMetadata?.axes?.map { it.tag.lowercase() }?.toSet() ?: emptySet()
            fontFeatureTags = fontMetadata?.features?.map { it.lowercase() }?.toSet() ?: emptySet()
            customFontActive = fontMetadata != null
            updateCustomAxisDescriptions()
            updateCustomFeatureDescriptions()
            applyFontSupportVisibility()

            try {
                val typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Typeface.Builder(fontFile).apply {
                        setFontVariationSettings(fontVariationSettings.toFeatures())
                        setTtcIndex(ttcIndexValue)
                    }.build()
                } else {
                    Typeface.createFromFile(fontFile)
                }
                previewContent?.typeface = typeface
                updateMetadataVisibility()
            } catch (e: Exception) {
                Log.w(TAG, "changeFontFromUri: Failed to set font.", e)
                Toast.makeText(context, R.string.font_import_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** 释放自定义字体的持久化读取权限并清除 URI 记录 */
    private fun releaseCustomFontPermission() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val uriStr = prefs.getString(Constants.PREF_CUSTOM_FONT_URI, null) ?: return
        try {
            requireContext().contentResolver.releasePersistableUriPermission(
                Uri.parse(uriStr), Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) { }
        prefs.edit().remove(Constants.PREF_CUSTOM_FONT_URI).apply()
    }

    // ══════════════════════════════════════════════
    //  字体元数据弹窗
    // ══════════════════════════════════════════════

    /** 把 OS/2 fsType 转成可读的嵌入许可文案。 */
    private fun formatEmbedding(info: FontMetadataParser.EmbeddingInfo): String {
        val parts = mutableListOf<String>()
        if (info.installable) {
            parts += getString(R.string.font_metadata_embedding_installable)
        } else {
            if (info.restricted) parts += getString(R.string.font_metadata_embedding_restricted)
            if (info.previewPrint) parts += getString(R.string.font_metadata_embedding_preview_print)
            if (info.editable) parts += getString(R.string.font_metadata_embedding_editable)
            if (parts.isEmpty()) parts += getString(R.string.font_metadata_embedding_unknown)
        }
        if (info.noSubsetting) {
            parts += getString(R.string.font_metadata_embedding_no_subsetting)
        }
        if (info.bitmapOnly) {
            parts += getString(R.string.font_metadata_embedding_bitmap_only)
        }
        return parts.joinToString(" · ")
    }

    /** 复制当前应用的完整 versionName（如 4.4-1a2b3d4）。 */
    @Suppress("DEPRECATION")
    private fun copyAppVersionName() {
        val context = requireContext()
        val versionName = try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        } catch (_: Exception) {
            null
        }
        if (versionName.isNullOrBlank()) return

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.pref_version), versionName))
        Toast.makeText(context, R.string.font_metadata_copied, Toast.LENGTH_SHORT).show()
    }

    private fun showFontMetadataDialog() {
        val context = requireContext()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val customFontUri = prefs.getString(Constants.PREF_CUSTOM_FONT_URI, null)

        // 未选择自定义字体时提示
        if (customFontUri == null) {
            Toast.makeText(context, R.string.font_metadata_no_custom_font, Toast.LENGTH_SHORT).show()
            return
        }

        // 读取当前 TTC 索引（与 changeFontFromUri 同源）
        val ttcIndex = findPreference<EditTextPreference>(Constants.PREF_TTC_INDEX)
            ?.text?.toIntOrNull() ?: 0

        // 解析字体文件：先缓存为普通文件，兼容只支持 openInputStream 的 ContentProvider
        val metadata = try {
            val fontUri = Uri.parse(customFontUri)
            val fontFile = cacheFontFromUri(fontUri)
                ?: cachedFontFile(fontUri)
                ?: error("cannot read font content from $customFontUri")
            java.io.FileInputStream(fontFile).use { fis ->
                FontMetadataParser.parse(fis, ttcIndex)
            }
        } catch (e: Exception) {
            Log.e(TAG, "showFontMetadataDialog: parse failed", e)
            null
        }

        if (metadata == null) {
            Toast.makeText(context, R.string.font_metadata_parse_error, Toast.LENGTH_SHORT).show()
            return
        }

        // ── 构建 4 页数据 ──
        val pages: List<Pair<String, List<Pair<String, String>>>> = listOf(
            // ① 名称与样式
            getString(R.string.font_metadata_tab_names) to listOf(
                getString(R.string.font_metadata_full_name) to metadata.nameInfo.fullName,
                getString(R.string.font_metadata_family) to metadata.nameInfo.fontFamily,
                getString(R.string.font_metadata_subfamily) to metadata.nameInfo.fontSubfamily,
                getString(R.string.font_metadata_unique_id) to metadata.nameInfo.uniqueId,
                getString(R.string.font_metadata_postscript) to metadata.nameInfo.postScriptName
            ),
            // ② 可变轴
            getString(R.string.font_metadata_tab_axes) to metadata.axes.map { axis ->
                "${axis.tag} (${axis.name})" to buildString {
                    append("${getString(R.string.font_metadata_axis_min)}: ${formatAxisValue(axis.min)}")
                    append("  ${getString(R.string.font_metadata_axis_default)}: ${formatAxisValue(axis.default)}")
                    append("  ${getString(R.string.font_metadata_axis_max)}: ${formatAxisValue(axis.max)}")
                }
            }.ifEmpty { listOf(getString(R.string.font_metadata_no_axes) to "") },
            // ③ OT 特性（每项下方追加友好名称；表中没有的 tag 不显示）
            getString(R.string.font_metadata_tab_features) to metadata.features.map { tag ->
                tag to (metadata.featureNames[tag] ?: OtFeatureNames.friendlyName(context, tag) ?: "")
            }.ifEmpty { listOf(getString(R.string.font_metadata_no_features) to "") },
            // ④ 版本与版权（含 OS/2 fsType 嵌入许可）
            getString(R.string.font_metadata_tab_version) to buildList {
                add(getString(R.string.font_metadata_version) to metadata.nameInfo.version)
                add(getString(R.string.font_metadata_manufacturer) to metadata.nameInfo.manufacturer)
                add(getString(R.string.font_metadata_designer) to metadata.nameInfo.designer)
                add(getString(R.string.font_metadata_copyright) to metadata.nameInfo.copyright)
                metadata.embedding?.let {
                    add(getString(R.string.font_metadata_embedding) to formatEmbedding(it))
                }
            },
            // ⑤ 度量（head / hhea / OS/2 / post，取 default master / regular 的数值）
            getString(R.string.font_metadata_tab_metrics) to run {
                val m = metadata.metrics
                listOf(
                    getString(R.string.font_metadata_units_per_em) to (m?.unitsPerEm?.toString() ?: ""),
                    getString(R.string.font_metadata_ascender) to (m?.ascender?.toString() ?: ""),
                    getString(R.string.font_metadata_descender) to (m?.descender?.toString() ?: ""),
                    getString(R.string.font_metadata_line_gap) to (m?.lineGap?.toString() ?: ""),
                    getString(R.string.font_metadata_typo_ascender) to (m?.typoAscender?.toString() ?: ""),
                    getString(R.string.font_metadata_typo_descender) to (m?.typoDescender?.toString() ?: ""),
                    getString(R.string.font_metadata_typo_line_gap) to (m?.typoLineGap?.toString() ?: ""),
                    getString(R.string.font_metadata_win_ascent) to (m?.winAscent?.toString() ?: ""),
                    getString(R.string.font_metadata_win_descent) to (m?.winDescent?.toString() ?: ""),
                    getString(R.string.font_metadata_cap_height) to (m?.capHeight?.toString() ?: ""),
                    getString(R.string.font_metadata_x_height) to (m?.xHeight?.toString() ?: ""),
                    getString(R.string.font_metadata_caret_offset) to (m?.caretOffset?.toString() ?: ""),
                    getString(R.string.font_metadata_caret_slope) to
                        (m?.caretSlopeDegrees?.let {
                            java.lang.String.format(java.util.Locale.US, "%.1f", it)
                        } ?: ""),
                    getString(R.string.font_metadata_strikeout_position) to (m?.strikeoutPosition?.toString() ?: ""),
                    getString(R.string.font_metadata_strikeout_thickness) to (m?.strikeoutSize?.toString() ?: ""),
                    getString(R.string.font_metadata_underline_position) to (m?.underlinePosition?.toString() ?: ""),
                    getString(R.string.font_metadata_underline_thickness) to (m?.underlineThickness?.toString() ?: ""),
                    getString(R.string.font_metadata_subscript_x_offset) to (m?.subscriptXOffset?.toString() ?: ""),
                    getString(R.string.font_metadata_subscript_x_size) to (m?.subscriptXSize?.toString() ?: ""),
                    getString(R.string.font_metadata_subscript_y_offset) to (m?.subscriptYOffset?.toString() ?: ""),
                    getString(R.string.font_metadata_subscript_y_size) to (m?.subscriptYSize?.toString() ?: ""),
                    getString(R.string.font_metadata_superscript_x_offset) to (m?.superscriptXOffset?.toString() ?: ""),
                    getString(R.string.font_metadata_superscript_x_size) to (m?.superscriptXSize?.toString() ?: ""),
                    getString(R.string.font_metadata_superscript_y_offset) to (m?.superscriptYOffset?.toString() ?: ""),
                    getString(R.string.font_metadata_superscript_y_size) to (m?.superscriptYSize?.toString() ?: "")
                )
            }
        )

        // ── 内置轴范围更新逻辑 ──
        fun updateBuiltinAxisRange(axisTag: String, metaMin: Float?, metaMax: Float?) {
            if (metaMin == null || metaMax == null) return
            val key = when (axisTag) {
                "ital" -> Constants.PREF_VARIATION_ITALIC
                "opsz" -> Constants.PREF_VARIATION_OPTICAL_SIZE
                "slnt" -> Constants.PREF_VARIATION_SLANT
                "wdth" -> Constants.PREF_VARIATION_WIDTH
                "wght" -> Constants.PREF_VARIATION_WEIGHT
                else -> return
            }
            
            val uiMin: Float
            val uiMax: Float
            when (axisTag) {
                "ital", "opsz", "wdth" -> { uiMin = metaMin * 10f; uiMax = metaMax * 10f }
                "slnt" -> { uiMin = metaMin + 90f; uiMax = metaMax + 90f }
                "wght" -> { uiMin = metaMin; uiMax = metaMax }
                else -> return
            }
            
            val pref = findPreference<SliderPreference>(key) ?: return
            pref.valueFrom = uiMin
            pref.valueTo = uiMax
            pref.sliderValue = pref.sliderValue.coerceIn(uiMin, uiMax)
            pref.refresh()
            Toast.makeText(requireContext(), R.string.metadata_axis_range_updated, Toast.LENGTH_SHORT).show()
        }

        val onLongClickAction: (PageType, String, Float?, Float?) -> Boolean = { type, tag, min, max ->
            when (type) {
                PageType.AXIS -> {
                    val builtinAxes = listOf("ital", "opsz", "slnt", "wdth", "wght")
                    if (tag in builtinAxes) {
                        updateBuiltinAxisRange(tag, min, max)
                        true
                    } else {
                        val category = findPreference<PreferenceCategory>(Constants.PREF_CATEGORY_VARIATIONS)
                        if (category != null) {
                            val dialog = createAddPreferenceDialog(
                                context = requireContext(), preferences = category,
                                setSetting = { tagName, value ->
                                    fontVariationSettings[tagName] = value
                                    val preview = previewEditText()
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        preview?.fontVariationSettings = fontVariationSettings.toFeatures()
                                    }
                                    persistSettings()
                                },
                                prefillName = tag, prefillType = Constants.ADD_FEATURE_TYPE_SEEK_BAR,
                                prefillMin = min ?: 0f, prefillMax = max ?: 100f, prefillStep = 0.1f
                            )
                            dialog.setTitle(R.string.add_font_variation)
                            dialog.show()
                        }
                        true
                    }
                }
                PageType.FEATURE -> {
                    val builtinFeatures = listOf("chws", "halt", "frac")
                    if (tag in builtinFeatures) {
                        false // 内置特性长按无反应
                    } else {
                        val category = findPreference<PreferenceCategory>(Constants.PREF_CATEGORY_FONT_FEATURES)
                        if (category != null) {
                            val dialog = createAddPreferenceDialog(
                                context = requireContext(), preferences = category,
                                setSetting = { tagName, value ->
                                    fontFeatureSettings[tagName] = value
                                    val preview = previewEditText()
                                    preview?.fontFeatureSettings = fontFeatureSettings.toFeatures()
                                    persistSettings()
                                },
                                prefillName = tag, prefillType = Constants.ADD_FEATURE_TYPE_SWITCH
                            )
                            dialog.setTitle(R.string.add_font_feature)
                            dialog.show()
                        }
                        true
                    }
                }
                else -> false
            }
        }

        // ── 构建 Dialog ──
        val dialogView = LayoutInflater.from(context)
            .inflate(R.layout.dialog_font_metadata, null)
        val tabLayout = dialogView.findViewById<TabLayout>(R.id.metadata_tab_layout)
        val viewPager = dialogView.findViewById<ViewPager2>(R.id.metadata_view_pager)

        // 直接从 dialogView 获取帮助按钮并设置点击事件
        dialogView.findViewById<ImageView>(R.id.metadata_help_button).setOnClickListener {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.help)
                .setMessage(R.string.font_metadata_help_message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        // 不再使用 setCustomTitle，直接 setView
        MaterialAlertDialogBuilder(context)
            .setView(dialogView)
            .setPositiveButton(android.R.string.ok, null)
            .show()

        // 使用 OnGlobalLayoutListener 确保布局完成后再设置 adapter
        viewPager.viewTreeObserver.addOnGlobalLayoutListener(
            object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    // 仅在 dialogView 宽度真正就绪后执行
                    if (dialogView.width > 0) {
                        viewPager.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        
                        // 核心修复：强制设置 ViewPager2 宽度为 dialogView 的实际宽度
                        // 解决平板上父容器宽度为 UNSPECIFIED 导致分页失效的问题
                        viewPager.layoutParams = viewPager.layoutParams.apply {
                            width = dialogView.width
                        }
                        
                        // 限制预加载页面数为 1，避免平板上渲染过多页面
                        viewPager.offscreenPageLimit = 1
                        
                        viewPager.adapter = MetadataPagerAdapter(pages, metadata, onLongClickAction)
                        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
                            tab.text = pages[position].first
                        }.attach()
                    }
                }
            }
        )
    }

    private fun updateMetadataVisibility(newFamilyValue: String? = null) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val hasUri = prefs.getString(Constants.PREF_CUSTOM_FONT_URI, null) != null
        
        // 优先使用传入的新值（解决 listener 中 SP 尚未更新的问题），
        // 其次读取 UI 控件当前值，最后回退到 SP（兼容初始化）
        val familyValue = newFamilyValue 
            ?: findPreference<ListPreference>(Constants.PREF_FONT_FAMILIES)?.value 
            ?: prefs.getString(Constants.PREF_FONT_FAMILY, null)
            
        fontMetadataPref?.isVisible = hasUri && familyValue == Constants.OPTION_CUSTOM_VALUE
    }

    private fun formatAxisValue(v: Float): String =
        if (v == v.toLong().toFloat()) v.toLong().toString()
        else String.format("%.2f", v)

    private enum class PageType { AXIS, FEATURE, OTHER }

    /** ViewPager2 适配器：每页一个纵向 RecyclerView */
    private inner class MetadataPagerAdapter(
        private val pages: List<Pair<String, List<Pair<String, String>>>>,
        private val metadata: FontMetadataParser.Metadata,
        private val onLongClickAction: (PageType, String, Float?, Float?) -> Boolean
    ) : RecyclerView.Adapter<MetadataPagerAdapter.PageViewHolder>() {

        inner class PageViewHolder(val rv: RecyclerView) : RecyclerView.ViewHolder(rv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
            val rv = RecyclerView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                layoutManager = LinearLayoutManager(parent.context)
            }
            return PageViewHolder(rv)
        }

        override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
            val pageType = when (position) {
                1 -> PageType.AXIS
                2 -> PageType.FEATURE
                else -> PageType.OTHER
            }
            holder.rv.adapter = MetadataEntryAdapter(
                entries = pages[position].second,
                // ④ OT 特性页（index=2）：空值不显示"—"，直接隐藏
                hideEmptyValue = position == 2,
                pageType = pageType,
                axes = metadata.axes,
                features = metadata.features,
                onLongClickAction = onLongClickAction
            )
        }

        override fun getItemCount() = pages.size
    }

    /**
     * 属性条目适配器：标题 + 值，点击复制。
     * 可变轴页特殊排版：轴名单独一行，最小值/最大值/默认值另起一行，
     * 数值字号比轴名小约 2sp，两行均单行省略号截断。
     * @param hideEmptyValue 空值时是否隐藏 value 行（true = 隐藏，false = 显示"—"）
     * @param pageType 页面类型（用于长按处理）
     * @param axes 轴数据列表（用于长按获取轴信息）
     * @param features 特性列表（用于长按获取特性标签）
     * @param onLongClickAction 长按回调
     */
    private inner class MetadataEntryAdapter(
        private val entries: List<Pair<String, String>>,
        private val hideEmptyValue: Boolean = false,
        private val pageType: PageType = PageType.OTHER,
        private val axes: List<FontMetadataParser.AxisInfo> = emptyList(),
        private val features: List<String> = emptyList(),
        private val onLongClickAction: (PageType, String, Float?, Float?) -> Boolean
    ) : RecyclerView.Adapter<MetadataEntryAdapter.VH>() {

        inner class VH(view: android.view.View) : RecyclerView.ViewHolder(view) {
            val label: TextView = view.findViewById(R.id.metadata_entry_label)
            val value: TextView = view.findViewById(R.id.metadata_entry_value)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_metadata_entry, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val (label, value) = entries[position]
            holder.label.text = label

            // ── 可变轴 / OT 特性页排版：标题单独一行，下方说明小字号并省略号截断 ──
            val isAxisPage = pageType == PageType.AXIS
            val isFeaturePage = pageType == PageType.FEATURE
            val isCompactPage = isAxisPage || isFeaturePage
            holder.label.isSingleLine = isCompactPage
            holder.label.ellipsize = if (isCompactPage) TextUtils.TruncateAt.END else null
            holder.value.isSingleLine = isCompactPage
            holder.value.ellipsize = if (isCompactPage) TextUtils.TruncateAt.END else null

            // ── ④ 空值处理 ──
            if (value.isEmpty()) {
                if (hideEmptyValue) {
                    holder.value.visibility = View.GONE
                } else {
                    holder.value.visibility = View.VISIBLE
                    holder.value.text = "—"
                }
            } else {
                holder.value.visibility = View.VISIBLE
                holder.value.text = value
            }

            // ── ③ 字号：可变轴 / OT 特性的说明行固定比标题小约 2sp ──
            if (isCompactPage) {
                // 用 applyDimension 换算 2sp，避免直接读取已废弃的 DisplayMetrics.scaledDensity
                val twoSpPx = android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_SP,
                    2f,
                    holder.itemView.resources.displayMetrics
                )
                val valueSizePx = (holder.label.textSize - twoSpPx).coerceAtLeast(10f)
                holder.value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, valueSizePx)
            }

            // ── ⑤ 复制逻辑：包含标题 ──
            holder.itemView.setOnClickListener { v ->
                val copyText = if (value.isEmpty()) label else "$label: $value"
                val cm = v.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(label, copyText))
                Toast.makeText(v.context, R.string.font_metadata_copied, Toast.LENGTH_SHORT).show()
            }

            // ── ⑥ 长按处理 ──
            holder.itemView.setOnLongClickListener {
                when (pageType) {
                    PageType.AXIS -> {
                        val axis = axes.getOrNull(position) ?: return@setOnLongClickListener false
                        onLongClickAction(PageType.AXIS, axis.tag, axis.min, axis.max)
                    }
                    PageType.FEATURE -> {
                        val tag = features.getOrNull(position) ?: return@setOnLongClickListener false
                        onLongClickAction(PageType.FEATURE, tag, null, null)
                    }
                    else -> false
                }
            }
        }

        override fun getItemCount() = entries.size
    }
}
