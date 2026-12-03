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

        positionHandle = GLES20.glGetAttribLocation(programId, "vPosition")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        colorHandle = GLES20.glGetUniformLocation(programId, "uColor")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, safeW, safeH)
        val ratio = safeW.toFloat() / safeH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 0.5f, 160f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) {
            0.016f
        } else {
            ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = now

        var crashedScore: Int? = null
        var crashedDist = 0
        var crashedNearMiss = 0
        var crashedPickups = 0
        var pickedNitro = false

        synchronized(lock) {
            val activePhase = phase
            when (activePhase) {
                GamePhase.GARAGE -> {
                    speedUnitsPerSec = carSpec.baseSpeed * 0.75f
                    roadScroll = (roadScroll + speedUnitsPerSec * dt) % 12f
                    playerX = sin(now * 0.0000000012) .toFloat() * 1.1f
                    playerRoll = -cos(now * 0.0000000012).toFloat() * 6f
                    playerYaw = -playerRoll * 0.5f
                }

                GamePhase.COUNTDOWN -> {
                    countdownTimer -= dt
                    val ceilVal = kotlin.math.ceil(countdownTimer).toInt().coerceIn(1, 3)
                    lastCountdownInt = ceilVal
                    if (countdownTimer <= 0f) {
                        phase = GamePhase.RACING
                        emitHudNow()
                    }
                }

                GamePhase.RACING -> {
                    val canBoost = boostPressed && nitro > 0.03f
                    isBoosting = canBoost

                    val progressionBoost = (distanceMeters * 0.012f).coerceAtMost(18f)
                    val targetSpeed = if (isBoosting) {
                        carSpec.baseSpeed * (1.42f * carSpec.nitroPower) + progressionBoost
                    } else {
                        carSpec.baseSpeed + progressionBoost
                    }
                    speedUnitsPerSec += (targetSpeed - speedUnitsPerSec) * (dt * 5.5f)

                    if (isBoosting) {
                        nitro = (nitro - dt * 0.34f).coerceAtLeast(0f)
                    } else {
                        nitro = (nitro + dt * 0.045f).coerceAtMost(1f)
                    }

                    var steerAxis = tiltInput
                    if (steerLeftPressed) steerAxis -= 1f
                    if (steerRightPressed) steerAxis += 1f
                    steerAxis = steerAxis.coerceIn(-1f, 1f)

                    val lateralSpeed = 8.4f * carSpec.handling
                    playerX += steerAxis * lateralSpeed * dt
                    val maxRoadX = 3.65f
                    if (playerX < -maxRoadX) {
                        playerX = -maxRoadX
                        steerAxis = 0f
                    } else if (playerX > maxRoadX) {
                        playerX = maxRoadX
                        steerAxis = 0f
                    }

                    val targetRoll = -steerAxis * 14f
                    val targetYaw = -steerAxis * 8f
                    playerRoll += (targetRoll - playerRoll) * (dt * 12f)
                    playerYaw += (targetYaw - playerYaw) * (dt * 12f)

                    val forwardStep = speedUnitsPerSec * dt
                    distanceMeters += forwardStep * 0.45f
                    roadScroll = (roadScroll + forwardStep) % 12f

                    // Update Nitro Orbs
                    for (orb in nitroOrbs) {
                        if (!orb.active) {
                            orb.z += forwardStep
                            if (orb.z > 6f) {
                                respawnOrb(orb)
                            }
                            continue
                        }
                        orb.z += forwardStep
                        val dx = abs(orb.x - playerX)
                        val dz = abs(orb.z - 0f)
                        if (dx < 1.15f && dz < 1.5f) {
                            orb.active = false
                            nitro = (nitro + 0.32f).coerceAtMost(1f)
                            score += 150
                            nitroPickups += 1
                            pickedNitro = true
                            respawnOrb(orb)
                        } else if (orb.z > 6f) {
                            respawnOrb(orb)
                        }
                    }

                    // Update Traffic Cars & Collisions
                    for (car in trafficCars) {
                        val relSpeed = (speedUnitsPerSec - car.speed).coerceAtLeast(8f)
                        car.z += relSpeed * dt

                        val dx = abs(car.x - playerX)
                        val dz = abs(car.z - 0f)

                        // Collision box (car width ~1.35, length ~2.8)
                        if (dx < 1.18f && dz < 2.25f) {
                            phase = GamePhase.GAME_OVER
                            isBoosting = false
                            val finalTotal = score + distanceMeters.toInt()
                            bestScore = maxOf(bestScore, finalTotal)
                            crashedScore = finalTotal
                            crashedDist = distanceMeters.toInt()
                            crashedNearMiss = nearMissCount
                            crashedPickups = nitroPickups
                            emitHudNow()
                            break
                        }

                        if (!car.passed && car.z > 1.8f) {
                            car.passed = true
                            if (dx < 2.05f) {
                                nearMissCount += 1
                                score += 100
                                nitro = (nitro + 0.08f).coerceAtMost(1f)
                            } else {
                                score += 25
                            }
                        }

                        if (car.z > 10f) {
                            respawnTraffic(car)
                        }
                    }

                    hudEmitAccum += dt
                    if (hudEmitAccum >= 0.06f) {
                        hudEmitAccum = 0f
                        emitHudNow()
                    }
                }

                GamePhase.PAUSED, GamePhase.GAME_OVER -> {
                    isBoosting = false
                }
            }
        }

        if (pickedNitro) {
            onPickupNitro()
        }
        if (crashedScore != null) {
            onCrash(crashedScore, crashedDist, crashedNearMiss, crashedPickups)
        }

        renderScene(now)
    }

    private fun respawnOrb(orb: NitroOrb) {
        val lane = rng.nextInt(3)
        orb.lane = lane
        orb.x = laneCenters[lane]
        orb.z = -65f - rng.nextFloat() * 55f
        orb.active = true
    }

    private fun respawnTraffic(car: TrafficCar) {
        val lane = rng.nextInt(3)
        car.lane = lane
        car.x = laneCenters[lane]
        // Avoid spawning directly on top of another car in the same lane
        var candidateZ = -78f - rng.nextFloat() * 55f
        for (other in trafficCars) {
            if (other !== car && other.lane == lane && abs(other.z - candidateZ) < 18f) {
                candidateZ -= 22f
            }
        }
        car.z = candidateZ
        car.speed = 15f + rng.nextFloat() * 12f
        car.color = rivalPalette[rng.nextInt(rivalPalette.size)]
        car.passed = false
    }

    private fun renderScene(nowNanos: Long) {
        val theme = trackTheme
        val car = carSpec
        val boosting = isBoosting

        GLES20.glClearColor(theme.skyColor[0], theme.skyColor[1], theme.skyColor[2], theme.skyColor[3])
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.glDepthBufferBIT)

        GLES20.glUseProgram(programId)

        val shakeX = if (boosting) sin(nowNanos * 0.000000065).toFloat() * 0.045f else 0f
        val shakeY = if (boosting) cos(nowNanos * 0.000000080).toFloat() * 0.03f else 0f

        val camX = playerX * 0.58f + shakeX
        val camY = 3.4f + shakeY
        val camZ = 6.8f
        val lookX = playerX * 0.85f
        val lookY = 1.0f
        val lookZ = -18f

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Road Surface
        drawQuad(
            x = 0f,
            y = -0.02f,
            z = -48f,
            rotX = -90f,
            rotY = 0f,
            rotZ = 0f,
            scaleX = 9.2f,
            scaleY = 110f,
            scaleZ = 1f,
            color = theme.roadColor
        )

        // 2. Scrolling Lane Stripes & Curbs
        val segSpacing = 12f
        val offset = roadScroll % segSpacing
        var z = 6f + offset
        var segIdx = 0
        while (z > -105f) {
            val curbCol = if (segIdx % 2 == 0) theme.curbColorA else theme.curbColorB
            // Left & Right Curbs
            drawCube(x = -4.35f, y = 0.05f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.45f, sy = 0.16f, sz = 5.5f, color = curbCol)
            drawCube(x = 4.35f, y = 0.05f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.45f, sy = 0.16f, sz = 5.5f, color = curbCol)

            // Lane divider dashes between lanes (-1.2f and +1.2f)
            drawCube(x = -1.2f, y = 0.01f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.12f, sy = 0.02f, sz = 3.2f, color = theme.stripeColor)
            drawCube(x = 1.2f, y = 0.01f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.12f, sy = 0.02f, sz = 3.2f, color = theme.stripeColor)

            // Roadside pylons every 2 segments
            if (segIdx % 2 == 0) {
                drawCube(x = -5.6f, y = 1.6f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.35f, sy = 3.2f, sz = 0.35f, color = theme.pillarColor)
                drawCube(x = 5.6f, y = 1.6f, z = z, rx = 0f, ry = 0f, rz = 0f, sx = 0.35f, sy = 3.2f, sz = 0.35f, color = theme.pillarColor)
            }

            z -= segSpacing
            segIdx++
        }

        // 3. Nitro Pickups
        val orbSpin = ((nowNanos / 6_000_000L) % 360L).toFloat()
        val nitroCol = floatArrayOf(0.18f, 0.96f, 0.88f, 1.0f)
        for (orb in nitroOrbs) {
            if (orb.active) {
                drawCube(
                    x = orb.x,
                    y = 0.72f,
                    z = orb.z,
                    rx = 18f,
                    ry = orbSpin,
                    rz = 0f,
                    sx = 0.65f,
                    sy = 0.65f,
                    sz = 0.65f,
                    color = nitroCol
                )
            }
        }

        // 4. Traffic Cars
        for (traffic in trafficCars) {
            drawCarMesh(
                x = traffic.x,
                y = 0f,
                z = traffic.z,
                yaw = 0f,
                roll = 0f,
                bodyColor = traffic.color,
                cabinColor = floatArrayOf(0.12f, 0.14f, 0.20f, 1.0f),
                boosting = false
            )
        }

        // 5. Player Car
        drawCarMesh(
            x = playerX,
            y = 0f,
            z = 0f,
            yaw = playerYaw,
            roll = playerRoll,
            bodyColor = car.bodyColor,
            cabinColor = car.accentColor,
            boosting = boosting
        )
    }

    private fun drawCarMesh(
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        roll: Float,
        bodyColor: FloatArray,
        cabinColor: FloatArray,
        boosting: Boolean
    ) {
        // Lower chassis
        drawCube(
            x = x,
            y = y + 0.42f,
            z = z,
            rx = 0f,
            ry = yaw,
            rz = roll,
            sx = 1.42f,
            sy = 0.46f,
            sz = 3.10f,
            color = bodyColor
        )
        // Upper cabin / cockpit
        drawCube(
            x = x,
            y = y + 0.82f,
            z = z - 0.15f,
            rx = 0f,
            ry = yaw,
            rz = roll,
            sx = 1.06f,
            sy = 0.36f,
            sz = 1.55f,
            color = cabinColor
        )
        // Rear spoiler
        drawCube(
            x = x,
            y = y + 0.88f,
            z = z + 1.38f,
            rx = 0f,
            ry = yaw,
            rz = roll,
            sx = 1.48f,
            sy = 0.10f,
            sz = 0.28f,
            color = cabinColor
        )

        // Wheels (4 dark blocks)
        val wheelCol = floatArrayOf(0.08f, 0.08f, 0.10f, 1.0f)
        val wheelOffsets = arrayOf(
            floatArrayOf(-0.76f, 0.30f, 0.95f),
            floatArrayOf(0.76f, 0.30f, 0.95f),
            floatArrayOf(-0.76f, 0.30f, -0.95f),
            floatArrayOf(0.76f, 0.30f, -0.95f)
        )
        for (w in wheelOffsets) {
            drawCube(
                x = x + w[0],
                y = y + w[1],
                z = z + w[2],
                rx = 0f,
                ry = yaw,
                rz = roll,
                sx = 0.24f,
                sy = 0.60f,
                sz = 0.66f,
                color = wheelCol
            )
        }

        // Nitro exhaust flame
        if (boosting) {
            val flameCol = floatArrayOf(0.25f, 0.92f, 1.0f, 1.0f)
            drawCube(
                x = x - 0.34f,
                y = y + 0.42f,
                z = z + 1.85f,
                rx = 0f,
                ry = yaw,
                rz = roll,
                sx = 0.22f,
                sy = 0.22f,
                sz = 0.95f,
                color = flameCol
            )
            drawCube(
                x = x + 0.34f,
                y = y + 0.42f,
                z = z + 1.85f,
                rx = 0f,
                ry = yaw,
                rz = roll,
                sx = 0.22f,
                sy = 0.22f,
                sz = 0.95f,
                color = flameCol
            )
        }
    }

    private fun drawCube(
        x: Float,
        y: Float,
        z: Float,
        rx: Float,
        ry: Float,
        rz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        color: FloatArray
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
        if (rz != 0f) Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)

        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4fv(colorHandle, 1, color, 0)

        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, unitCubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun drawQuad(
        x: Float,
        y: Float,
        z: Float,
        rotX: Float,
        rotY: Float,
        rotZ: Float,
        scaleX: Float,
        scaleY: Float,
        scaleZ: Float,
        color: FloatArray
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotX != 0f) Matrix.rotateM(modelMatrix, 0, rotX, 1f, 0f, 0f)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        if (rotZ != 0f) Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, scaleX, scaleY, scaleZ)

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
        val h = 0.5f
        val verts = floatArrayOf(
            // Front (+Z)
            -h, -h, h, h, -h, h, h, h, h,
            -h, -h, h, h, h, h, -h, h, h,
            // Back (-Z)
            h, -h, -h, -h, -h, -h, -h, h, -h,
            h, -h, -h, -h, h, -h, h, h, -h,
            // Left (-X)
            -h, -h, -h, -h, -h, h, -h, h, h,
            -h, -h, -h, -h, h, h, -h, h, -h,
            // Right (+X)
            h, -h, h, h, -h, -h, h, h, -h,
            h, -h, h, h, h, -h, h, h, h,
            // Top (+Y)
            -h, h, h, h, h, h, h, h, -h,
            -h, h, h, h, h, -h, -h, h, -h,
            // Bottom (-Y)
            -h, -h, -h, h, -h, -h, h, -h, h,
            -h, -h, -h, h, -h, h, -h, -h, h
        )
        return ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(verts)
                position(0)
            }
    }

    private fun buildUnitQuadBuffer(): FloatBuffer {
        val h = 0.5f
        val verts = floatArrayOf(
            -h, -h, 0f, h, -h, 0f, h, h, 0f,
            -h, -h, 0f, h, h, 0f, -h, h, 0f
        )
        return ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(verts)
                position(0)
            }
    }

    companion object {
        private const val VERTEX_SHADER_SRC = """
            attribute vec4 vPosition;
            uniform mat4 uMVPMatrix;
            void main() {
                gl_Position = uMVPMatrix * vPosition;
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
