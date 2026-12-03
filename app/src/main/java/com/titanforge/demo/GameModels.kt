package com.titanforge.demo

import androidx.compose.ui.graphics.Color

enum class CarSpec(
    val id: String,
    val displayName: String,
    val tagline: String,
    val topSpeedKmh: Int,
    val baseSpeed: Float,
    val handling: Float,
    val nitroPower: Float,
    val bodyColor: FloatArray,
    val accentColor: FloatArray,
    val uiPrimary: Color,
    val uiSecondary: Color
) {
    VORTEX_GT(
        id = "vortex_gt",
        displayName = "Vortex GT-R",
        tagline = "Balanced twin-turbo street racer",
        topSpeedKmh = 260,
        baseSpeed = 36f,
        handling = 1.0f,
        nitroPower = 1.0f,
        bodyColor = floatArrayOf(0.11f, 0.78f, 0.96f, 1.0f),
        accentColor = floatArrayOf(0.95f, 0.98f, 1.0f, 1.0f),
        uiPrimary = Color(0xFF1CC7F5),
        uiSecondary = Color(0xFF0A4D68)
    ),
    APEX_VENOM(
        id = "apex_venom",
        displayName = "Apex Venom",
        tagline = "High-velocity track hypercar",
        topSpeedKmh = 295,
        baseSpeed = 42f,
        handling = 0.92f,
        nitroPower = 1.15f,
        bodyColor = floatArrayOf(0.96f, 0.24f, 0.36f, 1.0f),
        accentColor = floatArrayOf(1.0f, 0.76f, 0.18f, 1.0f),
        uiPrimary = Color(0xFFF53D5C),
        uiSecondary = Color(0xFF631424)
    ),
    PHANTOM_X(
        id = "phantom_x",
        displayName = "Phantom X",
        tagline = "Razor-sharp cornering & rapid nitro",
        topSpeedKmh = 275,
        baseSpeed = 38f,
        handling = 1.18f,
        nitroPower = 1.25f,
        bodyColor = floatArrayOf(0.22f, 0.90f, 0.56f, 1.0f),
        accentColor = floatArrayOf(0.12f, 0.22f, 0.32f, 1.0f),
        uiPrimary = Color(0xFF38E58E),
        uiSecondary = Color(0xFF104A30)
    );

    companion object {
        fun fromId(id: String?): CarSpec = entries.firstOrNull { it.id == id } ?: VORTEX_GT
    }
}

enum class TrackTheme(
    val id: String,
    val displayName: String,
    val skyColor: FloatArray,
    val roadColor: FloatArray,
    val stripeColor: FloatArray,
    val curbColorA: FloatArray,
    val curbColorB: FloatArray,
    val pillarColor: FloatArray,
    val accentHex: Color
) {
    NEON_NIGHT(
        id = "neon_night",
        displayName = "Cyber Night Highway",
        skyColor = floatArrayOf(0.04f, 0.05f, 0.12f, 1.0f),
        roadColor = floatArrayOf(0.12f, 0.13f, 0.18f, 1.0f),
        stripeColor = floatArrayOf(0.16f, 0.86f, 0.98f, 1.0f),
        curbColorA = floatArrayOf(0.95f, 0.18f, 0.58f, 1.0f),
        curbColorB = floatArrayOf(0.14f, 0.16f, 0.26f, 1.0f),
        pillarColor = floatArrayOf(0.28f, 0.22f, 0.56f, 1.0f),
        accentHex = Color(0xFF29DBFA)
    ),
    SUNSET_CANYON(
        id = "sunset_canyon",
        displayName = "Crimson Canyon Run",
        skyColor = floatArrayOf(0.24f, 0.08f, 0.14f, 1.0f),
        roadColor = floatArrayOf(0.17f, 0.12f, 0.13f, 1.0f),
        stripeColor = floatArrayOf(1.0f, 0.78f, 0.28f, 1.0f),
        curbColorA = floatArrayOf(1.0f, 0.45f, 0.12f, 1.0f),
        curbColorB = floatArrayOf(0.95f, 0.92f, 0.85f, 1.0f),
        pillarColor = floatArrayOf(0.62f, 0.24f, 0.16f, 1.0f),
        accentHex = Color(0xFFFF8C24)
    ),
    ARCTIC_CIRCUIT(
        id = "arctic_circuit",
        displayName = "Glacier Speed Strip",
        skyColor = floatArrayOf(0.07f, 0.16f, 0.26f, 1.0f),
        roadColor = floatArrayOf(0.14f, 0.18f, 0.23f, 1.0f),
        stripeColor = floatArrayOf(0.75f, 0.95f, 1.0f, 1.0f),
        curbColorA = floatArrayOf(0.15f, 0.65f, 0.95f, 1.0f),
        curbColorB = floatArrayOf(0.88f, 0.95f, 1.0f, 1.0f),
        pillarColor = floatArrayOf(0.32f, 0.58f, 0.78f, 1.0f),
        accentHex = Color(0xFF56C2FF)
    );

    companion object {
        fun fromId(id: String?): TrackTheme = entries.firstOrNull { it.id == id } ?: NEON_NIGHT
    }
}

enum class SteeringMode(val label: String) {
    TOUCH("Touch Buttons"),
    TILT("Tilt Gyro")
}

enum class GamePhase {
    GARAGE,
    COUNTDOWN,
    RACING,
    PAUSED,
    GAME_OVER
}

data class RaceHudState(
    val phase: GamePhase = GamePhase.GARAGE,
    val score: Int = 0,
    val bestScore: Int = 0,
    val distanceMeters: Int = 0,
    val speedKmh: Int = 0,
    val nitro: Float = 0.75f, // 0f..1f
    val isBoosting: Boolean = false,
    val countdownValue: Int = 3,
    val isNewBest: Boolean = false,
    val nearMissCount: Int = 0,
    val nitroPickups: Int = 0
)
