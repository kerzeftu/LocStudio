package com.vincenthzr.locationspoofer.ui.screen.gps

/**
 * 一条真实 GPS 采样点。经纬度固定按 WGS-84 保存，时间戳来自系统 Location。
 */
internal data class GpsTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracyMeters: Float,
    val provider: String
)

/**
 * 一次已保存的真实 GPS 轨迹。
 *
 * 注意：这里只代表“前台真实 GPS”来源，不能和已有的环境采集路线、模拟路线混用。
 */
internal data class GpsTrackRecord(
    val id: String,
    val name: String,
    val startedAtMs: Long,
    val savedAtMs: Long,
    val durationMs: Long,
    val points: List<GpsTrackPoint>,
    val source: String = GpsTrackPolicy.SOURCE_REAL_GPS,
    val coordinateSystem: String = GpsTrackPolicy.DATUM_WGS84,
    val mockedDuringRecording: Boolean = false,
    val formatVersion: Int = GpsTrackJson.FORMAT_VERSION
)

/**
 * 自动停止后暂存在应用私有目录的未保存采样，用于跨旋转 / 进程重开恢复待保存状态。
 */
internal data class GpsTrackDraft(
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val points: List<GpsTrackPoint>
)
