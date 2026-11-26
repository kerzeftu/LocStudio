package com.vincenthzr.locationspoofer.ui.screen.gps

import com.vincenthzr.locationspoofer.utils.CoordinateUtils.LatLng
import com.vincenthzr.locationspoofer.utils.GeoMath
import kotlin.math.cos
import kotlin.math.min

/** 单个定位样本被拒绝的原因。 */
internal enum class GpsRejectReason {
    NOT_GPS,
    MOCK,
    STALE,
    OUT_OF_ORDER,
    INACCURATE,
    INVALID
}

internal data class GpsAcceptance(
    val accepted: Boolean,
    val reason: GpsRejectReason? = null
)

internal enum class GpsValidationError {
    INVALID_NAME,
    NAME_TOO_LONG,
    TOO_FEW_POINTS,
    INVALID_POINTS,
    INVALID_RECORD
}

internal data class GpsPoint2D(val x: Float, val y: Float)

/**
 * 真实 GPS 轨迹的纯逻辑：采样过滤、保存前校验、距离 / 配速、预览投影。
 * 这里不依赖 Android，方便在开发机上单独编译自测。
 */
internal object GpsTrackPolicy {
    const val SOURCE_REAL_GPS = "real_gps"
    const val DATUM_WGS84 = "WGS84"
    const val GPS_PROVIDER = "gps"
    const val MIN_SAVE_POINTS = 2
    const val MAX_NAME_CODE_POINTS = 20
    const val MAX_ACCURACY_METERS = 50f
    const val MAX_SAMPLE_AGE_MS = 10_000L
    const val MAX_FUTURE_SKEW_MS = 60_000L

