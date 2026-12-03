package com.titanforge.demo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    ) {
        when (hud.phase) {
            GamePhase.GARAGE -> {
                GarageScreen(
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

            GamePhase.COUNTDOWN -> {
                RaceHudOverlay(
                    hud = hud,
                    selectedCar = selectedCar,
                    steeringMode = steeringMode,
                    onPauseRace = onPauseRace,
                    onLeftPressChange = onLeftPressChange,
                    onRightPressChange = onRightPressChange,
                    onBoostPressChange = onBoostPressChange
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF101524).copy(alpha = 0.92f),
                        border = BorderStroke(2.dp, selectedCar.uiPrimary),
                        modifier = Modifier.size(124.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = hud.countdownValue.toString(),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 58.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = selectedCar.uiPrimary
                            )
                        }
                    }
                }
            }

            GamePhase.RACING -> {
                RaceHudOverlay(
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
                RaceHudOverlay(
                    hud = hud,
                    selectedCar = selectedCar,
                    steeringMode = steeringMode,
                    onPauseRace = onPauseRace,
                    onLeftPressChange = onLeftPressChange,
                    onRightPressChange = onRightPressChange,
                    onBoostPressChange = onBoostPressChange
                )
                OverlayCardModal(
                    title = "RACE PAUSED",
                    subtitle = "Score: ${hud.score} • Distance: ${hud.distanceMeters}m",
                    accentColor = selectedCar.uiPrimary
                ) {
                    Button(
                        onClick = onResumeRace,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = selectedCar.uiPrimary,
                            contentColor = Color(0xFF060911)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Resume Race", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRestartRace,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restart")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onReturnGarage,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Back to Garage")
                    }
                }
            }

            GamePhase.GAME_OVER -> {
                OverlayCardModal(
                    title = if (hud.isNewBest) "NEW RECORD!" else "CRASHED!",
                    subtitle = selectedCar.displayName,
                    accentColor = if (hud.isNewBest) Color(0xFFFFC837) else Color(0xFFFF4D67)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatPill(label = "SCORE", value = hud.score.toString(), highlight = selectedCar.uiPrimary)
                        StatPill(label = "DISTANCE", value = "${hud.distanceMeters}m", highlight = Color.White)
                        StatPill(label = "NEAR MISS", value = hud.nearMissCount.toString(), highlight = Color(0xFF38E58E))
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.EmojiEvents,
                                    contentDescription = null,
                                    tint = Color(0xFFFFC837),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Best Score", color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                text = hud.bestScore.toString(),
                                color = Color(0xFFFFC837),
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onRestartRace,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = selectedCar.uiPrimary,
                            contentColor = Color(0xFF060911)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Race Again", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onReturnGarage,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Garage & Track")
                    }
                }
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
    bestScore: Int,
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
                    colors = listOf(
                        Color(0xFF070A12).copy(alpha = 0.86f),
                        Color(0xFF070A12).copy(alpha = 0.35f),
                        Color(0xFF070A12).copy(alpha = 0.92f)
                    )
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    text = "DEMO 3D RACING",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White
                )
                Text(
                    text = "Best: $bestScore • Races: $totalRaces",
                    style = MaterialTheme.typography.labelMedium,
                    color = selectedCar.uiPrimary
                )
            }
            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                    contentDescription = "Toggle Sound",
                    tint = Color.White
                )
            }
        }

        // Bottom Controls Dock
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SELECT CAR",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(CarSpec.entries) { car ->
                    val isSelected = car == selectedCar
                    Card(
                        onClick = { onSelectCar(car) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                Color(0xFF141C30).copy(alpha = 0.95f)
                            } else {
                                Color(0xFF0D121E).copy(alpha = 0.82f)
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) car.uiPrimary else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.width(196.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = car.displayName,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(car.uiPrimary)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = car.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Top ${car.topSpeedKmh} KM/H • Nitro ${((car.nitroPower - 1f) * 100).toInt().let { if (it >= 0) "+$it%" else "$it%" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = car.uiPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "TRACK & CONTROLS",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TrackTheme.entries) { track ->
                    val selected = track == selectedTrack
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTrack(track) },
                        label = { Text(track.displayName, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = track.accentHex.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White,
                            containerColor = Color(0xFF101624).copy(alpha = 0.85f),
                            labelColor = Color.LightGray
                        )
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SteeringMode.entries.forEach { mode ->
                    val active = mode == steeringMode
                    FilterChip(
                        selected = active,
                        onClick = { onSelectSteering(mode) },
                        label = { Text(mode.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (mode == SteeringMode.TOUCH) {
                                    Icons.Filled.TouchApp
                                } else {
                                    Icons.Filled.ScreenRotation
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedCar.uiPrimary.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White,
                            containerColor = Color(0xFF101624).copy(alpha = 0.85f),
                            labelColor = Color.LightGray
                        )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onStartRace,
                colors = ButtonDefaults.buttonColors(
                    containerColor = selectedCar.uiPrimary,
                    contentColor = Color(0xFF060911)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "START 3D RACE",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }
}

@Composable
private fun RaceHudOverlay(
    hud: RaceHudState,
    selectedCar: CarSpec,
    steeringMode: SteeringMode,
    onPauseRace: () -> Unit,
    onLeftPressChange: (Boolean) -> Unit,
    onRightPressChange: (Boolean) -> Unit,
    onBoostPressChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Telemetry Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = Color(0xFF090E1A).copy(alpha = 0.78f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column {
                        Text("SCORE", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text(
                            text = hud.score.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                    Column {
                        Text("SPEED", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text(
                            text = "${hud.speedKmh} KM/H",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (hud.isBoosting) Color(0xFF29DBFA) else selectedCar.uiPrimary
                        )
                    }
                    Column {
                        Text("DIST", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text(
                            text = "${hud.distanceMeters}m",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.LightGray
                        )
                    }
                }
            }

            IconButton(
                onClick = onPauseRace,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF090E1A).copy(alpha = 0.78f))
            ) {
                Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White)
            }
        }

        // Bottom Controls + Nitro Gauge
        Column(modifier = Modifier.fillMaxWidth()) {
            // Nitro Meter
            Surface(
                color = Color(0xFF090E1A).copy(alpha = 0.78f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "NITRO BOOST",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF29DBFA)
                        )
                        Text(
                            text = "${(hud.nitro * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { hud.nitro.coerceIn(0f, 1f) },
                        color = if (hud.isBoosting) Color(0xFF38E58E) else Color(0xFF29DBFA),
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (steeringMode == SteeringMode.TOUCH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HoldPad(
                            onPressChange = onLeftPressChange,
                            accent = selectedCar.uiPrimary
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowLeft,
                                contentDescription = "Steer Left",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        HoldPad(
                            onPressChange = onRightPressChange,
                            accent = selectedCar.uiPrimary
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowRight,
                                contentDescription = "Steer Right",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xFF090E1A).copy(alpha = 0.72f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.ScreenRotation,
                                contentDescription = null,
                                tint = selectedCar.uiPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tilt phone to steer",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                // Nitro Boost Hold Button
                HoldPad(
                    onPressChange = onBoostPressChange,
                    accent = Color(0xFF29DBFA),
                    width = 112
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = "Boost",
                            tint = Color(0xFF29DBFA),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "NITRO",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldPad(
    onPressChange: (Boolean) -> Unit,
    accent: Color,
    width: Int = 76,
    content: @Composable () -> Unit
) {
    Surface(
        color = Color(0xFF0D1424).copy(alpha = 0.84f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .width(width.dp)
            .height(66.dp)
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
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun OverlayCardModal(
    title: String,
    subtitle: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1422)),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = accentColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.LightGray
                )
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, highlight: Color) {
    Surface(
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = highlight
            )
        }
    }
}
