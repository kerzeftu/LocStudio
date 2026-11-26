package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.math.abs

/**
 * v1 现场采集 JSONL 编解码与校验。
 *
 * 这个文件刻意不依赖任何 Android 类，便于在 JVM 上单独编译测试。
 * 行协议见 `.harness/runs/atlas-interaction/tasks.md:19`：
 * 第一行必须是 session 元数据行，其后每行是一条观测或一个 GPS 点。
 */

internal const val ATLAS_CAPTURE_FORMAT = "locstudio-field-capture"
internal const val ATLAS_CAPTURE_VERSION = 1
internal const val ATLAS_CAPTURE_MAX_NAME_CODE_POINTS = 40
internal const val ATLAS_CAPTURE_MAX_FILE_BYTES = 16L * 1024L * 1024L

internal const val ATLAS_GPS_MAX_ACCURACY_METERS = 50f
internal const val ATLAS_GPS_MAX_SAMPLE_AGE_MS = 10_000L
internal const val ATLAS_GPS_MAX_FUTURE_SKEW_MS = 60_000L

/** 观测与最近一个有效 GPS 点的时间窗。超出就不写 pointId，绝不补造关联。 */
internal const val ATLAS_OBSERVATION_ASSOCIATION_WINDOW_MS = 120_000L

internal const val ATLAS_WIFI_STALE_AFTER_MS = 5L * 60_000L
internal const val ATLAS_BLUETOOTH_STALE_AFTER_MS = 5L * 60_000L

internal const val ATLAS_WIFI_SCAN_INTERVAL_MS = 60_000L
internal const val ATLAS_WIFI_SCAN_SETTLE_MS = 3_000L
internal const val ATLAS_BLUETOOTH_SCAN_DURATION_MS = 6_000L
internal const val ATLAS_BLUETOOTH_SCAN_INTERVAL_MS = 60_000L
internal const val ATLAS_CELL_SCAN_INTERVAL_MS = 60_000L
internal const val ATLAS_LOCATION_REQUEST_INTERVAL_MS = 1_000L

internal val ATLAS_TIMESTAMP_SOURCES = setOf("observation", "receive", "fix")
internal val ATLAS_OBSERVATION_TYPES = setOf("wifi", "bluetooth", "cell")

internal fun canonicalAtlasUuid(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    val uuid = runCatching { UUID.fromString(text) }.getOrNull() ?: return null
    val canonical = uuid.toString()
    return if (text.equals(canonical, ignoreCase = true)) canonical else null
}

/** 返回修剪后的名字；空、过长或含换行的名字返回 null。 */
internal fun normalizeAtlasCaptureName(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.codePointCount(0, trimmed.length) > ATLAS_CAPTURE_MAX_NAME_CODE_POINTS) return null
    if (trimmed.any { it == '\n' || it == '\r' || it == '\t' }) return null
    return trimmed
}

internal fun buildAtlasSessionHeader(
    sessionId: String,
    timestampMs: Long,
    name: String
): String {
    val id = canonicalAtlasUuid(sessionId) ?: error("sessionId is not a UUID")
    val safeName = normalizeAtlasCaptureName(name) ?: error("capture name is invalid")
    return buildJsonObject {
        put("type", "session")
        put("format", ATLAS_CAPTURE_FORMAT)
        put("version", ATLAS_CAPTURE_VERSION)
        put("sessionId", id)
        put("timestamp", timestampMs)
        put("name", safeName)
    }.toString()
}

internal fun buildAtlasGpsRecord(
    sessionId: String,
    pointId: String,
    timestampMs: Long,
    latitude: Double,
    longitude: Double,
    accuracyMeters: Float,
    provider: String,
    speedMps: Float? = null,
    altitudeMeters: Double? = null,
    bearingDegrees: Float? = null
): String {
    val id = canonicalAtlasUuid(sessionId) ?: error("sessionId is not a UUID")
    require(latitude.isFinite() && latitude in -90.0..90.0) { "latitude out of range" }
    require(longitude.isFinite() && longitude in -180.0..180.0) { "longitude out of range" }
    require(accuracyMeters.isFinite() && accuracyMeters >= 0f) { "accuracy invalid" }
    return buildJsonObject {
        put("type", "gps")
        put("sessionId", id)
        put("timestamp", timestampMs)
        put("pointId", pointId)
        put("lat", latitude)
        put("lng", longitude)
        put("accuracyMeters", accuracyMeters.toDouble())
        put("provider", provider)
        put("datum", "WGS84")
        put("sourceStatus", "ok")
        if (speedMps != null && speedMps.isFinite() && speedMps >= 0f) {
            put("speedMps", speedMps.toDouble())
        }
        if (altitudeMeters != null && altitudeMeters.isFinite()) {
            put("altitudeMeters", altitudeMeters)
        }
        if (bearingDegrees != null && bearingDegrees.isFinite() && bearingDegrees in 0f..360f) {
            put("bearingDegrees", bearingDegrees.toDouble())
        }
    }.toString()
}

