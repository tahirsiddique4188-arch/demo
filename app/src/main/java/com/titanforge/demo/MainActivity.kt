package com.titanforge.demo

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var prefs: GamePrefs
    private lateinit var renderer: RacingGlRenderer
    private var glSurfaceView: GLSurfaceView? = null
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var toneGenerator: ToneGenerator? = null

    private var hudState by mutableStateOf(RaceHudState())
    private var selectedCar by mutableStateOf(CarSpec.VORTEX_GT)
    private var selectedTrack by mutableStateOf(TrackTheme.NEON_NIGHT)
    private var steeringMode by mutableStateOf(SteeringMode.TOUCH)
    private var soundEnabled by mutableStateOf(true)
    private var totalRaces by mutableIntStateOf(0)

    private var leftPressed = false
    private var rightPressed = false
    private var boostPressed = false
    private var tiltNormalized = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = GamePrefs(this)
        selectedCar = prefs.selectedCar
        selectedTrack = prefs.selectedTrack
        steeringMode = prefs.steeringMode
        soundEnabled = prefs.soundEnabled
        totalRaces = prefs.totalRaces
        hudState = RaceHudState(bestScore = prefs.bestScore)

        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
        } catch (_: RuntimeException) {
            toneGenerator = null
        }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        renderer = RacingGlRenderer(
            onHudUpdate = { updated ->
                runOnUiThread {
                    hudState = updated
                }
            },
            onCrash = { finalScore, _, _, _ ->
                runOnUiThread {
                    prefs.bestScore = finalScore
                    hudState = hudState.copy(
                        phase = GamePhase.GAME_OVER,
                        score = finalScore,
                        bestScore = prefs.bestScore,
                        isNewBest = finalScore > 0 && finalScore >= prefs.bestScore
                    )
                    playTone(ToneGenerator.TONE_PROP_BEEP2, 180)
                }
            },
            onPickupNitro = {
                runOnUiThread {
                    playTone(ToneGenerator.TONE_PROP_ACK, 90)
                }
            }
        ).apply {
            updateConfig(selectedCar, selectedTrack, prefs.bestScore)
        }

        setContent {
            val darkScheme = darkColorScheme(
                primary = selectedCar.uiPrimary,
                background = Color(0xFF070A12),
                surface = Color(0xFF0E1422),
                onPrimary = Color(0xFF060911),
                onBackground = Color.White,
                onSurface = Color.White
            )

            MaterialTheme(colorScheme = darkScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                setEGLContextClientVersion(2)
                                setRenderer(renderer)
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glSurfaceView = this
                            }
                        }
                    )

                    RacingRootOverlay(
                        hud = hudState,
                        selectedCar = selectedCar,
                        selectedTrack = selectedTrack,
                        steeringMode = steeringMode,
                        soundEnabled = soundEnabled,
                        totalRaces = totalRaces,
                        onSelectCar = { car ->
                            selectedCar = car
                            prefs.selectedCar = car
                            renderer.updateConfig(selectedCar, selectedTrack, prefs.bestScore)
                        },
                        onSelectTrack = { track ->
                            selectedTrack = track
                            prefs.selectedTrack = track
                            renderer.updateConfig(selectedCar, selectedTrack, prefs.bestScore)
                        },
                        onSelectSteering = { mode ->
                            steeringMode = mode
                            prefs.steeringMode = mode
                            syncSensorRegistration()
                        },
                        onToggleSound = {
                            soundEnabled = !soundEnabled
                            prefs.soundEnabled = soundEnabled
                        },
                        onStartRace = {
                            totalRaces += 1
                            prefs.totalRaces = totalRaces
                            leftPressed = false
                            rightPressed = false
                            boostPressed = false
                            tiltNormalized = 0f
                            pushSteeringState()
                            renderer.setPhase(GamePhase.COUNTDOWN, prefs.bestScore)
                        },
                        onPauseRace = {
                            if (hudState.phase == GamePhase.RACING || hudState.phase == GamePhase.COUNTDOWN) {
                                renderer.setPhase(GamePhase.PAUSED, prefs.bestScore)
                            }
                        },
                        onResumeRace = {
                            if (hudState.phase == GamePhase.PAUSED) {
                                renderer.setPhase(GamePhase.RACING, prefs.bestScore)
                            }
                        },
                        onRestartRace = {
                            totalRaces += 1
                            prefs.totalRaces = totalRaces
                            leftPressed = false
                            rightPressed = false
                            boostPressed = false
                            tiltNormalized = 0f
                            pushSteeringState()
                            renderer.setPhase(GamePhase.COUNTDOWN, prefs.bestScore)
                        },
                        onReturnGarage = {
                            leftPressed = false
                            rightPressed = false
                            boostPressed = false
                            tiltNormalized = 0f
                            pushSteeringState()
                            renderer.setPhase(GamePhase.GARAGE, prefs.bestScore)
                        },
                        onLeftPressChange = { pressed ->
                            leftPressed = pressed
                            pushSteeringState()
                        },
                        onRightPressChange = { pressed ->
                            rightPressed = pressed
                            pushSteeringState()
                        },
                        onBoostPressChange = { pressed ->
                            boostPressed = pressed
                            pushSteeringState()
                        }
                    )
                }
            }
        }
    }

    private fun pushSteeringState() {
        val activeTilt = if (steeringMode == SteeringMode.TILT) tiltNormalized else 0f
        renderer.setSteeringControls(
            left = leftPressed,
            right = rightPressed,
            tilt = activeTilt,
            boost = boostPressed
        )
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        if (!soundEnabled) return
        try {
            toneGenerator?.startTone(toneType, durationMs)
        } catch (_: RuntimeException) {
            // Ignore audio hardware issues on silent devices
        }
    }

    private fun syncSensorRegistration() {
        val mgr = sensorManager ?: return
        val accel = accelerometer ?: return
        mgr.unregisterListener(this)
        if (steeringMode == SteeringMode.TILT) {
            mgr.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER && steeringMode == SteeringMode.TILT) {
            // Portrait tilt: tilting left gives positive X acceleration, tilting right gives negative X
            val rawX = event.values.firstOrNull() ?: 0f
            tiltNormalized = (-rawX / 4.2f).coerceIn(-1f, 1f)
            pushSteeringState()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
        syncSensorRegistration()
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        glSurfaceView?.onPause()
        if (hudState.phase == GamePhase.RACING || hudState.phase == GamePhase.COUNTDOWN) {
            renderer.setPhase(GamePhase.PAUSED, prefs.bestScore)
        }
    }

    override fun onDestroy() {
        sensorManager?.unregisterListener(this)
        toneGenerator?.release()
        toneGenerator = null
        super.onDestroy()
    }
}
