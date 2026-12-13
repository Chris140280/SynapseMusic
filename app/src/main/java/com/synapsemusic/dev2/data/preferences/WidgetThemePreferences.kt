package com.synapsemusic.dev2.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hintergrund-Thema der Homescreen-Widgets. */
enum class WidgetBackground(val key: String) {
    OPAQUE("opaque"),
    SEMI_TRANSPARENT("semi_transparent"),
    TRANSPARENT("transparent"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): WidgetBackground =
            entries.firstOrNull { it.key == key } ?: OPAQUE
    }
}

/** Textfarbe der Homescreen-Widgets. */
enum class WidgetTextStyle(val key: String) {
    LIGHT_TEXT("light_text"),
    DARK_TEXT("dark_text");

    companion object {
        fun fromKey(key: String?): WidgetTextStyle =
            entries.firstOrNull { it.key == key } ?: LIGHT_TEXT
    }
}

/** Kombination aus Hintergrund und Textfarbe für ein Widget. */
data class WidgetThemeConfig(
    val background: WidgetBackground,
    val textStyle: WidgetTextStyle
)

/**
 * Design der Homescreen-Widgets (Miniplayer 4x1, 4x2, 2x2).
 * Global als Standard; einzelne Widget-Instanzen können pro appWidgetId
 * überschreiben (Konfigurations-Dialog beim Platzieren).
 */
class WidgetThemePreferences(context: Context) {

    private val prefs = context.getSharedPreferences("synapse_widget_theme", Context.MODE_PRIVATE)

    private val _background = MutableStateFlow(loadGlobalBackground())
    val background: StateFlow<WidgetBackground> = _background.asStateFlow()

    private val _textStyle = MutableStateFlow(loadGlobalTextStyle())
    val textStyle: StateFlow<WidgetTextStyle> = _textStyle.asStateFlow()

    fun loadGlobalBackground(): WidgetBackground =
        WidgetBackground.fromKey(prefs.getString(KEY_BACKGROUND, null) ?: migrateLegacyBackground())

    fun loadGlobalTextStyle(): WidgetTextStyle =
        WidgetTextStyle.fromKey(prefs.getString(KEY_TEXT_STYLE, null) ?: migrateLegacyTextStyle())

    fun saveGlobal(background: WidgetBackground, textStyle: WidgetTextStyle) {
        prefs.edit()
            .putString(KEY_BACKGROUND, background.key)
            .putString(KEY_TEXT_STYLE, textStyle.key)
            .apply()
        _background.value = background
        _textStyle.value = textStyle
    }

    /** Pro-Instanz-Override (appWidgetId). */
    fun saveForWidget(appWidgetId: Int, background: WidgetBackground, textStyle: WidgetTextStyle) {
        prefs.edit()
            .putString(KEY_BACKGROUND_PREFIX + appWidgetId, background.key)
            .putString(KEY_TEXT_STYLE_PREFIX + appWidgetId, textStyle.key)
            .apply()
    }

    fun clearForWidget(appWidgetId: Int) {
        prefs.edit()
            .remove(KEY_BACKGROUND_PREFIX + appWidgetId)
            .remove(KEY_TEXT_STYLE_PREFIX + appWidgetId)
            .apply()
    }

    /** Theme für eine konkrete Widget-Instanz, fällt auf den globalen Standard zurück. */
    fun themeForWidget(appWidgetId: Int): WidgetThemeConfig = WidgetThemeConfig(
        background = WidgetBackground.fromKey(prefs.getString(KEY_BACKGROUND_PREFIX + appWidgetId, null))
            .let { if (prefs.contains(KEY_BACKGROUND_PREFIX + appWidgetId)) it else _background.value },
        textStyle = WidgetTextStyle.fromKey(prefs.getString(KEY_TEXT_STYLE_PREFIX + appWidgetId, null))
            .let { if (prefs.contains(KEY_TEXT_STYLE_PREFIX + appWidgetId)) it else _textStyle.value }
    )

    /**
     * Migriert das alte kombinierte Theme (vor Trennung Hintergrund/Text):
     * "light" => LIGHT-Hintergrund + dunkler Text, sonst jeweiliger Hintergrund + heller Text.
     */
    private fun migrateLegacyBackground(): String {
        val legacy = prefs.getString(LEGACY_KEY_THEME, null) ?: return WidgetBackground.OPAQUE.key
        return if (legacy == "light") WidgetBackground.LIGHT.key else legacy
    }

    private fun migrateLegacyTextStyle(): String {
        val legacy = prefs.getString(LEGACY_KEY_THEME, null) ?: return WidgetTextStyle.LIGHT_TEXT.key
        return if (legacy == "light") WidgetTextStyle.DARK_TEXT.key else WidgetTextStyle.LIGHT_TEXT.key
    }

    private companion object {
        const val KEY_BACKGROUND = "widget_background"
        const val KEY_TEXT_STYLE = "widget_text_style"
        const val KEY_BACKGROUND_PREFIX = "widget_background_"
        const val KEY_TEXT_STYLE_PREFIX = "widget_text_style_"
        const val LEGACY_KEY_THEME = "widget_theme"
    }
}
