package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AvatarJerseyColor
import com.example.data.RiderProfile
import com.example.firebase.CloudLeague
import com.example.firebase.LeagueStandingEntry
import com.example.game.RaceEngine
import com.example.ui.CloudUiState
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime

private val LeagueButtonGrey = Color(0xFF475569)
private val LeagueButtonGreyDisabled = Color(0xFF334155)
private val LeagueButtonLightText = Color(0xFFF8FAFC)
private val LeagueButtonDisabledText = Color(0xFF94A3B8)
private val LeagueButtonBorder = Color(0xFF64748B)

private enum class LeagueTableSort(val label: String) {
    BEST_5K("5K Time"),
    PEAK_WATTS("Peak Watts"),
    TOTAL_RACES("Races")
}

private data class AvailableLeagueDirectoryItem(
    val joinCode: String,
    val name: String,
    val ownerName: String,
    val ownerIdLabel: String,
    val formatTag: String,
    val description: String
)

private val CommunityAvailableLeagues = listOf(
    AvailableLeagueDirectoryItem(
        joinCode = "WATT01",
        name = "WattLoop Founders Club",
        ownerName = "Coach Volt",
        ownerIdLabel = "#418205",
        formatTag = "ALL FORMATS",
        description = "Open club league for 5K circuits, 20K TTs, and weekly bragging rights."
    ),
    AvailableLeagueDirectoryItem(
        joinCode = "KOM999",
        name = "Col du Watt Climbers",
        ownerName = "Alpine Ace",
        ownerIdLabel = "#729410",
        formatTag = "KOM MOUNTAINS",
        description = "Dedicated to steep gradients, summit primes, and lightweight watt/kg battles."
    ),
    AvailableLeagueDirectoryItem(
        joinCode = "SPRINT5",
        name = "5-Lap Points Sprinters",
        ownerName = "Turbo Tess",
        ownerIdLabel = "#583912",
        formatTag = "POINTS RACE",
        description = "High-cadence intermediate sprints every lap with double points on the bell lap."
    ),
    AvailableLeagueDirectoryItem(
        joinCode = "HANDI1",
        name = "FTP Handicap Flyers",
        ownerName = "Equalizer Ed",
        ownerIdLabel = "#304881",
        formatTag = "FTP HANDICAP",
        description = "Levelled racing based on % of FTP so every rider fights for the podium."
    ),
    AvailableLeagueDirectoryItem(
        joinCode = "SUNDAY",
        name = "Sunday Espresso Peloton",
        ownerName = "Bistro Ben",
        ownerIdLabel = "#861244",
        formatTag = "SOCIAL CLUB",
        description = "Friendly weekend endurance spins, drafting trains, and post-ride banter."
    )
)

