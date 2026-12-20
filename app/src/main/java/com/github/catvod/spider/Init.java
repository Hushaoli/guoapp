package com.github.catvod.spider;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Init {
    private static Application sApp;
    private static WeakReference<Activity> sActivity;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXEC = Executors.newCachedThreadPool();

    public static void init(Application app) {
        sApp = app;
    }

    public static void init(Context context) {
        if (context != null && sApp == null) {
            Context appCtx = context.getApplicationContext();
            if (appCtx instanceof Application) {
                sApp = (Application) appCtx;
            }
        }
    }

    public static void setActivity(Activity activity) {
        sActivity = activity == null ? null : new WeakReference<>(activity);
    }

    public static Application context() {
        return sApp;
    }

    public static Activity getActivity() {
        return sActivity == null ? null : sActivity.get();
    }

    public static void run(Runnable runnable) {
        MAIN.post(runnable);
    }

    public static void run(Runnable runnable, int delayMs) {
        MAIN.postDelayed(runnable, delayMs);
    }

    public static void execute(Runnable runnable) {
        EXEC.execute(runnable);
    }

    public static void show(String msg) {
        if (sApp == null || msg == null) return;
        MAIN.post(() -> android.widget.Toast.makeText(sApp, msg, android.widget.Toast.LENGTH_SHORT).show());
    }
}
