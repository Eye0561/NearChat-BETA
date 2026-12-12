package com.example.ui.state

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.p2p.ConnectedPeerSession
import com.example.data.p2p.DiscoveredPeer
import com.example.data.p2p.DiscoveredRoom
import com.example.data.p2p.NearbyMeshCoordinator
import com.example.data.p2p.PendingConnection
import com.example.data.p2p.RadioStatus
import com.example.data.preferences.CustomStickerItem
import com.example.data.preferences.UserProfile
import com.example.data.remote.DirectoryUser
import com.example.data.remote.StoryItem
import com.example.data.repository.ChatRepository
import com.example.media.VoiceAudioController
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecordingState
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ConversationFilter {
    ALL,
    PEOPLE,
    ROOMS,
    NEARBY,
    INTERNET,
}

data class NearChatUiState(
    val profile: UserProfile = UserProfile(),
    val conversations: List<ConversationEntity> = emptyList(),
    val onlinePeerUuids: Set<String> = emptySet(),
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val pendingConnections: List<PendingConnection> = emptyList(),
    val connectedSessions: Map<String, ConnectedPeerSession> = emptyMap(),
    val discoveredRooms: List<DiscoveredRoom> = emptyList(),
    val isRadarActive: Boolean = false,
    val hasNearbyPermissions: Boolean = false,
    val radioStatus: RadioStatus = RadioStatus(),
    val statusMessage: String? = null,
    val relayStatusMessage: String? = null,
    val searchQuery: String = "",
    val conversationFilter: ConversationFilter = ConversationFilter.ALL,
    val currentUser: FirebaseUser? = null,
    val isEmailVerified: Boolean = false,
    val isCheckingVerification: Boolean = false,
    val internetSearchQuery: String = "",
    val internetSearchResults: List<DirectoryUser> = emptyList(),
    val isSearchingInternetUsers: Boolean = false,
    val internetSearchError: String? = null,
    val localKeyFingerprint: String = "",
    val customStickers: List<CustomStickerItem> = emptyList(),
    val stories: List<StoryItem> = emptyList(),
    val selectedStory: StoryItem? = null,
    val showCreateStoryDialog: Boolean = false,
)

class NearChatViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    private val mesh: NearbyMeshCoordinator = repository.mesh
    private val audio: VoiceAudioController = repository.audioController

    private val searchQuery = MutableStateFlow("")
    private val conversationFilter = MutableStateFlow(ConversationFilter.ALL)
    private val hasNearbyPermissions = MutableStateFlow(false)
    private val radioStatus = MutableStateFlow(RadioStatus())

    private val internetSearchQuery = MutableStateFlow("")
    private val internetSearchResults = MutableStateFlow<List<DirectoryUser>>(emptyList())
    private val isSearchingInternetUsers = MutableStateFlow(false)
    private val internetSearchError = MutableStateFlow<String?>(null)
    private val localKeyFingerprint = MutableStateFlow("")
    private val customStickers = MutableStateFlow<List<CustomStickerItem>>(emptyList())
    private val isEmailVerifiedOverride = MutableStateFlow<Boolean?>(null)
    private val isCheckingVerification = MutableStateFlow(false)

    val voiceRecordingState: StateFlow<VoiceRecordingState> = audio.recordingState
    val voicePlaybackState: StateFlow<VoicePlaybackState> = audio.playbackState
    val questUnlockedEvent: SharedFlow<String> = repository.questUnlockedEvent

    init {
        viewModelScope.launch {
            localKeyFingerprint.value = repository.getLocalPublicKeyFingerprint()
            customStickers.value = repository.profileStore.loadCustomStickers()
        }
        refreshPermissionsAndRadios()
    }

    override fun onCleared() {
        super.onCleared()
        audio.cancelRecording()
        audio.stopPlayback()
    }

    private val meshSnapshotFlow = combine(
        mesh.isAdvertising,
        mesh.isDiscovering,
        mesh.discoveredPeers,
        mesh.pendingConnections,
        mesh.connectedSessions,
    ) { adv, disc, peers, pending, sessions ->
        MeshSnapshot(adv || disc, peers, pending, sessions)
    }

    private val internetSnapshotFlow = combine(
        repository.currentUser,
        internetSearchQuery,
        internetSearchResults,
        isSearchingInternetUsers,
        internetSearchError,
    ) { user, query, results, searching, error ->
        InternetSnapshot(user, query, results, searching, error)
    }

    private val controlsSnapshotFlow = combine(
        searchQuery,
        conversationFilter,
        hasNearbyPermissions,
        radioStatus,
        mesh.statusMessage,
    ) { query, filter, perms, radio, status ->
        UiControlsSnapshot(query, filter, perms, radio, status)
    }

    private val extrasSnapshotFlow = combine(
        localKeyFingerprint,
        repository.relayStatusMessage,
        customStickers,
        isEmailVerifiedOverride,
        isCheckingVerification,
    ) { fp, relayMsg, stickers, verifiedOverride, checkingVerif ->
        ExtrasSnapshot(fp, relayMsg, stickers, verifiedOverride, checkingVerif)
    }

    private val storiesSnapshotFlow = combine(
        stories,
        selectedStory,
        showCreateStoryDialog,
    ) { stList, selSt, showCreate ->
        StoriesSnapshot(stList, selSt, showCreate)
    }

    val uiState: StateFlow<NearChatUiState> = combine(
        repository.userProfile,
        repository.conversations,
        repository.onlinePeerUuids,
        meshSnapshotFlow,
        repository.discoveredRooms,
    ) { profile, conversations, onlineUuids, meshSnap, rooms ->
        NearChatUiState(
            profile = profile,
            conversations = conversations,
            onlinePeerUuids = onlineUuids,
            discoveredPeers = meshSnap.discoveredPeers,
            pendingConnections = meshSnap.pendingConnections,
            connectedSessions = meshSnap.connectedSessions,
            discoveredRooms = rooms,
            isRadarActive = meshSnap.isRadarActive,
        )
    }.combine(controlsSnapshotFlow) { base, controls ->
        base.copy(
            searchQuery = controls.searchQuery,
            conversationFilter = controls.filter,
            hasNearbyPermissions = controls.hasPermissions,
            radioStatus = controls.radioStatus,
            statusMessage = controls.statusMessage,
        )
    }.combine(internetSnapshotFlow) { base, inet ->
        base.copy(
            currentUser = inet.user,
            internetSearchQuery = inet.query,
            internetSearchResults = inet.results,
            isSearchingInternetUsers = inet.isSearching,
            internetSearchError = inet.error,
        )
    }.combine(extrasSnapshotFlow) { base, extras ->
        base.copy(
            localKeyFingerprint = extras.fingerprint,
            relayStatusMessage = extras.relayMessage,
            customStickers = extras.customStickers,
            isEmailVerified = extras.verifiedOverride ?: (base.currentUser?.isEmailVerified == true),
            isCheckingVerification = extras.checkingVerif,
        )
    }.combine(storiesSnapshotFlow) { base, stSnap ->
        base.copy(
            stories = stSnap.stories,
            selectedStory = stSnap.selectedStory,
            showCreateStoryDialog = stSnap.showCreate,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NearChatUiState(),
    )

    val clockTicker: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), System.currentTimeMillis())

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        repository.observeConversation(conversationId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        repository.observeMessages(conversationId)

    suspend fun computeSafetyFingerprint(conversationId: String): String? =
        repository.getSafetyFingerprint(conversationId)

    fun refreshPermissionsAndRadios() {
        viewModelScope.launch {
            val (perms, radio) = withContext(Dispatchers.IO) {
                mesh.hasRequiredPermissions() to mesh.checkRadioStatus()
            }
            hasNearbyPermissions.value = perms
            radioStatus.value = radio
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterChange(filter: ConversationFilter) {
        conversationFilter.value = filter
    }

    fun onInternetSearchQueryChange(query: String) {
        internetSearchQuery.value = query
        if (query.isBlank()) {
            internetSearchResults.value = emptyList()
            internetSearchError.value = null
        }
    }

    fun searchInternetUsers(overrideQuery: String? = null) {
        val query = (overrideQuery ?: internetSearchQuery.value).trim()
        if (query.isBlank()) {
            internetSearchResults.value = emptyList()
            internetSearchError.value = null
            return
        }
        viewModelScope.launch {
            isSearchingInternetUsers.value = true
            internetSearchError.value = null
            repository.searchInternetUsers(query)
                .onSuccess { results ->
                    internetSearchResults.value = results
                }
                .onFailure { err ->
                    internetSearchError.value = err.localizedMessage ?: "Search failed"
                }
            isSearchingInternetUsers.value = false
        }
    }

    fun clearInternetSearchState() {
        internetSearchQuery.value = ""
        internetSearchResults.value = emptyList()
        internetSearchError.value = null
        isSearchingInternetUsers.value = false
    }

    fun openInternetDirectChat(
        peer: DirectoryUser,
        onReady: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.openOrCreateInternetDirectChat(peer)
                .onSuccess { convId -> onReady(convId) }
                .onFailure { err -> onError(err.localizedMessage ?: "Unable to start encrypted chat") }
        }
    }

    fun createInternetGroupRoom(
        title: String,
        ttlSeconds: Int,
        invitedPeers: List<DirectoryUser>,
        onCreated: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.createInternetGroupRoom(title, ttlSeconds, invitedPeers)
                .onSuccess { convId -> onCreated(convId) }
                .onFailure { err -> onError(err.localizedMessage ?: "Unable to create Internet room") }
        }
    }

    fun joinInternetGroupRoomByCode(
        roomCode: String,
        onJoined: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.joinInternetGroupRoomByCode(roomCode)
                .onSuccess { convId -> onJoined(convId) }
                .onFailure { err -> onError(err.localizedMessage ?: "Unable to join room") }
        }
    }

    fun saveProfile(
        nickname: String,
        avatarBorderId: String,
        colorIndex: Int,
        completeOnboarding: Boolean = true,
    ) {
        viewModelScope.launch {
            repository.profileStore.saveProfile(nickname, avatarBorderId, colorIndex, completeOnboarding)
            repository.broadcastUpdatedProfile()
        }
    }

    fun updateBio(bio: String) {
        viewModelScope.launch {
            repository.profileStore.updateBio(bio)
            repository.broadcastUpdatedProfile()
        }
    }

    fun updateSocialLink(link: String) {
        viewModelScope.launch {
            repository.profileStore.updateSocialLink(link)
            repository.broadcastUpdatedProfile()
        }
    }

    fun updateGender(gender: String) {
        viewModelScope.launch {
            repository.profileStore.updateGender(gender)
            repository.broadcastUpdatedProfile()
        }
    }

    fun selectAvatarBorder(borderId: String) {
        viewModelScope.launch {
            if (repository.profileStore.selectAvatarBorder(borderId)) {
                repository.broadcastUpdatedProfile()
            }
        }
    }

    fun saveCroppedAvatarBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            repository.profileStore.setCroppedAvatarBitmap(bitmap)
            repository.broadcastUpdatedProfile()
        }
    }

    fun setAvatarPhoto(uri: Uri) {
        viewModelScope.launch {
            repository.profileStore.setAvatarPhoto(uri)
            repository.broadcastUpdatedProfile()
        }
    }

    fun clearAvatarPhoto() {
        viewModelScope.launch {
            repository.profileStore.clearAvatarPhoto()
            repository.broadcastUpdatedProfile()
        }
    }

    fun saveCroppedBannerBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            repository.profileStore.setCroppedBannerBitmap(bitmap)
            repository.broadcastUpdatedProfile()
        }
    }

    fun clearBannerPhoto() {
        viewModelScope.launch {
            repository.profileStore.clearBannerPhoto()
            repository.broadcastUpdatedProfile()
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.profileStore.setDynamicColor(enabled)
        }
    }

    fun setAppLanguageTag(languageTag: String) {
        viewModelScope.launch {
            repository.profileStore.setAppLanguageTag(languageTag)
            repository.notificationManager.ensureChannels(languageTag)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.profileStore.setNotificationsEnabled(enabled)
            if (enabled) {
                val lang = uiState.value.profile.appLanguageTag.ifBlank { "en" }
                repository.notificationManager.ensureChannels(lang)
            }
        }
    }

    fun sendVerificationEmail(onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            isCheckingVerification.value = true
            repository.sendEmailVerificationLink()
                .onSuccess { onResult(true, null) }
                .onFailure { onResult(false, it.localizedMessage) }
            isCheckingVerification.value = false
        }
    }

    fun refreshEmailVerificationStatus(onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            isCheckingVerification.value = true
            val verified = repository.refreshEmailVerificationStatus().getOrDefault(false)
            isEmailVerifiedOverride.value = verified
            isCheckingVerification.value = false
            onResult(verified)
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        repository.setAppForeground(inForeground)
    }

    fun setActiveConversation(conversationId: String?) {
        repository.setActiveConversation(conversationId)
    }

    fun toggleRadar() {
        viewModelScope.launch {
            val (perms, radio) = withContext(Dispatchers.IO) {
                mesh.hasRequiredPermissions() to mesh.checkRadioStatus()
            }
            hasNearbyPermissions.value = perms
            radioStatus.value = radio
            if (!perms) return@launch
            if (uiState.value.isRadarActive) {
                repository.stopDiscoveryAndAdvertising()
            } else {
                repository.startDiscoveryAndAdvertising()
            }
        }
    }

    fun startRadarIfPermitted() {
        viewModelScope.launch {
            val (perms, radio) = withContext(Dispatchers.IO) {
                mesh.hasRequiredPermissions() to mesh.checkRadioStatus()
            }
            hasNearbyPermissions.value = perms
            radioStatus.value = radio
            if (perms && !uiState.value.isRadarActive) {
                repository.startDiscoveryAndAdvertising()
            }
        }
    }

    fun connectToPeer(endpointId: String) {
        viewModelScope.launch {
            repository.connectToPeer(endpointId)
        }
    }

    fun acceptPendingConnection(endpointId: String) {
        repository.notificationManager.cancelPairingNotification(endpointId)
        mesh.acceptConnection(endpointId)
    }

    fun rejectPendingConnection(endpointId: String) {
        repository.notificationManager.cancelPairingNotification(endpointId)
        mesh.rejectConnection(endpointId)
    }

    fun disconnectEndpoint(endpointId: String) {
        mesh.disconnectEndpoint(endpointId)
    }

    fun openDirectChat(session: ConnectedPeerSession, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val convId = repository.openOrCreateDirectChat(session)
            if (convId != null) {
                onReady(convId)
            }
        }
    }

    fun createGroupRoom(title: String, ttlSeconds: Int, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val convId = repository.createGroupRoom(title, ttlSeconds)
            onCreated(convId)
        }
    }

    fun joinGroupRoom(room: DiscoveredRoom, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            val convId = repository.joinGroupRoom(room)
            onJoined(convId)
        }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
        }
    }

    fun onConversationClosed(conversationId: String) {
        audio.cancelRecording()
        audio.stopPlayback()
        viewModelScope.launch {
            repository.onConversationClosed(conversationId)
        }
    }

    fun sendTextMessage(conversationId: String, text: String) {
        viewModelScope.launch {
            repository.sendTextMessage(conversationId, text)
        }
    }

    fun sendMediaAttachment(conversationId: String, uri: Uri, isImage: Boolean) {
        viewModelScope.launch {
            repository.sendMediaAttachment(conversationId, uri, isImage)
        }
    }

    fun startVoiceRecording(conversationId: String): Boolean {
        return audio.startRecording { completed ->
            viewModelScope.launch {
                repository.sendVoiceNote(conversationId, completed.file, completed.durationMs)
            }
        }
    }

    fun stopAndSendVoiceRecording(conversationId: String) {
        val result = audio.stopAndSave() ?: return
        viewModelScope.launch {
            repository.sendVoiceNote(conversationId, result.file, result.durationMs)
        }
    }

    fun cancelVoiceRecording() {
        audio.cancelRecording()
    }

    fun toggleVoicePlayback(messageId: String, filePath: String) {
        audio.togglePlay(messageId, filePath)
    }

    fun seekVoicePlayback(messageId: String, fraction: Float) {
        audio.seekTo(messageId, fraction)
    }

    fun sendBuiltInSticker(conversationId: String, stickerId: String) {
        viewModelScope.launch {
            repository.sendBuiltInSticker(conversationId, stickerId)
        }
    }

    fun sendCustomSticker(conversationId: String, sticker: CustomStickerItem) {
        viewModelScope.launch {
            repository.sendCustomSticker(conversationId, sticker)
        }
    }

    fun createAndSendCustomSticker(
        conversationId: String,
        croppedBitmap: Bitmap,
        label: String,
        isCircle: Boolean,
    ) {
        viewModelScope.launch {
            val saved = repository.profileStore.saveCustomSticker(croppedBitmap, label, isCircle)
            customStickers.value = repository.profileStore.loadCustomStickers()
            repository.recordStickerCreatedQuest()
            repository.sendCustomSticker(conversationId, saved)
        }
    }

    fun deleteCustomSticker(sticker: CustomStickerItem) {
        viewModelScope.launch {
            repository.profileStore.deleteCustomSticker(sticker.filePath)
            customStickers.value = repository.profileStore.loadCustomStickers()
        }
    }

    fun shareStory(text: String) {
        viewModelScope.launch {
            val prof = uiState.value.profile
            val newStory = StoryItem(
                storyId = "st_${System.currentTimeMillis()}",
                authorUid = uiState.value.currentUser?.uid ?: "local_user",
                authorName = prof.nickname.ifBlank { "You" },
                authorUserNumber = prof.userNumber,
                authorColorIndex = prof.avatarColorIndex,
                authorBorderId = prof.avatarBorderId,
                authorThumbnailBase64 = prof.avatarThumbnailBase64,
                textContent = text,
                expiresAtLong = System.currentTimeMillis() + 86400000L,
            )
            stories.value = listOf(newStory) + stories.value
            showCreateStoryDialog.value = false
            repository.recordStoriesSharedQuest()
        }
    }

    fun selectStory(story: StoryItem?) {
        selectedStory.value = story
    }

    fun setShowCreateStoryDialog(show: Boolean) {
        showCreateStoryDialog.value = show
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
        }
    }

    fun dismissStatusMessage() {
        mesh.clearStatusMessage()
        repository.clearRelayStatusMessage()
    }

    fun dismissRelayStatusMessage() {
        repository.clearRelayStatusMessage()
    }

    private data class MeshSnapshot(
        val isRadarActive: Boolean,
        val discoveredPeers: List<DiscoveredPeer>,
        val pendingConnections: List<PendingConnection>,
        val connectedSessions: Map<String, ConnectedPeerSession>,
    )

    private data class InternetSnapshot(
        val user: FirebaseUser?,
        val query: String,
        val results: List<DirectoryUser>,
        val isSearching: Boolean,
        val error: String?,
    )

    private data class UiControlsSnapshot(
        val searchQuery: String,
        val filter: ConversationFilter,
        val hasPermissions: Boolean,
        val radioStatus: RadioStatus,
        val statusMessage: String?,
    )

    private data class ExtrasSnapshot(
        val fingerprint: String,
        val relayMessage: String?,
        val customStickers: List<CustomStickerItem>,
        val verifiedOverride: Boolean?,
        val checkingVerif: Boolean,
    )

    private data class StoriesSnapshot(
        val stories: List<StoryItem>,
        val selectedStory: StoryItem?,
        val showCreate: Boolean,
    )

    class Factory(private val repository: ChatRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NearChatViewModel(repository) as T
        }
    }
}
