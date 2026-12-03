package com.titanforge.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    Box(modifier = Modifier.fillMaxSize()) {
        when (hud.phase) {
            GamePhase.GARAGE -> {
                GarageScreen(
                    selectedCar = selectedCar,
                    selectedTrack = selectedTrack,
                    steeringMode = steeringMode,
                    soundEnabled = soundEnabled,
                    totalRaces = totalRaces,
                    onSelectCar = onSelectCar,
                    onSelectTrack = onSelectTrack,
                    onSelectSteering = onSelectSteering,
                    onToggleSound = onToggleSound,
                    onStartRace = onStartRace
                )
            }
            GamePhase.COUNTDOWN -> {
                CountdownHud(
                    countdownValue = hud.countdownValue,
                    selectedCar = selectedCar
                )
            }
            GamePhase.RACING -> {
                ActiveRacingHud(
                    hud = hud,
                    selectedCar = selectedCar,
                    onPause = onPauseRace,
                    onLeftPressChange = onLeftPressChange,
                    onRightPressChange = onRightPressChange,
                    onBoostPressChange = onBoostPressChange
                )
            }
            GamePhase.PAUSED -> {
                PauseMenu(
                    onResume = onResumeRace,
                    onRestart = onRestartRace,
                    onGarage = onReturnGarage
                )
            }
            GamePhase.GAME_OVER -> {
                GameOverScreen(
                    hud = hud,
                    selectedCar = selectedCar,
                    onRestart = onRestartRace,
                    onGarage = onReturnGarage
                )
            }
        }
    }
}

@Composable
private fun GarageScreen(
    selectedCar: CarSpec,
    selectedTrack: TrackTheme,
    steeringMode: SteeringMode,
    soundEnabled: Boolean,
    totalRaces: Int,
    onSelectCar: (CarSpec) -> Unit,
    onSelectTrack: (TrackTheme) -> Unit,
    onSelectSteering: (SteeringMode) -> Unit,
    onToggleSound: () -> Unit,
    onStartRace: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF050811), Color(0xFF0E1426), Color(0xFF04060C))
                )
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TITANFORGE RACING",
                    color = selectedCar.uiPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "3D HIGHWAY SPEEDWAY • TOTAL RACES: $totalRaces",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
            }

            IconButton(onClick = onToggleSound) {
                Icon(
                    imageVector = if (soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    contentDescription = "Toggle Sound",
                    tint = selectedCar.uiPrimary
                )
            }
        }

        // Center Content Selection
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Car Picker
            Text(
                text = "SELECT VEHICLE",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CarSpec.entries.forEach { car ->
                    val isSelected = car == selectedCar
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectCar(car) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) car.uiPrimary.copy(alpha = 0.2f) else Color(0xFF131A2E)
                        ),
                        border = if (isSelected) BorderStroke(2.dp, car.uiPrimary) else null
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = car.displayName,
                                color = if (isSelected) car.uiPrimary else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${car.topSpeedKmh} KM/H",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Track Picker
            Text(
                text = "SELECT TRACK & ENVIRONMENT",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrackTheme.entries.forEach { track ->
                    val isSelected = track == selectedTrack
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTrack(track) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) selectedCar.uiPrimary.copy(alpha = 0.2f) else Color(0xFF131A2E)
                        ),
                        border = if (isSelected) BorderStroke(2.dp, selectedCar.uiPrimary) else null
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = track.displayName.split(" ").first(),
                                color = if (isSelected) selectedCar.uiPrimary else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Steering Mode
            Text(
                text = "STEERING CONFIG",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SteeringMode.entries.forEach { mode ->
                    val isSelected = mode == steeringMode
                    Button(
                        onClick = { onSelectSteering(mode) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) selectedCar.uiPrimary else Color(0xFF1B243B)
                        )
                    ) {
                        Text(
                            text = mode.label,
                            color = if (isSelected) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Start Button
        Button(
            onClick = onStartRace,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = selectedCar.uiPrimary)
        ) {
            Text(
                text = "START RACE",
                color = Color.Black,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun CountdownHud(countdownValue: Int, selectedCar: CarSpec) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (countdownValue > 0) "$countdownValue" else "GO!",
            color = selectedCar.uiPrimary,
            fontSize = 80.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun ActiveRacingHud(
    hud: RaceHudState,
    selectedCar: CarSpec,
    onPause: () -> Unit,
    onLeftPressChange: (Boolean) -> Unit,
    onRightPressChange: (Boolean) -> Unit,
    onBoostPressChange: (Boolean) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top HUD Info Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "${hud.speedKmh} KM/H",
                        color = selectedCar.uiPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "SCORE: ${hud.score} | DIST: ${hud.distanceMeters}M",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }

            IconButton(
                onClick = onPause,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Pause,
                    contentDescription = "Pause",
                    tint = Color.White
                )
            }
        }

        // Bottom Controls Overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Nitro Meter
            LinearProgressIndicator(
                progress = { hud.nitro },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = selectedCar.uiPrimary,
                trackColor = Color.White.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ControlButton(
                        label = "◀",
                        onPress = { onLeftPressChange(true) },
                        onRelease = { onLeftPressChange(false) },
                        color = selectedCar.uiPrimary
                    )
                    ControlButton(
                        label = "▶",
                        onPress = { onRightPressChange(true) },
                        onRelease = { onRightPressChange(false) },
                        color = selectedCar.uiPrimary
                    )
                }

                ControlButton(
                    label = "NITRO",
                    onPress = { onBoostPressChange(true) },
                    onRelease = { onBoostPressChange(false) },
                    color = Color(0xFFFF4500)
                )
            }
        }
    }
}

@Composable
private fun ControlButton(
    label: String,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    color: Color
) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .background(color.copy(alpha = 0.25f), CircleShape)
            .border(2.dp, color, CircleShape)
            .pointerInteropFilter { event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN,
                    android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                        onPress()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP,
                    android.view.MotionEvent.ACTION_CANCEL,
                    android.view.MotionEvent.ACTION_POINTER_UP -> {
                        onRelease()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = if (label.length > 1) 14.sp else 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PauseMenu(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onGarage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101628)),
            modifier = Modifier.width(280.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "GAME PAUSED",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth()) {
                    Text("RESUME")
                }
                Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
                    Text("RESTART")
                }
                Button(onClick = onGarage, modifier = Modifier.fillMaxWidth()) {
                    Text("GARAGE")
                }
            }
        }
    }
}

@Composable
private fun GameOverScreen(
    hud: RaceHudState,
    selectedCar: CarSpec,
    onRestart: () -> Unit,
    onGarage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF12182B)),
            modifier = Modifier.width(320.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "CRASHED!",
                    color = Color(0xFFFF3B30),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                if (hud.isNewBest) {
                    Text(
                        text = "🏆 NEW HIGH SCORE! 🏆",
                        color = Color(0xFFFFD700),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Final Score: ${hud.score}\nDistance: ${hud.distanceMeters}M\nNear Misses: ${hud.nearMissCount}\nNitro Pickups: ${hud.nitroPickups}",
                    color = Color.White,
                    fontSize = 14.sp
                )
                Button(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = selectedCar.uiPrimary)
                ) {
                    Text("PLAY AGAIN", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onGarage, modifier = Modifier.fillMaxWidth()) {
                    Text("GARAGE", color = Color.White)
                }
            }
        }
    }
}
