package com.v2ray.ang.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

object CoreServiceManager {
    val isServiceRunning = MutableStateFlow(false)

    fun startVService(context: Context) {
        isServiceRunning.value = true
    }

    fun stopVService(context: Context) {
        isServiceRunning.value = false
    }
}
