package com.vincenthzr.locationspoofer.ui.screen.gps

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/**
 * 应用私有目录里的 JSON 编解码。只描述本任务自己的真实 GPS 轨迹格式，不碰旧 Room 数据。
 */
internal object GpsTrackJson {
    const val FORMAT_VERSION = 1

    fun encodeRecord(record: GpsTrackRecord): String {
        return buildJsonObject {
            put("formatVersion", record.formatVersion)
            put("id", record.id)
            put("name", record.name)
            put("startedAtMs", record.startedAtMs)
            put("savedAtMs", record.savedAtMs)
            put("durationMs", record.durationMs)
            put("source", record.source)
            put("coordinateSystem", record.coordinateSystem)
            put("mockedDuringRecording", record.mockedDuringRecording)
            put("points", pointsToJson(record.points))
        }.toString()
    }

    fun decodeRecord(raw: String): GpsTrackRecord? {
        return try {
            val element = Json.parseToJsonElement(raw)
            val json = element as? JsonObject ?: return null
            if (json["formatVersion"]?.jsonPrimitive?.int != FORMAT_VERSION) return null

            val points = decodePoints(json["points"] as? JsonArray ?: return null) ?: return null
            val record = GpsTrackRecord(
                id = json["id"]?.jsonPrimitive?.content ?: return null,
                name = json["name"]?.jsonPrimitive?.content ?: return null,
                startedAtMs = points.first().timestampMs,
                savedAtMs = json["savedAtMs"]?.jsonPrimitive?.long ?: return null,
                durationMs = GpsTrackPolicy.durationMs(points),
                points = points,
                source = json["source"]?.jsonPrimitive?.content ?: return null,
                coordinateSystem = json["coordinateSystem"]?.jsonPrimitive?.content ?: return null,
                mockedDuringRecording = json["mockedDuringRecording"]?.jsonPrimitive?.boolean ?: return null,
                formatVersion = FORMAT_VERSION
            )
            if (!GpsTrackPolicy.validateRecord(record)) null else record
        } catch (e: Exception) {
            null
        }
    }

    fun encodeDraft(draft: GpsTrackDraft): String {
        return buildJsonObject {
            put("formatVersion", FORMAT_VERSION)
            put("createdAtMs", draft.createdAtMs)
            put("updatedAtMs", draft.updatedAtMs)
            put("points", pointsToJson(draft.points))
        }.toString()
    }

    fun decodeDraft(raw: String): GpsTrackDraft? {
        return try {
            val element = Json.parseToJsonElement(raw)
            val json = element as? JsonObject ?: return null
            if (json["formatVersion"]?.jsonPrimitive?.int != FORMAT_VERSION) return null

            val points = decodePoints(json["points"] as? JsonArray ?: return null) ?: return null
            if (GpsTrackPolicy.validatePoints(points, 1) != null) return null

            val createdAt = json["createdAtMs"]?.jsonPrimitive?.long ?: return null
            val updatedAt = json["updatedAtMs"]?.jsonPrimitive?.long ?: return null
            if (createdAt <= 0L || updatedAt <= 0L) return null
            GpsTrackDraft(createdAtMs = createdAt, updatedAtMs = updatedAt, points = points)
        } catch (e: Exception) {
            null
        }
    }

    private fun pointsToJson(points: List<GpsTrackPoint>): JsonArray {
        return buildJsonArray {
            points.forEach { point ->
                add(
                    buildJsonObject {
                        put("latitude", point.latitude)
                        put("longitude", point.longitude)
                        put("timestampMs", point.timestampMs)
                        put("accuracyMeters", point.accuracyMeters)
                        put("provider", point.provider)
                    }
                )
            }
        }
    }

    private fun decodePoints(array: JsonArray): List<GpsTrackPoint>? {
        if (array.isEmpty()) return null
        val points = ArrayList<GpsTrackPoint>(array.size)
        for (element in array) {
            val json = element as? JsonObject ?: return null
            points.add(
                GpsTrackPoint(
                    latitude = json["latitude"]?.jsonPrimitive?.double ?: return null,
                    longitude = json["longitude"]?.jsonPrimitive?.double ?: return null,
                    timestampMs = json["timestampMs"]?.jsonPrimitive?.long ?: return null,
                    accuracyMeters = (json["accuracyMeters"]?.jsonPrimitive?.double ?: return null).toFloat(),
                    provider = json["provider"]?.jsonPrimitive?.content ?: return null
                )
            )
        }
        return points
    }
}
