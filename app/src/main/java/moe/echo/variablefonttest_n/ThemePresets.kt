package moe.echo.variablefonttest_n

/** Material 500 preset seed colors; hardcoded so they can be applied directly on every API. */
object ThemePresets {
    data class Preset(
        val id: String,
        val hex: String,
        val labelRes: Int,
        val styleRes: Int
    )

    val all: List<Preset> = listOf(
        Preset("red", "#F44336", R.string.preset_color_red, R.style.ThemeOverlay_App_Preset_Red),
        Preset("pink", "#E91E63", R.string.preset_color_pink, R.style.ThemeOverlay_App_Preset_Pink),
        Preset("purple", "#9C27B0", R.string.preset_color_purple, R.style.ThemeOverlay_App_Preset_Purple),
        Preset("deeppurple", "#673AB7", R.string.preset_color_deeppurple, R.style.ThemeOverlay_App_Preset_Deeppurple),
        Preset("indigo", "#3F51B5", R.string.preset_color_indigo, R.style.ThemeOverlay_App_Preset_Indigo),
        Preset("blue", "#2196F3", R.string.preset_color_blue, R.style.ThemeOverlay_App_Preset_Blue),
        Preset("lightblue", "#03A9F4", R.string.preset_color_lightblue, R.style.ThemeOverlay_App_Preset_Lightblue),
        Preset("cyan", "#00BCD4", R.string.preset_color_cyan, R.style.ThemeOverlay_App_Preset_Cyan),
        Preset("teal", "#009688", R.string.preset_color_teal, R.style.ThemeOverlay_App_Preset_Teal),
        Preset("green", "#4CAF50", R.string.preset_color_green, R.style.ThemeOverlay_App_Preset_Green),
        Preset("lightgreen", "#8BC34A", R.string.preset_color_lightgreen, R.style.ThemeOverlay_App_Preset_Lightgreen),
        Preset("lime", "#CDDC39", R.string.preset_color_lime, R.style.ThemeOverlay_App_Preset_Lime),
        Preset("yellow", "#FFEB3B", R.string.preset_color_yellow, R.style.ThemeOverlay_App_Preset_Yellow),
        Preset("amber", "#FFC107", R.string.preset_color_amber, R.style.ThemeOverlay_App_Preset_Amber),
        Preset("orange", "#FF9800", R.string.preset_color_orange, R.style.ThemeOverlay_App_Preset_Orange),
        Preset("deeporange", "#FF5722", R.string.preset_color_deeporange, R.style.ThemeOverlay_App_Preset_Deeporange),
        Preset("brown", "#795548", R.string.preset_color_brown, R.style.ThemeOverlay_App_Preset_Brown),
        Preset("grey", "#9E9E9E", R.string.preset_color_grey, R.style.ThemeOverlay_App_Preset_Grey),
        Preset("bluegrey", "#607D8B", R.string.preset_color_bluegrey, R.style.ThemeOverlay_App_Preset_Bluegrey),
    )

    fun find(hex: String?): Preset? {
        val value = hex?.trim()?.replace("#", "")?.uppercase() ?: return null
        return all.firstOrNull { it.hex.removePrefix("#").uppercase() == value }
    }

    fun findById(id: String?): Preset? = all.firstOrNull { it.id == id }
}
