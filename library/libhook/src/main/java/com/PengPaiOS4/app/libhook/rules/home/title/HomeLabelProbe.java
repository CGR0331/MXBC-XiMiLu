package com.PengPaiOS4.app.libhook.rules.home.title;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import com.PengPaiOS4.app.libhook.base.BaseHook;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook;
import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;

/**
 * 标签查询探针兼改写器。
 *
 * <p>桌面（MiuiHome 8.x）是 Flutter + Rust，包内没有 dex。它取应用名字可能走两条路：
 * 一是通过 JNI 问 PackageManager（那这里就能拦到），
 * 二是 Rust 自己解析目标 APK 的 resources.arsc（那这里一次都不会命中）。
 * 两者必须分清，所以这里既改值也计数。</p>
 */
public final class HomeLabelProbe {

    private static final String TAG = "PengPaiOS4Label";
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicInteger HITS = new AtomicInteger();
    private static final AtomicInteger LOGGED = new AtomicInteger();
    private static volatile Map<String, String> MAPPING = Collections.emptyMap();

    private HomeLabelProbe() {
    }

    public static void install(ClassLoader loader) {
        android.util.Log.i("PP4Entry", "probe.install enter already=" + INSTALLED.get());
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            MAPPING = HomeTitleDatabaseWriter.readMappings();
        } catch (Throwable t) {
            Log.w(TAG, "read mapping failed", t);
        }
        Log.i(TAG, "install begin entries=" + MAPPING.size());
        android.util.Log.i("PP4Entry", "probe.install begin entries=" + MAPPING.size());
        hook(loader, "android.content.pm.PackageItemInfo", "loadLabel", new Class<?>[]{PackageManager.class});
        hook(loader, "android.content.pm.LauncherActivityInfo", "getLabel", new Class<?>[0]);
        hook(loader, "android.app.ApplicationPackageManager", "getApplicationLabel",
            new Class<?>[]{ApplicationInfo.class});
        hook(loader, "android.content.pm.ResolveInfo", "loadLabel", new Class<?>[]{PackageManager.class});
    }

    private static void hook(ClassLoader loader, String className, String method, Class<?>[] types) {
        try {
            Class<?> clazz = loader != null
                ? Class.forName(className, false, loader)
                : Class.forName(className);
            Object[] args = new Object[types.length + 1];
            System.arraycopy(types, 0, args, 0, types.length);
            args[types.length] = new IMethodHook() {
                @Override
                public void before(HookParam param) {
                }

                @Override
                public void after(HookParam param) {
                    rewrite(param);
                }
            };
            BaseHook.findAndHookMethod(clazz, method, args);
            Log.i(TAG, "hooked " + className + "#" + method);
            android.util.Log.i("PP4Entry", "hooked " + className + "#" + method);
        } catch (Throwable t) {
            Log.w(TAG, "hook failed " + className + "#" + method + " : " + t);
            android.util.Log.w("PP4Entry", "hook failed " + className + "#" + method + " : " + t);
        }
    }

    private static void rewrite(HookParam param) {
        try {
            Object result = param.getResult();
            if (!(result instanceof CharSequence)) return;
            Object self = param.getThisObject();
            String pkg = packageOf(self, result.toString());
            if (pkg == null) return;
            int hits = HITS.incrementAndGet();
            if (LOGGED.incrementAndGet() <= 30) {
                Log.i(TAG, "hit pkg=" + pkg + " label=" + result);
            }
            String want = MAPPING.get(pkg);
            if (want == null) return;
            param.setResult(want);
            if (LOGGED.get() <= 60) {
                Log.i(TAG, "rewrite pkg=" + pkg + " -> " + want + " hits=" + hits);
            }
        } catch (Throwable t) {
            Log.w(TAG, "rewrite failed", t);
        }
    }

    private static String packageOf(Object self, String label) {
        if (self instanceof PackageItemInfo) {
            String name = ((PackageItemInfo) self).packageName;
            if (name != null) return name;
        }
        if (self instanceof ApplicationInfo) {
            String name = ((ApplicationInfo) self).packageName;
            if (name != null) return name;
        }
        try {
            java.lang.reflect.Field f = self.getClass().getField("packageName");
            Object v = f.get(self);
            if (v instanceof String) return (String) v;
        } catch (Throwable ignored) {
            // 反射拿不到就放弃这条。
        }
        return null;
    }

    public static int hits() {
        return HITS.get();
    }
}
