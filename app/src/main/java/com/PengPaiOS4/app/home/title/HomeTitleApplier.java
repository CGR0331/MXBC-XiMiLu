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
package com.PengPaiOS4.app.home.title;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.topjohnwu.superuser.Shell;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 把模块里配置的自定义应用标题导出成系统框架侧要读的那份映射表。
 *
 * <p>生效链路：系统框架的 AppLabelOverride 在 ApplicationInfo 写进 Parcel 之前
 * 把 nonLocalizedLabel 改成自定义标题，桌面经 JNI 问 PackageManager 拿名字时拿到的就是新名。
 * 那份映射表固定放在本应用私有目录下的 pengpai_titles.txt，
 * 由本类维护属主、权限与 SELinux 标签，让 system_server 读得到。</p>
 *
 * <p>用户在本应用里改完标题，prefs 一变就自动导出并重启桌面，无需手工放文件。</p>
 */
public final class HomeTitleApplier {

    private static final String TAG = "PengPaiOS4TitleSync";
    private static final String PREFS_NAME = "hyperceiler_prefs";
    private static final String KEY_SET = "prefs_key_home_title_title_icontitlecustomization";
    private static final String KEY_ONOFF = "prefs_key_home_title_title_icontitlecustomization_onoff";
    private static final String KEY_STAMP = "pptitles_synced_stamp";
    private static final String TITLE_FILE = "pengpai_titles.txt";
    private static final String LAUNCHER_PACKAGE = "com.miui.home";
    private static final String SEP = "\u0e3f";
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");

    private static SharedPreferences.OnSharedPreferenceChangeListener sListener;
    private static volatile long sLastApplyAt;

    private HomeTitleApplier() {
    }

    /** 应用启动时调用，工作线程执行，不阻塞主线程。 */
    public static void applyAsync(Context context) {
        Context app = context.getApplicationContext();
        Thread worker = new Thread(() -> {
            try {
                apply(app);
            } catch (Throwable t) {
                Log.w(TAG, "sync failed", t);
            }
        }, "PengPaiTitleSync");
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    /**
     * 监听标题配置的改动。用户在本应用里增删自定义标题后，
     * 立刻重新导出映射表并让桌面重建，随后由系统框架把新名字带进桌面。
     */
    public static void watch(Context context) {
        if (sListener != null) return;
        Context app = context.getApplicationContext();
        SharedPreferences sp = prefs(app);
        sListener = (sharedPreferences, key) -> {
            if (!KEY_SET.equals(key) && !KEY_ONOFF.equals(key)) return;
            long now = System.currentTimeMillis();
            if (now - sLastApplyAt < 1500L) return;
            sLastApplyAt = now;
            Log.i(TAG, "preference changed key=" + key + ", re-export title table");
            applyAsync(app);
        };
        sp.registerOnSharedPreferenceChangeListener(sListener);
        Log.i(TAG, "title preference watcher registered");
    }

    private static SharedPreferences prefs(Context context) {
        Context target = context;
        try {
            target = context.createDeviceProtectedStorageContext();
        } catch (Throwable ignored) {
            // 老版本系统没有 DE 存储时退回默认上下文。
        }
        return target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static Map<String, String> readMappings(Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        SharedPreferences sp = prefs(context);
        if (!sp.getBoolean(KEY_ONOFF, true)) return out;
        Set<String> records = sp.getStringSet(KEY_SET, null);
        if (records == null) return out;
        for (String record : records) {
            if (record == null) continue;
            String[] parts = record.split(Pattern.quote(SEP));
            if (parts.length != 3) continue;
            String pkg = parts[0].trim();
            String title = parts[1].trim();
            if (pkg.isEmpty() || title.isEmpty() || !PACKAGE.matcher(pkg).matches()) continue;
            out.put(pkg, title);
        }
        return out;
    }

    /** @return 结果摘要，写进操作日志便于用户查看。 */
    public static String apply(Context context) {
        Map<String, String> mappings = readMappings(context);
        if (mappings.isEmpty()) {
            Log.i(TAG, "no custom titles configured");
            return "skip: no custom titles";
        }

        File dir = context.getFilesDir() == null ? null : context.getFilesDir().getParentFile();
        if (dir == null) {
            Log.w(TAG, "private directory unavailable");
            return "skip: private directory unavailable";
        }
        File target = new File(dir, TITLE_FILE);

        StringBuilder body = new StringBuilder(mappings.size() * 32);
        for (Map.Entry<String, String> entry : mappings.entrySet()) {
            body.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        try (FileOutputStream out = new FileOutputStream(target, false)) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable t) {
            Log.w(TAG, "write title table failed", t);
            return "skip: write failed";
        }

        String dirPath = dir.getAbsolutePath();
        String filePath = target.getAbsolutePath();
        Shell.Result result = Shell.cmd(
            "chmod 751 '" + dirPath + "'",
            "chown system:system '" + filePath + "'",
            "chmod 644 '" + filePath + "'",
            "chcon u:object_r:system_data_file:s0 '" + filePath + "'",
            "am force-stop " + LAUNCHER_PACKAGE
        ).exec();

        String summary = "exported " + mappings.size() + " titles -> " + TITLE_FILE
            + " (code " + result.getCode() + ")";
        Log.i(TAG, summary);
        prefs(context).edit().putString(KEY_STAMP, summary).apply();
        return summary;
    }

    /** 最近一次同步结果，供设置页展示。 */
    public static String lastResult(Context context) {
        return prefs(context).getString(KEY_STAMP, "尚未同步");
    }
}
