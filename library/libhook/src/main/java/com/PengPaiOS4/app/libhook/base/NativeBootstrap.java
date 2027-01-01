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
package com.PengPaiOS4.app.libhook.base;

/**
 * 最先被初始化的一层：只负责把 native 库装进当前进程。
 *
 * <p>模块所有字符串常量都由 {@code Deobfuscator$HyperCeiler$libhook.getString(long)} 还原，
 * 那是 native 方法，实现在 libHyperCeilerNative.so 里。目标进程若没有这个 so，
 * 任何一处字符串求值都会直接抛，模块的 Java 入口还没来得及执行就整段停摆——
 * com.miui.home 正是这种情况（maps 里查不到该 so）。</p>
 *
 * <p>所以这层刻意不使用任何字符串字面量：tag 与消息全部用字符数组现场拼接，
 * 绕开构建期的字符串替换，保证本类能在 so 缺席时仍然跑完并留下日志。</p>
 */
public final class NativeBootstrap {

    private static final String TAG = new String(new char[]{'P', 'P', '4', 'B', 'o', 'o', 't'});
    private static final String LIB_NAME =
        new String(new char[]{'H', 'y', 'p', 'e', 'r', 'C', 'e', 'i', 'l', 'e', 'r', 'N', 'a', 't', 'i', 'v', 'e'});

    private NativeBootstrap() {
    }

    static {
        String state;
        try {
            System.loadLibrary(LIB_NAME);
            state = new String(new char[]{'l', 'o', 'a', 'd', ' ', 'o', 'k'});
        } catch (Throwable t) {
            state = new String(new char[]{'l', 'o', 'a', 'd', ' ', 'f', 'a', 'i', 'l', ':', ' '}) + t;
        }
        android.util.Log.i(TAG, state);
    }

    /** 供 java_init.list 顺序初始化用，空实现。 */
    public static void ping() {
    }
}
