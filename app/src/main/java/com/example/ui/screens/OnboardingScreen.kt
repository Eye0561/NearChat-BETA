package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.preferences.AvatarBordersCatalog
import com.example.data.preferences.BorderIds
import com.example.data.preferences.UserProfile
import com.example.ui.components.AvatarColorPickerRow
import com.example.ui.components.CropAspect
import com.example.ui.components.ImageCropperDialog
import com.example.ui.components.PeerAvatar
import com.example.ui.i18n.appStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    profile: UserProfile,
    onSaveCroppedAvatar: (Bitmap) -> Unit,
    onClearPhoto: () -> Unit,
    onComplete: (nickname: String, borderId: String, colorIndex: Int) -> Unit,
) {
    var nickname by remember(profile.nickname) { mutableStateOf(profile.nickname) }
    var selectedBorder by remember(profile.avatarBorderId) {
        mutableStateOf(
            if (profile.avatarBorderId in profile.unlockedBorderIds) profile.avatarBorderId
            else BorderIds.CLASSIC
        )
    }
    var selectedColor by remember(profile.avatarColorIndex) { mutableIntStateOf(profile.avatarColorIndex) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    val defaultNickname = appStr(R.string.onboarding_default_name)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pendingCropUri = uri },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.height(175.dp)) {
                    AsyncImage(
                        model = R.drawable.img_nearby_empty_1797062737271,
                        contentDescription = appStr(R.string.onboarding_badge),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WifiTethering,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = appStr(R.string.onboarding_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = appStr(R.string.onboarding_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = appStr(R.string.onboarding_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PeerAvatar(
                        displayName = nickname.ifBlank { defaultNickname },
                        colorIndex = selectedColor,
                        size = 88.dp,
                        borderId = selectedBorder,
                        photoPath = profile.avatarPhotoPath,
                        isOnline = true,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("onboarding_pick_photo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddAPhoto,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(appStr(R.string.onboarding_choose_photo))
                        }
                        if (!profile.avatarPhotoPath.isNullOrBlank()) {
                            TextButton(onClick = onClearPhoto) {
                                Text(appStr(R.string.onboarding_use_monogram))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { nickname = it.take(28) },
                        label = { Text(appStr(R.string.onboarding_nickname_label)) },
                        placeholder = { Text(appStr(R.string.onboarding_nickname_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_nickname_input"),
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = appStr(R.string.onboarding_avatar_border_title),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Text(
                            text = appStr(R.string.onboarding_avatar_border_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AvatarBordersCatalog.allBorders.forEach { spec ->
                                val unlocked = spec.id in profile.unlockedBorderIds
                                val isSelected = spec.id == selectedBorder
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    RoundedCornerShape(14.dp),
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(enabled = unlocked) { selectedBorder = spec.id }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        PeerAvatar(
                                            displayName = nickname.ifBlank { defaultNickname },
                                            colorIndex = selectedColor,
                                            size = 44.dp,
                                            borderId = spec.id,
                                        )
                                        if (!unlocked) {
                                            Surface(
                                                shape = RoundedCornerShape(100.dp),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                                modifier = Modifier.align(Alignment.BottomEnd),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .padding(2.dp)
                                                        .size(12.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = appStr(spec.nameRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (unlocked) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = appStr(R.string.onboarding_accent_color),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        AvatarColorPickerRow(
                            selectedIndex = selectedColor,
                            onSelect = { selectedColor = it },
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    onComplete(
                        nickname.trim().ifBlank { defaultNickname },
                        selectedBorder,
                        selectedColor,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_button"),
            ) {
                Text(
                    text = appStr(R.string.onboarding_continue),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                )
            }
        }
    }

    val cropUri = pendingCropUri
    if (cropUri != null) {
        ImageCropperDialog(
            imageUri = cropUri,
            aspect = CropAspect.AVATAR_1_1,
            title = appStr(R.string.crop_avatar_title),
            onDismiss = { pendingCropUri = null },
            onConfirmCropped = { bitmap ->
                pendingCropUri = null
                onSaveCroppedAvatar(bitmap)
            },
        )
    }
}
