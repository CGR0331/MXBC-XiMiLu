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
package com.PengPaiOS4.app.libhook.util;

/**
 * 直写 logcat 的诊断日志。
 *
 * <p>模块自己的日志系统会按等级过滤，排障时经常连一条 INFO 都留不下；这里直接用
 * {@code android.util.Log}，tag 固定，设备上一条命令就能抓全：
 *
 * <pre>logcat -d -s PengPaiOS4Diag</pre>
 */
public final class DiagLog {

    public static final String TAG = "PengPaiOS4Diag";

    private DiagLog() {
    }

    public static void i(String message) {
        try {
            android.util.Log.i(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    public static void w(String message) {
        try {
            android.util.Log.w(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String message, Throwable throwable) {
        try {
            android.util.Log.e(TAG, message, throwable);
        } catch (Throwable ignored) {
        }
    }
}