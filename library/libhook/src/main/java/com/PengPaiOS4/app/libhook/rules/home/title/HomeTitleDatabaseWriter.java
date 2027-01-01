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
    /** 桌面把条目库放在 device-encrypted 分区，这里把几种可能的落点都试一遍。 */
    private static final String[] CANDIDATE_FILES = {
        "/data/user_de/0/com.miui.home/databases/launcher6x10.db",
        "/data/user_de/0/com.miui.home/databases/launcher5x6.db",
        "/data/user/0/com.miui.home/databases/launcher6x10.db",
        "/data/data/com.miui.home/databases/launcher6x10.db",
    };
    private static final String[] CANDIDATE_DIRS = {
        "/data/user_de/0/com.miui.home/databases",
        "/data/user/0/com.miui.home/databases",
        "/data/data/com.miui.home/databases",
    };

    private static final java.util.concurrent.atomic.AtomicBoolean SCAN_REPORTED =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    private static File newestLauncherDb(File dir, StringBuilder trace) {
        File[] files = dir.listFiles((d, name) ->
            name.startsWith("launcher") && name.endsWith(".db"));
        if (files == null || files.length == 0) {
            trace.append(dir).append("=empty;");
            return null;
        }
        File newest = files[0];
        for (File f : files) {
            if (f.lastModified() > newest.lastModified()) newest = f;
        }
        trace.append(dir).append("=hit;");
        return newest;
    }

    private static File findLauncherDatabase(Context context) {
        StringBuilder trace = new StringBuilder();
        for (String path : CANDIDATE_FILES) {
            File file = new File(path);
            if (file.isFile()) {
                trace.append(path).append("=file;");
                return file;
            }
            trace.append(path).append("=no;");
        }
        for (String path : CANDIDATE_DIRS) {
            File dir = new File(path);
            if (!dir.isDirectory()) {
                trace.append(path).append("=nodir;");
                continue;
            }
            File found = newestLauncherDb(dir, trace);
            if (found != null) return found;
        }
        try {
            Context de = context.createDeviceProtectedStorageContext();
            File probe = de.getDatabasePath("probe.db");
            File dir = probe.getParentFile();
            if (dir != null && dir.isDirectory()) {
                File found = newestLauncherDb(dir, trace);
                if (found != null) return found;
            } else {
                trace.append("ctxdb=nodir;");
            }
        } catch (Throwable t) {
            trace.append("ctxdb=err(").append(t.getClass().getSimpleName()).append(");");
        }
        if (SCAN_REPORTED.compareAndSet(false, true)) {
            Log.w(TAG, "launcher database not found; tried " + trace);
        }
        return null;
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
     * 进程刚起来（Application.attach）时从模块配置里读，直接写库。
     *
     * <p>这条不依赖桌面布局，是启动最早的一次机会；布局快照那条留作兜底。</p>
     */
    public static boolean applyFromPrefs(Context context) {
        Log.i(TAG, "attach sync begin");
        if (context == null) {
            Log.w(TAG, "attach sync skipped: no context");
            return false;
        }
        Map<String, String> mappings;
        try {
            mappings = readMappings();
        } catch (Throwable t) {
            Log.w(TAG, "attach sync read prefs failed", t);
            return false;
        }
        Log.i(TAG, "attach sync mappings=" + mappings.size());
        if (mappings.isEmpty()) return false;
        return applyIfNeeded(context, mappings);
    }

    /**
     * 直接吃桌面布局快照里的自定义标题包，解析后按需写库。
     *
     * <p>调用点是 native 每次布局都会走的快照构造，必定执行；写库前先比对库里的现值，
     * 已经在位就什么都不做，因此不会形成「写库 → 重启 → 又写库」的循环。</p>
     *
     * @return 是否真的写入并触发了桌面重启
     */
    public static boolean syncFromSnapshotValues(java.util.Map<String, Object> values) {
        try {
            if (values == null) return false;
            Object packet = values.get(KEY_SET);
            if (!(packet instanceof String)) return false;
            Object onoff = values.get(KEY_ONOFF);
            if (onoff instanceof Boolean && !((Boolean) onoff)) return false;
            String[][] parsed = com.PengPaiOS4.app.libhook.provider.HomeLayoutPrefsSnapshot
                .customTitles((String) packet);
            if (parsed == null || parsed.length == 0) return false;
            Map<String, String> mappings = new LinkedHashMap<>();
            for (String[] row : parsed) {
                if (row == null || row.length != 2) continue;
                mappings.put(row[0], row[1]);
            }
            if (mappings.isEmpty()) return false;
            Context context = currentApplication();
            if (context == null) {
                Log.w(TAG, "no application context");
                return false;
            }
            return applyIfNeeded(context, mappings);
        } catch (Throwable t) {
            Log.w(TAG, "sync failed", t);
            return false;
        }
    }

    private static Context currentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
            // 拿不到上下文就跳过这一轮。
        }
        return null;
    }

    /** 库里已经是目标标题就直接返回，不重复写入。 */
    private static boolean alreadyApplied(SQLiteDatabase db, Map<String, String> mappings) {
        boolean withLabel = hasColumn(db, "favorites", "label");
        Cursor cursor = null;
        try {
            for (Map.Entry<String, String> entry : mappings.entrySet()) {
                String sql = withLabel
                    ? "select count(*) from favorites where intent like ? and title=? and label=?"
                    : "select count(*) from favorites where intent like ? and title=?";
                String like = "%component=" + entry.getKey() + "/%";
                cursor = withLabel
                    ? db.rawQuery(sql, new String[]{like, entry.getValue(), entry.getValue()})
                    : db.rawQuery(sql, new String[]{like, entry.getValue()});
                int count = cursor.moveToFirst() ? cursor.getInt(0) : 0;
                cursor.close();
                cursor = null;
                if (count <= 0) return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    /**
     * 比对后按需写库；写入成功则在几秒后让桌面重启一次，让新标题在本次开机内就显示。
     */
    public static boolean applyIfNeeded(Context context, Map<String, String> mappings) {
        File dbFile = findLauncherDatabase(context);
        if (dbFile == null) return false;
        Log.i(TAG, "using " + dbFile.getAbsolutePath());
        SQLiteDatabase db = null;
        int updated = 0;
        try {
            db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
            if (alreadyApplied(db, mappings)) {
                Log.i(TAG, "already applied, nothing to do");
                return false;
            }
            boolean withLabel = hasColumn(db, "favorites", "label");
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
            try {
                db.rawQuery("pragma wal_checkpoint(TRUNCATE)", null).close();
            } catch (Throwable ignored) {
                // 桌面还持有连接时 checkpoint 会失败，写入本身已提交。
            }
        } catch (Throwable t) {
            Log.w(TAG, "open launcher database failed", t);
            return false;
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Throwable ignored) {
                    // 忽略关闭异常。
                }
            }
        }
        Log.i(TAG, "applied=" + updated + "/" + mappings.size() + " db=" + dbFile.getName());
        if (updated > 0) {
            restartLauncherLater();
            return true;
        }
        return false;
    }

    /** 延后几秒结束桌面进程，让内核把新库读进内存；桌面是 home，系统会立即重建它。 */
    private static void restartLauncherLater() {
        Thread restarter = new Thread(() -> {
            try {
                Thread.sleep(4000);
                Runtime.getRuntime().exec(new String[]{"sh", "-c", "am force-stop com.miui.home"}).waitFor();
                Log.i(TAG, "launcher restart requested");
            } catch (Throwable t) {
                Log.w(TAG, "launcher restart failed", t);
            }
        }, "PengPaiTitleRestart");
        restarter.setDaemon(true);
        restarter.start();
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