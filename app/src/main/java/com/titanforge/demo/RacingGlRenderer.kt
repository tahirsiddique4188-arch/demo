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

    @Volatile private var phase: GamePhase = GamePhase.GARAGE
    @Volatile private var carSpec: CarSpec = CarSpec.VORTEX_GT
    @Volatile private var trackTheme: TrackTheme = TrackTheme.NEON_NIGHT
    @Volatile private var steerLeftPressed: Boolean = false
    @Volatile private var steerRightPressed: Boolean = false
    @Volatile private var tiltInput: Float = 0f
    @Volatile private var boostPressed: Boolean = false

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
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vertexShader)
            GLES20.glAttachShader(it, fragmentShader)
            GLES20.glLinkProgram(it)
        }
        positionHandle = GLES20.glGetAttribLocation(programId, "vPosition")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        colorHandle = GLES20.glGetUniformLocation(programId, "uColor")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, ratio, 0.1f, 150f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrameNanos = now

        updateSimulation(dt)

        val sky = trackTheme.skyColor
        GLES20.glClearColor(sky[0], sky[1], sky[2], sky[3])
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (programId == 0) return
        GLES20.glUseProgram(programId)

        // Setup camera
        Matrix.setLookAtM(
            viewMatrix, 0,
            playerX * 0.3f, 3.2f, 6.2f,
            playerX * 0.15f, 1.2f, -2.5f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        drawRoadAndScenery()
        drawTraffic()
        drawNitroOrbs()
        drawPlayerCar()
    }

    private fun updateSimulation(dt: Float) {
        val currentPhase = phase
        if (currentPhase == GamePhase.RACING) {
            isBoosting = boostPressed && nitro > 0.05f
            if (isBoosting) {
                nitro = (nitro - dt * 0.35f).coerceAtLeast(0f)
                speedUnitsPerSec = carSpec.baseSpeed * 1.5f * carSpec.nitroPower
            } else {
                nitro = (nitro + dt * 0.08f).coerceAtMost(1.0f)
                speedUnitsPerSec = carSpec.baseSpeed
            }

            val distStep = speedUnitsPerSec * dt
            distanceMeters += distStep * 2.2f
            roadScroll = (roadScroll + distStep * 3f) % 10f

            // Steering
            val steerInput = when {
                steerLeftPressed -> -1f
                steerRightPressed -> 1f
                else -> tiltInput
            }
            val targetX = steerInput * 3.6f * carSpec.handling
            playerX += (targetX - playerX) * (dt * 10f)
            playerX = playerX.coerceIn(-3.8f, 3.8f)
            playerRoll = -playerX * 12f
            playerYaw = -steerInput * 8f

            // Update traffic
            for (car in trafficCars) {
                car.z += (speedUnitsPerSec - car.speed) * dt
                if (car.z > 5f) {
                    car.lane = rng.nextInt(3)
                    car.x = laneCenters[car.lane]
                    car.z = -75f - rng.nextFloat() * 30f
                    car.speed = 14f + rng.nextFloat() * 12f
                    car.passed = false
                    score += 50
                }

                // Check collision
                val zDist = abs(car.z - (-1.5f))
                val xDist = abs(car.x - playerX)
                if (zDist < 1.8f && xDist < 1.1f) {
                    setPhase(GamePhase.GAME_OVER)
                    onCrash(score + distanceMeters.toInt(), distanceMeters.toInt(), nearMissCount, nitroPickups)
                    return
                }

                // Near miss
                if (!car.passed && car.z > -2.5f && car.z < 0f && xDist < 1.6f) {
                    car.passed = true
                    nearMissCount++
                    score += 150
                }
            }

            // Update nitro orbs
            for (orb in nitroOrbs) {
                orb.z += speedUnitsPerSec * dt
                if (orb.z > 4f) {
                    orb.lane = rng.nextInt(3)
                    orb.x = laneCenters[orb.lane]
                    orb.z = -90f - rng.nextFloat() * 40f
                    orb.active = true
                }
                if (orb.active) {
                    val zDist = abs(orb.z - (-1.5f))
                    val xDist = abs(orb.x - playerX)
                    if (zDist < 1.5f && xDist < 1.2f) {
                        orb.active = false
                        nitro = (nitro + 0.35f).coerceAtMost(1.0f)
                        nitroPickups++
                        score += 200
                        onPickupNitro()
                    }
                }
            }

            hudEmitAccum += dt
            if (hudEmitAccum >= 0.1f) {
                hudEmitAccum = 0f
                emitHudNow()
            }
        } else if (currentPhase == GamePhase.COUNTDOWN) {
            countdownTimer -= dt
            val intVal = countdownTimer.toInt() + 1
            if (intVal != lastCountdownInt) {
                lastCountdownInt = intVal
                emitHudNow()
            }
            if (countdownTimer <= 0f) {
                setPhase(GamePhase.RACING)
            }
        }
    }

    private fun drawRoadAndScenery() {
        // Road surface
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.1f, -25f)
        Matrix.scaleM(modelMatrix, 0, 9f, 0.1f, 70f)
        drawCube(trackTheme.roadColor)

        // Center Stripe
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.01f, -25f)
        Matrix.scaleM(modelMatrix, 0, 0.25f, 0.12f, 70f)
        drawCube(trackTheme.stripeColor)

        // Curbs
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -4.6f, 0.02f, -25f)
        Matrix.scaleM(modelMatrix, 0, 0.4f, 0.12f, 70f)
        drawCube(trackTheme.curbColorA)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 4.6f, 0.02f, -25f)
        Matrix.scaleM(modelMatrix, 0, 0.4f, 0.12f, 70f)
        drawCube(trackTheme.curbColorB)
    }

    private fun drawTraffic() {
        for (car in trafficCars) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, car.x, 0.45f, car.z)
            Matrix.scaleM(modelMatrix, 0, 1.5f, 0.8f, 2.8f)
            drawCube(car.color)
        }
    }

    private fun drawNitroOrbs() {
        for (orb in nitroOrbs) {
            if (!orb.active) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, orb.x, 0.6f, orb.z)
            Matrix.scaleM(modelMatrix, 0, 0.7f, 0.7f, 0.7f)
            drawCube(floatArrayOf(0.1f, 0.9f, 1.0f, 1.0f))
        }
    }

    private fun drawPlayerCar() {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, playerX, 0.45f, -1.5f)
        Matrix.rotateM(modelMatrix, 0, playerYaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, playerRoll, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 1.55f, 0.75f, 2.9f)
        drawCube(carSpec.bodyColor)
    }

    private fun drawCube(color: FloatArray) {
        GLES20.glUniform4fv(colorHandle, 1, color, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)

        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, unitCubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun compileShader(type: Int, shaderCode: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, shaderCode)
            GLES20.glCompileShader(shader)
        }
    }

    private fun buildUnitCubeBuffer(): FloatBuffer {
        val coords = floatArrayOf(
            // Front
            -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
            // Back
            -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,
            // Left
            -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f,
            // Right
            0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,
            0.5f, -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,
            // Top
            -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,
            -0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,
            // Bottom
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f
        )
        return ByteBuffer.allocateDirect(coords.size * 4).run {
            order(ByteOrder.nativeOrder())
            asFloatBuffer().apply {
                put(coords)
                position(0)
            }
        }
    }

    private fun buildUnitQuadBuffer(): FloatBuffer {
        val coords = floatArrayOf(
            -0.5f,  0.5f, 0f,
            -0.5f, -0.5f, 0f,
             0.5f, -0.5f, 0f,
            -0.5f,  0.5f, 0f,
             0.5f, -0.5f, 0f,
             0.5f,  0.5f, 0f
        )
        return ByteBuffer.allocateDirect(coords.size * 4).run {
            order(ByteOrder.nativeOrder())
            asFloatBuffer().apply {
                put(coords)
                position(0)
            }
        }
    }

    companion object {
        private const val VERTEX_SHADER_SRC =
            "uniform mat4 uMVPMatrix;\n" +
            "attribute vec4 vPosition;\n" +
            "void main() {\n" +
            "  gl_Position = uMVPMatrix * vPosition;\n" +
            "}\n"

        private const val FRAGMENT_SHADER_SRC =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "void main() {\n" +
            "  gl_FragColor = uColor;\n" +
            "}\n"
    }
}
