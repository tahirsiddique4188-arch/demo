package com.titanforge.demo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RacingRootOverlay(
    hud: RaceHudState,
    selectedCar: CarSpec,
    selectedTrack: TrackTheme,
    steeringMode: SteeringMode,
    soundEnabled: Boolean,
    totalRaces: Int,
    onSelectCar: (CarSpec) -> Unit,
    onSelectTrack: (TrackTheme) -> Unit,
    onSelectSteering: (SteeringMode) -> Unit,
    onToggleSound: () -> Unit,
    onStartRace: () -> Unit,
    onPauseRace: () -> Unit,
    onResumeRace: () -> Unit,
    onRestartRace: () -> Unit,
    onReturnGarage: () -> Unit,
    onLeftPressChange: (Boolean) -> Unit,
    onRightPressChange: (Boolean) -> Unit,
    onBoostPressChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        when (hud.phase) {
            GamePhase.GARAGE -> {
                GarageView(
                    selectedCar = selectedCar,
                    selectedTrack = selectedTrack,
                    steeringMode = steeringMode,
                    soundEnabled = soundEnabled,
                    bestScore = hud.bestScore,
                    totalRaces = totalRaces,
                    onSelectCar = onSelectCar,
                    onSelectTrack = onSelectTrack,
                    onSelectSteering = onSelectSteering,
                    onToggleSound = onToggleSound,
                    onStartRace = onStartRace
                )
            }

            GamePhase.COUNTDOWN, GamePhase.RACING -> {
                ActiveRaceHud(
                    hud = hud,
                    selectedCar = selectedCar,
                    steeringMode = steeringMode,
                    onPauseRace = onPauseRace,
                    onLeftPressChange = onLeftPressChange,
                    onRightPressChange = onRightPressChange,
                    onBoostPressChange = onBoostPressChange
                )
            }

            GamePhase.PAUSED -> {
                PausedModal(
                    onResume = onResumeRace,
                    onRestart = onRestartRace,
                    onGarage = onReturnGarage
                )
            }

            GamePhase.GAME_OVER -> {
                GameOverModal(
                    hud = hud,
                    onRestart = onRestartRace,
                    onGarage = onReturnGarage
                )
            }
        }
    }
}

