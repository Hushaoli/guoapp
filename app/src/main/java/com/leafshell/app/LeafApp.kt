package com.leafshell.app

import android.app.Application
import com.github.catvod.spider.Init
import com.leafshell.app.spider.LocalProxyServer

class LeafApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Init.init(this)
        LocalProxyServer.ensureStarted()
    }
}
