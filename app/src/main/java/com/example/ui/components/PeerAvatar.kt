package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.EphemeralPreset
import com.example.data.p2p.PendingConnection
import com.example.data.preferences.AvatarBordersCatalog
import com.example.data.preferences.BorderIds
import com.example.ui.i18n.appStr
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.LocalNearChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun monogramInitials(name: String): String {
    val parts = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "NC"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Composable
fun PeerAvatar(
    displayName: String,
    colorIndex: Int,
    size: Dp = 48.dp,
    borderId: String = BorderIds.CLASSIC,
    photoPath: String? = null,
    thumbnailBase64: String? = null,
    isOnline: Boolean = false,
    isGroup: Boolean = false,
    showAnimatedBorder: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val bgColor = AvatarPalette[colorIndex.mod(AvatarPalette.size)]
    val extendedColors = LocalNearChatColors.current
    val resolvedBorder = BorderIds.sanitize(borderId)

    val decodedThumb by produceState<ImageBitmap?>(initialValue = null, thumbnailBase64) {
        value = if (thumbnailBase64.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(thumbnailBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    val needsAnimation = showAnimatedBorder && (
        resolvedBorder == BorderIds.DIAMOND_PRISM ||
            resolvedBorder == BorderIds.AURORA_MESH ||
            resolvedBorder == BorderIds.CRYSTAL_HALO
        )
    val rotationDeg = if (needsAnimation) {
        val transition = rememberInfiniteTransition(label = "avatar_border_$resolvedBorder")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (resolvedBorder == BorderIds.DIAMOND_PRISM) 3600 else 5200,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "border_spin",
        )
        anim
    } else {
        0f
    }

    val ringThickness = (size.value * 0.085f).coerceIn(2.5f, 5.5f).dp
    val innerInset = ringThickness + 1.5.dp

    Box(modifier = modifier.size(size)) {
        // Collectible Avatar Border Ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringThickness.toPx()
            val radius = (this.size.minDimension - strokePx) / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            when (resolvedBorder) {
                BorderIds.CLASSIC -> {
                    drawCircle(
                        color = bgColor.copy(alpha = 0.65f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokePx * 0.72f),
                    )
                }

                BorderIds.EMERALD_PULSE -> {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFF059669),
                                Color(0xFF34D399),
                                Color(0xFFA7F3D0),
                                Color(0xFF10B981),
                                Color(0xFF059669),
                            ),
                            center = center,
                        ),
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                }

                BorderIds.CYBER_GOLD -> {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFFB45309),
                                Color(0xFFF59E0B),
                                Color(0xFFFEF08A),
                                Color(0xFFD97706),
                                Color(0xFFB45309),
                            ),
                            center = center,
                        ),
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                }

                BorderIds.AURORA_MESH -> {
                    rotate(degrees = rotationDeg, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF7C3AED),
                                    Color(0xFF06B6D4),
                                    Color(0xFF10B981),
                                    Color(0xFFEC4899),
                                    Color(0xFF7C3AED),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                    }
                }

                BorderIds.CRYSTAL_HALO -> {
                    rotate(degrees = rotationDeg, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF2563EB),
                                    Color(0xFF7DD3FC),
                                    Color(0xFFFFFFFF),
                                    Color(0xFF818CF8),
                                    Color(0xFF2563EB),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.05f),
                        )
                    }
                }

                BorderIds.DIAMOND_PRISM -> {
                    drawCircle(
                        color = Color(0x4438BDF8),
                        radius = radius + strokePx * 0.25f,
                        center = center,
                        style = Stroke(width = strokePx * 0.5f),
                    )
                    rotate(degrees = rotationDeg, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF06B6D4),
                                    Color(0xFFE0F2FE),
                                    Color(0xFFFFFFFF),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF38BDF8),
                                    Color(0xFFF0FDFA),
                                    Color(0xFF06B6D4),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.15f),
                        )
                        val angles = listOf(0.0, 120.0, 240.0)
                        angles.forEach { deg ->
                            val rad = deg * PI / 180.0
                            val sx = center.x + cos(rad).toFloat() * radius
                            val sy = center.y + sin(rad).toFloat() * radius
                            val facetR = strokePx * 1.15f
                            val sparkle = Path().apply {
                                moveTo(sx, sy - facetR)
                                lineTo(sx + facetR * 0.42f, sy - facetR * 0.42f)
                                lineTo(sx + facetR, sy)
                                lineTo(sx + facetR * 0.42f, sy + facetR * 0.42f)
                                lineTo(sx, sy + facetR)
                                lineTo(sx - facetR * 0.42f, sy + facetR * 0.42f)
                                lineTo(sx - facetR, sy)
                                lineTo(sx - facetR * 0.42f, sy - facetR * 0.42f)
                                close()
                            }
                            drawPath(sparkle, color = Color.White)
                            drawPath(
                                sparkle,
                                color = Color(0xFF0EA5E9),
                                style = Stroke(width = 1.2f, cap = StrokeCap.Round),
                            )
                        }
                    }
                }

                BorderIds.QUANTUM_SINGULARITY -> {
                    rotate(degrees = rotationDeg * 1.5f, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF06B6D4),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF3B82F6),
                                    Color(0xFF06B6D4),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.2f),
                        )
                    }
                }

                BorderIds.SOLAR_FLARE -> {
                    rotate(degrees = -rotationDeg, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFFEF4444),
                                    Color(0xFFF59E0B),
                                    Color(0xFFFEE2E2),
                                    Color(0xFFEF4444),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.25f),
                        )
                    }
                }

                BorderIds.OBSIDIAN_VOID -> {
                    drawCircle(
                        color = Color(0xFF1E1B4B),
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokePx * 1.3f),
                    )
                    rotate(degrees = rotationDeg * 0.8f, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF4C1D95),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF1E1B4B),
                                ),
                                center = center,
                            ),
                            radius = radius * 0.92f,
                            center = center,
                            style = Stroke(width = strokePx * 0.6f),
                        )
                    }
                }

                BorderIds.CELESTIAL_CROWN -> {
                    rotate(degrees = rotationDeg * 1.2f, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFFFBBF24),
                                    Color(0xFFFEF08A),
                                    Color(0xFFD97706),
                                    Color(0xFFFBBF24),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.3f),
                        )
                    }
                }

                BorderIds.CYBER_MATRIX -> {
                    rotate(degrees = rotationDeg * 2f, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF059669),
                                    Color(0xFF10B981),
                                    Color(0xFF6EE7B7),
                                    Color(0xFF059669),
                                ),
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx * 1.15f),
                        )
                    }
                }
            }
        }

        // Inner Avatar Circle (Photo, Thumbnail, Group Icon, or Crisp Monogram)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerInset)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            bgColor.copy(alpha = 0.24f),
                            bgColor.copy(alpha = 0.12f),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = decodedThumb
            when {
                !photoPath.isNullOrBlank() && File(photoPath).exists() -> {
                    AsyncImage(
                        model = File(photoPath),
                        contentDescription = appStr(R.string.cd_avatar_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                thumb != null -> {
                    Image(
                        bitmap = thumb,
                        contentDescription = appStr(R.string.cd_peer_avatar),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                isGroup -> {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = appStr(R.string.cd_group_room),
                        tint = bgColor,
                        modifier = Modifier.size(size * 0.46f),
                    )
                }
                else -> {
                    Text(
                        text = monogramInitials(displayName),
                        fontSize = (size.value * 0.34f).sp,
                        fontWeight = FontWeight.Bold,
                        color = bgColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }

        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.27f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(extendedColors.connectedSignal)
            )
        }
    }
}

@Composable
fun ProfileBannerImage(
    colorIndex: Int,
    bannerPath: String? = null,
    bannerThumbnailBase64: String? = null,
    modifier: Modifier = Modifier,
) {
    val accent = AvatarPalette[colorIndex.mod(AvatarPalette.size)]
    val decodedBanner by produceState<ImageBitmap?>(initialValue = null, bannerThumbnailBase64) {
        value = if (bannerThumbnailBase64.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(bannerThumbnailBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Box(modifier = modifier) {
        val localBannerExists = !bannerPath.isNullOrBlank() && File(bannerPath).exists()
        val thumb = decodedBanner
        when {
            localBannerExists -> {
                AsyncImage(
                    model = File(bannerPath!!),
                    contentDescription = appStr(R.string.cd_profile_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            thumb != null -> {
                Image(
                    bitmap = thumb,
                    contentDescription = appStr(R.string.cd_profile_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f),
                                )
                            )
                        )
                )
            }
        }
    }
}

data class ProfileViewPayload(
    val displayName: String,
    val userNumber: String = "",
    val email: String = "",
    val bio: String = "",
    val socialLink: String = "",
    val gender: String = "",
    val colorIndex: Int = 0,
    val borderId: String = BorderIds.CLASSIC,
    val avatarPhotoPath: String? = null,
    val avatarThumbnailBase64: String? = null,
    val bannerPhotoPath: String? = null,
    val bannerThumbnailBase64: String? = null,
    val isOnline: Boolean = false,
    val isGroup: Boolean = false,
    val isInternet: Boolean = false,
    val emailVerified: Boolean = false,
    val safetyFingerprint: String? = null,
    val roomCode: String? = null,
)

@Composable
fun ProfileViewDialog(
    payload: ProfileViewPayload,
    onDismiss: () -> Unit,
    onCopyNumber: ((String) -> Unit)? = null,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionLabel: String? = null,
) {
    val clipboard = LocalClipboardManager.current
    val borderSpec = AvatarBordersCatalog.borderById(payload.borderId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_view_dialog"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                ) {
                    ProfileBannerImage(
                        colorIndex = payload.colorIndex,
                        bannerPath = payload.bannerPhotoPath,
                        bannerThumbnailBase64 = payload.bannerThumbnailBase64,
                        modifier = Modifier.fillMaxSize(),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f)),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = appStr(R.string.action_cancel),
                            tint = Color.White,
                        )
                    }
                }

                // Overlapping Bordered Avatar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .offset(y = (-56).dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(4.dp),
                    ) {
                        PeerAvatar(
                            displayName = payload.displayName,
                            colorIndex = payload.colorIndex,
                            size = 110.dp,
                            borderId = payload.borderId,
                            photoPath = payload.avatarPhotoPath,
                            thumbnailBase64 = payload.avatarThumbnailBase64,
                            isOnline = payload.isOnline,
                            isGroup = payload.isGroup,
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-36).dp)
                        .padding(horizontal = 24.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = payload.displayName,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (payload.emailVerified) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = appStr(R.string.email_verified_badge),
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (borderSpec.isExclusiveVip) {
                                Color(0xFF0EA5E9).copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (borderSpec.isExclusiveVip) Color(0xFF0284C7) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = appStr(borderSpec.nameRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (borderSpec.isExclusiveVip) Color(0xFF0284C7) else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }

                        if (payload.userNumber.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    clipboard.setText(AnnotatedString(payload.userNumber))
                                    onCopyNumber?.invoke(payload.userNumber)
                                },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "#${payload.userNumber}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = appStr(R.string.action_copy),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (payload.gender.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = payload.gender,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    if (payload.bio.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Bio",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = payload.bio,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    if (payload.socialLink.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Social Media Link",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = payload.socialLink,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (payload.email.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (payload.emailVerified) Icons.Filled.CheckCircle else Icons.Filled.Security,
                                contentDescription = null,
                                tint = if (payload.emailVerified) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = payload.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (payload.isInternet) appStr(R.string.chat_e2ee_internet) else appStr(R.string.e2ee_badge_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (!payload.roomCode.isNullOrBlank()) {
                                Text(
                                    text = "${appStr(R.string.safety_room_code_label)}: ${payload.roomCode}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (!payload.safetyFingerprint.isNullOrBlank()) {
                                Text(
                                    text = payload.safetyFingerprint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = appStr(R.string.safety_pending_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    ) {
                        if (onPrimaryAction != null && !primaryActionLabel.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text(appStr(R.string.action_done))
                            }
                            Button(
                                onClick = onPrimaryAction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text(primaryActionLabel)
                            }
                        } else {
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Text(appStr(R.string.action_done))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VerificationPairingDialog(
    pending: PendingConnection,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        title = {
            Text(
                text = if (pending.isIncoming) {
                    appStr(R.string.pairing_incoming_title)
                } else {
                    appStr(R.string.pairing_confirm_title)
                },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = appStr(R.string.pairing_wants_connect, pending.endpointName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                    ) {
                        Text(
                            text = appStr(R.string.pairing_code_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = pending.authDigits,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                letterSpacing = 4.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = appStr(R.string.pairing_verify_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.testTag("accept_pairing_button"),
            ) {
                Text(appStr(R.string.action_accept))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onReject,
                modifier = Modifier.testTag("decline_pairing_button"),
            ) {
                Text(appStr(R.string.action_decline))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateGroupRoomDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, ttlSeconds: Int) -> Unit,
) {
    var roomName by remember { mutableStateOf("") }
    var selectedTtl by remember { mutableIntStateOf(EphemeralPreset.OFF) }
    val presets = listOf(
        EphemeralPreset.OFF to appStr(R.string.ephemeral_short_saved),
        EphemeralPreset.TEN_SECONDS to appStr(R.string.ephemeral_short_10s),
        EphemeralPreset.THIRTY_SECONDS to appStr(R.string.ephemeral_short_30s),
        EphemeralPreset.FIVE_MINUTES to appStr(R.string.ephemeral_short_5m),
        EphemeralPreset.ON_DISCONNECT to appStr(R.string.ephemeral_short_exit),
    )
    val defaultRoomName = appStr(R.string.room_local_default)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(appStr(R.string.room_create_local_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = appStr(R.string.room_create_local_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it.take(32) },
                    label = { Text(appStr(R.string.room_name_label)) },
                    placeholder = { Text(appStr(R.string.room_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("room_name_input"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = appStr(R.string.action_ephemeral_timer),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(roomName.ifBlank { defaultRoomName }, selectedTtl) },
                modifier = Modifier.testTag("confirm_create_room_button"),
            ) {
                Text(appStr(R.string.room_create_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appStr(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun AvatarColorPickerRow(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AvatarPalette.forEachIndexed { idx, color ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(
                        if (selected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelect(idx) },
            )
        }
    }
}

@Composable
fun SafetyFingerprintDialog(
    peerTitle: String,
    isRoom: Boolean,
    roomCode: String?,
    fingerprint: String?,
    transportLabel: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        title = {
            Text(
                text = if (isRoom) appStr(R.string.safety_room_title) else appStr(R.string.safety_dm_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isRoom) {
                        appStr(R.string.safety_room_desc, peerTitle, transportLabel)
                    } else {
                        appStr(R.string.safety_dm_desc, transportLabel, peerTitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (isRoom && !roomCode.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Text(
                                text = appStr(R.string.safety_room_code_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = roomCode,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else if (!fingerprint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Text(
                                text = appStr(R.string.safety_fingerprint_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = fingerprint,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                    letterSpacing = 1.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Text(
                        text = appStr(R.string.safety_compare_hint, peerTitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = appStr(R.string.safety_pending_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("safety_fingerprint_done_button"),
            ) {
                Text(appStr(R.string.action_done))
            }
        },
    )
}
