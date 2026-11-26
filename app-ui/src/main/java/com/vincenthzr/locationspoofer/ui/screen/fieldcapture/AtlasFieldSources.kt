package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * 前台四来源扫描器。只使用公开系统 API，不启动前台服务、不后台扫描。
 *
 * 限频策略：
 * - Wi-Fi：两次 startScan 之间至少 60s，失败/被限频不立即重试。
 * - Bluetooth：单次 6s 扫描 + 至少 60s 间隔；失败不绕过系统限频。
 * - Cell：两次请求之间至少 60s；优先 requestCellInfoUpdate（API 29+）。
 *
 * 观测时间：
 * - Wi-Fi / Bluetooth 使用系统给出的 ScanResult 时间戳（开机后微秒/纳秒）
 *   换算成 epoch ms，并把来源标成 observation；没有时间戳时退回接收时间。
 * - Cell 无法可靠拿到每条 CellInfo 的观测时刻，因此用接收时间并明确标成
 *   receive，绝不伪造成「刚刚观测」。
 */
internal class AtlasFieldSources(
    context: Context,
    private val scope: CoroutineScope,
    private val listener: AtlasFieldSourceListener
) {
    private val appContext = context.applicationContext
    private val jobs = mutableMapOf<AtlasCaptureSource, Job>()

    fun start(plannedSources: Set<AtlasCaptureSource>) {
        stop()
        if (AtlasCaptureSource.WIFI in plannedSources) {
            jobs[AtlasCaptureSource.WIFI] = scope.launch { runWifiLoop() }
        }
        if (AtlasCaptureSource.BLUETOOTH in plannedSources) {
            jobs[AtlasCaptureSource.BLUETOOTH] = scope.launch { runBluetoothLoop() }
        }
        if (AtlasCaptureSource.CELL in plannedSources) {
            jobs[AtlasCaptureSource.CELL] = scope.launch { runCellLoop() }
        }
    }

    fun stop() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    private suspend fun runWifiLoop() {
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifi == null) {
            listener.onSourceState(
                AtlasCaptureSource.WIFI,
                AtlasSourceState.UNAVAILABLE,
                AtlasSourceDetail.HARDWARE_OFF
            )
            return
        }
        while (currentCoroutineContext().isActive) {
            if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
                listener.onSourceState(
                    AtlasCaptureSource.WIFI,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.PERMISSION
                )
                return
            }
            val wifiEnabled = runCatching { wifi.isWifiEnabled }.getOrDefault(false)
            if (!wifiEnabled) {
                listener.onSourceState(
                    AtlasCaptureSource.WIFI,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.HARDWARE_OFF
                )
                return
            }
            if (!isLocationEnabled()) {
                listener.onSourceState(
                    AtlasCaptureSource.WIFI,
                    AtlasSourceState.LIMITED,
                    AtlasSourceDetail.LOCATION_SERVICES_OFF
                )
            }

            val attempt = withContext(Dispatchers.IO) {
                try {
                    val started = wifi.startScan()
                    // 给系统一点时间填充本次 scan 的结果；这不触发新的扫描请求。
                    if (started) delay(ATLAS_WIFI_SCAN_SETTLE_MS)
                    WifiScanAttempt(
                        started = started,
                        results = wifi.scanResults?.toList(),
                        failure = null
                    )
                } catch (t: Throwable) {
                    WifiScanAttempt(started = false, results = null, failure = t)
                }
            }

            val failure = attempt.failure
            if (failure != null) {
                val permissionLost = failure is SecurityException
                listener.onSourceState(
                    AtlasCaptureSource.WIFI,
                    if (permissionLost) AtlasSourceState.UNAVAILABLE else AtlasSourceState.LIMITED,
                    if (permissionLost) AtlasSourceDetail.PERMISSION else AtlasSourceDetail.ERROR
                )
                if (permissionLost) return
            } else {
                val nowWall = System.currentTimeMillis()
                val bootWall = nowWall - SystemClock.elapsedRealtime()
                val observations = attempt.results.orEmpty()
                    .asSequence()
                    .filter { !it.BSSID.isNullOrBlank() }
                    .distinctBy { it.BSSID }
                    .map { result ->
                        val hasSystemTime = result.timestamp > 0L
                        val observedAt = if (hasSystemTime) {
                            bootWall + result.timestamp / 1_000L
                        } else {
                            nowWall
                        }
                        val stale = if (hasSystemTime) {
                            isAtlasObservationStale(
                                observedAt,
                                nowWall,
                                ATLAS_WIFI_STALE_AFTER_MS
                            )
                        } else {
                            false
                        }
                        AtlasObservation(
                            type = "wifi",
                            timestampMs = observedAt,
                            timestampSource = if (hasSystemTime) "observation" else "receive",
                            stale = stale,
                            payload = buildJsonObject {
                                put("bssid", result.BSSID)
                                put("ssid", result.SSID ?: "")
                                put("rssi", result.level)
                                put("frequency", result.frequency)
                            }
                        )
                    }
                    .toList()

                if (observations.isEmpty()) {
                    if (!attempt.started) {
                        listener.onSourceState(
                            AtlasCaptureSource.WIFI,
                            AtlasSourceState.THROTTLED,
                            AtlasSourceDetail.RATE_LIMITED
                        )
                    } else {
                        listener.onSourceState(
                            AtlasCaptureSource.WIFI,
                            AtlasSourceState.LIMITED,
                            AtlasSourceDetail.NO_DATA
                        )
                    }
                } else {
                    listener.onObservationBatch(AtlasCaptureSource.WIFI, observations)
                    if (!attempt.started) {
                        // startScan 被系统限频时不能把旧结果标成新鲜状态。
                        listener.onSourceState(
                            AtlasCaptureSource.WIFI,
                            AtlasSourceState.THROTTLED,
                            AtlasSourceDetail.RATE_LIMITED
                        )
                    } else {
                        listener.onSourceState(
                            AtlasCaptureSource.WIFI,
                            AtlasSourceState.ACTIVE,
                            if (observations.any { it.stale }) {
                                AtlasSourceDetail.STALE
                            } else {
                                AtlasSourceDetail.NONE
                            }
                        )
                    }
                }
            }
            // 无论成功、被限频还是空结果，都等满间隔再发起下一次扫描。
            delay(ATLAS_WIFI_SCAN_INTERVAL_MS)
        }
    }

    private suspend fun runBluetoothLoop() {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        if (adapter == null) {
            listener.onSourceState(
                AtlasCaptureSource.BLUETOOTH,
                AtlasSourceState.UNAVAILABLE,
                AtlasSourceDetail.NO_BLUETOOTH
            )
            return
        }
        while (currentCoroutineContext().isActive) {
            if (!AtlasCapturePermissions.hasBluetoothScan(appContext) ||
                !AtlasCapturePermissions.hasBluetoothConnect(appContext)
            ) {
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.PERMISSION
                )
                return
            }
            val enabled = runCatching { adapter.isEnabled }.getOrElse { failure ->
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    if (failure is SecurityException) {
                        AtlasSourceState.UNAVAILABLE
                    } else {
                        AtlasSourceState.LIMITED
                    },
                    if (failure is SecurityException) {
                        AtlasSourceDetail.PERMISSION
                    } else {
                        AtlasSourceDetail.ERROR
                    }
                )
                return
            }
            if (!enabled) {
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.HARDWARE_OFF
                )
                return
            }
            val scanner = runCatching { adapter.bluetoothLeScanner }.getOrNull()
            if (scanner == null) {
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.NO_BLUETOOTH
                )
                return
            }

            val attempt = scanBluetoothOnce(scanner)
            val failure = attempt.failure
            if (failure != null) {
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    if (failure is SecurityException) {
                        AtlasSourceState.UNAVAILABLE
                    } else {
                        AtlasSourceState.LIMITED
                    },
                    if (failure is SecurityException) {
                        AtlasSourceDetail.PERMISSION
                    } else {
                        AtlasSourceDetail.ERROR
                    }
                )
                if (failure is SecurityException) return
            } else if (attempt.failed) {
                listener.onSourceState(
                    AtlasCaptureSource.BLUETOOTH,
                    if (attempt.errorCode == ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY) {
                        AtlasSourceState.THROTTLED
                    } else {
                        AtlasSourceState.LIMITED
                    },
                    if (attempt.errorCode == ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY) {
                        AtlasSourceDetail.RATE_LIMITED
                    } else {
                        AtlasSourceDetail.ERROR
                    }
                )
            }

            val nowWall = System.currentTimeMillis()
            val bootWall = nowWall - SystemClock.elapsedRealtime()
            val observations = attempt.results
                .asSequence()
                .distinctBy { result -> runCatching { result.device.address }.getOrNull() }
                .mapNotNull { result ->
                    val address = runCatching { result.device.address }.getOrNull()
                    if (address.isNullOrBlank()) return@mapNotNull null
                    val hasSystemTime = result.timestampNanos > 0L
                    val observedAt = if (hasSystemTime) {
                        bootWall + result.timestampNanos / 1_000_000L
                    } else {
                        nowWall
                    }
                    val stale = if (hasSystemTime) {
                        isAtlasObservationStale(
                            observedAt,
                            nowWall,
                            ATLAS_BLUETOOTH_STALE_AFTER_MS
                        )
                    } else {
                        false
                    }
                    val name = runCatching { result.device.name }.getOrNull()
                    AtlasObservation(
                        type = "bluetooth",
                        timestampMs = observedAt,
                        timestampSource = if (hasSystemTime) "observation" else "receive",
                        stale = stale,
                        payload = buildJsonObject {
                            put("address", address)
                            if (!name.isNullOrBlank()) put("name", name)
                            put("rssi", result.rssi)
                            put("connectable", result.isConnectable)
                        }
                    )
                }
                .toList()

            val scanFailed = failure != null || attempt.failed
            if (observations.isEmpty()) {
                if (!scanFailed) {
                    listener.onSourceState(
                        AtlasCaptureSource.BLUETOOTH,
                        AtlasSourceState.LIMITED,
                        AtlasSourceDetail.NO_DATA
                    )
                }
            } else {
                listener.onObservationBatch(AtlasCaptureSource.BLUETOOTH, observations)
                if (!scanFailed) {
                    listener.onSourceState(
                        AtlasCaptureSource.BLUETOOTH,
                        AtlasSourceState.ACTIVE,
                        if (observations.any { it.stale }) {
                            AtlasSourceDetail.STALE
                        } else {
                            AtlasSourceDetail.NONE
                        }
                    )
                }
            }
            delay(ATLAS_BLUETOOTH_SCAN_INTERVAL_MS)
        }
    }

    private suspend fun runCellLoop() {
        val telephony = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        if (telephony == null ||
            !appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY)
        ) {
            listener.onSourceState(
                AtlasCaptureSource.CELL,
                AtlasSourceState.UNAVAILABLE,
                AtlasSourceDetail.NO_TELEPHONY
            )
            return
        }
        while (currentCoroutineContext().isActive) {
            if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
                listener.onSourceState(
                    AtlasCaptureSource.CELL,
                    AtlasSourceState.UNAVAILABLE,
                    AtlasSourceDetail.PERMISSION
                )
                return
            }
            val simState = runCatching { telephony.simState }.getOrNull()
            if (simState == TelephonyManager.SIM_STATE_ABSENT) {
                listener.onSourceState(
                    AtlasCaptureSource.CELL,
                    AtlasSourceState.LIMITED,
                    AtlasSourceDetail.NO_SIM
                )
            }
            val fetch = fetchCells(telephony)
            val failure = fetch.failure
            if (failure != null) {
                val permissionLost = failure is SecurityException
                listener.onSourceState(
                    AtlasCaptureSource.CELL,
                    if (permissionLost) AtlasSourceState.UNAVAILABLE else AtlasSourceState.LIMITED,
                    if (permissionLost) AtlasSourceDetail.PERMISSION else AtlasSourceDetail.ERROR
                )
                if (permissionLost) return
            } else if (fetch.cells.isEmpty()) {
                listener.onSourceState(
                    AtlasCaptureSource.CELL,
                    AtlasSourceState.LIMITED,
                    AtlasSourceDetail.NO_DATA
                )
            } else {
                // CellInfo 没有稳定的公开观测时刻；这里明确用接收时间。
                val receivedAt = System.currentTimeMillis()
                val observations = fetch.cells.mapNotNull { info ->
                    buildCellObservation(info, receivedAt)
                }
                if (observations.isEmpty()) {
                    if (simState != TelephonyManager.SIM_STATE_ABSENT) {
                        listener.onSourceState(
                            AtlasCaptureSource.CELL,
                            AtlasSourceState.LIMITED,
                            AtlasSourceDetail.NO_DATA
                        )
                    }
                } else {
                    listener.onObservationBatch(AtlasCaptureSource.CELL, observations)
                    if (simState != TelephonyManager.SIM_STATE_ABSENT) {
                        listener.onSourceState(
                            AtlasCaptureSource.CELL,
                            AtlasSourceState.ACTIVE,
                            AtlasSourceDetail.NONE
                        )
                    }
                }
            }
            delay(ATLAS_CELL_SCAN_INTERVAL_MS)
        }
    }

    private suspend fun fetchCells(telephony: TelephonyManager): CellFetch {
        return try {
            val cells = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                requestCellInfoUpdate(telephony) ?: telephony.allCellInfo.orEmpty()
            } else {
                telephony.allCellInfo.orEmpty()
            }
            CellFetch(cells, null)
        } catch (t: Throwable) {
            CellFetch(emptyList(), t)
        }
    }

    private suspend fun requestCellInfoUpdate(telephony: TelephonyManager): List<CellInfo>? {
        val result = withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine<List<CellInfo>> { continuation ->
                try {
                    telephony.requestCellInfoUpdate(
                        appContext.mainExecutor,
                        object : TelephonyManager.CellInfoCallback() {
                            override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                if (continuation.isActive) {
                                    continuation.resume(cellInfo.toList())
                                }
                            }

                            override fun onError(errorCode: Int, detail: Throwable?) {
                                if (continuation.isActive) {
                                    continuation.resume(emptyList())
                                }
                            }
                        }
                    )
                } catch (t: Throwable) {
                    if (continuation.isActive) continuation.resume(emptyList())
                }
            }
        }
        return result
    }

    private fun buildCellObservation(info: CellInfo, receivedAtMs: Long): AtlasObservation? {
        val payload = buildJsonObject {
            put("registered", info.isRegistered)
            when (info) {
                is CellInfoLte -> {
                    put("radio", "LTE")
                    val identity = info.cellIdentity
                    // mcc/mnc 的 int 访问器在部分旧版本上不可用；拿不到就不写，不伪造。
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        putMccMnc(identity.mcc, identity.mnc)
                    }
                    putIntIfKnown("tac", identity.tac)
                    putIntIfKnown("ci", identity.ci)
                    putIntIfKnown("pci", identity.pci)
                    putDbm(info.cellSignalStrength.dbm)
                }

                is CellInfoGsm -> {
                    put("radio", "GSM")
                    val identity = info.cellIdentity
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        putMccMnc(identity.mcc, identity.mnc)
                    }
                    putIntIfKnown("lac", identity.lac)
                    putIntIfKnown("cid", identity.cid)
                    putDbm(info.cellSignalStrength.dbm)
                }

                is CellInfoWcdma -> {
                    put("radio", "WCDMA")
                    val identity = info.cellIdentity
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        putMccMnc(identity.mcc, identity.mnc)
                    }
                    putIntIfKnown("lac", identity.lac)
                    putIntIfKnown("cid", identity.cid)
                    putIntIfKnown("psc", identity.psc)
                    putDbm(info.cellSignalStrength.dbm)
                }

                is CellInfoCdma -> {
                    put("radio", "CDMA")
                    val identity = info.cellIdentity
                    putIntIfKnown("networkId", identity.networkId)
                    putIntIfKnown("systemId", identity.systemId)
                    putIntIfKnown("basestationId", identity.basestationId)
                    putDbm(info.cellSignalStrength.dbm)
                }

                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr) {
                        put("radio", "NR")
                        val identity = info.cellIdentity as? CellIdentityNr ?: return null
                        putIntIfKnown("tac", identity.tac)
                        putLongIfKnown("nci", identity.nci)
                        putIntIfKnown("pci", identity.pci)
                        val signal = info.cellSignalStrength as? CellSignalStrengthNr
                        if (signal != null) putDbm(signal.dbm)
                    } else {
                        return null
                    }
                }
            }
        }
        return AtlasObservation(
            type = "cell",
            timestampMs = receivedAtMs,
            timestampSource = "receive",
            stale = false,
            payload = payload
        )
    }

    private fun JsonObjectBuilder.putMccMnc(mcc: Int, mnc: Int) {
        if (mcc in 1..999) put("mcc", mcc)
        if (mnc in 0..999) put("mnc", mnc)
    }

    private fun JsonObjectBuilder.putIntIfKnown(key: String, value: Int) {
        if (value != Int.MAX_VALUE && value != Int.MIN_VALUE) put(key, value)
    }

    private fun JsonObjectBuilder.putLongIfKnown(key: String, value: Long) {
        if (value != Long.MAX_VALUE && value != Long.MIN_VALUE) put(key, value)
    }

    private fun JsonObjectBuilder.putDbm(value: Int) {
        if (value in -200..0) put("dbm", value)
    }

    private fun isLocationEnabled(): Boolean {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            runCatching {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    private suspend fun scanBluetoothOnce(scanner: BluetoothLeScanner): BluetoothScanAttempt {
        return withContext(Dispatchers.IO) {
            val results = Collections.synchronizedList(mutableListOf<ScanResult>())
            val failed = AtomicBoolean(false)
            val errorCode = AtomicInteger(0)
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    if (result != null) results.add(result)
                }

                override fun onBatchScanResults(resultsBatch: MutableList<ScanResult>?) {
                    if (resultsBatch != null) results.addAll(resultsBatch)
                }

                override fun onScanFailed(errorCodeValue: Int) {
                    failed.set(true)
                    errorCode.set(errorCodeValue)
                }
            }
            var failure: Throwable? = null
            try {
                scanner.startScan(callback)
                delay(ATLAS_BLUETOOTH_SCAN_DURATION_MS)
            } catch (t: Throwable) {
                failure = t
            } finally {
                runCatching { scanner.stopScan(callback) }
            }
            val snapshot = synchronized(results) { results.toList() }
            BluetoothScanAttempt(
                results = snapshot,
                failure = failure,
                failed = failed.get(),
                errorCode = errorCode.get()
            )
        }
    }

    private data class WifiScanAttempt(
        val started: Boolean,
        val results: List<android.net.wifi.ScanResult>?,
        val failure: Throwable?
    )

    private data class BluetoothScanAttempt(
        val results: List<ScanResult>,
        val failure: Throwable?,
        val failed: Boolean,
        val errorCode: Int
    )

    private data class CellFetch(
        val cells: List<CellInfo>,
        val failure: Throwable?
    )
}
