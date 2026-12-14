package com.daykit.feature.eventlight.data

import android.content.Context
import com.daykit.core.backup.BackupContributor
import com.daykit.core.backup.BackupToolKeys
import org.json.JSONObject

class EventLightBackupContributor(private val context: Context) : BackupContributor {
    override val toolKey = BackupToolKeys.EVENT_LIGHT
    override val schemaVersion = 2

    override suspend fun exportJson(): JSONObject {
        val s = EventLightStore.get(context)
        return JSONObject()
            .put("thicknessDp", s.thicknessDp.toDouble())
            .put("colorTemp", s.colorTemp.toDouble())
    }

    override suspend fun importJson(payload: JSONObject) {
        // Parse everything before writing, and never start an overlay as a side effect of restore.
        // Accept v1 backups (which omitted colorTemp and allowed wider thicknessDp bounds) so
        // pre-1.4.0 archives remain verifiable and restorable.
        val rawThickness = payload.getDouble("thicknessDp").toFloat()
        val colorTemp = if (payload.has("colorTemp") && !payload.isNull("colorTemp")) {
            payload.getDouble("colorTemp").toFloat()
        } else {
            EVENT_LIGHT_DEFAULT_COLOR_TEMP
        }
        require(
            rawThickness.isFinite() &&
                rawThickness > 0f &&
                colorTemp.isFinite() &&
                colorTemp in 0f..1f,
        ) { "Invalid Event Light settings" }
        val thickness = rawThickness.coerceIn(EVENT_LIGHT_MIN_THICKNESS_DP, EVENT_LIGHT_MAX_THICKNESS_DP)
        EventLightStore.setThickness(context, thickness)
        EventLightStore.setColorTemp(context, colorTemp)
    }
}