@Composable
private fun GarageView(
    selectedCar: CarSpec,
    selectedTrack: TrackTheme,
    steeringMode: SteeringMode,
    soundEnabled: Boolean,
    bestScore: Int,
    totalRaces: Int,
    onSelectCar: (CarSpec) -> Unit,
    onSelectTrack: (TrackTheme) -> Unit,
    onSelectSteering: (SteeringMode) -> Unit,
    onToggleSound: () -> Unit,
    onStartRace: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TITAN FORGE 3D",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Best: $bestScore  •  Races: $totalRaces",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB8C4DC)
                )
            }
            IconButton(onClick = onToggleSound) {
                Icon(
                    imageVector = if (soundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = "Toggle Sound",
                    tint = Color.White
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "SELECT MACHINE",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF9FB0CC)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarSpec.entries.forEach { car ->
                    val active = car == selectedCar
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectCar(car) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) car.uiSecondary.copy(alpha = 0.85f) else Color(0xCC0D1320),
                        border = BorderStroke(
                            width = if (active) 2.dp else 1.dp,
                            color = if (active) car.uiPrimary else Color(0x33FFFFFF)
                        )
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = car.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                            Text(
                                text = "${car.topSpeedKmh} km/h",
                                fontSize = 11.sp,
                                color = car.uiPrimary
                            )
                        }
                    }
                }
            }

            Text(
                text = "TRACK & CONTROLS",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF9FB0CC)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrackTheme.entries.forEach { track ->
                    val active = track == selectedTrack
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTrack(track) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) Color(0xCC19263D) else Color(0xB30B101B),
                        border = BorderStroke(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) track.accentHex else Color(0x28FFFFFF)
                        )
                    ) {
                        Text(
                            text = track.displayName,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SteeringMode.entries.forEach { mode ->
                    val active = mode == steeringMode
                    OutlinedButton(
                        onClick = { onSelectSteering(mode) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (active) selectedCar.uiPrimary else Color(0x44FFFFFF)
                        )
                    ) {
                        Text(
                            text = mode.label,
                            color = if (active) selectedCar.uiPrimary else Color.White,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Button(
                onClick = onStartRace,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = selectedCar.uiPrimary,
                    contentColor = Color(0xFF060911)
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("START RACE", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun ActiveRaceHud(
    hud: RaceHudState,
    selectedCar: CarSpec,
    steeringMode: SteeringMode,
    onPauseRace: () -> Unit,
    onLeftPressChange: (Boolean) -> Unit,
    onRightPressChange: (Boolean) -> Unit,
    onBoostPressChange: (Boolean) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xB3090E1A)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = "${hud.score} PTS",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = Color.White
                    )
                    Text(
                        text = "${hud.distanceMeters} m  •  ${hud.speedKmh} km/h",
                        fontSize = 12.sp,
                        color = selectedCar.uiPrimary
                    )
                }
            }

            IconButton(
                onClick = onPauseRace,
                modifier = Modifier.background(Color(0xB3090E1A), RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = Color.White)
            }
        }

        if (hud.phase == GamePhase.COUNTDOWN) {
            Text(
                text = hud.countdownValue.toString(),
                modifier = Modifier.align(Alignment.Center),
                fontSize = 72.sp,
                fontWeight = FontWeight.Black,
                color = selectedCar.uiPrimary
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "NITRO ${(hud.nitro * 100).toInt()}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                LinearProgressIndicator(
                    progress = { hud.nitro.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = selectedCar.uiPrimary,
                    trackColor = Color(0x55FFFFFF)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (steeringMode == SteeringMode.TOUCH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HoldButton(
                            onPressChange = onLeftPressChange,
                            accent = selectedCar.uiPrimary
                        ) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Steer Left", tint = Color.White)
                        }
                        HoldButton(
                            onPressChange = onRightPressChange,
                            accent = selectedCar.uiPrimary
                        ) {
                            Icon(Icons.Rounded.ArrowForward, contentDescription = "Steer Right", tint = Color.White)
                        }
                    }
                } else {
                    Text(
                        text = "Tilt device to steer",
                        fontSize = 12.sp,
                        color = Color(0xFFD0D8E8)
                    )
                }

                HoldButton(
                    onPressChange = onBoostPressChange,
                    accent = selectedCar.uiPrimary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = "Nitro Boost", tint = selectedCar.uiPrimary)
                        Text("NITRO", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldButton(
    onPressChange: (Boolean) -> Unit,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(58.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        try {
                            awaitRelease()
                        } finally {
                            onPressChange(false)
                        }
                    }
                )
            },
        shape = RoundedCornerShape(14.dp),
        color = Color(0xCC0D1424),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun PausedModal(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onGarage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99050811)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0E1422),
            border = BorderStroke(1.dp, Color(0x33FFFFFF))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("PAUSED", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White)
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth()) {
                    Text("Resume")
                }
                OutlinedButton(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Restart")
                }
                OutlinedButton(onClick = onGarage, modifier = Modifier.fillMaxWidth()) {
                    Text("Garage")
                }
            }
        }
    }
}

@Composable
private fun GameOverModal(
    hud: RaceHudState,
    onRestart: () -> Unit,
    onGarage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA050811)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0E1422),
            border = BorderStroke(1.dp, Color(0x33FFFFFF))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("CRASHED!", fontWeight = FontWeight.Black, fontSize = 24.sp, color = Color.White)
                if (hud.isNewBest) {
                    Text("NEW BEST SCORE", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFFFD166))
                }
                Text("Score: ${hud.score}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                Text("Distance: ${hud.distanceMeters} m  •  Near Misses: ${hud.nearMissCount}", fontSize = 13.sp, color = Color(0xFFB8C4DC))
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
                    Text("Race Again")
                }
                OutlinedButton(onClick = onGarage, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to Garage")
                }
            }
        }
    }
}
