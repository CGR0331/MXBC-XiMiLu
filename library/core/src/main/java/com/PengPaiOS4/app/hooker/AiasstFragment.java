package com.PengPaiOS4.app.hooker;

import androidx.preference.SwitchPreference;

import com.PengPaiOS4.app.core.R;
import com.PengPaiOS4.app.dashboard.DashboardFragment;

public class AiasstFragment extends DashboardFragment {

    SwitchPreference mSplitTranslation;

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.aiasst;
    }

    @Override
    public void initPrefs() {
        mSplitTranslation = findPreference("prefs_key_aiasst_unlock_split_screen_translation");

        setFuncHints("com.xiaomi.aiasst.vision",
            rule(mSplitTranslation, APP_HINT_UNSUPPORTED, APP_MATCH_OUT_OF_RANGE, atMost(540110140))
        );
    }
}
