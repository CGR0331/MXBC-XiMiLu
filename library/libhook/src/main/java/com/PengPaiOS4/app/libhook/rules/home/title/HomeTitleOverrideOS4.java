/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */

package com.PengPaiOS4.app.libhook.rules.home.title;

import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;

import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.appbase.mihome.HomeBaseHookNew;
import com.PengPaiOS4.app.libhook.appbase.mihome.Version;
import com.PengPaiOS4.app.libhook.util.DiagLog;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;
import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook;

/**
 * OS4（Flutter）桌面下的「自定义应用标题」。
 *
 * <p>老实现改的是 {@code ShortcutInfo.mLabel}，那是 Java 桌面的图标对象；HyperOS 4 的桌面是
 * Flutter 渲染，标题由 Dart 侧按包名取应用标签，Java 对象上的改动根本传不过去，所以设置打开后
 * 看起来毫无效果。
 *
 * <p>这里改在标签查询的源头：{@code PackageItemInfo.loadLabel} 与
 * {@code LauncherActivityInfo.getLabel}。桌面无论是走 PackageManager 还是 LauncherApps，
 * 最终都要落到这两个方法，拦在这里返回自定义标题，Dart 侧拿到的就是新标题。
 *
 * <p>只对开关打开时生效，并且只改设置里点名过的包，其余包原样返回。
 */
public class HomeTitleOverrideOS4 {

    private static final String PREF_SET_KEY = "home_title_title_icontitlecustomization";
    private static final Pattern TITLE_PATTERN = Pattern.compile(".*฿(.*)฿.*");

    private static final java.util.concurrent.atomic.AtomicBoolean INSTALLED =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    /**
     * 从模块入口直接安装，绕过桌面规则本身的加载门槛。
     *
     * <p>桌面规则（HomePhone.onPackageLoaded）要过设备与 OS 版本的 gate，某些版本上根本不会
     * 选中，于是这条 hook 从来没被装上。模块入口在 launcher 进程启动早期就会进来，这里装上最稳。
     */
    public static void installEarly(String packageName) {
        installEarly(packageName, null);
    }

