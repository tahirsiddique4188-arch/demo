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
        positionHandle = GLES20.glGetAttribLocation(programId, "vPosition")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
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
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now

        var crashedScore: Int? = null
        var crashedDist = 0
        var crashedNearMiss = 0
        var crashedPickups = 0
        var pickedUpNitro = false

        synchronized(lock) {
            val sky = trackTheme.skyColor
            GLES20.glClearColor(sky[0], sky[1], sky[2], sky[3])
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

            if (phase == GamePhase.COUNTDOWN) {
                countdownTimer -= dt
                val nextInt = kotlin.math.ceil(countdownTimer.toDouble()).toInt().coerceIn(1, 3)
                if (nextInt != lastCountdownInt) {
                    lastCountdownInt = nextInt
                    emitHudNow()
                }
                if (countdownTimer <= 0f) {
                    phase = GamePhase.RACING
                    emitHudNow()
                }
            } else if (phase == GamePhase.RACING) {
                val wantsBoost = boostPressed && nitro > 0.02f
                isBoosting = wantsBoost
                if (wantsBoost) {
                    nitro = (nitro - dt * 0.34f).coerceAtLeast(0f)
                    speedUnitsPerSec = carSpec.baseSpeed * (1.35f * carSpec.nitroPower)
                } else {
                    nitro = (nitro + dt * 0.05f).coerceAtMost(1f)
                    speedUnitsPerSec = carSpec.baseSpeed
                }

                val steerDir = when {
                    steerLeftPressed && !steerRightPressed -> -1f
                    steerRightPressed && !steerLeftPressed -> 1f
                    abs(tiltInput) > 0.06f -> tiltInput
                    else -> 0f
                }

                val lateralSpeed = 9.5f * carSpec.handling
                playerX = (playerX + steerDir * lateralSpeed * dt).coerceIn(-3.6f, 3.6f)
                playerRoll = -steerDir * 14f
                playerYaw = -steerDir * 7f

                val deltaDist = speedUnitsPerSec * dt
                distanceMeters += deltaDist
                roadScroll = (roadScroll + deltaDist) % 12f

                for (orb in nitroOrbs) {
                    if (!orb.active) {
                        orb.z += deltaDist
                        if (orb.z > 8f) {
                            orb.lane = rng.nextInt(3)
                            orb.x = laneCenters[orb.lane]
                            orb.z = -75f - rng.nextFloat() * 35f
                            orb.active = true
                        }
                        continue
                    }
                    orb.z += deltaDist
                    if (abs(orb.z) < 1.8f && abs(orb.x - playerX) < 1.35f) {
                        orb.active = false
                        nitro = (nitro + 0.32f).coerceAtMost(1f)
                        nitroPickups += 1
                        score += 150
                        pickedUpNitro = true
                    } else if (orb.z > 8f) {
                        orb.lane = rng.nextInt(3)
                        orb.x = laneCenters[orb.lane]
                        orb.z = -75f - rng.nextFloat() * 35f
                        orb.active = true
                    }
                }

                for (car in trafficCars) {
                    val relSpeed = (speedUnitsPerSec - car.speed) * dt
                    car.z += relSpeed
                    if (abs(car.z) < 2.2f && abs(car.x - playerX) < 1.25f) {
                        phase = GamePhase.GAME_OVER
                        isBoosting = false
                        crashedScore = score + distanceMeters.toInt()
                        crashedDist = distanceMeters.toInt()
                        crashedNearMiss = nearMissCount
                        crashedPickups = nitroPickups
                        break
                    }
                    if (!car.passed && car.z > 1.5f) {
                        car.passed = true
                        if (abs(car.x - playerX) in 1.25f..2.2f) {
                            nearMissCount += 1
                            score += 100
                        }
                    }
                    if (car.z > 12f) {
                        car.lane = rng.nextInt(3)
                        car.x = laneCenters[car.lane]
                        car.z = -95f - rng.nextFloat() * 35f
                        car.speed = 16f + rng.nextFloat() * 10f
                        car.color = rivalPalette[rng.nextInt(rivalPalette.size)]
                        car.passed = false
                    }
                }

                hudEmitAccum += dt
                if (hudEmitAccum >= 0.08f) {
                    hudEmitAccum = 0f
                    emitHudNow()
                }
            } else if (phase == GamePhase.GARAGE) {
                roadScroll = (roadScroll + carSpec.baseSpeed * 0.45f * dt) % 12f
                playerX = 0f
                playerRoll = 0f
                playerYaw = 0f
            }

            renderScene()
        }

        if (pickedUpNitro) {
            onPickupNitro()
        }
        crashedScore?.let { finalScore ->
            onCrash(finalScore, crashedDist, crashedNearMiss, crashedPickups)
        }
    }

    private fun renderScene() {
        GLES20.glUseProgram(programId)
        Matrix.setLookAtM(
            viewMatrix, 0,
            playerX * 0.65f, 4.4f, 8.5f,
            playerX * 0.4f, 1.1f, -18f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Road surface
        drawBox(0f, -0.1f, -45f, 8.6f, 0.2f, 110f, trackTheme.roadColor)

        // Curbs & pillars
        for (i in -8..1) {
            val z = i * 12f + roadScroll
            val curbCol = if (abs(i) % 2 == 0) trackTheme.curbColorA else trackTheme.curbColorB
            drawBox(-4.5f, 0.05f, z, 0.5f, 0.25f, 6f, curbCol)
            drawBox(4.5f, 0.05f, z, 0.5f, 0.25f, 6f, curbCol)
            drawBox(-5.6f, 3.2f, z, 0.6f, 6.4f, 0.6f, trackTheme.pillarColor)
            drawBox(5.6f, 3.2f, z, 0.6f, 6.4f, 0.6f, trackTheme.pillarColor)
        }

        // Lane stripes
        for (laneX in floatArrayOf(-1.2f, 1.2f)) {
            for (i in -8..1) {
                val z = i * 12f + roadScroll
                drawQuad(laneX, 0.02f, z, 0.14f, 3.2f, trackTheme.stripeColor)
            }
        }

        // Nitro orbs
        for (orb in nitroOrbs) {
            if (orb.active) {
                drawBox(orb.x, 0.9f, orb.z, 0.75f, 0.75f, 0.75f, floatArrayOf(0.15f, 0.95f, 1.0f, 1.0f))
            }
        }

        // Traffic cars
        for (car in trafficCars) {
            drawBox(car.x, 0.65f, car.z, 1.75f, 1.05f, 3.6f, car.color)
            drawBox(car.x, 1.32f, car.z + 0.2f, 1.35f, 0.55f, 1.7f, floatArrayOf(0.12f, 0.15f, 0.22f, 1.0f))
        }

        // Player car
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, playerX, 0.65f, 0f)
        Matrix.rotateM(modelMatrix, 0, playerYaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, playerRoll, 0f, 0f, 1f)
        drawWithModelMatrix(1.8f, 1.0f, 3.8f, carSpec.bodyColor)

        Matrix.translateM(modelMatrix, 0, 0f, 0.62f, 0.2f)
        drawWithModelMatrix(1.32f, 0.5f, 1.7f, carSpec.accentColor)
    }

    private fun drawBox(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, color: FloatArray) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        drawWithModelMatrix(sx, sy, sz, color)
    }

    private fun drawWithModelMatrix(sx: Float, sy: Float, sz: Float, color: FloatArray) {
        val scaledModel = FloatArray(16)
        Matrix.scaleM(scaledModel, 0, modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, scaledModel, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4fv(colorHandle, 1, color, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, unitCubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun drawQuad(x: Float, y: Float, z: Float, sx: Float, sz: Float, color: FloatArray) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, 1f, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4fv(colorHandle, 1, color, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, unitQuadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun compileShader(type: Int, src: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
        }
    }

    private fun buildUnitCubeBuffer(): FloatBuffer {
        val v = floatArrayOf(
            // Front
            -0.5f, -0.5f, 0.5f,  0.5f, -0.5f, 0.5f,  0.5f, 0.5f, 0.5f,
            -0.5f, -0.5f, 0.5f,  0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
            // Back
            -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f,
            // Left
            -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
