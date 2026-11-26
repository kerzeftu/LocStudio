package com.vincenthzr.locationspoofer.data.state

import com.vincenthzr.locationspoofer.data.model.RoutePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 本进程内可确认的模拟会话快照；坐标为 GCJ-02，允许 (0,0) 这类合法零值。 */
data class SpoofRuntimeSession(
    val latitude: Double,
    val longitude: Double,
    val isRouteMode: Boolean,
    val routePoints: List<RoutePoint>,
    val startedAt: Long
)

/**
 * 模拟运行状态的进程内记录器。
 *
 * 只记录本进程真实发生过的启动 / 停止 / 失败 / 服务结束事件，不读写
 * SharedPreferences，也不发布框架配置。它刻意做成 object：DI 模块与
 * MainViewModel 构造器都不需要改动，且服务与 UI 处于同一进程，可直接共享。
 */
object SpoofRuntimeTracker {

    private val _status = MutableStateFlow(SpoofRuntimeStatus.CHECKING)
    val status: StateFlow<SpoofRuntimeStatus> = _status.asStateFlow()

    private val _session = MutableStateFlow<SpoofRuntimeSession?>(null)
    val session: StateFlow<SpoofRuntimeSession?> = _session.asStateFlow()

    /** 启动成功后记录 ACTIVE；[latitude]/[longitude] 允许为 0.0。 */
    @Synchronized
    fun markStarted(
        latitude: Double,
        longitude: Double,
        isRouteMode: Boolean,
        routePoints: List<RoutePoint>,
        startedAt: Long
    ): SpoofRuntimeStatus {
        _session.value = SpoofRuntimeSession(latitude, longitude, isRouteMode, routePoints, startedAt)
        _status.value = SpoofRuntimeStatus.ACTIVE
        return SpoofRuntimeStatus.ACTIVE
    }

    /**
     * UI 重开时用现有运行证据恢复会话快照。
     * 只由 [com.vincenthzr.locationspoofer.data.repository.LocationRepository]
     * 的只读对账调用，调用方必须已经确认会话状态与前台服务都在运行。
     */
    @Synchronized
    fun markActiveFromRuntime(
        latitude: Double,
        longitude: Double,
        isRouteMode: Boolean,
        routePoints: List<RoutePoint>,
        startedAt: Long
    ): SpoofRuntimeStatus {
        _session.value = SpoofRuntimeSession(latitude, longitude, isRouteMode, routePoints, startedAt)
        _status.value = SpoofRuntimeStatus.ACTIVE
        return SpoofRuntimeStatus.ACTIVE
    }

    /** 显式停止完成；没有运行中的模拟会话。 */
    @Synchronized
    fun markStopped(): SpoofRuntimeStatus {
        _session.value = null
        _status.value = SpoofRuntimeStatus.INACTIVE
        return SpoofRuntimeStatus.INACTIVE
    }

    /** 启动失败或证据不完整：无法确认是否正在模拟，清空会话快照。 */
    @Synchronized
    fun markUnknown(): SpoofRuntimeStatus {
        _session.value = null
        _status.value = SpoofRuntimeStatus.UNKNOWN
        return SpoofRuntimeStatus.UNKNOWN
    }

    /** 前台服务在非显式停止的情况下结束：配置可能仍在 Xposed 侧生效，只能标为无法确认。 */
    @Synchronized
    fun onServiceDestroyed() {
        if (_status.value != SpoofRuntimeStatus.ACTIVE) return
        // stopSpoofing() 会先清 SpoofingState.isActive，再停服务；这里不把正常停止误判为异常结束。
        if (!SpoofingState.isActive) return
        _session.value = null
        _status.value = SpoofRuntimeStatus.UNKNOWN
    }
}
