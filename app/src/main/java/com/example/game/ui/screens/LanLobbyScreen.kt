package com.example.game.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.data.UiStrings
import com.example.game.model.BotDifficulty
import com.example.game.model.LanLobbyPhase
import com.example.game.model.LanLobbyUiState
import com.example.game.model.LobbyPlayerSlot
import com.example.game.model.MatchMode
import com.example.game.model.Team
import com.example.ui.theme.ArenaBlack
import com.example.ui.theme.ArenaOutline
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceHigh
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CourtMint
import com.example.ui.theme.DeepOnLime
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.SmashCoral
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LanLobbyScreen(
    strings: UiStrings,
    lobbyState: LanLobbyUiState,
    onHostRoom: (MatchMode, BotDifficulty) -> Unit,
    onJoinRoom: (String, Int) -> Unit,
    onSwitchTeam: () -> Unit,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onBackHome: () -> Unit
) {
    BackHandler {
        if (lobbyState.phase == LanLobbyPhase.IN_ROOM) {
            onLeaveRoom()
        } else {
            onBackHome()
        }
    }

    var selectedHostMode by remember { mutableStateOf(MatchMode.SINGLES_1V1) }
    var selectedBotDiff by remember { mutableStateOf(BotDifficulty.MEDIUM) }
    var directIpInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (lobbyState.phase == LanLobbyPhase.IN_ROOM) onLeaveRoom() else onBackHome()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lan_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backHomeLabel,
                        tint = TextPrimary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.lanLobbyTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (lobbyState.errorMessage.isNotEmpty()) {
                    Surface(
                        color = SmashCoral.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SmashCoral, RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = lobbyState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SmashCoral,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (lobbyState.phase == LanLobbyPhase.BROWSE) {
                    // HOST SECTION
                    Surface(
                        color = ArenaSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ArenaOutline, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = ElectricLime)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.hostRoomLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SelectChip(
                                    label = strings.singlesLabel,
                                    selected = selectedHostMode == MatchMode.SINGLES_1V1,
                                    onClick = { selectedHostMode = MatchMode.SINGLES_1V1 },
                                    modifier = Modifier.weight(1f).testTag("lan_host_1v1")
                                )
                                SelectChip(
                                    label = strings.doublesLabel,
                                    selected = selectedHostMode == MatchMode.DOUBLES_2V2,
                                    onClick = { selectedHostMode = MatchMode.DOUBLES_2V2 },
                                    modifier = Modifier.weight(1f).testTag("lan_host_2v2")
                                )
                            }

                            if (selectedHostMode == MatchMode.DOUBLES_2V2) {
                                Text(
                                    text = strings.botFillHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BotDifficulty.entries.forEach { diff ->
                                        SelectChip(
                                            label = difficultyLabel(diff, strings),
                                            selected = selectedBotDiff == diff,
                                            onClick = { selectedBotDiff = diff },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { onHostRoom(selectedHostMode, selectedBotDiff) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("btn_host_lan_room"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricLime,
                                    contentColor = DeepOnLime
                                )
                            ) {
                                Text(
                                    text = strings.hostRoomLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // DISCOVERED NEARBY ROOMS
                    Surface(
                        color = ArenaSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ArenaOutline, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.joinRoomLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                if (lobbyState.isConnecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = ElectricLime,
                                        strokeWidth = 2.dp
                                    )
                                }
                            }

                            Text(
                                text = "${strings.scanningWifiLabel} (${lobbyState.localIp})",
                                style = MaterialTheme.typography.labelSmall,
                                color = CourtMint
                            )

                            if (lobbyState.discoveredRooms.isEmpty()) {
                                Text(
                                    text = strings.noRoomsFoundLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            } else {
                                lobbyState.discoveredRooms.forEach { room ->
                                    Surface(
                                        onClick = { onJoinRoom(room.hostIp, room.gamePort) },
                                        color = ArenaSurfaceHigh,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .border(1.dp, ElectricLime.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "${room.hostName} • ${room.roomCode}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${room.hostIp} • ${if (room.mode == MatchMode.SINGLES_1V1) "1v1" else "2v2"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            Surface(
                                                color = ElectricLime.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "${room.playerCount}/${room.maxPlayers}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = ElectricLime,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Direct IP fallback input
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = directIpInput,
                                    onValueChange = { directIpInput = it },
                                    label = { Text(strings.directIpHint) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_host_ip")
                                )
                                Button(
                                    onClick = { onJoinRoom(directIpInput, com.example.game.net.NetworkProtocol.GAME_PORT) },
                                    enabled = directIpInput.isNotBlank() && !lobbyState.isConnecting,
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("btn_join_ip"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CourtMint,
                                        contentColor = ArenaBlack
                                    )
                                ) {
                                    Text(strings.connectIpLabel, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    // IN_ROOM LOBBY VIEW
                    Surface(
                        color = ArenaSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricLime.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(strings.roomCodeLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = lobbyState.roomCode,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = ElectricLime,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.yourIpLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = lobbyState.localIp,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CourtMint
                                )
                            }
                        }
                    }

                    // TEAM A & TEAM B ROSTERS
                    val teamASlots = lobbyState.slots.filter { it.team == Team.TEAM_A }
                    val teamBSlots = lobbyState.slots.filter { it.team == Team.TEAM_B }

                    TeamRosterCard(
                        title = strings.teamALabel,
                        accent = ElectricLime,
                        slots = teamASlots,
                        myClientId = lobbyState.myClientId,
                        strings = strings
                    )

                    TeamRosterCard(
                        title = strings.teamBLabel,
                        accent = SmashCoral,
                        slots = teamBSlots,
                        myClientId = lobbyState.myClientId,
                        strings = strings
                    )

                    val humanCount = lobbyState.slots.count { !it.isBot }
                    if (humanCount < 2) {
                        Text(
                            text = strings.waitingForPlayersLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChampionshipGold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSwitchTeam,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("btn_switch_team"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.switchTeamLabel)
                        }

                        val myReady = lobbyState.slots.firstOrNull { it.clientId == lobbyState.myClientId }?.isReady == true
                        Button(
                            onClick = onToggleReady,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("btn_toggle_ready"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (myReady) CourtMint else ArenaSurfaceHigh,
                                contentColor = if (myReady) ArenaBlack else TextPrimary
                            )
                        ) {
                            Text(
                                text = if (myReady) strings.readyLabel else strings.notReadyLabel,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (lobbyState.isHost) {
                        Button(
                            onClick = onStartMatch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("btn_start_lan_match"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricLime,
                                contentColor = DeepOnLime
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.startMatch,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onLeaveRoom,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_leave_lan_room"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.leaveRoomLabel, color = SmashCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamRosterCard(
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    slots: List<LobbyPlayerSlot>,
    myClientId: String,
    strings: UiStrings
) {
    Surface(
        color = ArenaSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ArenaOutline, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
            if (slots.isEmpty()) {
                Text("—", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            } else {
                slots.forEach { slot ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ArenaSurfaceHigh, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (slot.isBot) {
                                Icon(
                                    imageVector = Icons.Rounded.SmartToy,
                                    contentDescription = "Bot",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            val suffix = buildString {
                                if (slot.clientId == myClientId) append(" (${strings.youTag})")
                                if (slot.isHost) append(" [HOST]")
                            }
                            Text(
                                text = "${slot.name}$suffix",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (slot.clientId == myClientId) ElectricLime else TextPrimary
                            )
                        }

                        Icon(
                            imageVector = if (slot.isReady) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (slot.isReady) "Ready" else "Not Ready",
                            tint = if (slot.isReady) CourtMint else TextSecondary
                        )
                    }
                }
            }
        }
    }
}
