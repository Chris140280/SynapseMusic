package com.synapsemusic.dev2.ui.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.RadioGroup
import com.synapsemusic.dev2.R
import com.synapsemusic.dev2.data.preferences.WidgetBackground
import com.synapsemusic.dev2.data.preferences.WidgetTextStyle
import com.synapsemusic.dev2.data.preferences.WidgetThemePreferences

/**
 * Konfigurations-Dialog beim Platzieren eines Widgets (android:configure).
 * Ermöglicht ein Theme pro Widget-Instanz, unabhängig vom globalen Standard.
 */
class WidgetConfigActivity : Activity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var prefs: WidgetThemePreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Standard: Abbrechen — Widget wird nur bei OK hinzugefügt
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContentView(R.layout.activity_widget_config)
        prefs = WidgetThemePreferences(this)

        // Vorbelegung: gespeichertes Instanz-Theme oder globaler Standard
        val current = prefs.themeForWidget(appWidgetId)
        val groupBackground = findViewById<RadioGroup>(R.id.group_background)
        val groupText = findViewById<RadioGroup>(R.id.group_text)

        groupBackground.check(
            when (current.background) {
                WidgetBackground.OPAQUE -> R.id.radio_bg_opaque
                WidgetBackground.SEMI_TRANSPARENT -> R.id.radio_bg_semi
                WidgetBackground.TRANSPARENT -> R.id.radio_bg_transparent
                WidgetBackground.LIGHT -> R.id.radio_bg_light
            }
        )
        groupText.check(
            if (current.textStyle == WidgetTextStyle.DARK_TEXT) R.id.radio_text_dark else R.id.radio_text_light
        )

        findViewById<android.widget.Button>(R.id.btn_cancel).setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }
        findViewById<android.widget.Button>(R.id.btn_ok).setOnClickListener {
            val background = when (groupBackground.checkedRadioButtonId) {
                R.id.radio_bg_semi -> WidgetBackground.SEMI_TRANSPARENT
                R.id.radio_bg_transparent -> WidgetBackground.TRANSPARENT
                R.id.radio_bg_light -> WidgetBackground.LIGHT
                else -> WidgetBackground.OPAQUE
            }
            val textStyle = if (groupText.checkedRadioButtonId == R.id.radio_text_dark) {
                WidgetTextStyle.DARK_TEXT
            } else {
                WidgetTextStyle.LIGHT_TEXT
            }

            prefs.saveForWidget(appWidgetId, background, textStyle)

            // Widget mit neuem Theme sofort rendern
            SynapseWidgetProvider.refreshAllWidgets(applicationContext)

            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultValue)
            finish()
        }
    }
}
