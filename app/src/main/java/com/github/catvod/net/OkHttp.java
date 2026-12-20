package com.github.catvod.net;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class OkHttp {
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();

    public static OkHttpClient client() {
        return CLIENT;
    }

    public static String string(String url) {
        return string(url, null);
    }

    public static String string(String url, Map<String, String> headers) {
        try {
            Request.Builder b = new Request.Builder().url(url);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        b.header(e.getKey(), e.getValue());
                    }
                }
            }
            try (Response resp = CLIENT.newCall(b.build()).execute()) {
                return resp.body() != null ? resp.body().string() : "";
            }
        } catch (IOException e) {
            return "";
        }
    }
}
