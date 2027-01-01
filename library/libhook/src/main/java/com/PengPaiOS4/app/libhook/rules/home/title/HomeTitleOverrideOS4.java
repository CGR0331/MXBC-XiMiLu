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

import com.PengPaiOS4.app.common.log.XposedLog;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.appbase.mihome.HomeBaseHookNew;
import com.PengPaiOS4.app.libhook.appbase.mihome.Version;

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
public class HomeTitleOverrideOS4 extends HomeBaseHookNew {

    private static final String PREF_SET_KEY = "home_title_title_icontitlecustomization";
    private static final Pattern TITLE_PATTERN = Pattern.compile(".*฿(.*)฿.*");

    @Version(isPad = false, min = 600000000)
    private void initOS4Hook() {
        hookLabelQueries();
    }

    @Override
    public void initBase() {
        hookLabelQueries();
    }

    private void hookLabelQueries() {
        runCatching(() -> findAndHookMethod(
            "android.content.pm.PackageItemInfo", "loadLabel", PackageManager.class,
            new PackageItemLabelHook()));

        runCatching(() -> findAndHookMethod(
            "android.content.pm.LauncherActivityInfo", "getLabel",
            new LauncherActivityLabelHook()));

        XposedLog.i(TAG, lpparam.packageName, "custom app title override installed");
    }

    /** PackageItemInfo 覆盖 ApplicationInfo / ActivityInfo / 其它 PackageItemInfo 子类。 */
    private class PackageItemLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object self = param.getThisObject();
                if (!(self instanceof PackageItemInfo)) return;
                String custom = customTitle(((PackageItemInfo) self).packageName);
                if (custom != null && !custom.isEmpty()) param.setResult(custom);
            } catch (Throwable t) {
                XposedLog.e(TAG, lpparam.packageName, "loadLabel hook failed", t);
            }
        }
    }

    /** 桌面走 LauncherApps 时会直接问 LauncherActivityInfo。 */
    private class LauncherActivityLabelHook implements IMethodHook {
        @Override
        public void after(HookParam param) {
            try {
                Object self = param.getThisObject();
                if (!(self instanceof LauncherActivityInfo)) return;
                ApplicationInfo info = ((LauncherActivityInfo) self).getApplicationInfo();
                if (info == null) return;
                String custom = customTitle(info.packageName);
                if (custom != null && !custom.isEmpty()) param.setResult(custom);
            } catch (Throwable t) {
                XposedLog.e(TAG, lpparam.packageName, "getLabel hook failed", t);
            }
        }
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

    private void runCatching(ThrowingRunnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            XposedLog.e(TAG, lpparam == null ? "com.miui.home" : lpparam.packageName, "install failed", t);
        }
    }
}