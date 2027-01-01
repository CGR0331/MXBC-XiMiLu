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
package com.PengPaiOS4.app.libhook.app.Home.os4;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.home.HomePortraitReverse;
import com.PengPaiOS4.app.libhook.rules.home.gesture.HomeGestureOS4;
import com.PengPaiOS4.app.libhook.rules.home.other.HomeSettingsOS4;
import com.PengPaiOS4.app.libhook.rules.home.other.NativeHomeHooksOS4;
import com.PengPaiOS4.app.libhook.rules.home.title.HomeTitleOverrideOS4;
import com.PengPaiOS4.app.libhook.rules.home.title.IconTitleCustomization;

@HookBase(targetPackage = "com.miui.home", deviceType = 2, minOSVersion = 4.0F)
public class HomePhone extends BaseLoad {
    @Override
    public void onPackageLoaded() {
        NativeHomeHooksOS4.INSTANCE.init();
        initHook(HomeSettingsOS4.INSTANCE, true);
        // OS4 dock background is installed by SystemFrameworkB (HomeDockWindow).
        initHook(HomeGestureOS4.INSTANCE, true);
        initHook(new HomePortraitReverse(), PrefsBridge.getBoolean("home_other_portrait_reverse"));
        // OS4 桌面是 Flutter 渲染，老 ShortcutInfo.mLabel 那套传不过去，改在标签查询源头
        initHook(new HomeTitleOverrideOS4(),
            PrefsBridge.getBoolean("home_title_title_icontitlecustomization_onoff"));
        // Java 侧 ShortcutInfo 那条老通路也一并挂上，两路一起兜
        initHook(new IconTitleCustomization(),
            PrefsBridge.getBoolean("home_title_title_icontitlecustomization_onoff"));
    }
}
