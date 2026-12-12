package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.i18n.appStr
import kotlinx.coroutines.delay

@Composable
fun CallScreenDialog(
    peerName: String,
    colorIndex: Int,
    borderId: String,
    avatarThumbnailBase64: String?,
    isVideo: Boolean,
    onEndCall: () -> Unit,
) {
    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(true) }
    var cameraOn by remember { mutableStateOf(isVideo) }
    var secondsElapsed by remember { mutableIntStateOf(0) }
    var isConnected by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(2000)
        isConnected = true
        while (true) {
            delay(1000)
            secondsElapsed++
        }
    }

    val minutes = secondsElapsed / 60
    val seconds = secondsElapsed % 60
    val timerFormatted = String.format("%02d:%02d", minutes, seconds)

    Dialog(
        onDismissRequest = onEndCall,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F172A),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (cameraOn) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .padding(bottom = 24.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Filled.Videocam,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(64.dp),
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = appStr(R.string.call_status_connected),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF94A3B8),
                                    )
                                }
                            }
                        }
                    } else {
                        PeerAvatar(
                            displayName = peerName,
                            colorIndex = colorIndex,
                            size = 120.dp,
                            borderId = borderId,
                            thumbnailBase64 = avatarThumbnailBase64,
                        )
                        Spacer(Modifier.height(24.dp))
                    }

                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isConnected) timerFormatted else appStr(R.string.call_status_ringing),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isConnected) Color(0xFF38BDF8) else Color(0xFFFBBF24),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = appStr(R.string.call_status_connected),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF34D399),
                        )
                    }

                    Spacer(Modifier.height(48.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(if (isMuted) Color(0xFFEF4444) else Color(0xFF334155)),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = appStr(R.string.action_mute),
                                tint = Color.White,
                            )
                        }

                        IconButton(
                            onClick = { isSpeaker = !isSpeaker },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(if (isSpeaker) Color(0xFF3B82F6) else Color(0xFF334155)),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = appStr(R.string.action_speaker),
                                tint = Color.White,
                            )
                        }

                        if (isVideo) {
                            IconButton(
                                onClick = { cameraOn = !cameraOn },
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(if (cameraOn) Color(0xFF3B82F6) else Color(0xFF334155)),
                            ) {
                                Icon(
                                    imageVector = if (cameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                    contentDescription = appStr(R.string.action_camera),
                                    tint = Color.White,
                                )
                            }
                        }

                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444)),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = appStr(R.string.action_end_call),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
