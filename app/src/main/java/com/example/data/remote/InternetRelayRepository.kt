package com.example.data.remote

import android.util.Base64
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.local.ConversationType
import com.example.data.local.EphemeralPreset
import com.example.data.local.MessageType
import com.example.data.preferences.BorderIds
import com.example.data.preferences.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.crypto.SecretKey

class InternetRelayRepository(
    private val db: FirebaseFirestore,
    private val crypto: E2eeCryptoManager,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        const val MAX_RELAY_MEDIA_RAW_BYTES = 600_000
        private val USER_NUMBER_REGEX = Regex("^[0-9]{6}$")
    }

    suspend fun publishSignedInIdentity(profile: UserProfile): Result<Pair<String, String>> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val nickname = profile.nickname.trim().ifBlank { user.displayName ?: "NearChat User" }.take(40)
        val nicknameLower = nickname.lowercase()
        val emoji = ""
        val colorIdx = profile.avatarColorIndex.coerceIn(0, 7)
        val borderId = BorderIds.sanitize(profile.avatarBorderId)
        val pubKey = crypto.getOrCreateIdentityPublicKeyBase64()
        val email = user.email?.trim()?.lowercase().orEmpty().ifBlank { "$uid@nearchat.local" }
        val emailHash = crypto.sha256Hex(email)
        val isVerified = user.isEmailVerified
        val thumb = profile.avatarThumbnailBase64?.takeIf { it.isNotBlank() && it.length <= 25000 }
        val bannerThumb = profile.bannerThumbnailBase64?.takeIf { it.isNotBlank() && it.length <= 45000 }

        return try {
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val remoteSavedNumber = userSnap.getString("userNumber")?.takeIf { it.matches(USER_NUMBER_REGEX) }
            val initialCandidate = remoteSavedNumber
                ?: profile.userNumber.takeIf { it.matches(USER_NUMBER_REGEX) }
                ?: generateRandomSixDigitNumber()

            var claimedNumber = initialCandidate
            var numberSnap = db.collection("number_lookup").document(claimedNumber).get().await()
            var attempts = 0
            while (numberSnap.exists() && numberSnap.getString("uid") != uid && attempts < 8) {
                claimedNumber = generateRandomSixDigitNumber()
                numberSnap = db.collection("number_lookup").document(claimedNumber).get().await()
                attempts++
            }

            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "emailHash" to emailHash,
                        "userNumber" to claimedNumber,
                        "nickname" to nickname,
                        "publicKeyBase64" to pubKey,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "uid" to uid,
                        "emailHash" to emailHash,
                        "userNumber" to claimedNumber,
                        "nickname" to nickname,
                        "publicKeyBase64" to pubKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val dirRef = db.collection("directory").document(uid)
            val dirSnap = dirRef.get().await()
            val dirMap = buildMap<String, Any> {
                put("uid", uid)
                put("userNumber", claimedNumber)
                put("nickname", nickname)
                put("nicknameLower", nicknameLower)
                put("avatarEmoji", emoji)
                put("avatarColorIndex", colorIdx)
                put("avatarBorderId", borderId)
                put("emailVerified", isVerified)
                if (thumb != null) put("avatarThumbnailBase64", thumb)
                if (bannerThumb != null) put("bannerThumbnailBase64", bannerThumb)
                put("publicKeyBase64", pubKey)
                if (!dirSnap.exists()) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (dirSnap.exists()) {
                dirRef.update(dirMap.filterKeys { it != "uid" && it != "createdAt" }).await()
            } else {
                dirRef.set(dirMap).await()
            }

            val lookupRef = db.collection("email_lookup").document(emailHash)
            val lookupSnap = lookupRef.get().await()
            val lookupData = mapOf(
                "uid" to uid,
                "userNumber" to claimedNumber,
                "nickname" to nickname,
                "avatarEmoji" to emoji,
                "avatarColorIndex" to colorIdx,
                "avatarBorderId" to borderId,
                "emailVerified" to isVerified,
                "publicKeyBase64" to pubKey,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (lookupSnap.exists()) {
                lookupRef.update(lookupData.filterKeys { it != "uid" }).await()
            } else {
                lookupRef.set(lookupData).await()
            }

            val numberRef = db.collection("number_lookup").document(claimedNumber)
            val numberData = buildMap<String, Any> {
                put("uid", uid)
                put("userNumber", claimedNumber)
                put("nickname", nickname)
                put("avatarEmoji", emoji)
                put("avatarColorIndex", colorIdx)
                put("avatarBorderId", borderId)
                put("emailVerified", isVerified)
                if (thumb != null) put("avatarThumbnailBase64", thumb)
                if (bannerThumb != null) put("bannerThumbnailBase64", bannerThumb)
                put("publicKeyBase64", pubKey)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (numberSnap.exists() && numberSnap.getString("uid") == uid) {
                numberRef.update(numberData.filterKeys { it != "uid" && it != "userNumber" }).await()
            } else {
                numberRef.set(numberData).await()
            }

            Result.success(pubKey to claimedNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = OperationType.WRITE
            handleFirestoreError(e, op, "directory/$uid")
            Result.failure(e)
        }
    }

    suspend fun fetchDirectoryUser(uid: String): DirectoryUser? {
        return try {
            db.collection("directory").document(uid).get().await().toObject(DirectoryUser::class.java)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchUsersByEmailOrNickname(rawQuery: String): Result<List<DirectoryUser>> {
        val currentUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val query = rawQuery.trim()
        if (query.isBlank()) return Result.success(emptyList())

        return try {
            val results = linkedMapOf<String, DirectoryUser>()
            val cleanedNumber = query.removePrefix("#").replace("-", "").replace(" ", "")

            if (cleanedNumber.matches(USER_NUMBER_REGEX)) {
                val numberSnap = db.collection("number_lookup").document(cleanedNumber).get().await()
                val numDoc = numberSnap.toObject(NumberLookupDoc::class.java)
                if (numDoc != null && numDoc.uid.isNotBlank() && numDoc.uid != currentUid) {
                    val dirSnap = db.collection("directory").document(numDoc.uid).get().await()
                    val dirUser = dirSnap.toObject(DirectoryUser::class.java) ?: DirectoryUser(
                        id = numDoc.uid,
                        uid = numDoc.uid,
                        userNumber = numDoc.userNumber,
                        nickname = numDoc.nickname,
                        nicknameLower = numDoc.nickname.lowercase(),
                        avatarEmoji = numDoc.avatarEmoji,
                        avatarColorIndex = numDoc.avatarColorIndex,
                        avatarBorderId = BorderIds.sanitize(numDoc.avatarBorderId),
                        avatarThumbnailBase64 = numDoc.avatarThumbnailBase64,
                        bannerThumbnailBase64 = numDoc.bannerThumbnailBase64,
                        emailVerified = numDoc.emailVerified,
                        publicKeyBase64 = numDoc.publicKeyBase64,
                    )
                    results[dirUser.uid] = dirUser
                }
            }

            if (query.contains("@")) {
                val emailHash = crypto.sha256Hex(query)
                val lookupSnap = db.collection("email_lookup").document(emailHash).get().await()
                val lookup = lookupSnap.toObject(EmailLookupDoc::class.java)
                if (lookup != null && lookup.uid.isNotBlank() && lookup.uid != currentUid) {
                    val dirSnap = db.collection("directory").document(lookup.uid).get().await()
                    val dirUser = dirSnap.toObject(DirectoryUser::class.java) ?: DirectoryUser(
                        id = lookup.uid,
                        uid = lookup.uid,
                        userNumber = lookup.userNumber,
                        nickname = lookup.nickname,
                        nicknameLower = lookup.nickname.lowercase(),
                        avatarEmoji = lookup.avatarEmoji,
                        avatarColorIndex = lookup.avatarColorIndex,
                        avatarBorderId = BorderIds.sanitize(lookup.avatarBorderId),
                        emailVerified = lookup.emailVerified,
                        publicKeyBase64 = lookup.publicKeyBase64,
                    )
                    results[dirUser.uid] = dirUser
                }
            }

            val lower = query.lowercase()
            val dirSnaps = db.collection("directory")
                .whereGreaterThanOrEqualTo("nicknameLower", lower)
                .whereLessThanOrEqualTo("nicknameLower", "$lower\uf8ff")
                .limit(20)
                .get()
                .await()

            dirSnaps.documents.mapNotNull { it.toObject(DirectoryUser::class.java) }
                .filter { it.uid.isNotBlank() && it.uid != currentUid }
                .forEach { user -> results[user.uid] = user }

            Result.success(results.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "directory")
            Result.failure(e)
        }
    }

    private fun generateRandomSixDigitNumber(): String {
        return (100_000 + java.security.SecureRandom().nextInt(900_000)).toString()
    }

    fun observeConversations(uid: String): Flow<List<RelayConversationDoc>> {
        return db.collection("conversations")
            .whereArrayContains("memberUids", uid)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { it.toObject(RelayConversationDoc::class.java) }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, "conversations")
            }
    }

    fun observeMessages(uid: String, conversationId: String): Flow<List<RelayMessageDoc>> {
        val path = "conversations/$conversationId/messages"
        return db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { it.toObject(RelayMessageDoc::class.java) }
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, path)
            }
    }

    suspend fun openOrCreateDirectConversation(
        localProfile: UserProfile,
        peer: DirectoryUser,
    ): Result<RelayConversationDoc> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val myNick = localProfile.nickname.trim().ifBlank { auth.currentUser?.displayName ?: "NearChat User" }.take(40)
        val sortedPair = listOf(myUid, peer.uid).sorted()
        val convId = "inet_dm_${sortedPair[0]}_${sortedPair[1]}"
        val convRef = db.collection("conversations").document(convId)

        return try {
            val snap = convRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(RelayConversationDoc::class.java)!!
                val updatedPubKeys = existing.memberPublicKeys.toMutableMap().apply {
                    put(myUid, myPub)
                    if (peer.publicKeyBase64.isNotBlank()) put(peer.uid, peer.publicKeyBase64)
                }
                val updatedNicks = existing.memberNicknames.toMutableMap().apply {
                    put(myUid, myNick)
                    if (peer.nickname.isNotBlank()) put(peer.uid, peer.nickname)
                }
                val updatedEmojis = existing.memberEmojis.toMutableMap().apply {
                    put(myUid, localProfile.avatarEmoji.take(16))
                    put(peer.uid, peer.avatarEmoji.take(16))
                }
                val updatedColors = existing.memberColors.toMutableMap().apply {
                    put(myUid, localProfile.avatarColorIndex.coerceIn(0, 7))
                    put(peer.uid, peer.avatarColorIndex.coerceIn(0, 7))
                }
                val updatedBorders = existing.memberBorders.toMutableMap().apply {
                    put(myUid, BorderIds.sanitize(localProfile.avatarBorderId))
                    put(peer.uid, BorderIds.sanitize(peer.avatarBorderId))
                }
                convRef.update(
                    mapOf(
                        "memberPublicKeys" to updatedPubKeys,
                        "memberNicknames" to updatedNicks,
                        "memberEmojis" to updatedEmojis,
                        "memberColors" to updatedColors,
                        "memberBorders" to updatedBorders,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                val refreshed = convRef.get().await().toObject(RelayConversationDoc::class.java) ?: existing
                Result.success(refreshed)
            } else {
                val myBorder = BorderIds.sanitize(localProfile.avatarBorderId)
                val peerBorder = BorderIds.sanitize(peer.avatarBorderId)
                val docData = mapOf(
                    "type" to ConversationType.DIRECT,
                    "title" to peer.nickname.take(60).ifBlank { "Direct Chat" },
                    "creatorUid" to myUid,
                    "memberUids" to sortedPair,
                    "memberNicknames" to mapOf(myUid to myNick, peer.uid to peer.nickname.take(40)),
                    "memberEmojis" to mapOf(myUid to "", peer.uid to ""),
                    "memberColors" to mapOf(myUid to localProfile.avatarColorIndex.coerceIn(0, 7), peer.uid to peer.avatarColorIndex.coerceIn(0, 7)),
                    "memberBorders" to mapOf(myUid to myBorder, peer.uid to peerBorder),
                    "memberPublicKeys" to mapOf(myUid to myPub, peer.uid to peer.publicKeyBase64),
                    "wrappedRoomKeys" to emptyMap<String, String>(),
                    "ephemeralTtlSeconds" to EphemeralPreset.OFF,
                    "lastMessagePreview" to "End-to-end encrypted chat",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                convRef.set(docData).await()
                val created = convRef.get().await().toObject(RelayConversationDoc::class.java)
                    ?: RelayConversationDoc(
                        id = convId,
                        type = ConversationType.DIRECT,
                        title = peer.nickname,
                        creatorUid = myUid,
                        memberUids = sortedPair,
                        memberNicknames = mapOf(myUid to myNick, peer.uid to peer.nickname),
                        memberEmojis = mapOf(myUid to "", peer.uid to ""),
                        memberColors = mapOf(myUid to localProfile.avatarColorIndex, peer.uid to peer.avatarColorIndex),
                        memberBorders = mapOf(myUid to myBorder, peer.uid to peerBorder),
                        memberPublicKeys = mapOf(myUid to myPub, peer.uid to peer.publicKeyBase64),
                    )
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun createInternetGroupRoom(
        localProfile: UserProfile,
        title: String,
        ttlSeconds: Int,
        invitedPeers: List<DirectoryUser>,
    ): Result<Pair<RelayConversationDoc, String>> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val myNick = localProfile.nickname.trim().ifBlank { auth.currentUser?.displayName ?: "NearChat User" }.take(40)
        val cleanTitle = title.trim().ifBlank { "Encrypted Room" }.take(60)
        val validTtl = if (ttlSeconds in listOf(-1, 0, 10, 30, 300)) ttlSeconds else 0

        val roomCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6).uppercase()
        val convId = "inet_room_$roomCode"

        val roomKey = crypto.generateRoomKey()
        val roomKeyB64 = crypto.roomKeyToBase64(roomKey)

        val allPeers = invitedPeers.distinctBy { it.uid }.filter { it.uid != myUid }.take(24)
        val memberUids = listOf(myUid) + allPeers.map { it.uid }

        val memberNicknames = mutableMapOf(myUid to myNick)
        val memberEmojis = mutableMapOf(myUid to "")
        val memberColors = mutableMapOf(myUid to localProfile.avatarColorIndex.coerceIn(0, 7))
        val memberBorders = mutableMapOf(myUid to BorderIds.sanitize(localProfile.avatarBorderId))
        val memberPublicKeys = mutableMapOf(myUid to myPub)
        val wrappedKeys = mutableMapOf<String, String>()

        return try {
            wrappedKeys[myUid] = crypto.wrapRoomKeyForPeer(roomKey, myPub, myUid, myUid)
            allPeers.forEach { peer ->
                memberNicknames[peer.uid] = peer.nickname.take(40)
                memberEmojis[peer.uid] = ""
                memberColors[peer.uid] = peer.avatarColorIndex.coerceIn(0, 7)
                memberBorders[peer.uid] = BorderIds.sanitize(peer.avatarBorderId)
                if (peer.publicKeyBase64.isNotBlank()) {
                    memberPublicKeys[peer.uid] = peer.publicKeyBase64
                    wrappedKeys[peer.uid] = crypto.wrapRoomKeyForPeer(roomKey, peer.publicKeyBase64, myUid, peer.uid)
                }
            }

            val convData = mapOf(
                "type" to ConversationType.GROUP_ROOM,
                "title" to cleanTitle,
                "roomCode" to roomCode,
                "creatorUid" to myUid,
                "memberUids" to memberUids,
                "memberNicknames" to memberNicknames,
                "memberEmojis" to memberEmojis,
                "memberColors" to memberColors,
                "memberBorders" to memberBorders,
                "memberPublicKeys" to memberPublicKeys,
                "wrappedRoomKeys" to wrappedKeys,
                "ephemeralTtlSeconds" to validTtl,
                "lastMessagePreview" to "E2EE room created · Code $roomCode",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("conversations").document(convId).set(convData).await()
            db.collection("room_invites").document(roomCode).set(
                mapOf(
                    "roomCode" to roomCode,
                    "conversationId" to convId,
                    "title" to cleanTitle,
                    "creatorUid" to myUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val createdDoc = db.collection("conversations").document(convId).get().await()
                .toObject(RelayConversationDoc::class.java)
                ?: RelayConversationDoc(
                    id = convId,
                    type = ConversationType.GROUP_ROOM,
                    title = cleanTitle,
                    roomCode = roomCode,
                    creatorUid = myUid,
                    memberUids = memberUids,
                    memberNicknames = memberNicknames,
                    memberEmojis = memberEmojis,
                    memberColors = memberColors,
                    memberBorders = memberBorders,
                    memberPublicKeys = memberPublicKeys,
                    wrappedRoomKeys = wrappedKeys,
                    ephemeralTtlSeconds = validTtl,
                    lastMessagePreview = "E2EE room created · Code $roomCode",
                )
            Result.success(createdDoc to roomKeyB64)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun joinInternetGroupRoomByCode(
        localProfile: UserProfile,
        rawRoomCode: String,
    ): Result<RelayConversationDoc> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = rawRoomCode.trim().uppercase()
        if (code.length < 4 || code.length > 12 || !code.matches(Regex("^[A-Z0-9]+$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid 4–12 character room code."))
        }
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val myNick = localProfile.nickname.trim().ifBlank { auth.currentUser?.displayName ?: "NearChat User" }.take(40)

        return try {
            val inviteSnap = db.collection("room_invites").document(code).get().await()
            val invite = inviteSnap.toObject(RoomInviteDoc::class.java)
                ?: return Result.failure(IllegalStateException("No Internet room found for code $code."))

            val convRef = db.collection("conversations").document(invite.conversationId)
            val convSnap = convRef.get().await()
            if (!convSnap.exists()) {
                return Result.failure(IllegalStateException("This Internet room is no longer available."))
            }
            val conv = convSnap.toObject(RelayConversationDoc::class.java)
                ?: return Result.failure(IllegalStateException("Unable to read room details."))

            val newMembers = (conv.memberUids + myUid).distinct().take(25)
            val newNicknames = conv.memberNicknames + (myUid to myNick)
            val newEmojis = conv.memberEmojis + (myUid to "")
            val newColors = conv.memberColors + (myUid to localProfile.avatarColorIndex.coerceIn(0, 7))
            val newBorders = conv.memberBorders + (myUid to BorderIds.sanitize(localProfile.avatarBorderId))
            val newPubKeys = conv.memberPublicKeys + (myUid to myPub)

            convRef.update(
                mapOf(
                    "memberUids" to newMembers,
                    "memberNicknames" to newNicknames,
                    "memberEmojis" to newEmojis,
                    "memberColors" to newColors,
                    "memberBorders" to newBorders,
                    "memberPublicKeys" to newPubKeys,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val updated = convRef.get().await().toObject(RelayConversationDoc::class.java) ?: conv
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "room_invites/$code")
            Result.failure(e)
        }
    }

    suspend fun fulfillPendingRoomKeys(
        conv: RelayConversationDoc,
        localRoomKey: SecretKey,
    ): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val missingPeers = conv.memberUids.filter { memberUid ->
            !conv.wrappedRoomKeys.containsKey(memberUid) &&
                !conv.memberPublicKeys[memberUid].isNullOrBlank()
        }
        if (missingPeers.isEmpty()) return Result.success(Unit)

        return try {
            val updatedWrapped = conv.wrappedRoomKeys.toMutableMap()
            missingPeers.forEach { memberUid ->
                val peerPub = conv.memberPublicKeys[memberUid] ?: return@forEach
                updatedWrapped[memberUid] = crypto.wrapRoomKeyForPeer(
                    roomKey = localRoomKey,
                    peerPublicKeyBase64 = peerPub,
                    localId = myUid,
                    peerId = memberUid,
                )
            }
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "wrappedRoomKeys" to updatedWrapped,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
            Result.failure(e)
        }
    }

    suspend fun sendEncryptedMessage(
        conversationId: String,
        messageId: String,
        localProfile: UserProfile,
        memberUids: List<String>,
        aesKey: SecretKey,
        messageType: String,
        content: EncryptedMessageContent,
        ttlSeconds: Int,
        mediaBytes: ByteArray? = null,
    ): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (mediaBytes != null && mediaBytes.size > MAX_RELAY_MEDIA_RAW_BYTES) {
            return Result.failure(
                IllegalArgumentException("Attachments over Internet Relay must be under 600 KB. Use Nearby P2P for large files.")
            )
        }

        val myNick = localProfile.nickname.trim().ifBlank { auth.currentUser?.displayName ?: "NearChat User" }.take(40)
        val validTtl = if (ttlSeconds in listOf(-1, 0, 10, 30, 300)) ttlSeconds else 0
        val payloadJson = json.encodeToString(content)
        val encryptedBody = crypto.encryptText(aesKey, payloadJson, aad = "$conversationId|$messageId")
        val encryptedMedia = mediaBytes?.let { bytes ->
            crypto.encryptBytes(aesKey, bytes, aad = "$conversationId|$messageId|media")
        }

        val docMap = buildMap<String, Any> {
            put("memberUids", memberUids.distinct().take(25))
            put("senderUid", myUid)
            put("senderName", myNick)
            put("senderAvatarEmoji", "")
            put("senderAvatarColorIndex", localProfile.avatarColorIndex.coerceIn(0, 7))
            put("senderBorderId", BorderIds.sanitize(localProfile.avatarBorderId))
            put("type", messageType)
            put("ciphertextBase64", encryptedBody.ciphertextBase64)
            put("ivBase64", encryptedBody.ivBase64)
            if (encryptedMedia != null) {
                put("mediaCiphertextBase64", encryptedMedia.ciphertextBase64)
                put("mediaIvBase64", encryptedMedia.ivBase64)
            }
            put("readByUids", listOf(myUid))
            put("ttlSeconds", validTtl)
            put("createdAt", FieldValue.serverTimestamp())
        }

        val safePreview = when (messageType) {
            MessageType.IMAGE -> "Encrypted photo"
            MessageType.FILE -> "Encrypted document"
            MessageType.VOICE -> "Encrypted voice note"
            MessageType.STICKER -> "Encrypted sticker"
            MessageType.SYSTEM -> content.body.take(80)
            else -> "Encrypted message"
        }

        return try {
            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages").document(messageId).set(docMap).await()
            convRef.update(
                mapOf(
                    "lastMessagePreview" to safePreview,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$conversationId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun markMessagesAsRead(conversationId: String, messageIds: List<String>) {
        val myUid = auth.currentUser?.uid ?: return
        if (messageIds.isEmpty()) return
        val messagesCol = db.collection("conversations").document(conversationId).collection("messages")
        messageIds.forEach { msgId ->
            runCatching {
                messagesCol.document(msgId)
                    .update("readByUids", FieldValue.arrayUnion(myUid))
                    .await()
            }
        }
    }

    suspend fun sendEmailVerificationLink(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.sendEmailVerification().await()
            Unit
        }
    }

    suspend fun reloadAndCheckEmailVerified(): Result<Boolean> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.reload().await()
            auth.currentUser?.isEmailVerified == true
        }
    }

    suspend fun updateEphemeralSetting(
        conversationId: String,
        ttlSeconds: Int,
        localProfile: UserProfile,
        memberUids: List<String>,
        aesKey: SecretKey?,
    ): Result<Unit> {
        val validTtl = if (ttlSeconds in listOf(-1, 0, 10, 30, 300)) ttlSeconds else 0
        return try {
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "ephemeralTtlSeconds" to validTtl,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (aesKey != null) {
                val label = if (validTtl == EphemeralPreset.OFF) {
                    "Disappearing messages turned off."
                } else {
                    "Disappearing messages set to ${EphemeralPreset.label(validTtl)}."
                }
                sendEncryptedMessage(
                    conversationId = conversationId,
                    messageId = UUID.randomUUID().toString(),
                    localProfile = localProfile,
                    memberUids = memberUids,
                    aesKey = aesKey,
                    messageType = MessageType.SYSTEM,
                    content = EncryptedMessageContent(body = label),
                    ttlSeconds = validTtl,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun deleteRelayMessage(conversationId: String, messageId: String) {
        try {
            db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .delete()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId/messages/$messageId")
        }
    }

    fun decryptMessageContent(
        aesKey: SecretKey,
        conversationId: String,
        doc: RelayMessageDoc,
    ): EncryptedMessageContent? {
        val plaintext = crypto.decryptText(
            aesKey = aesKey,
            ciphertextBase64 = doc.ciphertextBase64,
            ivBase64 = doc.ivBase64,
            aad = "$conversationId|${doc.id}",
        ) ?: return null
        return runCatching { json.decodeFromString<EncryptedMessageContent>(plaintext) }.getOrNull()
    }

    fun decryptMessageMedia(
        aesKey: SecretKey,
        conversationId: String,
        doc: RelayMessageDoc,
    ): ByteArray? {
        val ct = doc.mediaCiphertextBase64 ?: return null
        val iv = doc.mediaIvBase64 ?: return null
        return crypto.decryptBytes(
            aesKey = aesKey,
            ciphertextBase64 = ct,
            ivBase64 = iv,
            aad = "$conversationId|${doc.id}|media",
        )
    }

    fun isSignedIn(): Boolean = auth.currentUser != null

    fun currentUserUid(): String? = auth.currentUser?.uid

    fun encodeBytesForSizeCheck(bytes: ByteArray): Int =
        Base64.encodeToString(bytes, Base64.NO_WRAP).length
}
