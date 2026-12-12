package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.preferences.CustomStickerItem
import com.example.ui.i18n.appStr
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object BuiltInStickerIds {
    const val WAVE_HI = "wave_hi"
    const val LOCK_SHIELD = "lock_shield"
    const val GG_SPARK = "gg_spark"
    const val HEART_PULSE = "heart_pulse"
    const val COFFEE_CHILL = "coffee_chill"
    const val ROCKET_GO = "rocket_go"
    const val THUMBS_MINT = "thumbs_mint"
    const val DIAMOND_WOW = "diamond_wow"
}

data class BuiltInStickerSpec(
    val id: String,
    @StringRes val titleRes: Int,
    val primaryColor: Color,
    val secondaryColor: Color,
    val badgeTag: String,
)

object BuiltInStickersCatalog {
    val all: List<BuiltInStickerSpec> = listOf(
        BuiltInStickerSpec(
            id = BuiltInStickerIds.WAVE_HI,
            titleRes = R.string.sticker_wave_hi,
            primaryColor = Color(0xFF1A6DFF),
            secondaryColor = Color(0xFF38BDF8),
            badgeTag = "HI!",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.LOCK_SHIELD,
            titleRes = R.string.sticker_lock_shield,
            primaryColor = Color(0xFF0E9F6E),
            secondaryColor = Color(0xFF34D399),
            badgeTag = "E2EE",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.GG_SPARK,
            titleRes = R.string.sticker_gg_spark,
            primaryColor = Color(0xFF7C3AED),
            secondaryColor = Color(0xFFF59E0B),
            badgeTag = "GG",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.HEART_PULSE,
            titleRes = R.string.sticker_heart_pulse,
            primaryColor = Color(0xFFE11D48),
            secondaryColor = Color(0xFFFB7185),
            badgeTag = "LOVE",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.COFFEE_CHILL,
            titleRes = R.string.sticker_coffee_chill,
            primaryColor = Color(0xFFD97706),
            secondaryColor = Color(0xFFFBBF24),
            badgeTag = "CHILL",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.ROCKET_GO,
            titleRes = R.string.sticker_rocket_go,
            primaryColor = Color(0xFF2563EB),
            secondaryColor = Color(0xFFFB923C),
            badgeTag = "GO!",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.THUMBS_MINT,
            titleRes = R.string.sticker_thumbs_mint,
            primaryColor = Color(0xFF059669),
            secondaryColor = Color(0xFF6EE7B7),
            badgeTag = "NICE",
        ),
        BuiltInStickerSpec(
            id = BuiltInStickerIds.DIAMOND_WOW,
            titleRes = R.string.sticker_diamond_wow,
            primaryColor = Color(0xFF06B6D4),
            secondaryColor = Color(0xFFE0F2FE),
            badgeTag = "VIP",
        ),
    )

    fun byId(id: String?): BuiltInStickerSpec {
        return all.firstOrNull { it.id == id } ?: all.first()
    }
}

