package com.example.ui.components

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.local.EphemeralPreset
import com.example.data.remote.DirectoryUser
import com.example.data.remote.onGoogleSignInClicked
import com.example.ui.i18n.SupportedLanguages
import com.example.ui.i18n.appStr
import java.security.SecureRandom

private fun generateEmailSecurityCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val rnd = SecureRandom()
    return buildString {
        repeat(4) { append(chars[rnd.nextInt(chars.length)]) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionsBottomSheet(
    onDismiss: () -> Unit,
    onAddPersonClick: () -> Unit,
    onFindNearbyClick: () -> Unit,
    onNewLocalRoomClick: () -> Unit,
    onNewInternetRoomClick: () -> Unit,
    onJoinRoomCodeClick: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = appStr(R.string.sheet_quick_actions_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = appStr(R.string.sheet_quick_actions_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            QuickActionItem(
                icon = Icons.Filled.PersonAdd,
                title = appStr(R.string.action_add_person),
                subtitle = appStr(R.string.action_add_person_desc),
                tag = "quick_action_add_person",
                onClick = {
                    onDismiss()
                    onAddPersonClick()
                },
            )
            QuickActionItem(
                icon = Icons.Filled.Radar,
                title = appStr(R.string.action_find_nearby),
                subtitle = appStr(R.string.action_find_nearby_desc),
                tag = "quick_action_find_nearby",
                onClick = {
                    onDismiss()
                    onFindNearbyClick()
                },
            )
            QuickActionItem(
                icon = Icons.Filled.Groups,
                title = appStr(R.string.action_new_local_room),
                subtitle = appStr(R.string.action_new_local_room_desc),
                tag = "quick_action_new_local_room",
                onClick = {
                    onDismiss()
                    onNewLocalRoomClick()
                },
            )
            QuickActionItem(
                icon = Icons.Filled.Cloud,
                title = appStr(R.string.action_new_internet_room),
                subtitle = appStr(R.string.action_new_internet_room_desc),
                tag = "quick_action_new_internet_room",
                onClick = {
                    onDismiss()
                    onNewInternetRoomClick()
                },
            )
            QuickActionItem(
                icon = Icons.Filled.Key,
                title = appStr(R.string.action_join_room_code),
                subtitle = appStr(R.string.action_join_room_code_desc),
                tag = "quick_action_join_room_code",
                onClick = {
                    onDismiss()
                    onJoinRoomCodeClick()
                },
            )
        }
    }
}

@Composable
private fun QuickActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun AddPersonDialog(
    userNumber: String,
    isSignedIn: Boolean,
    isEmailVerified: Boolean = false,
    isCheckingVerification: Boolean = false,
    searchQuery: String,
    searchResults: List<DirectoryUser>,
    isSearching: Boolean,
    searchError: String?,
    onSearchQueryChange: (String) -> Unit,
    onRunSearch: () -> Unit,
    onSendVerificationEmail: ((Boolean, String?) -> Unit) -> Unit = {},
    onRefreshVerificationStatus: ((Boolean) -> Unit) -> Unit = {},
    onSelectPeer: (DirectoryUser) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var copiedNotice by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Email typing verification + in-app security challenge state
    var challengeCode by remember { mutableStateOf(generateEmailSecurityCode()) }
    var challengeInput by remember { mutableStateOf("") }
    var emailCheckError by remember { mutableStateOf<String?>(null) }
    var verifyBannerMsg by remember { mutableStateOf<String?>(null) }
    var inspectedPeer by remember { mutableStateOf<DirectoryUser?>(null) }

    val isTypingEmail = searchQuery.contains("@")
    val trimmedEmail = searchQuery.trim()
    val emailFormatValid = !isTypingEmail || Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()
    val securityCodeMatched = !isTypingEmail || challengeInput.trim().equals(challengeCode, ignoreCase = true)

    val invalidEmailMsg = appStr(R.string.email_check_invalid_format)
    val invalidCodeMsg = appStr(R.string.email_check_wrong_code)
    val verifySentLabel = appStr(R.string.email_verify_sent_msg)
    val verifyConfirmedLabel = appStr(R.string.email_verify_confirmed_msg)
    val verifyPendingLabel = appStr(R.string.email_verify_pending_msg)

    val triggerSearch = {
        emailCheckError = null
        if (isTypingEmail && !emailFormatValid) {
            emailCheckError = invalidEmailMsg
        } else if (isTypingEmail && !securityCodeMatched) {
            emailCheckError = invalidCodeMsg
        } else {
            onRunSearch()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.PersonAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(appStr(R.string.add_person_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = appStr(R.string.add_person_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (userNumber.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appStr(R.string.add_person_your_id),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "#$userNumber",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("add_person_own_user_number"),
                                )
                            }
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(userNumber))
                                    copiedNotice = true
                                },
                                modifier = Modifier.testTag("add_person_copy_id_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (copiedNotice) {
                                        appStr(R.string.copied_user_number)
                                    } else {
                                        appStr(R.string.action_copy)
                                    },
                                )
                            }
                        }
                    }
                }

                if (!isSignedIn) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = appStr(R.string.add_person_signin_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (authError != null) {
                                Text(
                                    text = authError!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Button(
                                onClick = {
                                    isSigningIn = true
                                    authError = null
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = { isSigningIn = false },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        onAuthCancelled = { isSigningIn = false },
                                        scope = scope,
                                    )
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_person_google_signin_button"),
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.internet_signing_in))
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.internet_signin_cta))
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                emailCheckError = null
                                onSearchQueryChange(it)
                            },
                            label = { Text(appStr(R.string.add_person_input_label)) },
                            placeholder = { Text(appStr(R.string.add_person_input_placeholder)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = appStr(R.string.chat_clear_search_cd),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_person_input"),
                        )
                        FilledTonalButton(
                            onClick = triggerSearch,
                            enabled = searchQuery.isNotBlank() && !isSearching,
                            modifier = Modifier.testTag("add_person_find_button"),
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(appStr(R.string.add_person_find_btn))
                            }
                        }
                    }

                    // Typing Email Security Check & Firebase Verification Helper
                    if (isTypingEmail) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_typing_verification_box"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Security,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = appStr(R.string.email_check_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = appStr(R.string.email_check_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Text(
                                            text = challengeCode,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 3.sp,
                                            modifier = Modifier
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                                .testTag("email_security_challenge_code"),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            challengeCode = generateEmailSecurityCode()
                                            challengeInput = ""
                                            emailCheckError = null
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = appStr(R.string.crop_reset_btn),
                                        )
                                    }
                                    OutlinedTextField(
                                        value = challengeInput,
                                        onValueChange = {
                                            emailCheckError = null
                                            challengeInput = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(4)
                                        },
                                        label = { Text(appStr(R.string.email_check_code_label)) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("email_security_code_input"),
                                    )
                                }

                                if (!isEmailVerified) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        TextButton(
                                            enabled = !isCheckingVerification,
                                            onClick = {
                                                onSendVerificationEmail { ok, err ->
                                                    verifyBannerMsg = if (ok) verifySentLabel else (err ?: verifyPendingLabel)
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MarkEmailRead,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(appStr(R.string.email_verify_send_btn))
                                        }
                                        TextButton(
                                            enabled = !isCheckingVerification,
                                            onClick = {
                                                onRefreshVerificationStatus { verified ->
                                                    verifyBannerMsg = if (verified) verifyConfirmedLabel else verifyPendingLabel
                                                }
                                            },
                                        ) {
                                            Text(appStr(R.string.email_verify_check_btn))
                                        }
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = appStr(R.string.email_verified_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                if (!verifyBannerMsg.isNullOrBlank()) {
                                    Text(
                                        text = verifyBannerMsg!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (!emailCheckError.isNullOrBlank()) {
                                    Text(
                                        text = emailCheckError!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }

                    if (!searchError.isNullOrBlank()) {
                        Text(
                            text = searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (searchResults.isNotEmpty()) {
                        Text(
                            text = appStr(R.string.add_person_results_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(items = searchResults, key = { it.uid }) { peer ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { inspectedPeer = peer }
                                        .testTag("add_person_result_${peer.uid}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PeerAvatar(
                                            displayName = peer.nickname,
                                            colorIndex = peer.avatarColorIndex,
                                            size = 42.dp,
                                            borderId = peer.avatarBorderId,
                                            thumbnailBase64 = peer.avatarThumbnailBase64,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = peer.nickname,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (peer.emailVerified) {
                                                    Icon(
                                                        imageVector = Icons.Filled.VerifiedUser,
                                                        contentDescription = appStr(R.string.email_verified_badge),
                                                        tint = MaterialTheme.colorScheme.tertiary,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = if (peer.userNumber.isNotBlank()) {
                                                        "#${peer.userNumber}"
                                                    } else {
                                                        appStr(R.string.internet_e2ee_key_ready)
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { onSelectPeer(peer) },
                                            modifier = Modifier.testTag("add_person_chat_${peer.uid}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(appStr(R.string.add_person_chat_btn))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (searchQuery.isNotBlank() && !isSearching && searchError == null) {
                        Text(
                            text = appStr(R.string.add_person_no_results),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("add_person_close_button"),
            ) {
                Text(appStr(R.string.action_done))
            }
        },
    )

    val peerToView = inspectedPeer
    if (peerToView != null) {
        ProfileViewDialog(
            payload = ProfileViewPayload(
                displayName = peerToView.nickname,
                userNumber = peerToView.userNumber,
                colorIndex = peerToView.avatarColorIndex,
                borderId = peerToView.avatarBorderId,
                avatarThumbnailBase64 = peerToView.avatarThumbnailBase64,
                bannerThumbnailBase64 = peerToView.bannerThumbnailBase64,
                isInternet = true,
                emailVerified = peerToView.emailVerified,
                safetyFingerprint = peerToView.publicKeyBase64.take(16).chunked(4).joinToString(" "),
            ),
            onDismiss = { inspectedPeer = null },
            onPrimaryAction = {
                inspectedPeer = null
                onSelectPeer(peerToView)
            },
            primaryActionLabel = appStr(R.string.add_person_chat_btn),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateInternetRoomDialog(
    suggestedPeers: List<DirectoryUser>,
    onDismiss: () -> Unit,
    onCreate: (title: String, ttlSeconds: Int, invited: List<DirectoryUser>) -> Unit,
) {
    var roomName by remember { mutableStateOf("") }
    var selectedTtl by remember { mutableIntStateOf(EphemeralPreset.OFF) }
    val selectedPeers = remember { mutableStateListOf<DirectoryUser>() }
    val presets = listOf(
        EphemeralPreset.OFF to appStr(R.string.ephemeral_short_saved),
        EphemeralPreset.TEN_SECONDS to appStr(R.string.ephemeral_short_10s),
        EphemeralPreset.THIRTY_SECONDS to appStr(R.string.ephemeral_short_30s),
        EphemeralPreset.FIVE_MINUTES to appStr(R.string.ephemeral_short_5m),
        EphemeralPreset.ON_DISCONNECT to appStr(R.string.ephemeral_short_exit),
    )
    val defaultRoomTitle = appStr(R.string.room_inet_default)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(appStr(R.string.room_create_inet_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = appStr(R.string.room_create_inet_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it.take(36) },
                    label = { Text(appStr(R.string.room_name_label)) },
                    placeholder = { Text(appStr(R.string.room_inet_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("internet_room_name_input"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.action_ephemeral_timer), style = MaterialTheme.typography.labelLarge)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    presets.forEach { (ttl, label) ->
                        FilterChip(
                            selected = selectedTtl == ttl,
                            onClick = { selectedTtl = ttl },
                            label = { Text(label) },
                        )
                    }
                }
                if (suggestedPeers.isNotEmpty()) {
                    Text(appStr(R.string.room_invite_suggested), style = MaterialTheme.typography.labelLarge)
                    suggestedPeers.take(4).forEach { peer ->
                        val checked = selectedPeers.any { it.uid == peer.uid }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedPeers.removeAll { it.uid == peer.uid }
                                    else selectedPeers.add(peer)
                                },
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (!checked) selectedPeers.add(peer)
                                    } else {
                                        selectedPeers.removeAll { it.uid == peer.uid }
                                    }
                                },
                            )
                            Text(peer.nickname, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        roomName.ifBlank { defaultRoomTitle },
                        selectedTtl,
                        selectedPeers.toList(),
                    )
                },
                modifier = Modifier.testTag("confirm_create_internet_room_button"),
            ) {
                Text(appStr(R.string.room_create_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appStr(R.string.action_cancel)) }
        },
    )
}

@Composable
fun JoinRoomByCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(appStr(R.string.room_join_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = appStr(R.string.room_join_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(12) },
                    label = { Text(appStr(R.string.room_code_label)) },
                    placeholder = { Text("A1B2C3") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_room_code_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.length >= 4,
                modifier = Modifier.testTag("confirm_join_room_button"),
            ) {
                Text(appStr(R.string.room_join_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appStr(R.string.action_cancel)) }
        },
    )
}

@Composable
fun LanguagePickerDialog(
    currentLanguageTag: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val activeTag = SupportedLanguages.findByTag(currentLanguageTag.ifBlank { "en" }).tag

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appStr(R.string.lang_dialog_title)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(items = SupportedLanguages.all, key = { it.tag }) { lang ->
                    ListItem(
                        headlineContent = {
                            Text(
                                text = lang.nativeName,
                                fontWeight = if (lang.tag == activeTag) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        supportingContent = {
                            Text("${lang.englishName} · ${lang.regionLabel}")
                        },
                        leadingContent = {
                            Text(text = lang.flagEmoji, fontSize = 22.sp)
                        },
                        trailingContent = {
                            RadioButton(
                                selected = lang.tag == activeTag,
                                onClick = { onSelect(lang.tag) },
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(lang.tag) }
                            .testTag("dialog_language_option_${lang.tag}"),
                    )
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(appStr(R.string.action_cancel))
            }
        },
    )
}
