package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifications.NearChatNotificationManager
import com.example.ui.NearChatApp
import com.example.ui.state.NearChatViewModel

data class DeepLinkRequest(
    val id: Long,
    val conversationId: String? = null,
    val openTab: String? = null,
)

class MainActivity : ComponentActivity() {
    private val deepLinkState = mutableStateOf<DeepLinkRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)
        val app = application as NearChatApplication
        val factory = NearChatViewModel.Factory(app.chatRepository)
        setContent {
            val viewModel: NearChatViewModel = viewModel(factory = factory)
            NearChatApp(
                viewModel = viewModel,
                deepLinkRequest = deepLinkState.value,
                onConsumeDeepLink = { deepLinkState.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        val convId = intent.getStringExtra(NearChatNotificationManager.EXTRA_CONVERSATION_ID)
        val openTab = intent.getStringExtra(NearChatNotificationManager.EXTRA_OPEN_TAB)
        if (!convId.isNullOrBlank() || !openTab.isNullOrBlank()) {
            deepLinkState.value = DeepLinkRequest(
                id = System.nanoTime(),
                conversationId = convId,
                openTab = openTab,
            )
            intent.removeExtra(NearChatNotificationManager.EXTRA_CONVERSATION_ID)
            intent.removeExtra(NearChatNotificationManager.EXTRA_OPEN_TAB)
        }
    }
}