    public static void installEarly(String packageName, ClassLoader loader) {
        DiagLog.i("title override installEarly enter pkg=" + packageName
            + " loader=" + (loader == null ? "default" : loader.getClass().getSimpleName())
            + " already=" + INSTALLED.get());
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            hookLabelQueries(packageName, loader);
        } catch (Throwable t) {
            DiagLog.e("title override install early crashed: " + t, t);
        }
    }

    private static void hookLabelQueries(String packageName, ClassLoader loader) {
        int entries = 0;
        try {
            Set<String> set = PrefsBridge.getStringSet(PREF_SET_KEY);
            entries = set == null ? 0 : set.size();
        } catch (Throwable ignored) {
        }

        runCatching("hook1 PackageItemInfo.loadLabel", () -> com.PengPaiOS4.app.libhook.base.BaseHook.findAndHookMethod(
            resolve("android.content.pm.PackageItemInfo", loader), "loadLabel", PackageManager.class,
            new PackageItemLabelHook()));

        runCatching("hook2 LauncherActivityInfo.getLabel", () -> com.PengPaiOS4.app.libhook.base.BaseHook.findAndHookMethod(
            resolve("android.content.pm.LauncherActivityInfo", loader), "getLabel",
            new LauncherActivityLabelHook()));

        // 桌面若直接问实现类，也一并拦
        runCatching("hook3 ApplicationPackageManager.getApplicationLabel", () -> com.PengPaiOS4.app.libhook.base.BaseHook.findAndHookMethod(
            resolve("android.app.ApplicationPackageManager", loader), "getApplicationLabel",
            ApplicationInfo.class, new ApplicationLabelHook()));

        runCatching("hook4 ResolveInfo.loadLabel", () -> com.PengPaiOS4.app.libhook.base.BaseHook.findAndHookMethod(
            resolve("android.content.pm.ResolveInfo", loader), "loadLabel", PackageManager.class,
            new ResolveLabelHook()));

        DiagLog.i("title override installed pkg=" + packageName + " entries=" + entries);
    }

    /** 桌面直接调 PackageManager 的实现类时走这里。 */
    private static class ApplicationLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object[] args = param.getArgs();
                if (args == null || args.length == 0 || !(args[0] instanceof ApplicationInfo)) return;
                String custom = hit(((ApplicationInfo) args[0]).packageName);
                if (custom != null) param.setResult(custom);
            } catch (Throwable t) {
                DiagLog.e("label hook callback failed", t);
            }
        }
    }

    /** ResolveInfo.loadLabel 内部会转给 ActivityInfo，但有些调用方自己实现，这里直接兜住。 */
    private static class ResolveLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object self = param.getThisObject();
                if (!(self instanceof android.content.pm.ResolveInfo)) return;
                android.content.pm.ActivityInfo info =
                    ((android.content.pm.ResolveInfo) self).activityInfo;
                if (info == null) return;
                String custom = hit(info.packageName);
                if (custom != null) param.setResult(custom);
            } catch (Throwable t) {
                DiagLog.e("label hook callback failed", t);
            }
        }
    }

    /** PackageItemInfo 覆盖 ApplicationInfo / ActivityInfo / 其它 PackageItemInfo 子类。 */
    private static class PackageItemLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object self = param.getThisObject();
                if (!(self instanceof PackageItemInfo)) return;
                String custom = hit(((PackageItemInfo) self).packageName);
                if (custom != null) param.setResult(custom);
            } catch (Throwable t) {
                DiagLog.e("label hook callback failed", t);
            }
        }
    }

    /** 桌面走 LauncherApps 时会直接问 LauncherActivityInfo。 */
    private static class LauncherActivityLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object self = param.getThisObject();
                if (!(self instanceof LauncherActivityInfo)) return;
                ApplicationInfo info = ((LauncherActivityInfo) self).getApplicationInfo();
                if (info == null) return;
                String custom = hit(info.packageName);
                if (custom != null) param.setResult(custom);
            } catch (Throwable t) {
                DiagLog.e("label hook callback failed", t);
            }
        }
    }

    private static int switchProbeCount;

    /** 开关在运行时读，注册时不再用它做条件（早期读到的往往是默认值）。 */
    private static boolean switchOn() {
        boolean on;
        try {
            on = PrefsBridge.getBoolean("home_title_title_icontitlecustomization_onoff", false);
        } catch (Throwable t) {
            on = false;
        }
        if (switchProbeCount < 3) {
            switchProbeCount++;
            DiagLog.i("title override switch=" + on);
        }
        return on;
    }

    /** 命中就打一条 logcat，方便在设备上确认 hook 到底装没装、命中没命中。 */
    private static String hit(String packageName) {
        if (!switchOn()) return null;
        String custom = customTitle(packageName);
        if (custom != null && !custom.isEmpty()) {
            DiagLog.i("title override hit " + packageName + " -> " + custom);
            return custom;
        }
        return null;
    }

    /** 设置里存的记录形如 包名 + ฿ + 自定义标题 + ฿ + 随机后缀。 */
    private static String customTitle(String packageName) {
        if (packageName == null || packageName.isEmpty()) return null;
        Set<String> entries = PrefsBridge.getStringSet(PREF_SET_KEY);
        if (entries == null || entries.isEmpty()) return null;

        final String prefix = packageName + "฿";
        for (String entry : entries) {
            if (entry == null || !entry.startsWith(prefix)) continue;
            Matcher matcher = TITLE_PATTERN.matcher(entry);
            if (matcher.find()) {
                String title = matcher.group(1);
                if (title != null && !title.isEmpty()) return title;
            }
        }
        return null;
    }

    private interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private static Class<?> resolve(String name, ClassLoader loader) throws ClassNotFoundException {
        if (loader != null) {
            try {
                return Class.forName(name, false, loader);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return Class.forName(name);
    }

    private static void runCatching(String label, ThrowingRunnable body) {
        try {
            body.run();
            DiagLog.i("title override " + label + " ok");
        } catch (Throwable t) {
            DiagLog.e("title override " + label + " failed: " + t, t);
        }
    }
}