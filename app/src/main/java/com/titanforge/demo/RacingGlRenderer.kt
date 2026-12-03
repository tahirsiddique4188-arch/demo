package com.titanforge.demo

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class RacingGlRenderer(
    private val onHudUpdate: (RaceHudState) -> Unit,
    private val onCrash: (finalScore: Int, distanceMeters: Int, nearMisses: Int, pickups: Int) -> Unit,
    private val onPickupNitro: () -> Unit
) : GLSurfaceView.Renderer {

    private data class TrafficCar(
        var lane: Int,
        var x: Float,
        var z: Float,
        var speed: Float,
        var color: FloatArray,
        var passed: Boolean = false
    )

    private data class NitroOrb(
        var lane: Int,
        var x: Float,
        var z: Float,
        var active: Boolean = true
    )

    private val lock = Any()

    @Volatile
    private var phase: GamePhase = GamePhase.GARAGE

    @Volatile
    private var carSpec: CarSpec = CarSpec.VORTEX_GT

    @Volatile
    private var trackTheme: TrackTheme = TrackTheme.NEON_NIGHT

    @Volatile
    private var steerLeftPressed: Boolean = false

    @Volatile
    private var steerRightPressed: Boolean = false

    @Volatile
    private var tiltInput: Float = 0f // -1f..1f

    @Volatile
    private var boostPressed: Boolean = false

    private var bestScore: Int = 0
    private var score: Int = 0
    private var distanceMeters: Float = 0f
    private var speedUnitsPerSec: Float = 36f
    private var nitro: Float = 0.75f
    private var isBoosting: Boolean = false
    private var nearMissCount: Int = 0
    private var nitroPickups: Int = 0

    private var playerX: Float = 0f
    private var playerRoll: Float = 0f
    private var playerYaw: Float = 0f
    private var roadScroll: Float = 0f
    private var countdownTimer: Float = 0f
    private var lastCountdownInt: Int = 3
    private var hudEmitAccum: Float = 0f
    private var lastFrameNanos: Long = 0L

    private val laneCenters = floatArrayOf(-2.4f, 0f, 2.4f)
    private val trafficCars = mutableListOf<TrafficCar>()
    private val nitroOrbs = mutableListOf<NitroOrb>()
    private val rng = Random(System.currentTimeMillis())

    private val rivalPalette = arrayOf(
        floatArrayOf(0.95f, 0.62f, 0.14f, 1.0f),
        floatArrayOf(0.68f, 0.25f, 0.95f, 1.0f),
        floatArrayOf(0.92f, 0.22f, 0.32f, 1.0f),
        floatArrayOf(0.20f, 0.76f, 0.65f, 1.0f)
    )

    // GL matrices & buffers
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var programId: Int = 0
    private var positionHandle: Int = 0
    private var mvpHandle: Int = 0
    private var colorHandle: Int = 0

    private lateinit var unitCubeBuffer: FloatBuffer
    private lateinit var unitQuadBuffer: FloatBuffer

    init {
        initEntities()
    }

    fun updateConfig(newCar: CarSpec, newTrack: TrackTheme, currentBest: Int) {
        synchronized(lock) {
            carSpec = newCar
            trackTheme = newTrack
            bestScore = maxOf(bestScore, currentBest)
            if (phase == GamePhase.GARAGE) {
                speedUnitsPerSec = newCar.baseSpeed
            }
        }
    }

    fun setPhase(newPhase: GamePhase, currentBest: Int = bestScore) {
        synchronized(lock) {
            bestScore = maxOf(bestScore, currentBest)
            phase = newPhase
            lastFrameNanos = 0L
            if (newPhase == GamePhase.COUNTDOWN) {
                resetRunState()
            }
            emitHudNow()
        }
    }

    fun setSteeringControls(left: Boolean, right: Boolean, tilt: Float, boost: Boolean) {
        steerLeftPressed = left
        steerRightPressed = right
        tiltInput = tilt.coerceIn(-1f, 1f)
        boostPressed = boost
    }

    private fun resetRunState() {
        score = 0
        distanceMeters = 0f
        speedUnitsPerSec = carSpec.baseSpeed
        nitro = 0.75f
        isBoosting = false
        nearMissCount = 0
        nitroPickups = 0
        playerX = 0f
        playerRoll = 0f
        playerYaw = 0f
        roadScroll = 0f
        countdownTimer = 3.0f
        lastCountdownInt = 3
        initEntities()
    }

    private fun initEntities() {
        trafficCars.clear()
        nitroOrbs.clear()

        for (i in 0 until 5) {
            val lane = rng.nextInt(3)
            val zPos = -34f - i * 24f
            val speed = 16f + rng.nextFloat() * 10f
            val col = rivalPalette[rng.nextInt(rivalPalette.size)]
            trafficCars.add(TrafficCar(lane, laneCenters[lane], zPos, speed, col))
        }

        for (i in 0 until 3) {
            val lane = rng.nextInt(3)
            val zPos = -22f - i * 38f
            nitroOrbs.add(NitroOrb(lane, laneCenters[lane], zPos, active = true))
        }
    }

    private fun emitHudNow() {
        val kmh = ((speedUnitsPerSec / carSpec.baseSpeed) * (carSpec.topSpeedKmh * 0.68f))
            .toInt()
            .coerceIn(0, carSpec.topSpeedKmh)
        val displayScore = score + distanceMeters.toInt()
        onHudUpdate(
            RaceHudState(
                phase = phase,
                score = displayScore,
                bestScore = maxOf(bestScore, displayScore),
                distanceMeters = distanceMeters.toInt(),
                speedKmh = kmh,
                nitro = nitro,
                isBoosting = isBoosting,
                countdownValue = lastCountdownInt.coerceAtLeast(1),
                isNewBest = displayScore > bestScore && displayScore > 0,
                nearMissCount = nearMissCount,
                nitroPickups = nitroPickups
            )
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val sky = trackTheme.skyColor
        GLES20.glClearColor(sky[0], sky[1], sky[2], sky[3])
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)

        unitCubeBuffer = buildUnitCubeBuffer()
        unitQuadBuffer = buildUnitQuadBuffer()

        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_SRC)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_SRC)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vertexShader)
            GLES20.glAttachShader(prog, fragmentShader)
            GLES20.glLinkProgram(prog)
        }

        positionHandle = GLES20.glGetAttribLocation(programId, "aPosition")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        colorHandle = GLES20.glGetUniformLocation(programId, "uColor")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, width, safeHeight)
        val ratio = width.toFloat() / safeHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, ratio, 0.5f, 180f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) {
            0.016f
        } else {
            ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = now

        val currentTheme = trackTheme
        val currentCar = carSpec

        synchronized(lock) {
            when (phase) {
                GamePhase.GARAGE -> {
                    roadScroll = (roadScroll + currentCar.baseSpeed * 0.45f * dt) % 8f
                    playerX = sin(now * 0.0000000012).toFloat() * 0.8f
                    playerRoll = 0f
                    playerYaw = sin(now * 0.0000000018).toFloat() * 6f
                }

                GamePhase.COUNTDOWN -> {
                    countdownTimer -= dt
                    val nextInt = kotlin.math.ceil(countdownTimer).toInt().coerceIn(1, 3)
                    if (nextInt != lastCountdownInt) {
                        lastCountdownInt = nextInt
                        emitHudNow()
                    }
                    if (countdownTimer <= 0f) {
                        phase = GamePhase.RACING
                        emitHudNow()
                    }
                }

                GamePhase.RACING -> {
                    updateRaceSimulation(dt, currentCar)
                }

                GamePhase.PAUSED, GamePhase.GAME_OVER -> {
                    // Hold current frame
                }
            }
        }

        val sky = currentTheme.skyColor
        GLES20.glClearColor(sky[0], sky[1], sky[2], sky[3])
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        GLES20.glUseProgram(programId)

        val camX = if (phase == GamePhase.GARAGE) playerX * 0.5f else playerX * 0.65f
        val camY = if (phase == GamePhase.GARAGE) 3.4f else 4.2f
        val camZ = if (phase == GamePhase.GARAGE) 7.5f else 8.5f
        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            playerX * 0.45f, 1.0f, -14f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        drawRoadAndProps(currentTheme)
        drawNitroOrbs(now)
        drawTrafficCars()
        drawPlayerCar(currentCar)
    }

    private fun updateRaceSimulation(dt: Float, car: CarSpec) {
        val steerAxis = when {
            steerLeftPressed && !steerRightPressed -> -1f
            steerRightPressed && !steerLeftPressed -> 1f
            abs(tiltInput) > 0.08f -> tiltInput
            else -> 0f
        }

        val lateralSpeed = 8.8f * car.handling
        playerX = (playerX + steerAxis * lateralSpeed * dt).coerceIn(-3.6f, 3.6f)
        val targetRoll = -steerAxis * 16f
        val targetYaw = -steerAxis * 10f
        playerRoll += (targetRoll - playerRoll) * (10f * dt).coerceAtMost(1f)
        playerYaw += (targetYaw - playerYaw) * (10f * dt).coerceAtMost(1f)

        val wantsBoost = boostPressed && nitro > 0.02f
        if (wantsBoost) {
            isBoosting = true
            nitro = (nitro - 0.34f * dt).coerceAtLeast(0f)
        } else {
            isBoosting = false
            nitro = (nitro + 0.09f * dt).coerceAtMost(1f)
        }

        val targetSpeed = car.baseSpeed +
            (distanceMeters * 0.015f).coerceAtMost(18f) +
            if (isBoosting) 16f * car.nitroPower else 0f
        speedUnitsPerSec += (targetSpeed - speedUnitsPerSec) * (5.5f * dt).coerceAtMost(1f)

        val travelDelta = speedUnitsPerSec * dt
        distanceMeters += travelDelta * 0.65f
        roadScroll = (roadScroll + travelDelta) % 8f

        for (orb in nitroOrbs) {
            if (!orb.active) {
                orb.z += travelDelta * 0.7f
                if (orb.z > 8f) {
                    respawnOrb(orb)
                }
                continue
            }
            orb.z += travelDelta
            if (abs(orb.z) < 2.1f && abs(orb.x - playerX) < 1.35f) {
                orb.active = false
                nitro = (nitro + 0.32f).coerceAtMost(1f)
                nitroPickups += 1
                score += 120
                onPickupNitro()
                emitHudNow()
            } else if (orb.z > 9f) {
                respawnOrb(orb)
            }
        }

        for (rival in trafficCars) {
            val relativeDelta = (speedUnitsPerSec - rival.speed) * dt
            rival.z += relativeDelta

            if (!rival.passed && rival.z > 1.8f) {
                rival.passed = true
                val lateralGap = abs(rival.x - playerX)
                if (lateralGap in 1.35f..2.35f) {
                    nearMissCount += 1
                    score += 150
                } else {
                    score += 40
                }
            }

            if (abs(rival.z) < 2.5f && abs(rival.x - playerX) < 1.25f) {
                phase = GamePhase.GAME_OVER
                val finalScore = score + distanceMeters.toInt()
                bestScore = maxOf(bestScore, finalScore)
                emitHudNow()
                onCrash(finalScore, distanceMeters.toInt(), nearMissCount, nitroPickups)
                return
            }

            if (rival.z > 12f) {
                respawnTrafficCar(rival)
            }
        }

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.08f) {
            hudEmitAccum = 0f
            emitHudNow()
        }
    }

    private fun respawnOrb(orb: NitroOrb) {
        val lane = rng.nextInt(3)
        orb.lane = lane
        orb.x = laneCenters[lane]
        orb.z = -75f - rng.nextFloat() * 45f
        orb.active = true
    }

    private fun respawnTrafficCar(car: TrafficCar) {
        val lane = rng.nextInt(3)
        car.lane = lane
        car.x = laneCenters[lane]
        car.z = -85f - rng.nextFloat() * 40f
        car.speed = 15f + rng.nextFloat() * 12f
        car.color = rivalPalette[rng.nextInt(rivalPalette.size)]
        car.passed = false
    }

    private fun drawRoadAndProps(theme: TrackTheme) {
        // Main asphalt deck
        drawBox(0f, -0.15f, -45f, 9.6f, 0.3f, 110f, theme.roadColor)

        // Left & right alternating curbs
        val segmentLen = 8f
        var z = -96f + roadScroll
        var index = 0
        while (z < 16f) {
            val curbCol = if (index % 2 == 0) theme.curbColorA else theme.curbColorB
            drawBox(-4.95f, 0.05f, z, 0.45f, 0.25f, segmentLen * 0.92f, curbCol)
            drawBox(4.95f, 0.05f, z, 0.45f, 0.25f, segmentLen * 0.92f, curbCol)

            // Lane dividers
            drawBox(-1.2f, 0.01f, z, 0.12f, 0.02f, segmentLen * 0.45f, theme.stripeColor)
            drawBox(1.2f, 0.01f, z, 0.12f, 0.02f, segmentLen * 0.45f, theme.stripeColor)

            // Side pylons / pillars every 2nd segment
            if (index % 2 == 0) {
                drawBox(-6.6f, 2.2f, z, 0.55f, 4.4f, 0.55f, theme.pillarColor)
                drawBox(6.6f, 2.2f, z, 0.55f, 4.4f, 0.55f, theme.pillarColor)
            }

            z += segmentLen
            index += 1
        }
    }

    private fun drawNitroOrbs(nowNanos: Long) {
        val bob = sin(nowNanos * 0.000000005).toFloat() * 0.22f
        val orbColor = floatArrayOf(0.15f, 0.92f, 1.0f, 1.0f)
        for (orb in nitroOrbs) {
            if (orb.active) {
                drawBox(orb.x, 0.95f + bob, orb.z, 0.75f, 0.75f, 0.75f, orbColor)
            }
        }
    }

    private fun drawTrafficCars() {
        for (rival in trafficCars) {
            drawCarMesh(
                x = rival.x,
                z = rival.z,
                rollDeg = 0f,
                yawDeg = 0f,
                bodyColor = rival.color,
                cabinColor = floatArrayOf(0.10f, 0.13f, 0.18f, 1.0f),
                boosting = false
            )
        }
    }

    private fun drawPlayerCar(car: CarSpec) {
        drawCarMesh(
            x = playerX,
            z = 0f,
            rollDeg = playerRoll,
            yawDeg = playerYaw,
            bodyColor = car.bodyColor,
            cabinColor = car.accentColor,
            boosting = isBoosting
        )
    }

    private fun drawCarMesh(
        x: Float,
        z: Float,
        rollDeg: Float,
        yawDeg: Float,
        bodyColor: FloatArray,
        cabinColor: FloatArray,
        boosting: Boolean
    ) {
        // Lower chassis
        drawBox(x, 0.42f, z, 1.55f, 0.48f, 3.2f, bodyColor, rollDeg, yawDeg)
        // Upper cabin / cockpit
        drawBox(x, 0.86f, z + 0.1f, 1.22f, 0.42f, 1.65f, cabinColor, rollDeg, yawDeg)
        // Rear spoiler
        drawBox(x, 0.95f, z + 1.45f, 1.62f, 0.14f, 0.35f, bodyColor, rollDeg, yawDeg)

        if (boosting) {
            val flameColor = floatArrayOf(1.0f, 0.65f, 0.12f, 1.0f)
            drawBox(x - 0.35f, 0.42f, z + 1.85f, 0.24f, 0.24f, 0.85f, flameColor, rollDeg, yawDeg)
            drawBox(x + 0.35f, 0.42f, z + 1.85f, 0.24f, 0.24f, 0.85f, flameColor, rollDeg, yawDeg)
        }
    }

    private fun drawBox(
        x: Float,
        y: Float,
        z: Float,
        scaleX: Float,
        scaleY: Float,
        scaleZ: Float,
        color: FloatArray,
        rollDeg: Float = 0f,
        yawDeg: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        }
        if (rollDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        }
        Matrix.scaleM(modelMatrix, 0, scaleX, scaleY, scaleZ)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, unitCubeBuffer)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4fv(colorHandle, 1, color, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun buildUnitCubeBuffer(): FloatBuffer {
        val vertices = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f,   0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
            // Back (-Z)
             0.5f, -0.5f, -0.5f,  -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,
             0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,   0.5f,  0.5f, -0.5f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f,  -0.5f, -0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f,  0.5f,  -0.5f,  0.5f, -0.5f,
            // Right (+X)
             0.5f, -0.5f,  0.5f,   0.5f, -0.5f, -0.5f,   0.5f,  0.5f, -0.5f,
             0.5f, -0.5f,  0.5f,   0.5f,  0.5f, -0.5f,   0.5f,  0.5f,  0.5f,
            // Top (+Y)
            -0.5f,  0.5f,  0.5f,   0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,
            -0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f,   0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,  -0.5f, -0.5f,  0.5f
        )
        return ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertices)
                position(0)
            }
    }

    private fun buildUnitQuadBuffer(): FloatBuffer {
        val vertices = floatArrayOf(
            -0.5f, 0f, -0.5f,
             0.5f, 0f, -0.5f,
             0.5f, 0f,  0.5f,
            -0.5f, 0f, -0.5f,
             0.5f, 0f,  0.5f,
            -0.5f, 0f,  0.5f
        )
        return ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertices)
                position(0)
            }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER_SRC = """
            uniform mat4 uMvpMatrix;
            attribute vec4 aPosition;
            void main() {
                gl_Position = uMvpMatrix * aPosition;
            }
        """

        private const val FRAGMENT_SHADER_SRC = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
    }
}