@Composable
fun BuiltInStickerArt(
    stickerId: String,
    size: Dp = 128.dp,
    modifier: Modifier = Modifier,
) {
    val spec = BuiltInStickersCatalog.byId(stickerId)
    val stickerDesc = appStr(spec.titleRes)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.43f

            // White die-cut sticker halo
            drawCircle(
                color = Color.White,
                radius = r * 1.07f,
                center = Offset(cx, cy),
            )
            // Soft outer rim
            drawCircle(
                color = Color(0x22000000),
                radius = r * 1.08f,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.014f),
            )
            // Vibrant gradient core
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(spec.primaryColor, spec.secondaryColor),
                    start = Offset(cx - r, cy - r),
                    end = Offset(cx + r, cy + r),
                ),
                radius = r * 0.96f,
                center = Offset(cx, cy),
            )

            // Draw distinct vector illustration inside the sticker
            when (spec.id) {
                BuiltInStickerIds.WAVE_HI -> {
                    // Sunburst ring + stylized hand wave arcs
                    for (i in 0 until 8) {
                        val angle = (i * 45.0) * PI / 180.0
                        val sx = cx + cos(angle).toFloat() * r * 0.62f
                        val sy = cy + sin(angle).toFloat() * r * 0.62f
                        val ex = cx + cos(angle).toFloat() * r * 0.78f
                        val ey = cy + sin(angle).toFloat() * r * 0.78f
                        drawLine(
                            color = Color.White.copy(alpha = 0.75f),
                            start = Offset(sx, sy),
                            end = Offset(ex, ey),
                            strokeWidth = w * 0.035f,
                            cap = StrokeCap.Round,
                        )
                    }
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(cx - r * 0.34f, cy - r * 0.34f),
                        size = Size(r * 0.68f, r * 0.68f),
                        cornerRadius = CornerRadius(r * 0.24f, r * 0.24f),
                        style = Stroke(width = w * 0.045f),
                    )
                }

                BuiltInStickerIds.LOCK_SHIELD -> {
                    val shield = Path().apply {
                        moveTo(cx, cy - r * 0.58f)
                        lineTo(cx + r * 0.48f, cy - r * 0.36f)
                        lineTo(cx + r * 0.42f, cy + r * 0.2f)
                        quadraticTo(cx, cy + r * 0.62f, cx, cy + r * 0.62f)
                        quadraticTo(cx, cy + r * 0.62f, cx - r * 0.42f, cy + r * 0.2f)
                        lineTo(cx - r * 0.48f, cy - r * 0.36f)
                        close()
                    }
                    drawPath(shield, color = Color.White.copy(alpha = 0.26f))
                    drawPath(
                        shield,
                        color = Color.White,
                        style = Stroke(width = w * 0.045f, join = StrokeJoin.Round),
                    )
                    // Checkmark inside shield
                    val check = Path().apply {
                        moveTo(cx - r * 0.22f, cy + r * 0.02f)
                        lineTo(cx - r * 0.05f, cy + r * 0.18f)
                        lineTo(cx + r * 0.26f, cy - r * 0.16f)
                    }
                    drawPath(
                        check,
                        color = Color.White,
                        style = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                BuiltInStickerIds.GG_SPARK -> {
                    val bolt = Path().apply {
                        moveTo(cx + r * 0.08f, cy - r * 0.56f)
                        lineTo(cx - r * 0.28f, cy + r * 0.05f)
                        lineTo(cx + r * 0.02f, cy + r * 0.05f)
                        lineTo(cx - r * 0.12f, cy + r * 0.56f)
                        lineTo(cx + r * 0.32f, cy - r * 0.06f)
                        lineTo(cx + r * 0.02f, cy - r * 0.06f)
                        close()
                    }
                    drawPath(bolt, color = Color.White.copy(alpha = 0.92f))
                }

                BuiltInStickerIds.HEART_PULSE -> {
                    val heart = Path().apply {
                        moveTo(cx, cy + r * 0.48f)
                        cubicTo(
                            cx - r * 0.62f, cy + r * 0.06f,
                            cx - r * 0.52f, cy - r * 0.48f,
                            cx, cy - r * 0.14f,
                        )
                        cubicTo(
                            cx + r * 0.52f, cy - r * 0.48f,
                            cx + r * 0.62f, cy + r * 0.06f,
                            cx, cy + r * 0.48f,
                        )
                        close()
                    }
                    drawPath(heart, color = Color.White.copy(alpha = 0.94f))
                }

                BuiltInStickerIds.COFFEE_CHILL -> {
                    // Cup body
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(cx - r * 0.36f, cy - r * 0.16f),
                        size = Size(r * 0.64f, r * 0.54f),
                        cornerRadius = CornerRadius(r * 0.14f, r * 0.14f),
                    )
                    // Handle
                    drawCircle(
                        color = Color.White,
                        radius = r * 0.16f,
                        center = Offset(cx + r * 0.34f, cy + r * 0.08f),
                        style = Stroke(width = w * 0.042f),
                    )
                    // Steam lines
                    for (dx in listOf(-0.18f, 0f, 0.18f)) {
                        drawLine(
                            color = Color.White,
                            start = Offset(cx + r * dx - r * 0.04f, cy - r * 0.28f),
                            end = Offset(cx + r * dx - r * 0.04f, cy - r * 0.48f),
                            strokeWidth = w * 0.032f,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                BuiltInStickerIds.ROCKET_GO -> {
                    val body = Path().apply {
                        moveTo(cx, cy - r * 0.55f)
                        quadraticTo(cx + r * 0.35f, cy - r * 0.1f, cx + r * 0.22f, cy + r * 0.35f)
                        lineTo(cx - r * 0.22f, cy + r * 0.35f)
                        quadraticTo(cx - r * 0.35f, cy - r * 0.1f, cx, cy - r * 0.55f)
                        close()
                    }
                    drawPath(body, color = Color.White)
                    drawCircle(
                        color = spec.primaryColor,
                        radius = r * 0.13f,
                        center = Offset(cx, cy - r * 0.08f),
                    )
                }

                BuiltInStickerIds.THUMBS_MINT -> {
                    val star = Path()
                    val points = 10
                    for (i in 0 until points) {
                        val rad = if (i % 2 == 0) r * 0.52f else r * 0.26f
                        val ang = (i * 36.0 - 90.0) * PI / 180.0
                        val px = cx + cos(ang).toFloat() * rad
                        val py = cy + sin(ang).toFloat() * rad
                        if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                    }
                    star.close()
                    drawPath(star, color = Color.White.copy(alpha = 0.92f))
                }

                BuiltInStickerIds.DIAMOND_WOW -> {
                    val diamond = Path().apply {
                        moveTo(cx - r * 0.38f, cy - r * 0.28f)
                        lineTo(cx + r * 0.38f, cy - r * 0.28f)
                        lineTo(cx + r * 0.54f, cy - r * 0.02f)
                        lineTo(cx, cy + r * 0.52f)
                        lineTo(cx - r * 0.54f, cy - r * 0.02f)
                        close()
                    }
                    drawPath(diamond, color = Color.White.copy(alpha = 0.94f))
                    drawLine(
                        color = spec.primaryColor,
                        start = Offset(cx - r * 0.54f, cy - r * 0.02f),
                        end = Offset(cx + r * 0.54f, cy - r * 0.02f),
                        strokeWidth = w * 0.028f,
                    )
                    drawLine(
                        color = spec.primaryColor,
                        start = Offset(cx, cy - r * 0.28f),
                        end = Offset(cx, cy + r * 0.52f),
                        strokeWidth = w * 0.024f,
                    )
                }
            }
        }

        // Bottom pill caption tag on larger renders (>= 72.dp)
        if (size >= 72.dp) {
            Surface(
                shape = CircleShape,
                color = Color(0xE6111827),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
            ) {
                Text(
                    text = spec.badgeTag,
                    color = Color.White,
                    fontSize = (size.value * 0.105f).coerceIn(9f, 14f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
fun StickerMessageContent(
    stickerId: String?,
    localFilePath: String?,
    stickerLabel: String?,
    size: Dp = 136.dp,
    modifier: Modifier = Modifier,
) {
    val hasCustomFile = !localFilePath.isNullOrBlank() && File(localFilePath).exists()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        if (hasCustomFile) {
            AsyncImage(
                model = File(localFilePath!!),
                contentDescription = stickerLabel?.takeIf { it.isNotBlank() }
                    ?: appStr(R.string.cd_custom_sticker),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size),
            )
        } else {
            BuiltInStickerArt(
                stickerId = stickerId ?: BuiltInStickerIds.WAVE_HI,
                size = size,
            )
        }
        if (!stickerLabel.isNullOrBlank() && hasCustomFile) {
            Spacer(Modifier.height(2.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerDrawerPanel(
    customStickers: List<CustomStickerItem>,
    onSendBuiltInSticker: (String) -> Unit,
    onSendCustomSticker: (CustomStickerItem) -> Unit,
    onDeleteCustomSticker: (CustomStickerItem) -> Unit,
    onOpenStickerMaker: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticker_drawer_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = appStr(R.string.stickers_drawer_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpenStickerMaker,
                    modifier = Modifier.testTag("open_sticker_maker_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(appStr(R.string.stickers_create_btn))
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = appStr(R.string.action_cancel),
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
            ) {
                if (customStickers.isNotEmpty()) {
                    items(customStickers, key = { "custom_${it.id}" }) { custom ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .combinedClickable(
                                    onClick = { onSendCustomSticker(custom) },
                                    onLongClick = { onDeleteCustomSticker(custom) },
                                )
                                .padding(6.dp)
                                .testTag("custom_sticker_${custom.id}"),
                        ) {
                            AsyncImage(
                                model = File(custom.filePath),
                                contentDescription = appStr(R.string.cd_custom_sticker),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(60.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                    .clickable { onDeleteCustomSticker(custom) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = appStr(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }

                items(BuiltInStickersCatalog.all, key = { it.id }) { spec ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable { onSendBuiltInSticker(spec.id) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("sticker_item_${spec.id}"),
                    ) {
                        BuiltInStickerArt(
                            stickerId = spec.id,
                            size = 54.dp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = appStr(spec.titleRes),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
