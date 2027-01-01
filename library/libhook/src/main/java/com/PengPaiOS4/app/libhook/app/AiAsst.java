package com.PengPaiOS4.app.libhook.app;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.aiasst.NewAiCaptions;
import com.PengPaiOS4.app.libhook.rules.aiasst.UnlockSplitTranslation;

@HookBase(targetPackage = "com.xiaomi.aiasst.vision")
public class AiAsst extends BaseLoad {


    @Override
    public void onPackageLoaded() {
        initHook(NewAiCaptions.INSTANCE, PrefsBridge.getBoolean("aiasst_ai_captions"));
        initHook(UnlockSplitTranslation.INSTANCE, PrefsBridge.getBoolean("aiasst_unlock_split_screen_translation"));
    }
}
