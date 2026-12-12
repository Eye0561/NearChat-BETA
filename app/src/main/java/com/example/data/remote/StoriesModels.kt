package com.example.data.remote

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

@IgnoreExtraProperties
data class StoryItem(
    @DocumentId val storyId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorUserNumber: String = "",
    val authorColorIndex: Int = 0,
    val authorBorderId: String = "classic",
    val authorThumbnailBase64: String? = null,
    val textContent: String = "",
    val mediaBase64: String? = null,
    val mediaIvBase64: String? = null,
    val viewersList: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Date? = null,
    val expiresAtLong: Long = 0L,
)
