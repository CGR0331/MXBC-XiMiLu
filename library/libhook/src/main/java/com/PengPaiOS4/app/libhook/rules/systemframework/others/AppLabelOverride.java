/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.PengPaiOS4.app.libhook.rules.systemframework.others;

import android.content.pm.ApplicationInfo;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;

import com.PengPaiOS4.app.libhook.base.BaseHook;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.api.XposedInterface;

/**
 * 在系统框架层改写应用的显示名。
 *
 * <p>桌面（MiuiHome 8.x）是 Flutter + Rust，包内没有 dex，它在启动扫描时经 JNI
 * 调 PackageManager 拿名字，并且不读自己的条目库。要让它显示自定义标题，
 * 唯一稳定的落点是系统框架：ApplicationInfo 被 Parcel 化送往各个进程之前，
 * 把 nonLocalizedLabel 填成自定义标题——PackageItemInfo.loadLabel 优先返回该字段，
 * 于是桌面拿到的就是自定义名，与它是否读库、是否有 dex 都无关。</p>
 *
 * <p>映射表放在 /data/local/tmp/pengpai_titles.txt，一行一条 pkg=标题，
 * system_server 以此为数据源，带 30 秒缓存。</p>
 */
public class AppLabelOverride extends BaseHook {

    private static final String TAG = "PP4LabelSys";
    private static final String[] SOURCES = {
        "/data/user/0/com.PengPaiOS4.app/pengpai_titles.txt",
        "/data/system/pengpai_titles.txt",
        "/data/local/tmp/pengpai_titles.txt"
    };
    private static final long TTL_MS = 30_000L;

    private static volatile Map<String, String> sMapping = Collections.emptyMap();
    private static volatile long sLoadedAt;

    @Override
    public void init() {
        reload(true);
        try {
            findAndChainMethod("android.content.pm.ApplicationInfo", "writeToParcel",
                new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(@NonNull XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        if (self instanceof ApplicationInfo) {
                            ApplicationInfo info = (ApplicationInfo) self;
                            String want = lookup(info.packageName);
                            if (want != null) {
                                info.nonLocalizedLabel = want;
                            }
                        }
                        return chain.proceed();
                    }
                }, Parcel.class, int.class);
            Log.i(TAG, "hook writeToParcel ok entries=" + sMapping.size());
        } catch (Throwable t) {
            Log.w(TAG, "hook writeToParcel failed: " + t);
        }
    }

    private static String lookup(String pkg) {
        if (pkg == null) return null;
        Map<String, String> map = sMapping;
        if (SystemClock.elapsedRealtime() - sLoadedAt > TTL_MS) {
            reload(false);
            map = sMapping;
        }
        return map.get(pkg);
    }

    private static synchronized void reload(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - sLoadedAt <= TTL_MS) return;
        Map<String, String> next = new HashMap<>();
        String used = "none";
        for (String source : SOURCES) {
            File file = new File(source);
            if (!file.canRead()) {
                Log.w(TAG, source + " not readable");
                continue;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    int at = line.indexOf('=');
                    if (at <= 0 || at == line.length() - 1) continue;
                    next.put(line.substring(0, at).trim(), line.substring(at + 1).trim());
                }
                used = source;
                break;
            } catch (Throwable t) {
                Log.w(TAG, "read " + source + " failed: " + t);
            }
        }
        if (next.isEmpty()) {
            Log.w(TAG, "no readable title source among " + SOURCES.length + " candidates");
        }
        sMapping = next;
        sLoadedAt = now;
        Log.i(TAG, "reload entries=" + next.size() + " from " + used);
    }
}