    /**
     * 只接受来自 GPS_PROVIDER 的新鲜、顺序、精度足够的点。
     * isMock 由记录层按 API 26 / 31 的不同系统标记计算后传入。
     */
    fun evaluateCandidate(
        latitude: Double,
        longitude: Double,
        timestampMs: Long,
        accuracyMeters: Float,
        provider: String?,
        isMock: Boolean,
        nowMs: Long,
        lastAcceptedTimestampMs: Long?
    ): GpsAcceptance {
        if (provider != GPS_PROVIDER) {
            return GpsAcceptance(false, GpsRejectReason.NOT_GPS)
        }
        if (isMock) {
            return GpsAcceptance(false, GpsRejectReason.MOCK)
        }
        if (!latitude.isFinite() || !longitude.isFinite()) {
            return GpsAcceptance(false, GpsRejectReason.INVALID)
        }
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return GpsAcceptance(false, GpsRejectReason.INVALID)
        }
        if (timestampMs <= 0L || timestampMs > nowMs + MAX_FUTURE_SKEW_MS) {
            return GpsAcceptance(false, GpsRejectReason.INVALID)
        }
        if (nowMs - timestampMs > MAX_SAMPLE_AGE_MS) {
            return GpsAcceptance(false, GpsRejectReason.STALE)
        }
        if (lastAcceptedTimestampMs != null && timestampMs <= lastAcceptedTimestampMs) {
            return GpsAcceptance(false, GpsRejectReason.OUT_OF_ORDER)
        }
        if (!accuracyMeters.isFinite() || accuracyMeters < 0f || accuracyMeters > MAX_ACCURACY_METERS) {
            return GpsAcceptance(false, GpsRejectReason.INACCURATE)
        }
        return GpsAcceptance(true)
    }

    fun validateName(rawName: String): GpsValidationError? {
        val name = rawName.trim()
        if (name.isEmpty()) return GpsValidationError.INVALID_NAME
        if (name.codePointCount(0, name.length) > MAX_NAME_CODE_POINTS) {
            return GpsValidationError.NAME_TOO_LONG
        }
        return null
    }

    fun isValidPoint(point: GpsTrackPoint): Boolean {
        return point.provider == GPS_PROVIDER &&
            point.latitude.isFinite() &&
            point.longitude.isFinite() &&
            point.latitude in -90.0..90.0 &&
            point.longitude in -180.0..180.0 &&
            point.timestampMs > 0L &&
            point.accuracyMeters.isFinite() &&
            point.accuracyMeters >= 0f &&
            point.accuracyMeters <= MAX_ACCURACY_METERS
    }

    /** 保存记录 / 草稿时逐点校验，并要求时间戳严格递增（排除倒序与重复）。 */
    fun validatePoints(points: List<GpsTrackPoint>, minimum: Int): GpsValidationError? {
        if (points.size < minimum) return GpsValidationError.TOO_FEW_POINTS
        var previousTimestamp = Long.MIN_VALUE
        for (point in points) {
            if (!isValidPoint(point)) return GpsValidationError.INVALID_POINTS
            if (point.timestampMs <= previousTimestamp) return GpsValidationError.INVALID_POINTS
            previousTimestamp = point.timestampMs
        }
        return null
    }

    fun validateForSave(
        name: String,
        points: List<GpsTrackPoint>,
        mockedDuringRecording: Boolean
    ): GpsValidationError? {
        validateName(name)?.let { return it }
        if (mockedDuringRecording) return GpsValidationError.INVALID_RECORD
        return validatePoints(points, MIN_SAVE_POINTS)
    }

    fun validateRecord(record: GpsTrackRecord): Boolean {
        if (record.formatVersion != GpsTrackJson.FORMAT_VERSION) return false
        if (record.id.isBlank() || record.id.length > 64) return false
        if (record.source != SOURCE_REAL_GPS) return false
        if (record.coordinateSystem != DATUM_WGS84) return false
        if (record.savedAtMs <= 0L) return false
        if (validateForSave(record.name, record.points, record.mockedDuringRecording) != null) return false
        if (record.startedAtMs != record.points.first().timestampMs) return false
        if (record.durationMs != durationMs(record.points)) return false
        return true
    }

    fun durationMs(points: List<GpsTrackPoint>): Long {
        if (points.size < 2) return 0L
        return (points.last().timestampMs - points.first().timestampMs).coerceAtLeast(0L)
    }

    fun distanceMeters(points: List<GpsTrackPoint>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            total += GeoMath.distance(
                LatLng(previous.latitude, previous.longitude),
                LatLng(current.latitude, current.longitude)
            )
        }
        return total
    }

    fun paceSecondsPerKm(points: List<GpsTrackPoint>): Double? {
        val duration = durationMs(points)
        val distance = distanceMeters(points)
        if (duration <= 0L || distance < 1.0) return null
        return (duration / 1000.0) / (distance / 1000.0)
    }

    /**
     * 把点序列按等比例投影到画布内。经度按平均纬度做 cos 修正，纬度大的一端在上方。
     */
    fun project(
        points: List<GpsTrackPoint>,
        width: Float,
        height: Float,
        padding: Float
    ): List<GpsPoint2D> {
        if (points.isEmpty() || width <= 0f || height <= 0f) return emptyList()
        if (points.size == 1) return listOf(GpsPoint2D(width / 2f, height / 2f))

        val usableWidth = (width - padding * 2f).coerceAtLeast(1f)
        val usableHeight = (height - padding * 2f).coerceAtLeast(1f)
        val meanLatitude = points.sumOf { it.latitude } / points.size
        val longitudeScale = cos(Math.toRadians(meanLatitude)).coerceIn(0.1, 1.0)

        val xs = points.map { it.longitude * longitudeScale }
        val ys = points.map { it.latitude }
        val minX = xs.minOrNull() ?: 0.0
        val maxX = xs.maxOrNull() ?: 0.0
        val minY = ys.minOrNull() ?: 0.0
        val maxY = ys.maxOrNull() ?: 0.0

        val spanX = (maxX - minX).coerceAtLeast(1e-9)
        val spanY = (maxY - minY).coerceAtLeast(1e-9)
        val scale = min(usableWidth / spanX, usableHeight / spanY).toFloat()
        val usedWidth = spanX.toFloat() * scale
        val usedHeight = spanY.toFloat() * scale
        val offsetX = padding + (usableWidth - usedWidth) / 2f

        // 纬度越高越靠上，所以 y 使用 maxY - latitude。
        val offsetY = padding + (usableHeight - usedHeight) / 2f
        return points.indices.map { index ->
            val x = offsetX + (xs[index] - minX).toFloat() * scale
            // 当所有点纬度相同（usedHeight 接近 0）时，让点落在垂直中央。
            val y = if (usedHeight < 0.5f) {
                height / 2f
            } else {
                offsetY + (maxY - ys[index]).toFloat() * scale
            }
            GpsPoint2D(x = x, y = y)
        }
    }
}
