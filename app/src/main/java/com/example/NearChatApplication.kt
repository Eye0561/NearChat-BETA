package com.example

import android.app.Application
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.local.NearChatDatabase
import com.example.data.p2p.NearbyMeshCoordinator
import com.example.data.preferences.UserProfileStore
import com.example.data.remote.InternetRelayRepository
import com.example.data.repository.ChatRepository
import com.example.notifications.NearChatNotificationManager
import com.google.firebase.firestore.FirebaseFirestore

class NearChatApplication : Application() {
    val database: NearChatDatabase by lazy { NearChatDatabase.getInstance(this) }
    val profileStore: UserProfileStore by lazy { UserProfileStore(this) }
    val meshCoordinator: NearbyMeshCoordinator by lazy { NearbyMeshCoordinator(this) }
    val e2eeCryptoManager: E2eeCryptoManager by lazy { E2eeCryptoManager(this) }
    val notificationManager: NearChatNotificationManager by lazy { NearChatNotificationManager(this) }
    val firestoreDb: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
    }
    val internetRelayRepository: InternetRelayRepository by lazy {
        InternetRelayRepository(
            db = firestoreDb,
            crypto = e2eeCryptoManager,
        )
    }
    val chatRepository: ChatRepository by lazy {
        ChatRepository(
            context = this,
            dao = database.nearChatDao(),
            profileStore = profileStore,
            mesh = meshCoordinator,
            crypto = e2eeCryptoManager,
            notificationManager = notificationManager,
            relayLazy = lazy { internetRelayRepository },
        )
    }
}