/**
 * 观测行。payload 由各来源提供；保留字段覆盖 payload 中的同名字段，
 * 避免来源数据破坏协议必需字段。
 */
internal fun buildAtlasObservationRecord(
    sessionId: String,
    type: String,
    timestampMs: Long,
    timestampSource: String,
    stale: Boolean,
    batchId: String,
    pointId: String?,
    payload: JsonObject
): String {
    val id = canonicalAtlasUuid(sessionId) ?: error("sessionId is not a UUID")
    require(type in ATLAS_OBSERVATION_TYPES) { "unsupported observation type" }
    require(timestampSource in ATLAS_TIMESTAMP_SOURCES) { "unsupported timestamp source" }
    require(batchId.isNotBlank()) { "batchId is blank" }
    return buildJsonObject {
        // 先放来源字段，后面写协议字段，保持 fixed protocol 不被扩展 payload 改写。
        payload.forEach { (key, value) -> put(key, value) }
        put("type", type)
        put("sessionId", id)
        put("timestamp", timestampMs)
        put("observedAt", timestampMs)
        put("timestampSource", timestampSource)
        put("stale", stale)
        put("batchId", batchId)
        if (pointId != null && pointId.isNotBlank()) put("pointId", pointId)
        put("sourceStatus", if (stale) "stale" else "ok")
    }.toString()
}

internal fun associateAtlasPointId(
    gpsPointId: String?,
    gpsTimestampMs: Long?,
    observationTimestampMs: Long,
    windowMs: Long = ATLAS_OBSERVATION_ASSOCIATION_WINDOW_MS
): String? {
    if (gpsPointId.isNullOrBlank() || gpsTimestampMs == null) return null
    val delta = observationTimestampMs - gpsTimestampMs
    if (abs(delta) > windowMs) return null
    return gpsPointId
}

internal fun isAtlasObservationStale(
    observedAtMs: Long,
    nowMs: Long,
    thresholdMs: Long
): Boolean {
    if (observedAtMs <= 0L) return true
    if (observedAtMs - nowMs > ATLAS_GPS_MAX_FUTURE_SKEW_MS) return true
    return nowMs - observedAtMs > thresholdMs
}

internal enum class AtlasGpsRejection {
    NONE,
    MOCK,
    NOT_GPS,
    MOCK_TIMESTAMP,
    INVALID,
    NO_ACCURACY,
    INACCURATE,
    STALE,
    FUTURE,
    OUT_OF_ORDER
}

internal data class AtlasGpsSample(
    val provider: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val elapsedRealtimeNanos: Long,
    val accuracyMeters: Float?,
    val isMock: Boolean
)

/**
 * 真实 GPS 采样判定。Android 分支（isMock/isFromMockProvider）由调用方处理，
 * 这里只做纯逻辑判定，方便 JVM 自测。
 */
internal fun evaluateAtlasGpsSample(
    sample: AtlasGpsSample,
    nowWallMs: Long,
    nowElapsedRealtimeNanos: Long,
    lastAcceptedTimestampMs: Long?
): AtlasGpsRejection {
    if (sample.isMock) return AtlasGpsRejection.MOCK
    if (sample.provider != "gps") return AtlasGpsRejection.NOT_GPS
    if (sample.elapsedRealtimeNanos <= 0L) return AtlasGpsRejection.MOCK_TIMESTAMP
    if (sample.timestampMs <= 0L) return AtlasGpsRejection.INVALID
    if (!sample.latitude.isFinite() || sample.latitude !in -90.0..90.0) {
        return AtlasGpsRejection.INVALID
    }
    if (!sample.longitude.isFinite() || sample.longitude !in -180.0..180.0) {
        return AtlasGpsRejection.INVALID
    }
    val accuracy = sample.accuracyMeters
    if (accuracy == null || !accuracy.isFinite() || accuracy <= 0f) {
        return AtlasGpsRejection.NO_ACCURACY
    }
    if (accuracy > ATLAS_GPS_MAX_ACCURACY_METERS) return AtlasGpsRejection.INACCURATE

    val ageNanos = nowElapsedRealtimeNanos - sample.elapsedRealtimeNanos
    if (ageNanos < -5_000_000_000L) return AtlasGpsRejection.INVALID
    if (ageNanos > ATLAS_GPS_MAX_SAMPLE_AGE_MS * 1_000_000L) {
        return AtlasGpsRejection.STALE
    }
    if (sample.timestampMs - nowWallMs > ATLAS_GPS_MAX_FUTURE_SKEW_MS) {
        return AtlasGpsRejection.FUTURE
    }
    if (lastAcceptedTimestampMs != null && sample.timestampMs <= lastAcceptedTimestampMs) {
        return AtlasGpsRejection.OUT_OF_ORDER
    }
    return AtlasGpsRejection.NONE
}

