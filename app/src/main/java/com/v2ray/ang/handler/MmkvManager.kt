package com.v2ray.ang.handler

object MmkvManager {
    private var selectedServer: String = ""

    fun getSelectServer(): String? {
        return selectedServer.ifEmpty { null }
    }

    fun setSelectServer(id: String) {
        selectedServer = id
    }
}
