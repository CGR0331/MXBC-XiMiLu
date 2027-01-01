package com.PengPaiOS4.app.libhook.app;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.photopicker.DisableReroute;

@HookBase(targetPackage = "com.android.photopicker")
public class PhotoPicker extends BaseLoad {
    @Override
    public void onPackageLoaded() {
        initHook(new DisableReroute(), PrefsBridge.getBoolean("photopicker_disable_reroute"));
    }
}