internal data class AtlasJsonValidation(
    val valid: Boolean,
    val error: String?,
    val sessionId: String?,
    val name: String?,
    val gpsCount: Int,
    val observationCount: Int
) {
    companion object {
        fun invalid(message: String) = AtlasJsonValidation(
            valid = false,
            error = message,
            sessionId = null,
            name = null,
            gpsCount = 0,
            observationCount = 0
        )
    }
}

/**
 * 发布前完整重读校验：文件名对应的 UUID、首行 header、每行 sessionId、
 * 必需字段、GPS 时间严格递增、至少一个真实 GPS 点。
 */
internal fun validateAtlasSessionJsonl(
    text: String,
    expectedSessionId: String? = null
): AtlasJsonValidation {
    if (text.isBlank()) return AtlasJsonValidation.invalid("empty file")
    if (text.toByteArray(Charsets.UTF_8).size.toLong() > ATLAS_CAPTURE_MAX_FILE_BYTES) {
        return AtlasJsonValidation.invalid("file too large")
    }

    val rawLines = text.split('\n')
    var end = rawLines.size
    while (end > 0 && rawLines[end - 1].isEmpty()) end--
    if (end == 0) return AtlasJsonValidation.invalid("empty file")

    var headerId: String? = null
    var headerName: String? = null
    var gpsCount = 0
    var observationCount = 0
    var lastGpsTimestamp: Long? = null
    val pointIds = mutableSetOf<String>()

    for (index in 0 until end) {
        val line = rawLines[index].trimEnd('\r')
        if (line.isBlank()) return AtlasJsonValidation.invalid("blank line ${index + 1}")
        val element = try {
            Json.parseToJsonElement(line)
        } catch (t: Exception) {
            return AtlasJsonValidation.invalid("malformed json on line ${index + 1}")
        }
        val obj = element as? JsonObject
            ?: return AtlasJsonValidation.invalid("non-object line ${index + 1}")

        if (index == 0) {
            val type = obj.stringField("type")
            if (type != "session") return AtlasJsonValidation.invalid("first line is not session")
            if (obj.stringField("format") != ATLAS_CAPTURE_FORMAT) {
                return AtlasJsonValidation.invalid("unsupported format")
            }
            if (obj.numberInt("version") != ATLAS_CAPTURE_VERSION) {
                return AtlasJsonValidation.invalid("unsupported version")
            }
            val id = canonicalAtlasUuid(obj.stringField("sessionId"))
                ?: return AtlasJsonValidation.invalid("invalid session id")
            val timestamp = obj.numberLong("timestamp")
                ?: return AtlasJsonValidation.invalid("invalid session timestamp")
            if (timestamp <= 0L) return AtlasJsonValidation.invalid("invalid session timestamp")
            val name = normalizeAtlasCaptureName(obj.stringField("name").orEmpty())
                ?: return AtlasJsonValidation.invalid("invalid session name")
            if (expectedSessionId != null && id != canonicalAtlasUuid(expectedSessionId)) {
                return AtlasJsonValidation.invalid("session id does not match file name")
            }
            headerId = id
            headerName = name
            continue
        }

        val type = obj.stringField("type")
            ?: return AtlasJsonValidation.invalid("missing type on line ${index + 1}")
        val id = canonicalAtlasUuid(obj.stringField("sessionId"))
            ?: return AtlasJsonValidation.invalid("invalid session id on line ${index + 1}")
        if (id != headerId) {
            return AtlasJsonValidation.invalid("session id mismatch on line ${index + 1}")
        }
        val timestamp = obj.numberLong("timestamp")
            ?: return AtlasJsonValidation.invalid("invalid timestamp on line ${index + 1}")
        if (timestamp <= 0L) {
            return AtlasJsonValidation.invalid("invalid timestamp on line ${index + 1}")
        }

        when (type) {
            "gps" -> {
                val pointId = obj.stringField("pointId")
                if (pointId.isNullOrBlank()) {
                    return AtlasJsonValidation.invalid("missing pointId on line ${index + 1}")
                }
                if (!pointIds.add(pointId)) {
                    return AtlasJsonValidation.invalid("duplicate pointId on line ${index + 1}")
                }
                val lat = obj.numberDouble("lat")
                    ?: return AtlasJsonValidation.invalid("invalid lat on line ${index + 1}")
                val lng = obj.numberDouble("lng")
                    ?: return AtlasJsonValidation.invalid("invalid lng on line ${index + 1}")
                if (!lat.isFinite() || lat !in -90.0..90.0) {
                    return AtlasJsonValidation.invalid("lat out of range on line ${index + 1}")
                }
                if (!lng.isFinite() || lng !in -180.0..180.0) {
                    return AtlasJsonValidation.invalid("lng out of range on line ${index + 1}")
                }
                val accuracy = obj.numberDouble("accuracyMeters")
                    ?: return AtlasJsonValidation.invalid("invalid accuracy on line ${index + 1}")
                if (!accuracy.isFinite() || accuracy < 0.0) {
                    return AtlasJsonValidation.invalid("invalid accuracy on line ${index + 1}")
                }
                if (accuracy > ATLAS_GPS_MAX_ACCURACY_METERS) {
                    return AtlasJsonValidation.invalid("accuracy too weak on line ${index + 1}")
                }
                if (obj.stringField("provider") != "gps") {
                    return AtlasJsonValidation.invalid("non-gps provider on line ${index + 1}")
                }
                val previous = lastGpsTimestamp
                if (previous != null && timestamp <= previous) {
                    return AtlasJsonValidation.invalid("gps timestamps not increasing")
                }
                lastGpsTimestamp = timestamp
                gpsCount++
            }

            in ATLAS_OBSERVATION_TYPES -> {
                val batchId = obj.stringField("batchId")
                if (batchId.isNullOrBlank()) {
                    return AtlasJsonValidation.invalid("missing batchId on line ${index + 1}")
                }
                val source = obj.stringField("timestampSource")
                if (source == null || source !in ATLAS_TIMESTAMP_SOURCES) {
                    return AtlasJsonValidation.invalid("invalid timestampSource on line ${index + 1}")
                }
                val stale = obj.booleanField("stale")
                    ?: return AtlasJsonValidation.invalid("invalid stale flag on line ${index + 1}")
                val observedAt = obj.numberLong("observedAt")
                if (observedAt != null && observedAt != timestamp) {
                    return AtlasJsonValidation.invalid("observedAt mismatch on line ${index + 1}")
                }
                val pointId = obj.stringField("pointId")
                if (pointId != null && pointId.isBlank()) {
                    return AtlasJsonValidation.invalid("blank pointId on line ${index + 1}")
                }
                // stale 观测绝不允许伪装成与某个 GPS 点关联。
                if (stale && pointId != null) {
                    return AtlasJsonValidation.invalid("stale observation is associated on line ${index + 1}")
                }
                // 关联只能指向已经写下的真实 GPS 点，不能凭空补充或前向引用。
                if (pointId != null && pointId !in pointIds) {
                    return AtlasJsonValidation.invalid("unknown associated pointId on line ${index + 1}")
                }
                observationCount++
            }

            else -> return AtlasJsonValidation.invalid("unknown record type on line ${index + 1}")
        }
    }

    if (headerId == null) return AtlasJsonValidation.invalid("missing header")
    if (gpsCount < 1) return AtlasJsonValidation.invalid("session has no true GPS point")
    return AtlasJsonValidation(
        valid = true,
        error = null,
        sessionId = headerId,
        name = headerName,
        gpsCount = gpsCount,
        observationCount = observationCount
    )
}

private fun JsonObject.stringField(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (!primitive.isString) return null
    return primitive.content
}

private fun JsonObject.numberLong(key: String): Long? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.longOrNull
}

private fun JsonObject.numberInt(key: String): Int? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.intOrNull
}

private fun JsonObject.numberDouble(key: String): Double? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.doubleOrNull
}

private fun JsonObject.booleanField(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.booleanOrNull
}