@Composable
fun LeaguesScreen(
    leaguesState: CloudUiState<List<CloudLeague>>,
    currentUserId: String,
    isBusy: Boolean,
    onCreateLeague: (String) -> Unit,
    onJoinLeague: (String) -> Unit,
    onDeleteLeague: (CloudLeague) -> Unit,
    onRequestJoinAvailableLeague: (joinCode: String, leagueName: String) -> Unit,
    onExportLeagueCsv: (CloudLeague) -> Unit,
    modifier: Modifier = Modifier
) {
    var leagueNameInput by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var selectedLeagueForTable by remember { mutableStateOf<CloudLeague?>(null) }

    val leagueButtonColors = ButtonDefaults.buttonColors(
        containerColor = LeagueButtonGrey,
        contentColor = LeagueButtonLightText,
        disabledContainerColor = LeagueButtonGreyDisabled,
        disabledContentColor = LeagueButtonDisabledText
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Create or Join League Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = SunGold
                        )
                        Column {
                            Text(
                                text = "User Leagues & Google Sheets Sync",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Create a club league or join with a code. Export any table to CSV for Google Sheets.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = leagueNameInput,
                            onValueChange = { if (it.length <= 40) leagueNameInput = it },
                            label = { Text("New League Name") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_league_name_input")
                        )
                        Button(
                            onClick = {
                                val clean = leagueNameInput.trim()
                                if (clean.length >= 2) {
                                    onCreateLeague(clean)
                                    leagueNameInput = ""
                                }
                            },
                            enabled = !isBusy && leagueNameInput.trim().length >= 2,
                            colors = leagueButtonColors,
                            border = BorderStroke(1.dp, LeagueButtonBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("create_league_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { if (it.length <= 12) joinCodeInput = it.uppercase() },
                            label = { Text("Join Code (e.g. K7P4MX)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_league_code_input")
                        )
                        Button(
                            onClick = {
                                val clean = joinCodeInput.trim()
                                if (clean.length >= 4) {
                                    onJoinLeague(clean)
                                    joinCodeInput = ""
                                }
                            },
                            enabled = !isBusy && joinCodeInput.trim().length >= 4,
                            colors = leagueButtonColors,
                            border = BorderStroke(1.dp, LeagueButtonBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("join_league_button")
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Join", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Active Cloud Leagues
        when (leaguesState) {
            is CloudUiState.Loading -> {
                item {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            is CloudUiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CoralClimb.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, CoralClimb),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = leaguesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            is CloudUiState.Success -> {
                if (leaguesState.data.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = "You haven't joined any leagues yet. Create one above and share the 6-character code with your cycling club!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(leaguesState.data, key = { it.joinCode }) { league ->
                        LeagueStandingsCard(
                            league = league,
                            currentUserId = currentUserId,
                            onOpenTable = { selectedLeagueForTable = league },
                            onExportCsv = { onExportLeagueCsv(league) }
                        )
                    }
                }
            }
        }

        // 3. Available Leagues Directory (with Owner & Request to Join)
        item {
            val joinedCodes = remember(leaguesState) {
                (leaguesState as? CloudUiState.Success)
                    ?.data
                    ?.map { it.joinCode.uppercase() }
                    ?.toSet()
                    ?: emptySet()
            }
            AvailableLeaguesCard(
                joinedLeagueCodes = joinedCodes,
                isBusy = isBusy,
                onRequestJoin = onRequestJoinAvailableLeague
            )
        }
    }

    selectedLeagueForTable?.let { activeLeague ->
        // Keep table synced if live Firestore updates arrive while modal is open
        val liveLeague = (leaguesState as? CloudUiState.Success)
            ?.data
            ?.firstOrNull { it.joinCode == activeLeague.joinCode }
            ?: activeLeague

        LeagueTableDialog(
            league = liveLeague,
            currentUserId = currentUserId,
            onExportCsv = { onExportLeagueCsv(liveLeague) },
            onDeleteLeague = {
                onDeleteLeague(liveLeague)
                selectedLeagueForTable = null
            },
            onDismiss = { selectedLeagueForTable = null }
        )
    }
}

@Composable
private fun LeagueStandingsCard(
    league: CloudLeague,
    currentUserId: String,
    onOpenTable: () -> Unit,
    onExportCsv: () -> Unit
) {
    val ordered = remember(league.standings) {
        league.standings.entries.sortedWith(
            compareBy<Map.Entry<String, LeagueStandingEntry>> {
                if (it.value.best5kmMs > 0L) it.value.best5kmMs else Long.MAX_VALUE
            }
                .thenByDescending { it.value.bestWatts }
                .thenBy { it.value.nickname.lowercase() }
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenTable)
            .testTag("league_card_${league.joinCode}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = league.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open League Table",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Join Code: ${league.joinCode} • ${league.memberUids.size}/20 riders",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Tap card to view full league table",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onExportCsv,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LeagueButtonGrey,
                        contentColor = LeagueButtonLightText
                    ),
                    border = BorderStroke(1.dp, LeagueButtonBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("export_csv_${league.joinCode}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV", fontWeight = FontWeight.Bold)
                }
            }

            ordered.forEachIndexed { idx, (uid, entry) ->
                val kit = AvatarJerseyColor.entries.firstOrNull { it.name == entry.jerseyColor }
                    ?: AvatarJerseyColor.VOLT
                val isMe = uid == currentUserId
                val riderIdTag = RiderProfile.formatRiderId(uid)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isMe) VoltLime.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(kit.jersey)
                        )
                        Column {
                            Text(
                                text = if (isMe) "${entry.nickname} (You)" else entry.nickname,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ID $riderIdTag • ${entry.totalRaces} races • ${entry.bestWatts}W peak • FTP ${entry.ftpWatts}W",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (entry.best5kmMs > 0L) "5K ${RaceEngine.formatRaceTime(entry.best5kmMs)}" else "5K --:--",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (entry.best20kmMs > 0L) {
                            Text(
                                text = "20K ${RaceEngine.formatRaceTime(entry.best20kmMs)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeagueTableDialog(
    league: CloudLeague,
    currentUserId: String,
    onExportCsv: () -> Unit,
    onDeleteLeague: () -> Unit,
    onDismiss: () -> Unit
) {
    var sortBy by remember { mutableStateOf(LeagueTableSort.BEST_5K) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val isOwner = league.ownerId == currentUserId

    val ordered = remember(league.standings, sortBy) {
        val comparator = when (sortBy) {
            LeagueTableSort.BEST_5K -> compareBy<Map.Entry<String, LeagueStandingEntry>> {
                if (it.value.best5kmMs > 0L) it.value.best5kmMs else Long.MAX_VALUE
            }.thenByDescending { it.value.bestWatts }
            LeagueTableSort.PEAK_WATTS -> compareByDescending<Map.Entry<String, LeagueStandingEntry>> {
                it.value.bestWatts
            }.thenBy { if (it.value.best5kmMs > 0L) it.value.best5kmMs else Long.MAX_VALUE }
            LeagueTableSort.TOTAL_RACES -> compareByDescending<Map.Entry<String, LeagueStandingEntry>> {
                it.value.totalRaces
            }.thenByDescending { it.value.bestWatts }
        }.thenBy { it.value.nickname.lowercase() }
        league.standings.entries.sortedWith(comparator)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 24.dp)
                .widthIn(max = 780.dp)
                .testTag("league_table_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = SunGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = league.name,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "League Table • Code ${league.joinCode} • ${league.memberUids.size}/20 riders",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close league table",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Sort selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sort:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LeagueTableSort.entries.forEach { option ->
                        val active = option == sortBy
                        Button(
                            onClick = { sortBy = option },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF64748B) else LeagueButtonGreyDisabled,
                                contentColor = LeagueButtonLightText
                            ),
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) VoltLime else LeagueButtonBorder
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Scrollable League Table
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableHeaderCell("POS", 44.dp)
                            TableHeaderCell("RIDER / ID", 160.dp)
                            TableHeaderCell("RACES", 56.dp, TextAlign.End)
                            TableHeaderCell("BEST 5K", 78.dp, TextAlign.End)
                            TableHeaderCell("BEST 20K", 78.dp, TextAlign.End)
                            TableHeaderCell("PEAK W", 68.dp, TextAlign.End)
                            TableHeaderCell("FTP", 62.dp, TextAlign.End)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        if (ordered.isEmpty()) {
                            Text(
                                text = "No riders recorded in this league yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            ordered.forEachIndexed { idx, (uid, entry) ->
                                val kit = AvatarJerseyColor.entries.firstOrNull { it.name == entry.jerseyColor }
                                    ?: AvatarJerseyColor.VOLT
                                val isMe = uid == currentUserId
                                val riderId = RiderProfile.formatRiderId(uid)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isMe) VoltLime.copy(alpha = 0.22f)
                                            else if (idx % 2 == 1) MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 8.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (idx == 0) SunGold else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.width(44.dp)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.width(160.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(kit.jersey)
                                        )
                                        Column {
                                            Text(
                                                text = if (isMe) "${entry.nickname} (You)" else entry.nickname,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "ID $riderId",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TableDataCell("${entry.totalRaces}", 56.dp)
                                    TableDataCell(
                                        text = if (entry.best5kmMs > 0L) RaceEngine.formatRaceTime(entry.best5kmMs) else "--:--",
                                        width = 78.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        bold = true
                                    )
                                    TableDataCell(
                                        text = if (entry.best20kmMs > 0L) RaceEngine.formatRaceTime(entry.best20kmMs) else "--:--",
                                        width = 78.dp
                                    )
                                    TableDataCell("${entry.bestWatts}W", 68.dp)
                                    TableDataCell("${entry.ftpWatts}W", 62.dp)
                                }
                            }
                        }
                    }
                }

                // Footer buttons (Grey with light text)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportCsv,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LeagueButtonGrey,
                                contentColor = LeagueButtonLightText
                            ),
                            border = BorderStroke(1.dp, LeagueButtonBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LeagueButtonGrey,
                                contentColor = LeagueButtonLightText
                            ),
                            border = BorderStroke(1.dp, LeagueButtonBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .height(48.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isOwner) {
                        Button(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LeagueButtonGrey,
                                contentColor = LeagueButtonLightText
                            ),
                            border = BorderStroke(1.5.dp, CoralClimb),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("delete_league_button_${league.joinCode}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = CoralClimb,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Delete League", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Delete League?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to permanently delete \"${league.name}\" (${league.joinCode})? All standings for ${league.memberUids.size} rider(s) will be removed and this cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteLeague()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralClimb,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_delete_league_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showDeleteConfirm = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LeagueButtonGrey,
                        contentColor = LeagueButtonLightText
                    ),
                    border = BorderStroke(1.dp, LeagueButtonBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun TableDataCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Text(
        text = text,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        fontSize = 12.sp,
        color = color,
        textAlign = TextAlign.End,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun AvailableLeaguesCard(
    joinedLeagueCodes: Set<String>,
    isBusy: Boolean,
    onRequestJoin: (joinCode: String, leagueName: String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Available Leagues",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Browse open WattLoop leagues and request to join.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CommunityAvailableLeagues.forEach { item ->
                val alreadyJoined = item.joinCode.uppercase() in joinedLeagueCodes
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Owner: ${item.ownerName} (${item.ownerIdLabel}) • Code ${item.joinCode}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            color = LeagueButtonGreyDisabled,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, LeagueButtonBorder)
                        ) {
                            Text(
                                text = item.formatTag,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LeagueButtonLightText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { onRequestJoin(item.joinCode, item.name) },
                            enabled = !isBusy && !alreadyJoined,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LeagueButtonGrey,
                                contentColor = LeagueButtonLightText,
                                disabledContainerColor = LeagueButtonGreyDisabled,
                                disabledContentColor = LeagueButtonDisabledText
                            ),
                            border = BorderStroke(1.dp, LeagueButtonBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("request_join_${item.joinCode}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GroupAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (alreadyJoined) "Joined ✓" else "Request to Join",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
