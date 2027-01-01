package com.PengPaiOS4.app.libhook.app;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.voiceassist.OpenRecognizedLinksInDefaultBrowser;
import com.PengPaiOS4.app.libhook.rules.voiceassist.RemoveScreenTransWatermark;
import com.PengPaiOS4.app.libhook.rules.voiceassist.UnlockScreenTransBlacklist;

@HookBase(targetPackage = "com.miui.voiceassist")
public class VoiceAssist extends BaseLoad {
    @Override
    public void onPackageLoaded() {
        initHook(OpenRecognizedLinksInDefaultBrowser.INSTANCE, PrefsBridge.getBoolean("voiceassist_use_default_browser"));
        initHook(new RemoveScreenTransWatermark(), PrefsBridge.getBoolean("voiceassist_remove_screen_trans_watermark"));
        initHook(UnlockScreenTransBlacklist.INSTANCE, PrefsBridge.getBoolean("voiceassist_unlock_screen_trans_blacklist"));
    }
}
