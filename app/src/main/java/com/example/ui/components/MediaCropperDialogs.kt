package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.i18n.appStr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

enum class CropAspect(val ratio: Float, val targetW: Int, val targetH: Int) {
    AVATAR_1_1(1f, 512, 512),
    BANNER_16_9(16f / 9f, 960, 540),
    STICKER_1_1(1f, 384, 384),
}

suspend fun loadOrientationCorrectedBitmap(
    context: Context,
    uri: Uri,
    maxDim: Int = 1280,
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDim * 2 || (rawH / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        val oriented = if (!matrix.isIdentity) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        oriented
    }.getOrNull()
}

private fun computeCropRectPx(containerSize: IntSize, aspect: CropAspect): Rect {
    val cw = containerSize.width.toFloat().coerceAtLeast(1f)
    val ch = containerSize.height.toFloat().coerceAtLeast(1f)
    val maxCropW = cw * 0.86f
    val maxCropH = ch * 0.82f
    val cropW: Float
    val cropH: Float
    if (maxCropW / aspect.ratio <= maxCropH) {
        cropW = maxCropW
        cropH = maxCropW / aspect.ratio
    } else {
        cropH = maxCropH
        cropW = maxCropH * aspect.ratio
    }
    val left = (cw - cropW) / 2f
    val top = (ch - cropH) / 2f
    return Rect(left, top, left + cropW, top + cropH)
}

private fun renderCroppedBitmapFromViewport(
    source: Bitmap,
    containerSize: IntSize,
    cropRect: Rect,
    userScale: Float,
    userOffset: Offset,
    targetW: Int,
    targetH: Int,
): Bitmap {
    val cw = containerSize.width.toFloat().coerceAtLeast(1f)
    val ch = containerSize.height.toFloat().coerceAtLeast(1f)
    // ContentScale.Fit base scale inside viewport
    val baseScale = minOf(cw / source.width.toFloat(), ch / source.height.toFloat())
    val totalScale = baseScale * userScale

    // Drawn image center in viewport coordinates
    val imgCenterX = cw / 2f + userOffset.x
    val imgCenterY = ch / 2f + userOffset.y

    val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(android.graphics.Color.BLACK)

    val outScaleX = targetW.toFloat() / cropRect.width
    val outScaleY = targetH.toFloat() / cropRect.height

    val matrix = Matrix().apply {
        postTranslate(-source.width / 2f, -source.height / 2f)
        postScale(totalScale, totalScale)
        postTranslate(imgCenterX - cropRect.left, imgCenterY - cropRect.top)
        postScale(outScaleX, outScaleY)
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, matrix, paint)
    return out
}

@Composable
fun ImageCropperDialog(
    imageUri: Uri,
    aspect: CropAspect,
    title: String,
    onDismiss: () -> Unit,
    onConfirmCropped: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    var loadedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(imageUri) { mutableStateOf(true) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1.25f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(imageUri) {
        isLoading = true
        loadedBitmap = loadOrientationCorrectedBitmap(context, imageUri)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = Color(0xFF0C111B),
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .testTag("image_cropper_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = appStr(R.string.action_cancel),
                            tint = Color.White,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Crop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            scale = 1.25f
                            offset = Offset.Zero
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(appStr(R.string.crop_reset_btn), color = Color.White)
                    }
                }

                Text(
                    text = appStr(R.string.crop_gesture_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF05080F))
                        .clipToBounds()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(loadedBitmap) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(0.8f, 5f)
                                scale = newScale
                                val maxPanX = (containerSize.width * 0.65f) * newScale
                                val maxPanY = (containerSize.height * 0.65f) * newScale
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                    y = (offset.y + pan.y).coerceIn(-maxPanY, maxPanY),
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = loadedBitmap
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White)
                    } else if (bmp == null) {
                        Text(
                            text = appStr(R.string.crop_load_error),
                            color = Color(0xFFFCA5A5),
                        )
                    } else {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = appStr(R.string.cd_avatar_photo),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                        )

                        // Crop mask overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val rect = computeCropRectPx(containerSize, aspect)
                            val holePath = Path().apply {
                                if (aspect == CropAspect.AVATAR_1_1) {
                                    addOval(rect)
                                } else {
                                    addRoundRect(
                                        RoundRect(
                                            rect = rect,
                                            cornerRadius = CornerRadius(32f, 32f),
                                        )
                                    )
                                }
                            }
                            clipPath(holePath, clipOp = ClipOp.Difference) {
                                drawRect(color = Color(0xAA020617))
                            }
                            drawPath(
                                path = holePath,
                                color = Color.White,
                                style = Stroke(width = 4f),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = appStr(R.string.crop_zoom_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFCBD5E1),
                    )
                    Spacer(Modifier.width(12.dp))
                    Slider(
                        value = scale,
                        onValueChange = { scale = it },
                        valueRange = 0.8f..5f,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(appStr(R.string.action_cancel), color = Color.White)
                    }
                    Button(
                        enabled = loadedBitmap != null && containerSize.width > 0,
                        onClick = {
                            val bmp = loadedBitmap ?: return@Button
                            val rect = computeCropRectPx(containerSize, aspect)
                            val cropped = renderCroppedBitmapFromViewport(
                                source = bmp,
                                containerSize = containerSize,
                                cropRect = rect,
                                userScale = scale,
                                userOffset = offset,
                                targetW = aspect.targetW,
                                targetH = aspect.targetH,
                            )
                            onConfirmCropped(cropped)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_crop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.crop_apply_btn))
                    }
                }
            }
        }
    }
}

