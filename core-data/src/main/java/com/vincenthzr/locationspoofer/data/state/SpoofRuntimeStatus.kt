package com.vincenthzr.locationspoofer.data.state

/**
 * 模拟运行时的可观察状态，供界面只读展示以及真实 GPS 录制入口做前置判断。
 *
 * 这些值描述的是"本应用此刻能否确认模拟正在运行"，不是用户偏好：
 * - [CHECKING] 进程刚启动，尚未完成只读对账；
 * - [ACTIVE] 进程内存在明确运行证据（模拟会话状态与前台服务都在运行）；
 * - [INACTIVE] 明确未运行（没有运行证据，也没有未完成的启动意向）；
 * - [UNKNOWN] 无法确认。可能来自宿主进程重建、服务意外结束或框架断联；
 *   它不能被当作"正在模拟"，也不能作为真实 GPS 录制的放行依据。
 */
enum class SpoofRuntimeStatus {
    CHECKING,
    ACTIVE,
    INACTIVE,
    UNKNOWN
}
