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
package com.PengPaiOS4.app.libhook.rules.home.layout

import com.PengPaiOS4.app.common.utils.PrefsBridge
import com.PengPaiOS4.app.libhook.util.DiagLog

/**
 * 网格解锁后自动缩放图标与标题。
 *
 * 桌面把格子改密（例如 6x10）时，格子尺寸会变小，但图标与标题仍按默认尺寸绘制，
 * 结果就是图标互相压住、标题被盖掉。这里按「列数 / 行数相对默认网格的比例」算一个
 * 缩放系数，供三处使用：
 *
 *   - 图标尺寸：IconSize 的 getIconSize 返回值
 *   - 原生通道图标缩放档位：HomeLayoutNativeEndpointOS4 的 tweaks[8]
 *   - 标题字号：HomeSettingsOS4 推给 native 的桌面标题 sp
 *
 * 只在网格确实比默认更密时返回小于 1 的系数，其余情况返回 1，保持原样。
 */
object GridAutoScale {
    /** HyperOS 桌面默认网格：5 列 x 6 行；只用于算比例，不写回任何配置。 */
    private const val DEFAULT_CELL_X = 5
    private const val DEFAULT_CELL_Y = 6

    /** 图标档位里 70 = 系统默认尺寸（与设置页 SeekBar 的 defaultValue 一致）。 */
    private const val DEFAULT_ICON_PERCENT = 70

    /** 标题字号默认 12sp。 */
    private const val DEFAULT_TITLE_SP = 12

    /** 缩放系数下限，避免极端网格把图标压成点。 */
    private const val MIN_RATIO = 0.5f

    @Volatile
    private var lastLogged = -1f

    @JvmStatic
    fun ratio(): Float {
        if (!runCatching { PrefsBridge.getBoolean("home_layout_unlock_grids_new") }.getOrDefault(false)) {
            return 1f
        }
        val cellX = runCatching { PrefsBridge.getInt("home_layout_unlock_grids_cell_x", 0) }.getOrDefault(0)
        val cellY = runCatching { PrefsBridge.getInt("home_layout_unlock_grids_cell_y", 0) }.getOrDefault(0)
        var ratio = 1f
        if (cellX > DEFAULT_CELL_X) ratio = minOf(ratio, DEFAULT_CELL_X.toFloat() / cellX)
        if (cellY > DEFAULT_CELL_Y) ratio = minOf(ratio, DEFAULT_CELL_Y.toFloat() / cellY)
        val result = ratio.coerceIn(MIN_RATIO, 1f)
        if (result != lastLogged) {
            lastLogged = result
            DiagLog.i("grid auto scale ratio=$result cellX=$cellX cellY=$cellY")
        }
        return result
    }

    /** 是否需要自动缩放（网格比默认更密）。 */
    @JvmStatic
    fun isDenser(): Boolean = ratio() < 1f

    /** 图标尺寸像素值按比例缩小。 */
    @JvmStatic
    fun iconSize(basePx: Int): Int {
        val ratio = ratio()
        if (ratio >= 1f) return basePx
        return (basePx * ratio).toInt().coerceAtLeast(24)
    }

    /** 图标缩放档位百分比按比例缩小（原生通道用 70 代表系统默认大小）。 */
    @JvmStatic
    fun iconScalePercent(basePercent: Int = DEFAULT_ICON_PERCENT): Int {
        val ratio = ratio()
        if (ratio >= 1f) return basePercent
        return (basePercent * ratio).toInt().coerceAtLeast(20)
    }

    /** 标题字号按比例缩小，最小 8sp。 */
    @JvmStatic
    fun titleSp(baseSp: Int): Int {
        val ratio = ratio()
        if (ratio >= 1f) return baseSp
        return (baseSp * ratio).toInt().coerceAtLeast(8).coerceAtMost(baseSp)
    }

    @JvmStatic
    fun defaultTitleSp(): Int = DEFAULT_TITLE_SP
}