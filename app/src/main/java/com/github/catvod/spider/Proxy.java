package com.github.catvod.spider;

import com.leafshell.app.spider.LocalProxyServer;

public class Proxy {
    public static int getPort() {
        return LocalProxyServer.INSTANCE.getPort();
    }

    public static String getUrl() {
        return "http://127.0.0.1:" + getPort() + "/proxy";
    }

    public static String getUrl(boolean local) {
        return getUrl();
    }

    public static void init() {
        LocalProxyServer.INSTANCE.ensureStarted();
    }
}
