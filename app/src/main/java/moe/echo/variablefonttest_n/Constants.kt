package moe.echo.variablefonttest_n

object Constants {
    const val PREF_TEXT_SIZE = "textSize"
    const val PREF_FONT_FAMILIES = "fontFamilies"
    const val PREF_TTC_INDEX = "ttcIndex"
    const val PREF_CUSTOM_FONT = "customFont"

    const val OPTION_CUSTOM_VALUE = "custom"

    const val VARIATION_AXIS_ITALIC = "ital"
    const val VARIATION_AXIS_OPTICAL_SIZE = "opsz"
    const val VARIATION_AXIS_SLANT = "slnt"
    const val VARIATION_AXIS_WIDTH = "wdth"
    const val VARIATION_AXIS_WEIGHT = "wght"

    const val PREF_CATEGORY_FONT_FEATURES = "fontFeatures"
    const val FEATURE_CHWS = "chws"
    const val FEATURE_HALT = "halt"
    const val FEATURE_FRAC = "frac"

    const val PREF_CATEGORY_VARIATIONS = "variations"
    const val PREF_UNSUPPORTED_ANDROID = "unsupportedAndroid"
    const val PREF_VARIATION_ITALIC = "${VARIATION_AXIS_ITALIC}Axis"
    const val PREF_VARIATION_OPTICAL_SIZE = "${VARIATION_AXIS_OPTICAL_SIZE}Axis"
    const val PREF_VARIATION_SLANT = "${VARIATION_AXIS_SLANT}Axis"
    const val PREF_VARIATION_WIDTH = "${VARIATION_AXIS_WIDTH}Axis"
    const val PREF_VARIATION_WEIGHT = "${VARIATION_AXIS_WEIGHT}Axis"
    const val PREF_VARIATION_EDITOR = "variationEditor"
    const val PREF_ADD_FONT_VARIATION = "addVariation"
    const val PREF_EDIT_VARIATION = "editVariation"

    const val PREF_FEATURE_CHWS = "${FEATURE_CHWS}Feature"
    const val PREF_FEATURE_HALT = "${FEATURE_HALT}Feature"
    const val PREF_FEATURE_FRAC = "${FEATURE_FRAC}Feature"
    const val PREF_FEATURE_EDITOR = "featureEditor"
    const val PREF_ADD_FONT_FEATURE = "addFeature"
    const val PREF_EDIT_FEATURE = "editFeature"

    const val ADD_FEATURE_TYPE_SWITCH = "switch"
    const val ADD_FEATURE_TYPE_SEEK_BAR = "seekBar"
    const val ADD_FEATURE_TYPE_EDIT_TEXT = "editText"

    // ── Slider style：false = MD3 Expressive（默认），true = MD3 Legacy ──
    const val PREF_USE_LEGACY_SLIDER = "use_legacy_slider"

    // ── Slider 附加显示项 ──
    /** 显示拖动数值浮标（labelBehavior = FLOATING / GONE），默认开启 */
    const val PREF_SHOW_SLIDER_VALUE_LABEL = "show_slider_value_label"
    /** 始终显示数值标签（labelBehavior = VISIBLE），仅父开关开启时生效 */
    const val PREF_SHOW_SLIDER_VALUE_LABEL_ALWAYS = "show_slider_value_label_always"
    /** 显示滑块刻度标签（tickVisibilityMode = AUTO_LIMIT / HIDDEN），默认关闭 */
    const val PREF_SHOW_SLIDER_TICKS = "show_slider_ticks"

    // ── About ──
    const val PREF_ABOUT_VERSION = "appVersion"

    // ── Keep params on launch toggle ──
    const val PREF_KEEP_PARAMS = "keep_params_on_launch"
    const val PREF_CUSTOM_PREFS_META = "custom_prefs_metadata"

    // ── 宽屏左右分栏比例（0.333~0.667，默认 0.5）──
    const val PREF_SPLIT_RATIO = "wide_split_ratio"

    // ── 应用语言（system / en / zh-CN / zh-TW）──
    const val PREF_APP_LANGUAGE = "app_language"

    // ── 主题模式（system / light / dark）、动态色、自定义种子色 ──
    const val PREF_THEME_MODE = "theme_mode"
    const val PREF_DYNAMIC_COLOR = "dynamic_color"
    const val PREF_SEED_COLOR = "seed_color"
    
    // ── Cached font URI（记录 cacheDir/imported_font.bin 对应哪个 URI）──
    const val PREF_CACHED_FONT_URI = "cached_font_uri"

    // ── Font family persistence ──
    const val PREF_FONT_FAMILY = "pref_font_family"
    const val PREF_CUSTOM_FONT_URI = "pref_custom_font_uri"
    
    // ── Preview text persistence ──
    const val PREF_PREVIEW_TEXT = "pref_preview_text"
    
    // ── Text size & TTC index persistence ──
    const val PREF_SAVED_TEXT_SIZE = "pref_saved_text_size"
    const val PREF_SAVED_TTC_INDEX = "pref_saved_ttc_index"
    
    // ── Font metadata ──
    const val PREF_FONT_METADATA = "fontMetadata"
    
    // ── External font intent flag ──
    const val PREF_IS_EXTERNAL_FONT_OPEN = "is_external_font_open"
}
