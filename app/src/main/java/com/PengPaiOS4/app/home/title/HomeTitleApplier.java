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
package com.PengPaiOS4.app.home.title;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.topjohnwu.superuser.Shell;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 把模块里配置的自定义应用标题同步进系统桌面自己的条目库。
 *
 * <p>HyperOS 4 的桌面（MiuiHome 8.x）是 Flutter + Rust 应用，包内没有 dex，
 * 取图标标题不经过 PackageManager，也不经过任何 Java 标签接口；
 * 它把 包名 + 标题 写在自己库的 favorites 表里，渲染时只读这份。
 * 因此唯一稳定生效的落点就是这份库。</p>
 *
 * <p>同步流程全部走 root：把桌面库复制到应用缓存、本地改库、再写回并重启桌面。
 * 由 {@code Application.onCreate} 触发，打开一次本应用即完成一次同步。</p>
 */
public final class HomeTitleApplier {

    private static final String TAG = "PengPaiOS4TitleSync";
    private static final String PREFS_NAME = "hyperceiler_prefs";
    private static final String KEY_SET = "prefs_key_home_title_title_icontitlecustomization";
    private static final String KEY_ONOFF = "prefs_key_home_title_title_icontitlecustomization_onoff";
    private static final String KEY_STAMP = "pptitles_synced_stamp";
    private static final String LAUNCHER_PACKAGE = "com.miui.home";
    private static final String LAUNCHER_DIR = "/data/user_de/0/com.miui.home/databases";
    private static final String SEP = "\u0e3f";
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");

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

    private static boolean hasColumn(SQLiteDatabase db, String table, String column) {
        Cursor cursor = null;
        try {
            cursor = db.rawQuery("pragma table_info(" + table + ")", null);
            while (cursor.moveToNext()) {
                String name = cursor.getString(cursor.getColumnIndexOrThrow("name"));
                if (column.equalsIgnoreCase(name)) return true;
            }
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
        return false;
    }

    private static int patch(SQLiteDatabase db, Map<String, String> mappings) {
        boolean withLabel = hasColumn(db, "favorites", "label");
        int updated = 0;
        for (Map.Entry<String, String> entry : mappings.entrySet()) {
            String like = "%component=" + entry.getKey() + "/%";
            try {
                if (withLabel) {
                    db.execSQL("update favorites set title=?, label=? where intent like ?",
                        new Object[]{entry.getValue(), entry.getValue(), like});
                } else {
                    db.execSQL("update favorites set title=? where intent like ?",
                        new Object[]{entry.getValue(), like});
                }
                updated++;
            } catch (Throwable t) {
                Log.w(TAG, "update failed pkg=" + entry.getKey(), t);
            }
        }
        db.execSQL("pragma wal_checkpoint(TRUNCATE)");
        return updated;
    }

    /** @return 结果摘要，写进操作日志便于用户查看。 */
    public static String apply(Context context) {
        Map<String, String> mappings = readMappings(context);
        if (mappings.isEmpty()) {
            Log.i(TAG, "no custom titles configured");
            return "skip: no custom titles";
        }

        Shell.Result listResult = Shell.cmd(
            "ls -t " + LAUNCHER_DIR + "/launcher*.db 2>/dev/null | head -n 1").exec();
        List<String> lines = listResult.getOut();
        if (lines.isEmpty()) {
            Log.w(TAG, "launcher database not found");
            return "skip: launcher database not found";
        }
        String remote = lines.get(0).trim();
        if (remote.isEmpty()) return "skip: launcher database not found";

        File local = new File(context.getCacheDir(), "launcher_sync.db");
        if (local.exists() && !local.delete()) {
            Log.w(TAG, "stale local copy could not be removed");
        }
        Shell.cmd("cp '" + remote + "' '" + local.getAbsolutePath() + "'",
            "chmod 600 '" + local.getAbsolutePath() + "'").exec();
        if (!local.exists() || local.length() == 0) {
            Log.w(TAG, "copy launcher database failed");
            return "skip: copy failed";
        }

        int updated = 0;
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(local.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
            updated = patch(db, mappings);
        } catch (Throwable t) {
            Log.w(TAG, "patch failed", t);
            return "skip: patch failed";
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Throwable ignored) {
                    // 忽略关闭异常。
                }
            }
        }

        Shell.Result writeBack = Shell.cmd(
            "cp '" + local.getAbsolutePath() + "' '" + remote + "'",
            "chown 10148:10148 '" + remote + "'",
            "chmod 600 '" + remote + "'",
            "rm -f '" + remote + "-wal' '" + remote + "-shm'",
            "am force-stop " + LAUNCHER_PACKAGE
        ).exec();

        String summary = "synced " + updated + "/" + mappings.size()
            + " -> " + new File(remote).getName()
            + " (writeback code " + writeBack.getCode() + ")";
        Log.i(TAG, summary);
        prefs(context).edit().putString(KEY_STAMP, summary).apply();
        return summary;
    }

    /** 最近一次同步结果，供设置页展示。 */
    public static String lastResult(Context context) {
        return prefs(context).getString(KEY_STAMP, "尚未同步");
    }
}