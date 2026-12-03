package com.titanforge.demo

import android.content.Context
import android.content.SharedPreferences

class GamePrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("titanforge_demo_prefs", Context.MODE_PRIVATE)

    var bestScore: Int
        get() = prefs.getInt(KEY_BEST_SCORE, 0)
        set(value) {
            prefs.edit().putInt(KEY_BEST_SCORE, maxOf(bestScore, value)).apply()
        }

    var totalRaces: Int
        get() = prefs.getInt(KEY_TOTAL_RACES, 0)
        set(value) {
            prefs.edit().putInt(KEY_TOTAL_RACES, value).apply()
        }

    var selectedCar: CarSpec
        get() = CarSpec.fromId(prefs.getString(KEY_CAR_ID, CarSpec.VORTEX_GT.id))
        set(value) {
            prefs.edit().putString(KEY_CAR_ID, value.id).apply()
        }

    var selectedTrack: TrackTheme
        get() = TrackTheme.fromId(prefs.getString(KEY_TRACK_ID, TrackTheme.NEON_NIGHT.id))
        set(value) {
            prefs.edit().putString(KEY_TRACK_ID, value.id).apply()
        }

    var steeringMode: SteeringMode
        get() {
            val raw = prefs.getString(KEY_STEERING_MODE, SteeringMode.TOUCH.name)
            return SteeringMode.entries.firstOrNull { it.name == raw } ?: SteeringMode.TOUCH
        }
        set(value) {
            prefs.edit().putString(KEY_STEERING_MODE, value.name).apply()
        }

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()
        }

    companion object {
        private const val KEY_BEST_SCORE = "best_score"
        private const val KEY_TOTAL_RACES = "total_races"
        private const val KEY_CAR_ID = "selected_car_id"
        private const val KEY_TRACK_ID = "selected_track_id"
        private const val KEY_STEERING_MODE = "steering_mode"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
    }
}
