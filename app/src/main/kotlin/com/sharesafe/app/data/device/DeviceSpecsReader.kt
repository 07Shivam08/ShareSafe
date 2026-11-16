package com.sharesafe.app.data.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.sharesafe.app.domain.perf.DeviceSpecs

object DeviceSpecsReader {
    fun read(context: Context): DeviceSpecs {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return DeviceSpecs(
            totalRamBytes = info.totalMem,
            isLowRamDevice = am.isLowRamDevice,
            cpuCores = Runtime.getRuntime().availableProcessors(),
        )
    }

    fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    fun androidVersion(): String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
}
