package com.hesab.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class AppleColorPalette(
  val groupedBackground: Color,
  val cardBackground: Color,
  val elevatedBackground: Color,
  val fill: Color,
  val secondaryFill: Color,
  val separator: Color,
  val label: Color,
  val secondaryLabel: Color,
  val tertiaryLabel: Color,
  val systemBlue: Color,
  val systemGreen: Color,
  val systemRed: Color,
  val systemOrange: Color,
  val systemIndigo: Color,
)

val LightApplePalette =
  AppleColorPalette(
    groupedBackground = Color(0xFFF2F2F7),
    cardBackground = Color(0xFFFFFFFF),
    elevatedBackground = Color(0xFFFFFFFF),
    fill = Color(0x1F767680),
    secondaryFill = Color(0x14767680),
    separator = Color(0x2E3C3C43),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    systemBlue = Color(0xFF007AFF),
    systemGreen = Color(0xFF34C759),
    systemRed = Color(0xFFFF3B30),
    systemOrange = Color(0xFFFF9500),
    systemIndigo = Color(0xFF5856D6),
  )

val DarkApplePalette =
  AppleColorPalette(
    groupedBackground = Color(0xFF000000),
    cardBackground = Color(0xFF1C1C1E),
    elevatedBackground = Color(0xFF2C2C2E),
    fill = Color(0x3D767680),
    secondaryFill = Color(0x2E767680),
    separator = Color(0x99545458),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    systemBlue = Color(0xFF0A84FF),
    systemGreen = Color(0xFF30D158),
    systemRed = Color(0xFFFF453A),
    systemOrange = Color(0xFFFF9F0A),
    systemIndigo = Color(0xFF5E5CE6),
  )

// Kept for backward compatibility if referenced directly
val IncomeGreenLight = LightApplePalette.systemGreen
val IncomeGreenDark = DarkApplePalette.systemGreen
val ExpenseRedLight = LightApplePalette.systemRed
val ExpenseRedDark = DarkApplePalette.systemRed
