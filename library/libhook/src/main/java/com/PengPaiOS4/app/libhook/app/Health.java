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

package com.PengPaiOS4.app.libhook.app;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.health.DisableSplashAd;
import com.PengPaiOS4.app.libhook.rules.health.UnlockFoucsAuth;

@HookBase(targetPackage = "com.mi.health")
public class Health extends BaseLoad {
    @Override
    public void onPackageLoaded() {
        initHook(new DisableSplashAd(), PrefsBridge.getBoolean("health_disable_splash_ad"));
        initHook(UnlockFoucsAuth.INSTANCE, PrefsBridge.getBoolean("health_unlock_foucs_app_sign_white_list"));
    }
}
