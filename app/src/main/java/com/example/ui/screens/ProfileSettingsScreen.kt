package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.preferences.AvatarBordersCatalog
import com.example.data.preferences.UserProfile
import com.example.data.remote.signOutGoogle
import com.example.ui.components.AvatarColorPickerRow
import com.example.ui.components.CropAspect
import com.example.ui.components.ImageCropperDialog
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.components.PeerAvatar
import com.example.ui.components.ProfileBannerImage
import com.example.ui.components.ProfileViewDialog
import com.example.ui.components.ProfileViewPayload
import com.example.ui.i18n.SupportedLanguages
import com.example.ui.i18n.appStr
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    profile: UserProfile,
    currentUser: FirebaseUser?,
    isEmailVerified: Boolean,
    isCheckingVerification: Boolean,
    localKeyFingerprint: String,
    onSaveProfile: (nickname: String, borderId: String, colorIndex: Int) -> Unit,
    onSelectBorder: (String) -> Unit,
    onSaveCroppedAvatar: (Bitmap) -> Unit,
    onClearPhoto: () -> Unit,
    onSaveCroppedBanner: (Bitmap) -> Unit,
    onClearBanner: () -> Unit,
    onSendVerificationEmail: ((Boolean, String?) -> Unit) -> Unit,
    onRefreshVerificationStatus: ((Boolean) -> Unit) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onClearAllHistory: () -> Unit,
    onSignedOut: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var nickname by remember(profile.nickname) { mutableStateOf(profile.nickname) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var socialLink by remember(profile.socialLink) { mutableStateOf(profile.socialLink) }
    var gender by remember(profile.gender) { mutableStateOf(profile.gender) }
    var selectedBorder by remember(profile.avatarBorderId) { mutableStateOf(profile.avatarBorderId) }
    var selectedColor by remember(profile.avatarColorIndex) { mutableIntStateOf(profile.avatarColorIndex) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showSelfProfileView by remember { mutableStateOf(false) }

    var pendingAvatarCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBannerCropUri by remember { mutableStateOf<Uri?>(null) }

    val defaultNickname = appStr(R.string.onboarding_default_name)
    val savedMsg = appStr(R.string.profile_saved_snackbar)
    val copiedMsg = appStr(R.string.copied_user_number)
    val signedOutMsg = appStr(R.string.profile_signed_out_msg)
    val clearedMsg = appStr(R.string.profile_cleared_snackbar)
    val notifEnabledMsg = appStr(R.string.profile_notif_enabled_msg)
    val notifDeniedMsg = appStr(R.string.profile_notif_denied_msg)
    val emailSentMsg = appStr(R.string.email_verify_sent_msg)
    val emailVerifiedToast = appStr(R.string.email_verify_confirmed_msg)
    val emailNotYetToast = appStr(R.string.email_verify_pending_msg)

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pendingAvatarCropUri = uri },
    )

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pendingBannerCropUri = uri },
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            onToggleNotifications(granted)
            scope.launch {
                snackbarHostState.showSnackbar(if (granted) notifEnabledMsg else notifDeniedMsg)
            }
        },
    )

    val currentLang = remember(profile.appLanguageTag) {
        SupportedLanguages.findByTag(profile.appLanguageTag.ifBlank { SupportedLanguages.systemDefaultOrFallback() })
    }
    val displayName = nickname.ifBlank { defaultNickname }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.profile_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = appStr(R.string.profile_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = { showSelfProfileView = true },
                        modifier = Modifier.testTag("profile_view_card_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(appStr(R.string.profile_view_btn))
                    }
                }
            }

            // Hero Profile Card with 16:9 Background Banner + Overlapping Bordered Avatar + Crop Tools
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(152.dp),
                        ) {
                            ProfileBannerImage(
                                colorIndex = selectedColor,
                                bannerPath = profile.bannerPhotoPath,
                                bannerThumbnailBase64 = profile.bannerThumbnailBase64,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = Color.Black.copy(alpha = 0.52f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .clickable {
                                            bannerPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        .testTag("profile_pick_banner_button"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Panorama,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = appStr(R.string.profile_change_banner),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                                if (!profile.bannerPhotoPath.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(100.dp),
                                        color = Color.Black.copy(alpha = 0.52f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(100.dp))
                                            .clickable(onClick = onClearBanner)
                                            .testTag("profile_clear_banner_button"),
                                    ) {
                                        Text(
                                            text = appStr(R.string.profile_remove_banner),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset(y = (-44).dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(4.dp)
                                    .clickable { showSelfProfileView = true },
                            ) {
                                PeerAvatar(
                                    displayName = displayName,
                                    colorIndex = selectedColor,
                                    size = 86.dp,
                                    borderId = selectedBorder,
                                    photoPath = profile.avatarPhotoPath,
                                    isOnline = true,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .offset(y = (-24).dp)
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("profile_pick_photo_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddAPhoto,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(R.string.profile_change_photo))
                                }
                                if (!profile.avatarPhotoPath.isNullOrBlank()) {
                                    TextButton(onClick = onClearPhoto) {
                                        Text(appStr(R.string.profile_remove_photo))
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = nickname,
                                onValueChange = { nickname = it.take(28) },
                                label = { Text(appStr(R.string.profile_nickname_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_nickname_input"),
                            )

                            OutlinedTextField(
                                value = bio,
                                onValueChange = { bio = it.take(160) },
                                label = { Text("Bio / Status") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                            )

                            OutlinedTextField(
                                value = socialLink,
                                onValueChange = { socialLink = it.take(120) },
                                label = { Text("Social Media Link (Instagram, Twitter, etc.)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            OutlinedTextField(
                                value = gender,
                                onValueChange = { gender = it.take(32) },
                                label = { Text("Gender") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(appStr(R.string.onboarding_accent_color), style = MaterialTheme.typography.labelLarge)
                                AvatarColorPickerRow(
                                    selectedIndex = selectedColor,
                                    onSelect = { selectedColor = it },
                                )
                            }

                            Button(
                                onClick = {
                                    onSaveProfile(
                                        nickname.trim().ifBlank { defaultNickname },
                                        selectedBorder,
                                        selectedColor,
                                    )
                                    onUpdateBio(bio)
                                    onUpdateSocialLink(socialLink)
                                    onUpdateGender(gender)
                                    scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("profile_save_button"),
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.profile_save_btn))
                            }
                        }
                    }
                }
            }

            // Collectible Avatar Borders & Quests Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_borders_quests_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appStr(R.string.borders_section_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = appStr(R.string.borders_section_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AvatarBordersCatalog.allBorders.forEach { spec ->
                                val unlocked = spec.id in profile.unlockedBorderIds
                                val isSelected = spec.id == selectedBorder
                                val isVipUnlocked = spec.isExclusiveVip && unlocked

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                isVipUnlocked -> Color(0xFF0EA5E9).copy(alpha = 0.14f)
                                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                            }
                                        )
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    RoundedCornerShape(16.dp),
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            if (unlocked) {
                                                selectedBorder = spec.id
                                                onSelectBorder(spec.id)
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        context.getString(spec.unlockHintRes)
                                                    )
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("border_option_${spec.id}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        PeerAvatar(
                                            displayName = displayName,
                                            colorIndex = selectedColor,
                                            size = 50.dp,
                                            borderId = spec.id,
                                            photoPath = profile.avatarPhotoPath,
                                        )
                                        if (!unlocked) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                                modifier = Modifier.align(Alignment.BottomEnd),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .padding(3.dp)
                                                        .size(12.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = appStr(spec.nameRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected || isVipUnlocked) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = appStr(R.string.quests_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AvatarBordersCatalog.allQuests.forEach { quest ->
                                val currentCount = quest.progressSelector(profile.questProgress)
                                val completed = quest.rewardBorderId in profile.unlockedBorderIds ||
                                    currentCount >= quest.targetCount
                                val progressFraction = (currentCount.toFloat() / quest.targetCount.toFloat()).coerceIn(0f, 1f)
                                val rewardSpec = AvatarBordersCatalog.borderById(quest.rewardBorderId)

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (completed) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quest_item_${quest.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = appStr(quest.titleRes),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = appStr(quest.descRes),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(100.dp),
                                                color = if (completed) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                },
                                            ) {
                                                Text(
                                                    text = if (completed) {
                                                        appStr(R.string.quest_unlocked_chip, appStr(rewardSpec.nameRes))
                                                    } else {
                                                        "${currentCount.coerceAtMost(quest.targetCount)}/${quest.targetCount}"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (completed) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { if (completed) 1f else progressFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (profile.userNumber.isNotBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Badge,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appStr(R.string.profile_user_number_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "#${profile.userNumber}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("profile_user_number_value"),
                                )
                                Text(
                                    text = appStr(R.string.profile_user_number_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(profile.userNumber))
                                    scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                },
                                modifier = Modifier.testTag("profile_copy_user_number_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(appStr(R.string.action_copy))
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showLanguageDialog = true }
                        .testTag("profile_language_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appStr(R.string.lang_current_label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = appStr(R.string.lang_change_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "${currentLang.flagEmoji} ${currentLang.nativeName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appStr(R.string.profile_notifications_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = appStr(R.string.profile_notifications_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = profile.notificationsEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!hasPerm) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Switch
                                    }
                                }
                                onToggleNotifications(wantEnabled)
                            },
                            modifier = Modifier.testTag("profile_notifications_switch"),
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appStr(R.string.profile_dynamic_color_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = appStr(R.string.profile_dynamic_color_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = profile.dynamicColor,
                                onCheckedChange = onToggleDynamicColor,
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = appStr(R.string.profile_worldwide_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = appStr(R.string.profile_worldwide_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Internet Relay Account & Firebase Email Verification Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Cloud,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = appStr(R.string.profile_account_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (currentUser != null) {
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = if (isEmailVerified) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isEmailVerified) Icons.Filled.CheckCircle else Icons.Filled.MarkEmailRead,
                                            contentDescription = null,
                                            tint = if (isEmailVerified) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isEmailVerified) {
                                                appStr(R.string.email_verified_badge)
                                            } else {
                                                appStr(R.string.email_unverified_badge)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isEmailVerified) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        if (currentUser != null) {
                            Text(
                                text = appStr(
                                    R.string.profile_signed_in_as,
                                    currentUser.displayName ?: "Google",
                                    currentUser.email ?: currentUser.uid.take(8),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (!isEmailVerified) {
                                    FilledTonalButton(
                                        enabled = !isCheckingVerification,
                                        onClick = {
                                            onSendVerificationEmail { ok, err ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (ok) emailSentMsg else (err ?: emailNotYetToast)
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("profile_send_verification_email_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MarkEmailRead,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(appStr(R.string.email_verify_send_btn))
                                    }
                                }
                                OutlinedButton(
                                    enabled = !isCheckingVerification,
                                    onClick = {
                                        onRefreshVerificationStatus { verified ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    if (verified) emailVerifiedToast else emailNotYetToast
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_refresh_verification_button"),
                                ) {
                                    if (isCheckingVerification) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(R.string.email_verify_check_btn))
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    signOutGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = {
                                            onSignedOut()
                                            scope.launch { snackbarHostState.showSnackbar(signedOutMsg) }
                                        },
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_google_signout_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.profile_signout_btn))
                            }
                        } else {
                            Text(
                                text = appStr(R.string.profile_not_signed_in_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = appStr(R.string.profile_identity_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = appStr(R.string.profile_peer_id, profile.peerUuid.take(18)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (localKeyFingerprint.isNotBlank()) {
                            Text(
                                text = appStr(R.string.profile_e2ee_key_id, localKeyFingerprint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("profile_e2ee_fingerprint"),
                            )
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_all_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.profile_clear_history_btn))
                        }
                    }
                }
            }

            // Developer Credits Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_credits_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Code,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appStr(R.string.profile_credits_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = appStr(R.string.profile_credits_body),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }

    val avatarUri = pendingAvatarCropUri
    if (avatarUri != null) {
        ImageCropperDialog(
            imageUri = avatarUri,
            aspect = CropAspect.AVATAR_1_1,
            title = appStr(R.string.crop_avatar_title),
            onDismiss = { pendingAvatarCropUri = null },
            onConfirmCropped = { bitmap ->
                pendingAvatarCropUri = null
                onSaveCroppedAvatar(bitmap)
                scope.launch { snackbarHostState.showSnackbar(savedMsg) }
            },
        )
    }

    val bannerUri = pendingBannerCropUri
    if (bannerUri != null) {
        ImageCropperDialog(
            imageUri = bannerUri,
            aspect = CropAspect.BANNER_16_9,
            title = appStr(R.string.crop_banner_title),
            onDismiss = { pendingBannerCropUri = null },
            onConfirmCropped = { bitmap ->
                pendingBannerCropUri = null
                onSaveCroppedBanner(bitmap)
                scope.launch { snackbarHostState.showSnackbar(savedMsg) }
            },
        )
    }

    if (showSelfProfileView) {
        ProfileViewDialog(
            payload = ProfileViewPayload(
                displayName = displayName,
                userNumber = profile.userNumber,
                email = currentUser?.email.orEmpty(),
                colorIndex = selectedColor,
                borderId = selectedBorder,
                avatarPhotoPath = profile.avatarPhotoPath,
                bannerPhotoPath = profile.bannerPhotoPath,
                isOnline = true,
                isInternet = currentUser != null,
                emailVerified = isEmailVerified,
                safetyFingerprint = localKeyFingerprint,
            ),
            onDismiss = { showSelfProfileView = false },
            onCopyNumber = {
                scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
            },
        )
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguageTag = profile.appLanguageTag,
            onSelect = { tag ->
                showLanguageDialog = false
                onChangeLanguage(tag)
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(appStr(R.string.profile_clear_confirm_title)) },
            text = { Text(appStr(R.string.profile_clear_confirm_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAllHistory()
                        scope.launch { snackbarHostState.showSnackbar(clearedMsg) }
                    }
                ) {
                    Text(appStr(R.string.profile_clear_confirm_btn), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(appStr(R.string.action_cancel))
                }
            },
        )
    }
}
