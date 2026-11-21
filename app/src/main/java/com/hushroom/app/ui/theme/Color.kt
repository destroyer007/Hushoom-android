package com.hushroom.app.ui.theme

import androidx.compose.ui.graphics.Color

// Surface Hierarchy (Ambient white with delicate purple glass backdrop)
val SurfaceBackground = Color(0xFFFAFAFD)
val SurfaceContainerLowest = Color(0xFFFFFFFF)
val SurfaceContainerLow = Color(0xFFFFFFFF)
val SurfaceContainer = Color(0xFFFFFFFF) // Pure White cards & sections
val SurfaceContainerHigh = Color(0xFFF7ECFC) // Soft glassy primary highlight
val SurfaceContainerHighest = Color(0xFFF2DEFA)

val OnSurface = Color(0xFF121316)
val OnSurfaceVariant = Color(0xFF555861)
val OutlineColor = Color(0xFFE9EBEF) // Ultra-clean subtle micro-border

// Primary: Bright & Vibrant Radiant Purple (#8E24AA - exact same purple hue, glowing & glassy)
val PrimaryEmerald = Color(0xFF8E24AA)
val PrimaryContainer = Color(0xFFF5E6FC)
val OnPrimary = Color(0xFFFFFFFF)
val OnPrimaryContainer = Color(0xFF3B0748)

// Secondary: Soft Warm Amber Accent
val SecondaryGold = Color(0xFF9C6A28)
val SecondaryContainer = Color(0xFFFDEFD8)
val OnSecondary = Color(0xFFFFFFFF)
val OnSecondaryContainer = Color(0xFF3D2305)

// Tertiary: Vibrant Mint (Presence & Live status indicators)
val TertiaryMint = Color(0xFF10B981)
val TertiaryContainer = Color(0xFFD1FAE5)
val OnTertiary = Color(0xFFFFFFFF)

// Glassmorphism & Translucent Overlays
val GlassSurfaceFill = Color(0xCCFFFFFF) // Semi-transparent frosted white glass
val GlassSurfaceTint = Color(0x148E24AA) // Subtle translucent purple glass wash
val GlassBorderStroke = Color(0x288E24AA) // Delicate glowing purple border
val GlassHighlightRim = Color(0x60FFFFFF) // Soft white edge rim
val GlassHeaderBackground = Color(0xF2FFFFFF) // Translucent top/bottom bar fill

// Error / Alert
val ErrorTone = Color(0xFFDC2626)
val ErrorContainer = Color(0xFFFEE2E2)
val OnError = Color(0xFFFFFFFF)

// Backward-compatibility aliases
val PrimaryElectricPurple = PrimaryEmerald
val SecondaryCyan = SecondaryGold
val TertiaryNeonGreen = TertiaryMint
val ErrorNeon = ErrorTone
