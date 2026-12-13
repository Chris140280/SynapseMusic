package com.synapsemusic.dev2.ui.widget

import com.synapsemusic.dev2.R

/** 4x2-Variante des Miniplayer-Widgets (großes Cover, zweizeilige Titel). */
class SynapseWidgetProvider4x2 : SynapseWidgetProvider() {
    override fun widgetLayoutRes(): Int = R.layout.widget_miniplayer_4x2
}

/** 2x2-Variante des Miniplayer-Widgets (kompakt, Cover oben / Steuerung unten). */
class SynapseWidgetProvider2x2 : SynapseWidgetProvider() {
    override fun widgetLayoutRes(): Int = R.layout.widget_miniplayer_2x2
}
