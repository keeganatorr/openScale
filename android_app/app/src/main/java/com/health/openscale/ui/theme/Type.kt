/*
 * openScale
 * Copyright (C) 2025 olie.xdev <olie.xdeveloper@googlemail.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.health.openscale.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val defaultType = Typography()

val AppTypography = defaultType.copy(
    displayLarge = defaultType.displayLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-2).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = defaultType.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = defaultType.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
    headlineSmall = defaultType.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    titleLarge = defaultType.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = defaultType.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = defaultType.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = defaultType.labelSmall.copy(fontWeight = FontWeight.SemiBold),
)
