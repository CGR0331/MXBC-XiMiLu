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
import com.PengPaiOS4.app.libhook.rules.notes.DisableAiWatermark;
import com.PengPaiOS4.app.libhook.rules.notes.UnlockAI;

@HookBase(targetPackage = "com.miui.notes")
public class Notes extends BaseLoad {

    @Override
    public void onPackageLoaded() {
        initHook(new DisableAiWatermark(), PrefsBridge.getBoolean("notes_disable_ai_watermark"));
        initHook(UnlockAI.INSTANCE, PrefsBridge.getStringAsInt("notes_unlock_ai_mode", 0) != 0);
    }
}
