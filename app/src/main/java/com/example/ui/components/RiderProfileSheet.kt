package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AvatarEyewear
import com.example.data.AvatarHairStyle
import com.example.data.AvatarJerseyColor
import com.example.data.AvatarSkinTone
import com.example.data.AvatarVibe
import com.example.data.RiderProfile
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VoltLime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiderProfileSheet(
    initialProfile: RiderProfile,
    riderUniqueIdLabel: String = "",
    onSave: (RiderProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialProfile) { mutableStateOf(initialProfile) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CartoonAvatarCanvas(
                    profile = draft,
                    modifier = Modifier.size(86.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rider Card & Cartoon Face",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Answer 4 quick questions to build your on-track avatar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = VoltLime,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, InkNavy),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        val idPrefix = if (riderUniqueIdLabel.isNotBlank()) "ID $riderUniqueIdLabel • " else ""
                        Text(
                            text = "${idPrefix}FTP: ${draft.ftpWatts} W • TAG: ${draft.shortTag}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = InkNavy,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.nickname,
                onValueChange = { draft = draft.copy(nickname = it.take(20)) },
                label = { Text("Rider Nickname") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nickname_input")
            )

            // Question 1: Riding Vibe
            QuizSectionTitle("1. What's your race-day expression?")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AvatarVibe.entries) { vibe ->
                    FilterChip(
                        selected = draft.vibe == vibe,
                        onClick = { draft = draft.copy(vibe = vibe) },
                        label = { Text(vibe.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltBlue,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Question 2: Eyewear
            QuizSectionTitle("2. Pick your riding eyewear:")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AvatarEyewear.entries) { eye ->
                    FilterChip(
                        selected = draft.eyewear == eye,
                        onClick = { draft = draft.copy(eyewear = eye) },
                        label = { Text(eye.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltBlue,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Question 3: Hair / Facial style
            QuizSectionTitle("3. Hair & aero facial style?")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AvatarHairStyle.entries) { hair ->
                    FilterChip(
                        selected = draft.hairStyle == hair,
                        onClick = { draft = draft.copy(hairStyle = hair) },
                        label = { Text(hair.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltBlue,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Question 4: Skin tone & Jersey Kit
            QuizSectionTitle("4. Skin tone & team jersey kit:")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarSkinTone.entries.forEach { tone ->
                    val selected = draft.skinTone == tone
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tone.fill)
                            .border(
                                width = if (selected) 3.dp else 1.5.dp,
                                color = if (selected) CobaltBlue else InkNavy,
                                shape = CircleShape
                            )
                            .clickable { draft = draft.copy(skinTone = tone) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AvatarJerseyColor.entries) { kit ->
                    val selected = draft.jerseyColor == kit
                    FilterChip(
                        selected = selected,
                        onClick = { draft = draft.copy(jerseyColor = kit) },
                        label = { Text(kit.label) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(kit.jersey)
                                    .border(1.dp, InkNavy, CircleShape)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = InkNavy,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Manual FTP quick adjuster
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Rider FTP", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Scales CPU opponent pace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                draft = draft.copy(ftpWatts = (draft.ftpWatts - 5).coerceAtLeast(80))
                            }
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease FTP")
                        }
                        Text(
                            text = "${draft.ftpWatts} W",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        IconButton(
                            onClick = {
                                draft = draft.copy(ftpWatts = (draft.ftpWatts + 5).coerceAtMost(550))
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase FTP")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(draft)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = VoltLime,
                    contentColor = InkNavy
                ),
                border = BorderStroke(1.5.dp, InkNavy),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_button")
            ) {
                Text("Save Rider Card", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QuizSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
fun NicknameOnboardingDialog(
    initialProfile: RiderProfile,
    riderUniqueIdLabel: String,
    onConfirm: (String) -> Unit
) {
    var nicknameInput by remember {
        mutableStateOf(
            if (RiderProfile.isDefaultPlaceholderNickname(initialProfile.nickname)) ""
            else initialProfile.nickname
        )
    }
    val trimmed = nicknameInput.trim()
    val isPlaceholder = RiderProfile.isDefaultPlaceholderNickname(trimmed)
    val isValid = trimmed.length >= 2 && !isPlaceholder

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, VoltLime),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CartoonAvatarCanvas(
                    profile = initialProfile.copy(nickname = trimmed.ifBlank { "You" }),
                    modifier = Modifier.size(84.dp)
                )

                Text(
                    text = "Choose Your Rider Nickname",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    color = VoltLime,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, InkNavy)
                ) {
                    Text(
                        text = "UNIQUE RIDER ID $riderUniqueIdLabel",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = InkNavy,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = "Pick a unique nickname for leaderboards, leagues, and group races. You can customise your cartoon face & FTP anytime from the Paddock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = nicknameInput,
                    onValueChange = { nicknameInput = it.take(20) },
                    label = { Text("Your Nickname (2–20 chars)") },
                    placeholder = { Text("e.g. TurboKev") },
                    singleLine = true,
                    isError = trimmed.isNotEmpty() && !isValid,
                    supportingText = {
                        when {
                            trimmed.isEmpty() -> Text("Required before entering the Paddock")
                            isPlaceholder -> Text("Please choose a personal nickname instead of '$trimmed'")
                            trimmed.length < 2 -> Text("Enter at least 2 characters")
                            else -> Text("Tag on track: ${trimmed.uppercase().replace(" ", "").take(4)}")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_nickname_input")
                )

                Button(
                    onClick = { if (isValid) onConfirm(trimmed) },
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VoltLime,
                        contentColor = InkNavy,
                        disabledContainerColor = Color(0xFF334155),
                        disabledContentColor = Color(0xFF94A3B8)
                    ),
                    border = BorderStroke(1.5.dp, if (isValid) InkNavy else Color(0xFF64748B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_save_button")
                ) {
                    Text("Save Nickname & Enter Paddock", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
