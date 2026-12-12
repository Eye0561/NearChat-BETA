package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationType
import com.example.data.local.EphemeralPreset
import com.example.data.local.TransportMode
import com.example.data.preferences.UserProfile
import com.example.data.remote.StoryItem
import androidx.compose.ui.graphics.Color
import com.example.ui.components.PeerAvatar
import com.example.ui.i18n.appStr
import com.example.ui.state.ConversationFilter
import com.example.ui.state.NearChatUiState
import com.example.ui.theme.LocalNearChatColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatsListScreen(
    uiState: NearChatUiState,
    selectedConversationId: String?,
    onSelectConversation: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (ConversationFilter) -> Unit,
    onOpenRadar: () -> Unit,
    onOpenQuickActions: () -> Unit,
    onOpenAddPerson: () -> Unit,
    onAddStory: () -> Unit,
    onSelectStory: (StoryItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalNearChatColors.current
    val normalizedQuery = remember(uiState.searchQuery) {
        uiState.searchQuery.trim().removePrefix("#")
    }
    val filteredConversations = remember(
        uiState.conversations,
        uiState.searchQuery,
        normalizedQuery,
        uiState.conversationFilter,
    ) {
        uiState.conversations.filter { conv ->
            val matchesFilter = when (uiState.conversationFilter) {
                ConversationFilter.ALL -> true
                ConversationFilter.PEOPLE -> conv.type == ConversationType.DIRECT
                ConversationFilter.ROOMS -> conv.type == ConversationType.GROUP_ROOM
                ConversationFilter.NEARBY -> conv.transportMode == TransportMode.NEARBY
                ConversationFilter.INTERNET -> conv.transportMode == TransportMode.INTERNET
            }
            val matchesQuery = uiState.searchQuery.isBlank() ||
                conv.title.contains(uiState.searchQuery, ignoreCase = true) ||
                conv.lastMessagePreview.contains(uiState.searchQuery, ignoreCase = true) ||
                (conv.peerUserNumber?.contains(normalizedQuery, ignoreCase = true) == true) ||
                (conv.roomCode?.contains(normalizedQuery, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenQuickActions,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_quick_actions"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = appStr(R.string.fab_quick_actions_cd),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appStr(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = appStr(R.string.chats_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.profile.userNumber.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .clickable { onOpenAddPerson() }
                                .testTag("header_user_number_chip"),
                        ) {
                            Text(
                                text = "#${uiState.profile.userNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }

                    val connectedCount = uiState.connectedSessions.size
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (connectedCount > 0) {
                            extendedColors.connectedSignal.copy(alpha = 0.14f)
                        } else if (uiState.isRadarActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable { onOpenRadar() }
                            .testTag("header_radar_pill"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            connectedCount > 0 -> extendedColors.connectedSignal
                                            uiState.isRadarActive -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        }
                                    )
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = when {
                                    connectedCount > 0 -> appStr(R.string.chats_connected_count, connectedCount)
                                    uiState.isRadarActive -> appStr(R.string.chats_radar_active)
                                    else -> appStr(R.string.chats_offline_radar)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            WhatsAppStoriesRow(
                profile = uiState.profile,
                stories = uiState.stories,
                onAddStory = onAddStory,
                onSelectStory = onSelectStory,
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(appStr(R.string.chats_search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = appStr(R.string.chat_clear_search_cd),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chats_search_input"),
            )

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                FilterChip(
                    selected = uiState.conversationFilter == ConversationFilter.ALL,
                    onClick = { onFilterChange(ConversationFilter.ALL) },
                    label = { Text(appStr(R.string.filter_all)) },
                    modifier = Modifier.testTag("filter_all"),
                )
                FilterChip(
                    selected = uiState.conversationFilter == ConversationFilter.PEOPLE,
                    onClick = { onFilterChange(ConversationFilter.PEOPLE) },
                    label = { Text(appStr(R.string.filter_people)) },
                    modifier = Modifier.testTag("filter_people"),
                )
                FilterChip(
                    selected = uiState.conversationFilter == ConversationFilter.ROOMS,
                    onClick = { onFilterChange(ConversationFilter.ROOMS) },
                    label = { Text(appStr(R.string.filter_rooms)) },
                    modifier = Modifier.testTag("filter_rooms"),
                )
                FilterChip(
                    selected = uiState.conversationFilter == ConversationFilter.NEARBY,
                    onClick = { onFilterChange(ConversationFilter.NEARBY) },
                    label = { Text(appStr(R.string.filter_nearby)) },
                    modifier = Modifier.testTag("filter_nearby"),
                )
                FilterChip(
                    selected = uiState.conversationFilter == ConversationFilter.INTERNET,
                    onClick = { onFilterChange(ConversationFilter.INTERNET) },
                    label = { Text(appStr(R.string.filter_internet)) },
                    modifier = Modifier.testTag("filter_internet"),
                )
            }

            Spacer(Modifier.height(8.dp))

            if (filteredConversations.isEmpty()) {
                EmptyChatsState(
                    hasFilter = uiState.searchQuery.isNotBlank() || uiState.conversationFilter != ConversationFilter.ALL,
                    onOpenAddPerson = onOpenAddPerson,
                    onOpenRadar = onOpenRadar,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                ) {
                    items(
                        items = filteredConversations,
                        key = { it.conversationId },
                    ) { conversation ->
                        val isOnline = if (conversation.transportMode == TransportMode.INTERNET) {
                            uiState.currentUser != null
                        } else if (conversation.type == ConversationType.DIRECT) {
                            conversation.peerUuid in uiState.onlinePeerUuids
                        } else {
                            uiState.connectedSessions.isNotEmpty()
                        }
                        ConversationListCard(
                            conversation = conversation,
                            isOnline = isOnline,
                            isSelected = conversation.conversationId == selectedConversationId,
                            onClick = { onSelectConversation(conversation.conversationId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationListCard(
    conversation: ConversationEntity,
    isOnline: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val extendedColors = LocalNearChatColors.current
    val isRoom = conversation.type == ConversationType.GROUP_ROOM
    val formattedTime = remember(conversation.lastMessageAt) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(conversation.lastMessageAt))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 0.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("conversation_card_${conversation.conversationId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeerAvatar(
                displayName = conversation.title,
                colorIndex = conversation.avatarColorIndex,
                size = 52.dp,
                borderId = conversation.avatarBorderId,
                thumbnailBase64 = conversation.avatarThumbnailBase64,
                isOnline = isOnline,
                isGroup = isRoom,
            )

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = conversation.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!isRoom && !conversation.peerUserNumber.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "#${conversation.peerUserNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                    val isInternet = conversation.transportMode == TransportMode.INTERNET
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isInternet) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = if (isInternet) Icons.Filled.Cloud else Icons.Filled.WifiTethering,
                                contentDescription = if (isInternet) appStr(R.string.internet_title) else appStr(R.string.nav_radar),
                                tint = if (isInternet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (isInternet) appStr(R.string.chats_badge_net) else appStr(R.string.chats_badge_p2p),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isInternet) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!conversation.peerPublicKeyBase64.isNullOrBlank() || !conversation.roomKeyBase64.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = appStr(R.string.e2ee_badge_label),
                            tint = extendedColors.connectedSignal,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (isRoom && !conversation.roomCode.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = conversation.roomCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    AnimatedVisibility(visible = conversation.ephemeralTtlSeconds != EphemeralPreset.OFF) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = extendedColors.ephemeralContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = appStr(R.string.action_ephemeral_timer),
                                    tint = extendedColors.ephemeralAccent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = localizedEphemeralShortLabel(conversation.ephemeralTtlSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.ephemeralAccent,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = conversation.lastMessagePreview.ifBlank { appStr(R.string.chats_tap_to_start) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (conversation.unreadCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = conversation.unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun localizedEphemeralShortLabel(ttlSeconds: Int): String = when (ttlSeconds) {
    EphemeralPreset.OFF -> appStr(R.string.ephemeral_short_saved)
    EphemeralPreset.TEN_SECONDS -> appStr(R.string.ephemeral_short_10s)
    EphemeralPreset.THIRTY_SECONDS -> appStr(R.string.ephemeral_short_30s)
    EphemeralPreset.FIVE_MINUTES -> appStr(R.string.ephemeral_short_5m)
    EphemeralPreset.ON_DISCONNECT -> appStr(R.string.ephemeral_short_exit)
    else -> "${ttlSeconds}s"
}

@Composable
private fun EmptyChatsState(
    hasFilter: Boolean,
    onOpenAddPerson: () -> Unit,
    onOpenRadar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_nearby_empty_1797062737271,
                contentDescription = appStr(R.string.chats_empty_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (hasFilter) appStr(R.string.chats_empty_filtered_title) else appStr(R.string.chats_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hasFilter) {
                appStr(R.string.chats_empty_filtered_subtitle)
            } else {
                appStr(R.string.chats_empty_subtitle)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!hasFilter) {
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onOpenAddPerson,
                    modifier = Modifier.testTag("empty_add_person_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.chats_empty_add_person))
                }
                OutlinedButton(
                    onClick = onOpenRadar,
                    modifier = Modifier.testTag("empty_open_radar_button"),
                ) {
                    Text(appStr(R.string.chats_empty_find_nearby))
                }
            }
        }
    }
}

@Composable
fun WhatsAppStoriesRow(
    profile: UserProfile,
    stories: List<StoryItem>,
    onAddStory: () -> Unit,
    onSelectStory: (StoryItem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(onClick = onAddStory),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                PeerAvatar(
                    displayName = profile.nickname.ifBlank { "You" },
                    colorIndex = profile.avatarColorIndex,
                    size = 64.dp,
                    borderId = profile.avatarBorderId,
                    photoPath = profile.avatarPhotoPath,
                    thumbnailBase64 = profile.avatarThumbnailBase64,
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = appStr(R.string.stories_my_story),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }

        stories.forEach { story ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelectStory(story) },
            ) {
                PeerAvatar(
                    displayName = story.authorName,
                    colorIndex = story.authorColorIndex,
                    size = 64.dp,
                    borderId = story.authorBorderId,
                    thumbnailBase64 = story.authorThumbnailBase64,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = story.authorName,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(64.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
