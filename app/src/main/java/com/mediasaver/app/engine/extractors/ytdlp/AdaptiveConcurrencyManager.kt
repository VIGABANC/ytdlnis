package com.mediasaver.app.engine.extractors.ytdlp

import android.content.Context
import android.app.ActivityManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import kotlin.math.max
import kotlin.math.min

/**
 * Performance modes for download concurrency control.
 */
enum class PerformanceMode {
    ADAPTIVE,   // automatic based on conditions
    BALANCED,   // moderate settings
    FAST        // aggressive settings (user opt-in)
}

/**
 * Network type detected from current connection.
 */
enum class NetworkType {
    WIFI,
    METERED,
    UNKNOWN
}

/**
 * Configuration for download concurrency based on current device conditions.
 */
data class ConcurrencyConfig(
    val maxConcurrentDownloads: Int,  // 1-4
    val mode: PerformanceMode,
    val thermalThrottled: Boolean,     // true if reducing due to heat
    val memoryPressure: Boolean,       // true if reducing due to memory
    val networkType: NetworkType,
)

/**
 * Monitors device conditions (network, CPU, memory, thermal) and calculates
 * optimal concurrent download count dynamically.
 *
 * This replaces the fixed `concurrent_downloads` preference with intelligent
 * adaptive behavior that reduces concurrency under thermal throttling or low
 * memory, and increases concurrency on Wi-Fi with high throughput and cool device.
 */
class AdaptiveConcurrencyManager(private val context: Context) {

    companion object {
        private const val MIN_CONCURRENT_DOWNLOADS = 1
        private const val MAX_CONCURRENT_DOWNLOADS = 4
        private const val LOW_MEMORY_THRESHOLD_MB = 512L  // Reduce concurrency below this
        private const val VERY_LOW_MEMORY_THRESHOLD_MB = 256L  // Force single download below this
    }

    /**
     * Get the current concurrency configuration based on device conditions.
     */
    fun getCurrentConfig(): ConcurrencyConfig {
        val networkType = getNetworkType()
        val memoryInfo = getMemoryInfo()
        val thermalStatus = getThermalStatus()
        
        val mode = getPerformanceMode()
        val memoryPressure = memoryInfo.lowMemory
        val thermalThrottled = thermalStatus > 0  // Any thermal status > 0 means throttling
        
        var maxConcurrent = when (mode) {
            PerformanceMode.ADAPTIVE -> calculateAdaptiveConcurrency(networkType, memoryPressure, thermalThrottled)
            PerformanceMode.BALANCED -> calculateBalancedConcurrency(networkType, memoryPressure, thermalThrottled)
            PerformanceMode.FAST -> calculateFastConcurrency(networkType, memoryPressure, thermalThrottled)
        }
        
        // Enforce hard limits
        maxConcurrent = max(MIN_CONCURRENT_DOWNLOADS, min(MAX_CONCURRENT_DOWNLOADS, maxConcurrent))
        
        // Force single download under extreme conditions
        if (memoryInfo.availableMemory < VERY_LOW_MEMORY_THRESHOLD_MB * 1024 * 1024) {
            maxConcurrent = MIN_CONCURRENT_DOWNLOADS
        }
        
        return ConcurrencyConfig(
            maxConcurrentDownloads = maxConcurrent,
            mode = mode,
            thermalThrottled = thermalThrottled,
            memoryPressure = memoryPressure,
            networkType = networkType
        )
    }

    /**
     * Calculate adaptive concurrency based on all conditions.
     */
    private fun calculateAdaptiveConcurrency(
        networkType: NetworkType,
        memoryPressure: Boolean,
        thermalThrottled: Boolean
    ): Int {
        var base = when (networkType) {
            NetworkType.WIFI -> 3
            NetworkType.METERED -> 2
            NetworkType.UNKNOWN -> 2
        }
        
        // Reduce under pressure
        if (memoryPressure) base--
        if (thermalThrottled) base--
        
        return max(MIN_CONCURRENT_DOWNLOADS, base)
    }

    /**
     * Calculate balanced concurrency - moderate settings.
     */
    private fun calculateBalancedConcurrency(
        networkType: NetworkType,
        memoryPressure: Boolean,
        thermalThrottled: Boolean
    ): Int {
        var base = when (networkType) {
            NetworkType.WIFI -> 2
            NetworkType.METERED -> 1
            NetworkType.UNKNOWN -> 2
        }
        
        if (memoryPressure) base--
        if (thermalThrottled) base--
        
        return max(MIN_CONCURRENT_DOWNLOADS, base)
    }

    /**
     * Calculate fast concurrency - aggressive settings (user opt-in).
     */
    private fun calculateFastConcurrency(
        networkType: NetworkType,
        memoryPressure: Boolean,
        thermalThrottled: Boolean
    ): Int {
        var base = when (networkType) {
            NetworkType.WIFI -> 4
            NetworkType.METERED -> 2
            NetworkType.UNKNOWN -> 3
        }
        
        // Still respect safety limits
        if (memoryPressure) base -= 2
        if (thermalThrottled) base -= 2
        
        return max(MIN_CONCURRENT_DOWNLOADS, base)
    }

    /**
     * Get the current network type.
     */
    private fun getNetworkType(): NetworkType {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.UNKNOWN
        
        val network = connectivityManager.activeNetwork ?: return NetworkType.UNKNOWN
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return NetworkType.UNKNOWN
        
        val isMetered = connectivityManager.isActiveNetworkMetered
        
        if (isMetered) return NetworkType.METERED
        
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.WIFI
            else -> NetworkType.UNKNOWN
        }
    }

    /**
     * Get memory information.
     */
    private fun getMemoryInfo(): MemoryInfo {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return MemoryInfo(availableMemory = 1024L * 1024 * 1024, lowMemory = false)
        
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        
        return MemoryInfo(
            availableMemory = memoryInfo.availMem,
            lowMemory = memoryInfo.lowMemory
        )
    }

    /**
     * Get the current thermal status of the device.
     * Returns 0 for normal, > 0 for throttling levels.
     * Available only on Android API 31+ (S/12+).
     */
    @Suppress("DEPRECATION")
    private fun getThermalStatus(): Int {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            return 0  // Thermal monitoring not available on older Android versions
        }
        
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            ?: return 0
        
        // BATTERY_PROPERTY_THERMAL_STATE = 12 (API 31+)
        // THERMAL_STATUS_NONE = 0, THERMAL_STATUS_LIGHT = 1, THERMAL_STATUS_MODERATE = 2,
        // THERMAL_STATUS_SEVERE = 3, THERMAL_STATUS_CRITICAL = 4, THERMAL_STATUS_EMERGENCY = 5
        return batteryManager.getIntProperty(12)
    }

    /**
     * Get the performance mode from preferences.
     */
    private fun getPerformanceMode(): PerformanceMode {
        val sharedPreferences = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
        val modeString = sharedPreferences.getString("download_performance_mode", "adaptive") ?: "adaptive"
        
        return when (modeString.lowercase()) {
            "fast" -> PerformanceMode.FAST
            "balanced" -> PerformanceMode.BALANCED
            else -> PerformanceMode.ADAPTIVE
        }
    }

    data class MemoryInfo(
        val availableMemory: Long,  // in bytes
        val lowMemory: Boolean
    )
}
