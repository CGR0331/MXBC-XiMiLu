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

import com.PengPaiOS4.app.common.log.XposedLog;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.appbase.mihome.HomeBaseHookNew;
import com.PengPaiOS4.app.libhook.appbase.mihome.Version;
import com.PengPaiOS4.app.libhook.rules.home.layout.GridAutoScale;

/**
 * 桌面图标尺寸。
 *
 * 原始行为是固定返回「用户设定值（默认 182px）」，网格解锁之后格子变小、图标不变，
 * 图标就会互相压住、把底下的标题也盖掉。这里让返回值再乘上网格缩放系数：
 * 只有网格确实比默认更密时才缩小，其余情况与原来完全一致。
 */
public class IconSize extends HomeBaseHookNew {

    private static int scaledIconSize() {
        final int base = PrefsBridge.getInt("home_title_icon_size", 182);
        final int scaled = GridAutoScale.iconSize(base);
        if (scaled != base) {
            XposedLog.d("IconSize", "grid denser, icon " + base + "px -> " + scaled + "px");
        }
        return scaled;
    }

    @Version(isPad = false, min = 600000000)
    private void initOS3Hook() {
        findAndHookMethod("com.miui.home.common.gridconfig.GridConfig$IconConfig", "getIconSize",
                returnConstant(scaledIconSize()));
    }

    @Override
    public void initBase() {
        findAndHookMethod("com.miui.home.launcher.GridConfig$IconConfig", "getIconSize",
                returnConstant(scaledIconSize()));
    }
}