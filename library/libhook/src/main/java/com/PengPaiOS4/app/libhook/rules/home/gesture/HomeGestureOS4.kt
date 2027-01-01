/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.PengPaiOS4.app.libhook.rules.home.gesture

import com.PengPaiOS4.app.libhook.base.BaseHook
import com.PengPaiOS4.app.libhook.rules.home.other.NativeHomeHooksOS4

/** Rust dispatch + DE bootstrap + authenticated WMS; no Java Activity or pre-fork callback thread. */
object HomeGestureOS4 : BaseHook() {
    override fun init() {
        NativeHomeHooksOS4.init()
    }
}
