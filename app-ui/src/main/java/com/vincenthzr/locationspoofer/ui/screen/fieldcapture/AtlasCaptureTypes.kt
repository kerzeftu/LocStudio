package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.JsonObject

/** 采集状态机。PREVIEW 是唯一不计入 isEngaged 的打开状态。 */
enum class AtlasCapturePhase {
    CLOSED,
    PREVIEW,
    WAITING,
    RECORDING,
    PAUSED,
    FINISHING,
    SAVING,
    SAVED,
    INTERRUPTED
}

enum class AtlasCapturePauseReason {
    NONE,
    MANUAL,
    BACKGROUND,
    GPS_OFF
}

enum class AtlasCaptureInterruptReason {
    NONE,
    MOCK,
    RUNTIME,
    PERMISSION,
    STORAGE
}

enum class AtlasCaptureIssue {
    NONE,
    RUNTIME_NOT_INACTIVE,
    RUNTIME_CHECKING,
    RUNTIME_UNKNOWN,
    PERMISSION_DENIED,
    GPS_OFF,
    LOCATION_SERVICES_OFF,
    NAME_INVALID,
    NO_GPS_FIX,
    NO_POINTS,
    SAVE_FAILED,
    STORAGE_FAILED
}

enum class AtlasCaptureSource {
    GPS,
    WIFI,
    BLUETOOTH,
    CELL
}

enum class AtlasSourceState {
    READY,
    WAITING,
    ACTIVE,
    PAUSED,
    LIMITED,
    THROTTLED,
    UNAVAILABLE,
    EXCLUDED
}

enum class AtlasSourceDetail {
    NONE,
    PERMISSION,
    HARDWARE_OFF,
    GPS_OFF,
    LOCATION_SERVICES_OFF,
    NO_TELEPHONY,
    NO_SIM,
    NO_BLUETOOTH,
    NO_DATA,
    RATE_LIMITED,
    STALE,
    WEAK_SIGNAL,
    ERROR,
    CONFIRMED_PARTIAL
}

/**
 * 四源各自的状态。UI 必须逐源显示，不能把「部分采集」合并成一个笼统的
 * 「采集中」，否则用户无法判断缺的是哪个来源。
 */
data class AtlasSourceStatus(
    val source: AtlasCaptureSource,
    val state: AtlasSourceState = AtlasSourceState.WAITING,
    val detail: AtlasSourceDetail = AtlasSourceDetail.NONE,
    val count: Int = 0,
    val lastObservedAtMs: Long? = null,
    val staleCount: Int = 0
)

internal data class AtlasGpsPoint(
    val pointId: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracyMeters: Float
)

internal data class AtlasObservation(
    val type: String,
    val timestampMs: Long,
    val timestampSource: String,
    val stale: Boolean,
    val payload: JsonObject
)

internal interface AtlasFieldSourceListener {
    fun onSourceState(
        source: AtlasCaptureSource,
        state: AtlasSourceState,
        detail: AtlasSourceDetail
    )

    fun onObservationBatch(
        source: AtlasCaptureSource,
        observations: List<AtlasObservation>
    )
}

internal object AtlasCapturePermissions {

    fun requiredRuntimePermissions(): Array<String> {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions += Manifest.permission.BLUETOOTH_SCAN
            permissions += Manifest.permission.BLUETOOTH_CONNECT
        }
        return permissions.toTypedArray()
    }

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasFineLocation(context: Context): Boolean =
        isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasCoarseLocation(context: Context): Boolean =
        isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasBluetoothScan(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            isGranted(context, Manifest.permission.BLUETOOTH_SCAN)

    fun hasBluetoothConnect(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            isGranted(context, Manifest.permission.BLUETOOTH_CONNECT)

    fun hasPhoneState(context: Context): Boolean =
        isGranted(context, Manifest.permission.READ_PHONE_STATE)
}

internal fun defaultAtlasSourceStatuses(): List<AtlasSourceStatus> = listOf(
    AtlasSourceStatus(AtlasCaptureSource.GPS),
    AtlasSourceStatus(AtlasCaptureSource.WIFI),
    AtlasSourceStatus(AtlasCaptureSource.BLUETOOTH),
    AtlasSourceStatus(AtlasCaptureSource.CELL)
)
