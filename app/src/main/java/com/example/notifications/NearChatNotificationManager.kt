package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.i18n.SupportedLanguages

class NearChatNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_MESSAGES = "nearchat_messages"
        const val CHANNEL_PAIRING = "nearchat_pairing"

        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val TAB_RADAR = "RADAR"
    }

    fun ensureChannels(languageTag: String = "en") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val res = SupportedLanguages.localizedContext(context, languageTag).resources
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            res.getString(R.string.notif_channel_messages_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = res.getString(R.string.notif_channel_messages_desc)
            enableVibration(true)
        }

        val pairingChannel = NotificationChannel(
            CHANNEL_PAIRING,
            res.getString(R.string.notif_channel_pairing_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = res.getString(R.string.notif_channel_pairing_desc)
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(messagesChannel, pairingChannel))
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewMessage(
        conversationId: String,
        conversationTitle: String,
        senderName: String,
        bodyPreview: String,
        isRoom: Boolean,
        languageTag: String,
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels(languageTag)

        val localized = SupportedLanguages.localizedContext(context, languageTag)
        val res = localized.resources
        val displayTitle = if (isRoom) conversationTitle else senderName.ifBlank { conversationTitle }
        val displayBody = if (isRoom && senderName.isNotBlank()) {
            "$senderName: $bodyPreview"
        } else {
            bodyPreview
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setSubText(res.getString(R.string.notif_encrypted_subtext))
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(conversationId.hashCode(), notification)
        }
    }

    fun notifyPairingRequest(
        endpointId: String,
        peerName: String,
        authDigits: String,
        languageTag: String,
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels(languageTag)

        val localized = SupportedLanguages.localizedContext(context, languageTag)
        val res = localized.resources
        val title = res.getString(R.string.notif_pairing_title)
        val body = res.getString(R.string.notif_pairing_body, peerName, authDigits)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_RADAR)
        }
        val requestCode = ("pair_$endpointId").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_PAIRING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        }
    }

    fun cancelConversationNotification(conversationId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(conversationId.hashCode())
        }
    }

    fun cancelPairingNotification(endpointId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(("pair_$endpointId").hashCode())
        }
    }
}
