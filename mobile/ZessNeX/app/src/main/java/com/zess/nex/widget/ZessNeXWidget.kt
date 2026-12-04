package com.zess.nex.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.unit.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.background
import androidx.glance.cornerRadius
import androidx.glance.layout.defaultWeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.zess.nex.PowerActionActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val KEY_POWER_ON = booleanPreferencesKey("power_on")
private val KEY_STATE_KNOWN = booleanPreferencesKey("state_known")
private val KEY_ONLINE = booleanPreferencesKey("online")
private val KEY_FEEDBACK = booleanPreferencesKey("feedback_ready")
private val KEY_LABEL = stringPreferencesKey("label")
private val KEY_STATUS = stringPreferencesKey("status")

class ZessNeXWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val state = currentState<Preferences>()
            val online = state[KEY_ONLINE] ?: false
            val known = state[KEY_STATE_KNOWN] ?: false
            val feedback = state[KEY_FEEDBACK] ?: false
            val isOn = state[KEY_POWER_ON] ?: false
            val label = state[KEY_LABEL] ?: "Alimentare casă"
            val status = state[KEY_STATUS] ?: when {
                !online -> "OFFLINE"
                !feedback || !known -> "STARE NECUNOSCUTĂ"
                isOn -> "PORNIT"
                else -> "OPRIT"
            }
            val enabled = online && feedback && known

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFF211B20)))
                    .cornerRadius(18.dp)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "Zess NeX",
                            style = TextStyle(color = ColorProvider(Color(0xFFFFE7D2)), fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = label,
                            style = TextStyle(color = ColorProvider(Color(0xFFD8C8BC))),
                        )
                        Text(
                            text = status,
                            style = TextStyle(
                                color = ColorProvider(
                                    when {
                                        !online || !enabled -> Color(0xFFE5B078)
                                        isOn -> Color(0xFF77C99A)
                                        else -> Color(0xFFD8C8BC)
                                    },
                                ),
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Box(
                        modifier = GlanceModifier
                            .padding(start = 8.dp)
                            .size(56.dp, 32.dp)
                            .background(
                                ColorProvider(
                                    if (isOn && enabled) Color(0xFF9A4A35) else Color(0xFF61545A),
                                ),
                            )
                            .cornerRadius(18.dp)
                            .clickable(actionStartActivity<PowerActionActivity>()),
                        contentAlignment = if (isOn && enabled) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .padding(4.dp)
                                .size(24.dp)
                                .background(ColorProvider(Color(0xFFFFE7D2)))
                                .cornerRadius(12.dp),
                        ) {}
                    }
                }
            }
        }
    }
}

class ZessNeXWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ZessNeXWidget()
}

object ZessNeXWidgetState {
    suspend fun update(
        context: Context,
        label: String,
        actualState: Boolean?,
        online: Boolean,
        feedbackReady: Boolean,
        status: String,
    ) = withContext(Dispatchers.IO) {
        val manager = GlanceAppWidgetManager(context)
        val ids = manager.getGlanceIds(ZessNeXWidget::class.java)
        ids.forEach { id ->
            updateAppWidgetState(context, id) { prefs ->
                prefs[KEY_POWER_ON] = actualState == true
                prefs[KEY_STATE_KNOWN] = actualState != null
                prefs[KEY_ONLINE] = online
                prefs[KEY_FEEDBACK] = feedbackReady
                prefs[KEY_LABEL] = label
                prefs[KEY_STATUS] = status
            }
            ZessNeXWidget().update(context, id)
        }
    }
}
