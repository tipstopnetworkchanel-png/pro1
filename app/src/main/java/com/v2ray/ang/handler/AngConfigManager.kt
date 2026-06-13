package com.v2ray.ang.handler

import com.v2ray.ang.viewmodel.MainViewModel

object AngConfigManager {
    fun importBatchConfig(address: String, subscriptionId: String, duplicateNo: Boolean): Int {
        MainViewModel.addManualServer(address)
        return 1
    }
}
