package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.training.BlockType
import com.example.training.StructuredWorkout
import com.example.training.TrainingZones
import com.example.training.WorkoutBlock
import com.example.training.WorkoutPresets
import com.example.ui.components.WorkoutProfileChart
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.VoltLime
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun TrainingHubScreen(
    ftpWatts: Int,
    customWorkouts: List<StructuredWorkout>,
    isGeneratingAiWorkout: Boolean,
    aiBuilderMessage: String?,
    pendingDraftWorkout: StructuredWorkout?,
    onGenerateAiWorkout: (String) -> Unit,
    onConsumeDraftWorkout: () -> Unit,
    onSaveCustomWorkout: (StructuredWorkout) -> Unit,
    onDeleteCustomWorkout: (String) -> Unit,
    onStartWorkout: (StructuredWorkout) -> Unit,
    onStartRampTest: () -> Unit,
    onOpenMusicPlayer: () -> Unit = {}
) {
    var aiPrompt by remember { mutableStateOf("") }
    var editingWorkout by remember { mutableStateOf<StructuredWorkout?>(null) }

    // Open editor automatically when AI finishes generating a draft workout
    if (pendingDraftWorkout != null && editingWorkout == null) {
        editingWorkout = pendingDraftWorkout
        onConsumeDraftWorkout()
    }

    val quickPrompts = listOf(
        "45 min Sweet Spot 3x8 min with warmup and cooldown",
        "35 min VO2 Max 5x3 min climbs at 115% FTP",
        "60 min Zone 2 endurance base ride",
        "30 min 40/20 sprint intervals"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header Banner + Build Custom / Ramp Test buttons
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.5.dp, VoltLime),
                    colors = CardDefaults.cardColors(containerColor = InkNavy),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ERG STRUCTURED TRAINING",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = VoltLime
                                )
                                Text(
                                    text = "Workouts & AI Coach",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SkyCyan)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("FTP", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                    Text(
                                        "${ftpWatts}W",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = SkyCyan
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingWorkout = StructuredWorkout(
                                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                                        title = "My Custom ERG Session",
                                        category = "Custom",
                                        description = "Custom block workout.",
                                        blocks = listOf(
                                            WorkoutBlock(label = "Warmup", durationSec = 300, startPercentFtp = 50, endPercentFtp = 70, targetCadenceRpm = 88, type = BlockType.WARMUP),
                                            WorkoutBlock(label = "Main Block", durationSec = 600, startPercentFtp = 88, endPercentFtp = 88, targetCadenceRpm = 90, type = BlockType.INTERVAL_WORK),
                                            WorkoutBlock(label = "Cooldown", durationSec = 300, startPercentFtp = 60, endPercentFtp = 45, targetCadenceRpm = 80, type = BlockType.COOLDOWN)
                                        ),
                                        isCustom = true
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VoltLime,
                                    contentColor = InkNavy
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("new_custom_workout_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Build Blocks", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = onStartRampTest,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF475569),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("training_ramp_test_button")
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("FTP Ramp Test", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenMusicPlayer,
                            border = BorderStroke(1.dp, SkyCyan.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("training_music_player_button")
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = SkyCyan, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Music App / Cycling Playlist", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // 2. AI Text-to-Workout Builder Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, SkyCyan.copy(alpha = 0.7f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CobaltBlue)
                            Text(
                                text = "AI Workout Builder",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Describe your session in plain English and WattLoop will build editable ERG time blocks scaled to your ${ftpWatts}W FTP.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = aiPrompt,
                            onValueChange = { aiPrompt = it },
                            placeholder = { Text("e.g. 40 min climbing session with 4x5 min at 95% FTP") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_workout_prompt_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrompts.forEach { sample ->
                                Surface(
                                    onClick = { aiPrompt = sample },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = sample.take(26) + if (sample.length > 26) "…" else "",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (aiPrompt.isNotBlank()) {
                                    onGenerateAiWorkout(aiPrompt)
                                }
                            },
                            enabled = aiPrompt.isNotBlank() && !isGeneratingAiWorkout,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CobaltBlue,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("generate_ai_workout_button")
                        ) {
                            if (isGeneratingAiWorkout) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Building ERG Blocks...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generate Workout", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!aiBuilderMessage.isNullOrBlank()) {
                            Text(
                                text = aiBuilderMessage,
                                fontSize = 12.sp,
                                color = CobaltBlue
                            )
                        }
                    }
                }
            }

            // 3. Saved Custom Workouts
            if (customWorkouts.isNotEmpty()) {
                item {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                        Text(
                            text = "MY CUSTOM & AI WORKOUTS (${customWorkouts.size})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(customWorkouts, key = { it.id }) { workout ->
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                        WorkoutCard(
                            workout = workout,
                            ftpWatts = ftpWatts,
                            onStart = { onStartWorkout(workout) },
                            onEdit = { editingWorkout = workout },
                            onDelete = { onDeleteCustomWorkout(workout.id) }
                        )
                    }
                }
            }

            // 4. Built-in Training Modes
            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    Text(
                        text = "ERG TRAINING MODES",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(WorkoutPresets.ALL, key = { it.id }) { workout ->
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    WorkoutCard(
                        workout = workout,
                        ftpWatts = ftpWatts,
                        onStart = { onStartWorkout(workout) },
                        onEdit = {
                            editingWorkout = workout.copy(
                                id = "custom_${UUID.randomUUID().toString().take(8)}",
                                title = "${workout.title} (Edited)",
                                isCustom = true
                            )
                        },
                        onDelete = null
                    )
                }
            }
        }
    }

    val draft = editingWorkout
    if (draft != null) {
        WorkoutBlockEditorDialog(
            initialWorkout = draft,
            ftpWatts = ftpWatts,
            onDismiss = { editingWorkout = null },
            onSaveOnly = { saved ->
                onSaveCustomWorkout(saved)
                editingWorkout = null
            },
            onSaveAndRide = { saved ->
                onSaveCustomWorkout(saved)
                editingWorkout = null
                onStartWorkout(saved)
            }
        )
    }
}

@Composable
private fun WorkoutCard(
    workout: StructuredWorkout,
    ftpWatts: Int,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = CobaltBlue.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = workout.category.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = CobaltBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${workout.totalDurationMinutes} min • ~${workout.estimatedTss} TSS • ${workout.blocks.size} blocks",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = workout.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (workout.description.isNotBlank()) {
                        Text(
                            text = workout.description,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete workout", tint = CoralClimb)
                    }
                }
            }

            WorkoutProfileChart(
                blocks = workout.blocks,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(42.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit Blocks", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VoltLime,
                        contentColor = InkNavy
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("start_workout_${workout.id}")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    val peakW = (workout.blocks.maxOf { maxOf(it.startPercentFtp, it.endPercentFtp) } * ftpWatts / 100f).roundToInt()
                    Text("Ride ERG (Peak ${peakW}W)", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun WorkoutBlockEditorDialog(
    initialWorkout: StructuredWorkout,
    ftpWatts: Int,
    onDismiss: () -> Unit,
    onSaveOnly: (StructuredWorkout) -> Unit,
    onSaveAndRide: (StructuredWorkout) -> Unit
) {
    var title by remember { mutableStateOf(initialWorkout.title) }
    var description by remember { mutableStateOf(initialWorkout.description) }
    val blocks = remember { mutableStateListOf<WorkoutBlock>().apply { addAll(initialWorkout.blocks) } }

    // New block controls (minutes + seconds so 40/20 & 30/30 intervals are easy to build)
    var newLabel by remember { mutableStateOf("Interval") }
    var newMinutes by remember { mutableIntStateOf(1) }
    var newSeconds by remember { mutableIntStateOf(0) }
    var newStartPct by remember { mutableIntStateOf(90) }
    var newEndPct by remember { mutableIntStateOf(90) }
    var newCadence by remember { mutableIntStateOf(90) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, InkNavy),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workout_block_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = CobaltBlue)
                    Text("Workout Block Editor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Workout Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                WorkoutProfileChart(
                    blocks = blocks.toList(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                )

                Text(
                    text = "BLOCKS (${blocks.size} • ${blocks.sumOf { it.durationSec } / 60} min total)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                blocks.forEachIndexed { idx, b ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, TrainingZones.zoneColor(b.avgPercentFtp)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${b.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                val pctText = if (b.isRamp) "${b.startPercentFtp}%→${b.endPercentFtp}%" else "${b.startPercentFtp}%"
                                val watts = (b.avgPercentFtp * ftpWatts / 100f).roundToInt()
                                Text(
                                    text = "${TrainingZones.formatDuration(b.durationSec)} • $pctText FTP (~${watts}W)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (blocks.size > 1) {
                                IconButton(onClick = { blocks.removeAt(idx) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove block", tint = CoralClimb, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Add New Block panel
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = InkNavy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ADD TIME BLOCK",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = VoltLime
                        )
                        OutlinedTextField(
                            value = newLabel,
                            onValueChange = { newLabel = it },
                            label = { Text("Block Label", color = Color(0xFFCBD5E1)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val totalNewDurationSec = (newMinutes * 60 + newSeconds).coerceAtLeast(10)
                        Text(
                            text = "Duration: ${TrainingZones.formatDuration(totalNewDurationSec)} (${newMinutes}m ${newSeconds}s)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color.White
                        )
                        Slider(
                            value = newMinutes.toFloat(),
                            onValueChange = { newMinutes = it.roundToInt().coerceIn(0, 45) },
                            valueRange = 0f..45f,
                            colors = SliderDefaults.colors(thumbColor = VoltLime, activeTrackColor = VoltLime)
                        )
                        Text(
                            text = "Seconds: ${newSeconds}s",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1)
                        )
                        Slider(
                            value = newSeconds.toFloat(),
                            onValueChange = { newSeconds = ((it / 5f).roundToInt() * 5).coerceIn(0, 55) },
                            valueRange = 0f..55f,
                            steps = 10,
                            colors = SliderDefaults.colors(thumbColor = VoltLime, activeTrackColor = VoltLime)
                        )
                        Text(
                            text = "Start Power: $newStartPct% FTP (${(newStartPct * ftpWatts / 100f).roundToInt()}W)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color.White
                        )
                        Slider(
                            value = newStartPct.toFloat(),
                            onValueChange = {
                                val v = it.roundToInt().coerceIn(40, 160)
                                val wasSteady = newStartPct == newEndPct
                                newStartPct = v
                                if (wasSteady) newEndPct = v
                            },
                            valueRange = 40f..160f,
                            colors = SliderDefaults.colors(thumbColor = SkyCyan, activeTrackColor = SkyCyan)
                        )
                        Text(
                            text = "End Power (Ramp): $newEndPct% FTP (${(newEndPct * ftpWatts / 100f).roundToInt()}W)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color.White
                        )
                        Slider(
                            value = newEndPct.toFloat(),
                            onValueChange = { newEndPct = it.roundToInt().coerceIn(40, 160) },
                            valueRange = 40f..160f,
                            colors = SliderDefaults.colors(thumbColor = MintSprint, activeTrackColor = MintSprint)
                        )
                        Button(
                            onClick = {
                                val blockType = when {
                                    newEndPct > newStartPct -> BlockType.WARMUP
                                    newEndPct < newStartPct -> BlockType.COOLDOWN
                                    newStartPct >= 88 -> BlockType.INTERVAL_WORK
                                    newStartPct <= 60 -> BlockType.INTERVAL_REST
                                    else -> BlockType.STEADY
                                }
                                blocks.add(
                                    WorkoutBlock(
                                        label = newLabel.ifBlank { "Block ${blocks.size + 1}" },
                                        durationSec = (newMinutes * 60 + newSeconds).coerceAtLeast(10),
                                        startPercentFtp = newStartPct,
                                        endPercentFtp = newEndPct,
                                        targetCadenceRpm = newCadence,
                                        type = blockType
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SkyCyan, contentColor = InkNavy),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Block", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val builtWorkout = initialWorkout.copy(
                    title = title.ifBlank { "Custom ERG Session" },
                    description = description.ifBlank { "Custom structured ERG workout." },
                    blocks = blocks.toList(),
                    isCustom = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("Cancel", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { onSaveOnly(builtWorkout) },
                        enabled = blocks.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("Save", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { onSaveAndRide(builtWorkout) },
                        enabled = blocks.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Ride Now", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