@Composable
fun StickerMakerDialog(
    onDismiss: () -> Unit,
    onCreateSticker: (croppedBitmap: Bitmap, label: String, isCircle: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var loadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1.35f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var isCircle by remember { mutableStateOf(true) }
    var label by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            scale = 1.35f
            offset = Offset.Zero
            isLoading = true
            scope.launch {
                loadedBitmap = loadOrientationCorrectedBitmap(context, uri, maxDim = 960)
                isLoading = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("sticker_maker_dialog"),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = appStr(R.string.sticker_maker_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = appStr(R.string.action_cancel),
                        )
                    }
                }

                Text(
                    text = appStr(R.string.sticker_maker_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Interactive Sticker Cutout Preview Stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF0F172A))
                        .clipToBounds()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(loadedBitmap) {
                            if (loadedBitmap != null) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(0.8f, 5f)
                                    scale = newScale
                                    val maxPan = (max(containerSize.width, containerSize.height) * 0.5f) * newScale
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxPan, maxPan),
                                        y = (offset.y + pan.y).coerceIn(-maxPan, maxPan),
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = loadedBitmap
                    when {
                        isLoading -> CircularProgressIndicator(color = Color.White)
                        bmp == null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        picker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("sticker_pick_photo_button"),
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(R.string.sticker_pick_photo))
                                }
                            }
                        }
                        else -> {
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imgBmp,
                                contentDescription = appStr(R.string.cd_custom_sticker),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    },
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val rect = computeCropRectPx(containerSize, CropAspect.STICKER_1_1)
                                val holePath = Path().apply {
                                    if (isCircle) {
                                        addOval(rect)
                                    } else {
                                        addRoundRect(
                                            RoundRect(
                                                rect = rect,
                                                cornerRadius = CornerRadius(44f, 44f),
                                            )
                                        )
                                    }
                                }
                                clipPath(holePath, clipOp = ClipOp.Difference) {
                                    drawRect(color = Color(0xBB020617))
                                }
                                // Crisp white sticker border preview
                                drawPath(
                                    path = holePath,
                                    color = Color.White,
                                    style = Stroke(width = 10f),
                                )
                            }
                            if (label.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xE6111827),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp),
                                ) {
                                    Text(
                                        text = label.trim(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Cutout shape & change photo row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilterChip(
                        selected = isCircle,
                        onClick = { isCircle = true },
                        label = { Text(appStr(R.string.sticker_shape_circle)) },
                    )
                    FilterChip(
                        selected = !isCircle,
                        onClick = { isCircle = false },
                        label = { Text(appStr(R.string.sticker_shape_rounded)) },
                    )
                    Spacer(Modifier.weight(1f))
                    if (selectedUri != null) {
                        TextButton(
                            onClick = {
                                picker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        ) {
                            Text(appStr(R.string.sticker_change_photo))
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(16) },
                    label = { Text(appStr(R.string.sticker_label_input)) },
                    placeholder = { Text(appStr(R.string.sticker_label_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sticker_label_input"),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(appStr(R.string.action_cancel))
                    }
                    Button(
                        enabled = loadedBitmap != null && containerSize.width > 0,
                        onClick = {
                            val bmp = loadedBitmap ?: return@Button
                            val rect = computeCropRectPx(containerSize, CropAspect.STICKER_1_1)
                            val cropped = renderCroppedBitmapFromViewport(
                                source = bmp,
                                containerSize = containerSize,
                                cropRect = rect,
                                userScale = scale,
                                userOffset = offset,
                                targetW = CropAspect.STICKER_1_1.targetW,
                                targetH = CropAspect.STICKER_1_1.targetH,
                            )
                            onCreateSticker(cropped, label.trim(), isCircle)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_sticker_button"),
                    ) {
                        Text(appStr(R.string.sticker_save_send_btn))
                    }
                }
            }
        }
    }
}
