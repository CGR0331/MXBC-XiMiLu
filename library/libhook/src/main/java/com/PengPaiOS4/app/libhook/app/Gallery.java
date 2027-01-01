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
package com.PengPaiOS4.app.libhook.app;

import com.hchen.database.HookBase;
import com.PengPaiOS4.app.common.utils.PrefsBridge;
import com.PengPaiOS4.app.libhook.base.BaseLoad;
import com.PengPaiOS4.app.libhook.rules.gallery.ChangeBackupServer;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableHdrEnhance;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableIdPhoto;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableMagicMatting;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableOcr;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableOcrForm;
import com.PengPaiOS4.app.libhook.rules.gallery.EnablePdf;
import com.PengPaiOS4.app.libhook.rules.gallery.EnablePhotoMovie;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableVideoEditor;
import com.PengPaiOS4.app.libhook.rules.gallery.EnableVideoPost;
import com.PengPaiOS4.app.libhook.rules.gallery.LongerTrashbinTime;
import com.PengPaiOS4.app.libhook.rules.gallery.UnPrivacyWatermark;
import com.PengPaiOS4.app.libhook.rules.screenshot.ScreenshotSaveMode;

@HookBase(targetPackage = "com.miui.gallery")
public class Gallery extends BaseLoad {

    @Override
    public void onPackageLoaded() {
        initHook(new LongerTrashbinTime(), PrefsBridge.getBoolean("gallery_longer_trashbin_time"));
        initHook(new UnPrivacyWatermark(), PrefsBridge.getBoolean("gallery_enable_un_privacy_watermark"));
        initHook(new EnableHdrEnhance(), PrefsBridge.getBoolean("gallery_enable_hdr_enhanced"));
        initHook(new EnablePdf(), PrefsBridge.getBoolean("gallery_enable_pdf"));
        initHook(new EnablePhotoMovie(), PrefsBridge.getBoolean("gallery_enable_photo_movie"));
        initHook(new EnableIdPhoto(), PrefsBridge.getBoolean("gallery_enable_id_photo"));
        initHook(new EnableMagicMatting(), PrefsBridge.getBoolean("gallery_enable_magic_matting"));
        initHook(new EnableVideoPost(), PrefsBridge.getBoolean("gallery_enable_video_post"));
        initHook(new EnableVideoEditor(), PrefsBridge.getBoolean("gallery_enable_video_editor"));
        initHook(new EnableOcr(), PrefsBridge.getBoolean("gallery_enable_ocr"));
        initHook(new EnableOcrForm(), PrefsBridge.getBoolean("gallery_enable_ocr_form"));
        initHook(new ChangeBackupServer(), PrefsBridge.getStringAsInt("gallery_backup_server", 0) != 0);
        initHook(ScreenshotSaveMode.INSTANCE, PrefsBridge.getBoolean("screenshot_save_mode_keep_both"));
    }
}
