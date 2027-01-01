package com.PengPaiOS4.app.libhook.rules.home.title;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.PengPaiOS4.app.common.utils.PrefsBridge;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 把模块里配置的自定义应用标题直接写进系统桌面自己的条目库。
 *
 * <p>HyperOS 4 的桌面（MiuiHome 8.x）是 Flutter + Rust，没有 dex，取应用名字不经过
 * PackageManager，也不经过任何 Java 标签接口——它把 包名 + 标题 写在
 * {@code /data/user_de/0/com.miui.home/databases/launcher<网格>.db} 的 favorites 表里，
 * 渲染时只读这份。所以标签层的 hook 对它无效，唯一稳定的落点是这份库。</p>
 *
 * <p>写库时机选在包就绪（{@code onPackageReady}）：桌面此时 Application 已经 attach、
 * 还没有读取条目库，写完它读到的就是自定义标题，本次启动即生效。</p>
 */
public final class HomeTitleDatabaseWriter {

    private static final String TAG = "PengPaiOS4TitleDb";
    /** StringSet，每条格式 包名฿标题฿随机后缀。 */
    private static final String KEY_SET = "home_title_title_icontitlecustomization";
    private static final String KEY_ONOFF = "home_title_title_icontitlecustomization_onoff";
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    private static final String SEP = "\u0e3f";

    private HomeTitleDatabaseWriter() {
    }

    /** 读模块配置，解析成 包名 -> 标题。 */
    private static Map<String, String> readMappings() {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            if (!PrefsBridge.getBoolean(KEY_ONOFF, true)) return out;
        } catch (Throwable ignored) {
            // 开关读不到时按开启处理，写入本身是幂等的。
        }
        Set<String> records;
        try {
            records = PrefsBridge.getStringSet(KEY_SET);
        } catch (Throwable t) {
            Log.w(TAG, "read prefs failed", t);
            return out;
        }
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

    /** 桌面自己的条目库，文件名随网格变化（launcher6x10.db / launcher5x6.db …）。 */
    private static File findLauncherDatabase(Context context) {
        Context de;
        try {
            de = context.createDeviceProtectedStorageContext();
        } catch (Throwable t) {
            de = context;
        }
        File probe = de.getDatabasePath("probe.db");
        File dir = probe.getParentFile();
        if (dir == null || !dir.isDirectory()) return null;
        File[] files = dir.listFiles((d, name) ->
            name.startsWith("launcher") && name.endsWith(".db"));
        if (files == null || files.length == 0) return null;
        File newest = files[0];
        for (File f : files) {
            if (f.lastModified() > newest.lastModified()) newest = f;
        }
        return newest;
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

    /**
     * 应用所有自定义标题。可重复调用：只按包名 update，不改动任何位置、图标与 id。
     *
     * @return 实际写入的条目数，失败返回 -1
     */
    public static int apply(Context context) {
        if (context == null) return -1;
        Map<String, String> mappings = readMappings();
        if (mappings.isEmpty()) {
            Log.i(TAG, "no custom titles configured");
            return 0;
        }
        File dbFile = findLauncherDatabase(context);
        if (dbFile == null) {
            Log.w(TAG, "launcher database not found");
            return -1;
        }
        SQLiteDatabase db = null;
        int updated = 0;
        try {
            db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
            boolean withLabel = hasColumn(db, "favorites", "label");
            for (Map.Entry<String, String> entry : mappings.entrySet()) {
                String pkg = entry.getKey();
                String title = entry.getValue();
                String like = "%component=" + pkg + "/%";
                try {
                    if (withLabel) {
                        db.execSQL("update favorites set title=?, label=? where intent like ?",
                            new Object[]{title, title, like});
                    } else {
                        db.execSQL("update favorites set title=? where intent like ?",
                            new Object[]{title, like});
                    }
                    updated++;
                } catch (Throwable t) {
                    Log.w(TAG, "update failed pkg=" + pkg, t);
                }
            }
            try {
                db.rawQuery("pragma wal_checkpoint(TRUNCATE)", null).close();
            } catch (Throwable ignored) {
                // 非 WAL 库或桌面仍持有连接时会失败，写入本身已经提交。
            }
        } catch (Throwable t) {
            Log.w(TAG, "open launcher database failed", t);
            return -1;
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Throwable ignored) {
                    // 忽略关闭异常。
                }
            }
        }
        Log.i(TAG, "custom titles applied=" + updated + "/" + mappings.size() + " db=" + dbFile.getName());
        return updated;
    }
}