package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Pure Obsidian & Warm Bronze-Charcoal Surfaces matching user's reference design
val ObsidianBlack = Color(0xFF0A0906)
val TrueBlack = Color(0xFF000000)
val CharcoalSurface = Color(0xFF15130E)
val ElevatedSurface = Color(0xFF1B1811)
val UserBubbleSurface = Color(0xFF1F1B12)
val InputDockSurface = Color(0xFF14120D)
val DrawerSurface = Color(0xFF0E0D09)

// Luminous Metallic Gold Palette matching user's real IKA IA logo & screenshot
val GoldBright = Color(0xFFF6D96B)
val GoldPrimary = Color(0xFFE5BE3F)
val GoldDeep = Color(0xFFB38A1E)
val GoldAntique = Color(0xFF7A5D12)
val GoldContainer = Color(0xFF241E10)
val GoldHairline = Color(0xFF3E3520)
val GoldOutlineSubtle = Color(0xFF2B2516)

// Warm Editorial Text Tokens (high contrast)
val IvoryText = Color(0xFFF8F5EC)
val WarmMutedText = Color(0xFFAFA693)
val SubtleHintText = Color(0xFF8B8270)

// Semantic Accents harmonious with Black & Gold
val TerracottaError = Color(0xFFE57363)
val TerracottaContainer = Color(0xFF2E1714)
val EmeraldLive = Color(0xFF74C68B)
val HealthAccent = Color(0xFFE5989B)
val FarmAccent = Color(0xFF8AC48E)
val TradeAccent = Color(0xFFE5BE65)
val LearnAccent = Color(0xFF8EB8E5)

// Reusable Metallic Gold Gradients
val MetallicGoldBrush = Brush.linearGradient(
    colors = listOf(GoldBright, GoldPrimary, GoldDeep)
)

val SubtleGoldBorderBrush = Brush.linearGradient(
    colors = listOf(
        GoldBright.copy(alpha = 0.72f),
        GoldPrimary.copy(alpha = 0.35f),
        GoldDeep.copy(alpha = 0.65f)
    )
)

val CardGoldBorderBrush = Brush.linearGradient(
    colors = listOf(
        GoldPrimary.copy(alpha = 0.42f),
        GoldHairline,
        GoldPrimary.copy(alpha = 0.25f)
    )
)
