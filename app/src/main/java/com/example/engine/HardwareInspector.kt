package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.data.LocalModelEntity
import com.example.domain.HardwareProfileProvider

data class DeviceHardwareProfile(
    val deviceModel: String,
    val totalRamGb: Double,
    val availableRamGb: Double,
    val freeStorageGb: Double,
    val cpuCores: Int,
    val primaryAbi: String,
    val supportsArm64Native: Boolean
)

enum class ModelCompatibility {
    RECOMMENDED,
    COMPATIBLE,
    HIGH_RAM_WARNING,
    UNSUPPORTED_ABI
}

class AndroidHardwareProfileProvider(private val context: Context) : HardwareProfileProvider {
    override fun inspect(): DeviceHardwareProfile = HardwareInspector.inspect(context)
}

object HardwareInspector {
    fun inspect(context: Context): DeviceHardwareProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val availableRamGb = memInfo.availMem.toDouble() / (1024.0 * 1024.0 * 1024.0)

        val stat = StatFs(context.filesDir.absolutePath.ifEmpty { Environment.getDataDirectory().absolutePath })
        val freeStorageGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)

        val abis = Build.SUPPORTED_ABIS.toList()
        val primaryAbi = abis.firstOrNull() ?: "unknown"
        val supportedNativeAbis = setOf("arm64-v8a", "x86_64")
        val supportsNative = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            abis.any { it.lowercase() in supportedNativeAbis }

        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val label = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"

        return DeviceHardwareProfile(
            deviceModel = label,
            totalRamGb = totalRamGb,
            availableRamGb = availableRamGb,
            freeStorageGb = freeStorageGb,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            primaryAbi = primaryAbi,
            supportsArm64Native = supportsNative
        )
    }

    fun evaluateModel(model: LocalModelEntity, profile: DeviceHardwareProfile): ModelCompatibility {
        if (!profile.supportsArm64Native) return ModelCompatibility.UNSUPPORTED_ABI
        if (profile.totalRamGb < model.minRamGb.toDouble() * 0.85) {
            return ModelCompatibility.HIGH_RAM_WARNING
        }
        return if (model.isRecommended) ModelCompatibility.RECOMMENDED else ModelCompatibility.COMPATIBLE
    }
}
