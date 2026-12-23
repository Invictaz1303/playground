package com.toytao.dice.data

/** Which colour scheme the app uses. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** How long the tumble animation runs. */
enum class AnimationSpeed { FAST, NORMAL, OFF }

/**
 * The selectable dice colours as ARGB values: [body] fills the die, [ink] draws pips and
 * numbers, [edge] draws the outline.
 */
enum class DiceColor(val body: Long, val ink: Long, val edge: Long) {
    IVORY(0xFFFDF6E3, 0xFF2B2118, 0xFF8A7A5C),
    RED(0xFFD32F2F, 0xFFFFFFFF, 0xFF8E1B1B),
    BLUE(0xFF1E63C9, 0xFFFFFFFF, 0xFF123F85),
    GREEN(0xFF2E8B57, 0xFFFFFFFF, 0xFF1B5A37),
    PURPLE(0xFF7B3FC4, 0xFFFFFFFF, 0xFF4E2683),
    BLACK(0xFF23272E, 0xFFFFD54F, 0xFF6B7280),
}

/** Everything on the settings screen. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val diceColor: DiceColor = DiceColor.IVORY,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val shakeToRoll: Boolean = true,
    val keepScreenOn: Boolean = false,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
)
