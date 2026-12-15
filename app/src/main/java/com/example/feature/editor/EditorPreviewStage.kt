package com.example.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoMaskPreset
import com.example.engine.video.VideoEffectProcessor
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun EditorPreviewStage(
    uiState: EditorUiState,
    exoPlayer: ExoPlayer,
    onAddMedia: () -> Unit,
    onSelectText: (String) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    onResizeTextSize: (String, Float) -> Unit,
    onSelectSticker: (String) -> Unit,
    onDragSticker: (String, Float, Float) -> Unit,
    onSelectImageOverlay: (String) -> Unit,
    onDragImageOverlay: (String, Float, Float) -> Unit,
    onPickChromaColor: (Long) -> Unit = {},
    onFinishChromaPicker: () -> Unit = {},
    onDragMaskCenter: (Float, Float) -> Unit = { _, _ -> },
    onStageBackgroundTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val timeline = uiState.timeline
    val canvas = timeline.canvas
    val ratio = canvas.aspectRatio
    val frameRatio = if (ratio == AspectRatioPreset.ORIGINAL) {
        16f / 9f
    } else {
        (ratio.widthRatio / ratio.heightRatio).coerceIn(0.45f, 2.2f)
    }

    val playhead = uiState.playheadMillis
    val clipOffsets = timeline.clipStartOffsets()
    val activePair = clipOffsets.firstOrNull { (clip, start) ->
        playhead >= start && playhead <= start + clip.effectiveDurationMs
    } ?: clipOffsets.firstOrNull()

    val activeClip = activePair?.first
    val activeClipStart = activePair?.second ?: 0L
    val localClipTime = (playhead - activeClipStart).coerceAtLeast(0L)

    val canvasBgColor = when (canvas.backgroundMode) {
        CanvasBackgroundMode.BLACK -> Color.Black
        CanvasBackgroundMode.WHITE -> Color.White
        CanvasBackgroundMode.CUSTOM -> Color(canvas.customColorArgb.toInt())
        CanvasBackgroundMode.BLUR -> Color(0xFF10131C)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val safeW = maxWidth.coerceAtLeast(1.dp)
        val safeH = maxHeight.coerceAtLeast(1.dp)
        val (fitW, fitH) = if (safeW.value / safeH.value > frameRatio) {
            val h = safeH
            val w = (h * frameRatio).coerceAtMost(safeW)
            w to h
        } else {
            val w = safeW
            val h = (w / frameRatio).coerceAtMost(safeH)
            w to h
        }

        Surface(
            modifier = Modifier.size(fitW, fitH),
            shape = MaterialTheme.shapes.medium,
            color = canvasBgColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = timeline.videoClips.isNotEmpty() && !uiState.isChromaColorPickerActive
                    ) {
                        onStageBackgroundTap()
                    }
            ) {
                val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                var activeTextureView by remember { mutableStateOf<TextureView?>(null) }

                if (timeline.videoClips.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Add videos or photos to start",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (canvas.backgroundMode == CanvasBackgroundMode.WHITE) Color.Black else Color.White
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Button(
                            onClick = onAddMedia,
                            modifier = Modifier.testTag("editor_add_media_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add Media")
                        }
                    }
                } else if (activeClip != null) {
                    // Blurred background if BLUR canvas mode
                    if (canvas.backgroundMode == CanvasBackgroundMode.BLUR && !activeClip.thumbnailPath.isNullOrBlank()) {
                        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val composeFx = remember {
                                runCatching {
                                    RenderEffect.createBlurEffect(
                                        25f, 25f, Shader.TileMode.CLAMP
                                    ).asComposeRenderEffect()
                                }.getOrNull()
                            }
                            if (composeFx != null) {
                                Modifier.graphicsLayer { renderEffect = composeFx }
                            } else Modifier
                        } else Modifier
                        AsyncImage(
                            model = File(activeClip.thumbnailPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.55f)
                                .then(blurModifier)
                        )
                    }

                    // Evaluate Keyframes + Clip In/Out/Combo Animation + Effect Motion + Transition Motion
                    val evalPosX = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_X, localClipTime, activeClip.positionX
                    )
                    val evalPosY = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_Y, localClipTime, activeClip.positionY
                    )
                    val evalScale = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.SCALE, localClipTime, activeClip.scale
                    )
                    val evalRot = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.ROTATION, localClipTime, activeClip.rotationDegrees
                    )
                    val evalOpacity = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.OPACITY, localClipTime, activeClip.opacity
                    )

                    val clipAnimMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
                        settings = activeClip.clipAnimation,
                        localTimeMs = localClipTime,
                        totalDurationMs = activeClip.effectiveDurationMs
                    )
                    val fxMotion = MotionAnimationEvaluator.evaluateVideoEffectMotion(
                        effect = activeClip.effect,
                        localTimeMs = localClipTime
                    )
                    val trMotion = MotionAnimationEvaluator.evaluateTransitionOut(
                        transition = activeClip.transitionOut,
                        clipDurationMs = activeClip.effectiveDurationMs,
                        localTimeMs = localClipTime
                    )

                    // Keep frame 0 visible while paused so user still sees the clip when configuring an In preset
                    val effectiveAnimAlpha = if (!uiState.isPlaying && localClipTime < 30L && clipAnimMotion.alphaMult < 0.2f) {
                        0.35f
                    } else {
                        clipAnimMotion.alphaMult
                    }

                    val flipScaleX = if (activeClip.flipHorizontal) -1f else 1f
                    val flipScaleY = if (activeClip.flipVertical) -1f else 1f
                    val motionScaleX = clipAnimMotion.scaleX * fxMotion.scaleX * trMotion.scaleX
                    val motionScaleY = clipAnimMotion.scaleY * fxMotion.scaleY * trMotion.scaleY
                    val combinedBlur = maxOf(clipAnimMotion.blurSigma, fxMotion.blurSigma, trMotion.blurSigma)
                    val combinedFlash = (clipAnimMotion.flashLift + fxMotion.flashLift + trMotion.flashLift).coerceIn(0f, 1f)

                    val layerModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = (evalPosX * 0.45f) * stageW +
                                (clipAnimMotion.txNorm + fxMotion.txNorm + trMotion.txNorm) * stageW * 0.5f
                            translationY = (evalPosY * 0.45f) * stageH +
                                (clipAnimMotion.tyNorm + fxMotion.tyNorm + trMotion.tyNorm) * stageH * 0.5f
                            scaleX = evalScale * flipScaleX * motionScaleX
                            scaleY = evalScale * flipScaleY * motionScaleY
                            rotationZ = evalRot + clipAnimMotion.rotationDeg + fxMotion.rotationDeg + trMotion.rotationDeg
                            alpha = (evalOpacity * effectiveAnimAlpha * fxMotion.alphaMult * trMotion.alphaMult).coerceIn(0f, 1f)
                        }

                    if (activeClip.mediaType == MediaType.IMAGE || activeClip.isFrozen) {
                        val useAgslChroma = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        val colorMatrix = VideoEffectProcessor.buildComposeColorMatrix(
                            filter = activeClip.filter,
                            adjustments = activeClip.adjustments,
                            chromaKey = activeClip.chromaKey,
                            includeChromaFallbackMatrix = !useAgslChroma
                        )
                        val imageFxMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val chromaFx = if (useAgslChroma) {
                                VideoEffectProcessor.buildChromaKeyRenderEffect(activeClip.chromaKey)
                            } else null
                            val maskFx = if (useAgslChroma) {
                                VideoEffectProcessor.buildMaskRenderEffect(
                                    mask = activeClip.mask,
                                    timeSec = localClipTime / 1000f,
                                    widthPx = stageW,
                                    heightPx = stageH
                                )
                            } else null
                            val blurFx = if (combinedBlur > 0.5f) {
                                val r = combinedBlur.coerceIn(0.6f, 25f)
                                runCatching {
                                    RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                                }.getOrNull()
                            } else null
                            val chained = listOfNotNull(chromaFx, maskFx, blurFx).reduceOrNull { acc, fx ->
                                runCatching { RenderEffect.createChainEffect(fx, acc) }.getOrNull() ?: acc
                            }
                            val composeFx = chained?.let { runCatching { it.asComposeRenderEffect() }.getOrNull() }
                            if (composeFx != null) {
                                Modifier.graphicsLayer {
                                    renderEffect = composeFx
                                }
                            } else Modifier
                        } else Modifier
                        val model: Any = activeClip.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                            ?: activeClip.sourceUri
                        AsyncImage(
                            model = model,
                            contentDescription = activeClip.displayName,
                            contentScale = if (canvas.fitMode == CanvasFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                            colorFilter = ColorFilter.colorMatrix(colorMatrix),
                            modifier = layerModifier.then(imageFxMod)
                        )
                    } else {
                        val maskAnimated = activeClip.mask.preset != VideoMaskPreset.NONE && activeClip.mask.animateMotion
                        val maskTimeBucket = if (maskAnimated) (localClipTime / 50L) else 0L
                        val blurBucket = if (combinedBlur > 0.5f) (combinedBlur * 4f).roundToInt() else 0
                        var surfaceDims by remember { mutableStateOf(stageW.roundToInt() to stageH.roundToInt()) }
                        val fxKey = remember(
                            activeClip.filter,
                            activeClip.adjustments,
                            activeClip.chromaKey,
                            activeClip.mask,
                            blurBucket,
                            maskTimeBucket,
                            surfaceDims.first / 8,
                            surfaceDims.second / 8
                        ) {
                            listOf(
                                activeClip.filter,
                                activeClip.adjustments,
                                activeClip.chromaKey,
                                activeClip.mask,
                                blurBucket,
                                maskTimeBucket,
                                surfaceDims.first / 8,
                                surfaceDims.second / 8
                            )
                        }
                        val previewRenderEffect = remember(fxKey) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching {
                                    val matrixValues = VideoEffectProcessor.buildAndroidColorMatrixValues(
                                        filter = activeClip.filter,
                                        adj = activeClip.adjustments,
                                        chromaKey = activeClip.chromaKey,
                                        includeChromaFallbackMatrix = false
                                    )
                                    val colorFx = if (!VideoEffectProcessor.isIdentityColorMatrix(matrixValues)) {
                                        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrixValues))
                                    } else null
                                    val blurFx = if (combinedBlur > 0.5f) {
                                        val r = combinedBlur.coerceIn(0.6f, 25f)
                                        RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                                    } else null
                                    val chromaFx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        VideoEffectProcessor.buildChromaKeyRenderEffect(activeClip.chromaKey)
                                    } else null
                                    val maskFx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        VideoEffectProcessor.buildMaskRenderEffect(
                                            mask = activeClip.mask,
                                            timeSec = maskTimeBucket * 0.05f,
                                            widthPx = surfaceDims.first.toFloat().coerceAtLeast(1f),
                                            heightPx = surfaceDims.second.toFloat().coerceAtLeast(1f)
                                        )
                                    } else null
                                    listOfNotNull(colorFx, blurFx, chromaFx, maskFx).reduceOrNull { acc, fx ->
                                        runCatching { RenderEffect.createChainEffect(fx, acc) }.getOrNull() ?: acc
                                    }
                                }.getOrNull()
                            } else null
                        }
                        var lastAppliedFxKey by remember { mutableStateOf<Any?>(Unit) }
                        var lastSurfaceRef by remember { mutableStateOf<android.view.View?>(null) }

                        AndroidView(
                            factory = { ctx ->
                                runCatching {
                                    (LayoutInflater.from(ctx).inflate(
                                        R.layout.ray_texture_player_view,
                                        null,
                                        false
                                    ) as PlayerView).apply {
                                        useController = false
                                        player = exoPlayer
                                        (videoSurfaceView as? TextureView)?.let { tv ->
                                            tv.isOpaque = false
                                            activeTextureView = tv
                                        }
                                    }
                                }.getOrElse {
                                    runCatching {
                                        PlayerView(ctx).apply {
                                            useController = false
                                            player = exoPlayer
                                            (videoSurfaceView as? TextureView)?.let { tv ->
                                                tv.isOpaque = false
                                                activeTextureView = tv
                                            }
                                        }
                                    }.getOrElse {
                                        android.widget.FrameLayout(ctx)
                                    }
                                }
                            },
                            update = { view ->
                                val playerView = view as? PlayerView ?: return@AndroidView
                                runCatching {
                                    val targetResize = if (canvas.fitMode == CanvasFitMode.FILL) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    if (playerView.resizeMode != targetResize) {
                                        playerView.resizeMode = targetResize
                                    }
                                    if (playerView.player !== exoPlayer) {
                                        playerView.player = exoPlayer
                                    }
                                    val surfaceView = playerView.videoSurfaceView
                                    if (surfaceView is TextureView) {
                                        surfaceView.isOpaque = false
                                        if (activeTextureView !== surfaceView) {
                                            activeTextureView = surfaceView
                                        }
                                        val w = surfaceView.width
                                        val h = surfaceView.height
                                        if (w > 4 && h > 4 && (w != surfaceDims.first || h != surfaceDims.second)) {
                                            surfaceView.post {
                                                if (surfaceDims.first != w || surfaceDims.second != h) {
                                                    surfaceDims = w to h
                                                }
                                            }
                                        }
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        (lastAppliedFxKey != fxKey || lastSurfaceRef !== surfaceView)
                                    ) {
                                        lastAppliedFxKey = fxKey
                                        lastSurfaceRef = surfaceView
                                        runCatching { surfaceView?.setRenderEffect(previewRenderEffect) }
                                    }
                                }
                            },
                            modifier = layerModifier
                        )
                    }

                    // Visual FX Overlay (Vignette, Viral Effects, Flash Lift, Transition Overlays)
                    VisualEffectOverlayCanvas(
                        clip = activeClip,
                        localTimeMs = localClipTime,
                        flashLift = combinedFlash
                    )

                    if (uiState.isChromaColorPickerActive) {
                        ChromaColorPickerOverlay(
                            activeClip = activeClip,
                            textureView = activeTextureView,
                            stageW = stageW,
                            stageH = stageH,
                            initialColorArgb = activeClip.chromaKey.keyColorArgb,
                            onColorSampled = onPickChromaColor,
                            onDone = onFinishChromaPicker
                        )
                    } else if (uiState.activeTarget == ActiveLayerTarget.MASK &&
                        activeClip.mask.preset != VideoMaskPreset.NONE
                    ) {
                        MaskStageGuideOverlay(
                            mask = activeClip.mask,
                            stageW = stageW,
                            stageH = stageH,
                            onDragCenter = onDragMaskCenter
                        )
                    }
                }

                // Image Overlays Layer (with In / Out / Combo animations)
                timeline.imageOverlays.forEach { img ->
                    if (playhead in img.startTimeMs..(img.startTimeMs + img.durationMs)) {
                        val isSelected = uiState.activeTarget == ActiveLayerTarget.IMAGE_OVERLAY &&
                            img.id == uiState.selectedImageOverlayId
                        val imgLocalMs = (playhead - img.startTimeMs).coerceAtLeast(0L)
                        val imgAnim = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = img.layerAnimation,
                            localTimeMs = imgLocalMs,
                            totalDurationMs = img.durationMs
                        )
                        val visibleAlpha = if (!uiState.isPlaying && imgLocalMs < 30L && imgAnim.alphaMult < 0.2f) {
                            0.35f
                        } else imgAnim.alphaMult
                        val model: Any = img.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                            ?: img.sourceUri
                        val imgBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && imgAnim.blurSigma > 0.5f) {
                            val r = imgAnim.blurSigma.coerceIn(0.6f, 25f)
                            val composeBlur = runCatching {
                                RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP).asComposeRenderEffect()
                            }.getOrNull()
                            if (composeBlur != null) {
                                Modifier.graphicsLayer { renderEffect = composeBlur }
                            } else Modifier
                        } else Modifier
                        AsyncImage(
                            model = model,
                            contentDescription = img.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size((150f * img.scale).coerceIn(24f, 360f).dp)
                                .offset {
                                    IntOffset(
                                        ((img.positionX * 0.4f + imgAnim.txNorm * 0.45f) * stageW).roundToInt(),
                                        ((img.positionY * 0.4f + imgAnim.tyNorm * 0.45f) * stageH).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = imgAnim.scaleX
                                    scaleY = imgAnim.scaleY
                                    rotationZ = img.rotationDegrees + imgAnim.rotationDeg
                                    alpha = (img.opacity * visibleAlpha).coerceIn(0f, 1f)
                                }
                                .then(imgBlurMod)
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(4.dp)
                                    ) else Modifier
                                )
                                .pointerInput(img.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectImageOverlay(img.id)
                                        onDragImageOverlay(
                                            img.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectImageOverlay(img.id) }
                        )
                    }
                }

                // Stickers Layer (with In / Out / Combo animations)
                timeline.stickerLayers.forEach { sticker ->
                    if (playhead in sticker.startTimeMs..(sticker.startTimeMs + sticker.durationMs)) {
                        val isSelected = uiState.activeTarget == ActiveLayerTarget.STICKER_LAYER &&
                            sticker.id == uiState.selectedStickerId
                        val stLocalMs = (playhead - sticker.startTimeMs).coerceAtLeast(0L)
                        val stAnim = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = sticker.layerAnimation,
                            localTimeMs = stLocalMs,
                            totalDurationMs = sticker.durationMs
                        )
                        val visibleAlpha = if (!uiState.isPlaying && stLocalMs < 30L && stAnim.alphaMult < 0.2f) {
                            0.35f
                        } else stAnim.alphaMult
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset {
                                    IntOffset(
                                        ((sticker.positionX * 0.4f + stAnim.txNorm * 0.45f) * stageW).roundToInt(),
                                        ((sticker.positionY * 0.4f + stAnim.tyNorm * 0.45f) * stageH).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = sticker.scale * stAnim.scaleX
                                    scaleY = sticker.scale * stAnim.scaleY
                                    rotationZ = sticker.rotationDegrees + stAnim.rotationDeg
                                    alpha = (sticker.opacity * visibleAlpha).coerceIn(0f, 1f)
                                }
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(8.dp)
                                    ) else Modifier
                                )
                                .pointerInput(sticker.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectSticker(sticker.id)
                                        onDragSticker(
                                            sticker.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectSticker(sticker.id) }
                                .padding(6.dp)
                        ) {
                            Text(
                                text = sticker.emojiOrCode,
                                fontSize = 42.sp
                            )
                        }
                    }
                }

                // Text Overlays Layer
                timeline.textLayers.forEach { textItem ->
                    if (playhead in textItem.startTimeMs..(textItem.startTimeMs + textItem.durationMs)) {
                        TextOverlayStageItem(
                            item = textItem,
                            localTimeMs = playhead - textItem.startTimeMs,
                            isPlaying = uiState.isPlaying,
                            isSelected = uiState.activeTarget == ActiveLayerTarget.TEXT_LAYER &&
                                textItem.id == uiState.selectedTextId,
                            stageW = stageW,
                            stageH = stageH,
                            onSelect = { onSelectText(textItem.id) },
                            onDrag = { dx, dy -> onDragText(textItem.id, dx, dy) },
                            onResizeDeltaSp = { deltaSp -> onResizeTextSize(textItem.id, deltaSp) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextOverlayStageItem(
    item: TextOverlayItem,
    localTimeMs: Long,
    isPlaying: Boolean,
    isSelected: Boolean,
    stageW: Float,
    stageH: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onResizeDeltaSp: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val animDuration = 550f
    val rawInProgress = (localTimeMs / animDuration).coerceIn(0f, 1f)
    // While paused at frame 0, keep text visible for real-time editing
    val animProgress = if (!isPlaying && localTimeMs < 40L) 1f else rawInProgress
    val outProgress = ((item.durationMs - localTimeMs) / animDuration).coerceIn(0f, 1f)

    val layerMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
        settings = item.layerAnimation,
        localTimeMs = localTimeMs,
        totalDurationMs = item.durationMs
    )
    val layerAlpha = if (!isPlaying && localTimeMs < 30L && layerMotion.alphaMult < 0.2f) {
        0.35f
    } else layerMotion.alphaMult

    var animAlpha = item.opacity * layerAlpha
    var animScaleX = item.scale * layerMotion.scaleX
    var animScaleY = item.scale * layerMotion.scaleY
    var animOffsetY = 0f
    var animRot = item.rotationDegrees + layerMotion.rotationDeg
    var visibleText = item.text

    when (item.animation) {
        TextAnimationType.NONE -> Unit
        TextAnimationType.POP_UP -> {
            val inv = animProgress - 1f
            val back = 1f + 2.7f * inv * inv * inv + 1.7f * inv * inv
            val s = (0.3f + 0.7f * back).coerceAtLeast(0.2f)
            animScaleX *= s
            animScaleY *= s
            animAlpha *= (animProgress * 2.2f).coerceIn(0f, 1f)
        }
        TextAnimationType.FLICKER_HOOK -> {
            animAlpha *= if (animProgress > 0.85f || ((localTimeMs / 60L) % 2L) == 0L) 1f else 0.15f
        }
        TextAnimationType.KARAOKE_POP -> {
            val words = item.text.split(" ").filter { it.isNotEmpty() }
            if (words.isNotEmpty()) {
                val wordP = (localTimeMs.toFloat() / item.durationMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                val idx = if (!isPlaying && localTimeMs < 40L) {
                    words.lastIndex
                } else {
                    (wordP * words.size).toInt().coerceIn(0, words.lastIndex)
                }
                visibleText = words.take(idx + 1).joinToString(" ")
            }
        }
        TextAnimationType.OUTLINE_GLOW -> {
            val pulse = 1f + sin(localTimeMs / 1000f * 3f) * 0.06f
            animScaleX *= pulse
            animScaleY *= pulse
        }
        TextAnimationType.PENDULUM -> {
            animRot += sin(localTimeMs / 1000f * 3.0f) * 7f
        }
        TextAnimationType.WAVE -> {
            animOffsetY += sin(localTimeMs / 1000f * 4.5f) * 14f
        }
        TextAnimationType.SPRING_DROP -> {
            animOffsetY -= (1f - animProgress) * (1f - animProgress) * 65f
            animAlpha *= (animProgress * 2f).coerceIn(0f, 1f)
        }
        TextAnimationType.FADE_IN -> animAlpha *= animProgress
        TextAnimationType.FADE_OUT -> animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        TextAnimationType.SLIDE_IN -> {
            animOffsetY += (1f - animProgress) * 40f
            animAlpha *= animProgress
        }
        TextAnimationType.SLIDE_OUT -> {
            animOffsetY -= (1f - outProgress) * 40f
            animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        }
        TextAnimationType.ZOOM_IN -> {
            val s = 0.4f + 0.6f * animProgress
            animScaleX *= s; animScaleY *= s
        }
        TextAnimationType.ZOOM_OUT -> {
            val s = 0.4f + 0.6f * outProgress
            animScaleX *= s; animScaleY *= s
        }
        TextAnimationType.BOUNCE -> {
            val bounce = abs(sin(animProgress * Math.PI * 2.5)).toFloat() * (1f - animProgress)
            animOffsetY -= bounce * 30f
        }
        TextAnimationType.TYPEWRITER -> {
            val count = ((item.text.length * animProgress).toInt()).coerceIn(0, item.text.length)
            visibleText = item.text.take(count)
        }
    }

    val family = when (item.fontOption) {
        TextFontOption.SANS, TextFontOption.BOLD_DISPLAY, TextFontOption.CONDENSED -> FontFamily.SansSerif
        TextFontOption.SERIF -> FontFamily.Serif
        TextFontOption.MONO -> FontFamily.Monospace
    }

    val textAlign = when (item.alignment) {
        TextAlignOption.LEFT -> TextAlign.Start
        TextAlignOption.CENTER -> TextAlign.Center
        TextAlignOption.RIGHT -> TextAlign.End
    }

    val isNeonGlow = item.animation == TextAnimationType.OUTLINE_GLOW
    val baseStyle = TextStyle(
        fontFamily = family,
        fontSize = item.fontSizeSp.sp,
        fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (item.isItalic) FontStyle.Italic else FontStyle.Normal,
        color = Color(item.colorArgb.toInt()),
        letterSpacing = item.letterSpacing.sp,
        lineHeight = (item.fontSizeSp * item.lineHeightMultiplier).sp,
        shadow = when {
            isNeonGlow -> Shadow(color = Color(0xFF22D3EE), offset = Offset.Zero, blurRadius = 16f)
            item.hasShadow -> Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(2f, 3f), blurRadius = 6f)
            else -> null
        }
    )

    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && layerMotion.blurSigma > 0.5f) {
        val r = layerMotion.blurSigma.coerceIn(0.6f, 25f)
        val composeBlur = runCatching {
            RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP).asComposeRenderEffect()
        }.getOrNull()
        if (composeBlur != null) {
            Modifier.graphicsLayer { renderEffect = composeBlur }
        } else Modifier
    } else Modifier

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    ((item.positionX * 0.4f + layerMotion.txNorm * 0.45f) * stageW).roundToInt(),
                    ((item.positionY * 0.4f + layerMotion.tyNorm * 0.45f) * stageH + animOffsetY).roundToInt()
                )
            }
            .graphicsLayer {
                scaleX = animScaleX
                scaleY = animScaleY
                rotationZ = animRot
                alpha = animAlpha.coerceIn(0f, 1f)
            }
            .then(blurMod)
            .then(
                if (isSelected) Modifier.border(
                    1.5.dp,
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(8.dp)
                ) else Modifier
            )
            .pointerInput(item.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onSelect()
                    onDrag(
                        dragAmount.x / (stageW * 0.4f),
                        dragAmount.y / (stageH * 0.4f)
                    )
                }
            }
            .clickable(onClick = onSelect)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (item.backgroundAlpha > 0.02f) {
                        Color(item.backgroundColorArgb.toInt()).copy(alpha = item.backgroundAlpha)
                    } else Color.Transparent
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (item.outlineWidth > 0.2f || isNeonGlow) {
                val strokeW = maxOf(item.outlineWidth, if (isNeonGlow) 2.5f else 0f)
                val strokeColor = if (isNeonGlow) Color(0xFF22D3EE) else Color(item.outlineColorArgb.toInt())
                Text(
                    text = visibleText,
                    style = baseStyle.copy(
                        color = strokeColor,
                        shadow = null,
                        drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW * 2.4f)
                    ),
                    textAlign = textAlign
                )
            }
            Text(
                text = visibleText,
                style = baseStyle,
                textAlign = textAlign
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .pointerInput(item.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onSelect()
                            onResizeDeltaSp((dragAmount.x + dragAmount.y) * 0.16f)
                        }
                    }
                    .testTag("preview_text_resize_handle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = "Drag to resize text",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun VisualEffectOverlayCanvas(
    clip: VideoClipItem,
    localTimeMs: Long,
    flashLift: Float = 0f
) {
    val vignette = clip.adjustments.vignette
    val fx = clip.effect
    val fxActive = fx.preset != VideoEffectPreset.NONE &&
        localTimeMs >= fx.startOffsetMs &&
        localTimeMs <= fx.startOffsetMs + fx.durationMs

    val tr = clip.transitionOut
    val remaining = clip.effectiveDurationMs - localTimeMs
    val trActive = tr.preset != TransitionPreset.NONE && remaining in 0L..tr.durationMs

    if (vignette <= 0.02f && !fxActive && !trActive && flashLift <= 0.01f) return

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 2f || size.height <= 2f) return@Canvas
        if (vignette > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = (vignette * 0.85f).coerceIn(0f, 0.9f))
                    ),
                    center = center,
                    radius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                )
            )
        }

        if (fxActive) {
            val intensity = fx.intensity.coerceIn(0f, 1f)
            val t = (localTimeMs % 1000L) / 1000f
            when (fx.preset) {
                VideoEffectPreset.VHS, VideoEffectPreset.RETRO_DV -> {
                    val lines = 28
                    val step = size.height / lines
                    for (i in 0 until lines) {
                        val y = (i * step + t * step * 2f) % size.height
                        drawLine(
                            color = Color.White.copy(alpha = 0.09f * intensity),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5f
                        )
                    }
                    if (fx.preset == VideoEffectPreset.RETRO_DV) {
                        drawCircle(
                            color = Color(0xFFFF4444).copy(alpha = 0.85f * intensity),
                            radius = 6.dp.toPx(),
                            center = Offset(size.width * 0.08f, size.height * 0.08f)
                        )
                    } else {
                        drawRect(Color(0x33FF0055).copy(alpha = 0.14f * intensity))
                    }
                }
                VideoEffectPreset.GLITCH -> {
                    val bandY = ((sin(t * 18f) * 0.5f + 0.5f) * size.height)
                    drawRect(
                        color = Color(0xFF22D3EE).copy(alpha = 0.28f * intensity),
                        topLeft = Offset(0f, bandY),
                        size = Size(size.width, 16f + 22f * intensity)
                    )
                    drawRect(
                        color = Color(0xFFFF5A6E).copy(alpha = 0.24f * intensity),
                        topLeft = Offset(0f, (bandY + 40f) % size.height),
                        size = Size(size.width, 12f)
                    )
                }
                VideoEffectPreset.FILM_GRAIN -> {
                    for (i in 0..70) {
                        val gx = ((i * 73 + (localTimeMs / 40L) * 19) % 100) / 100f * size.width
                        val gy = ((i * 41 + (localTimeMs / 40L) * 37) % 100) / 100f * size.height
                        drawCircle(
                            color = Color.White.copy(alpha = 0.18f * intensity),
                            radius = 1.6f,
                            center = Offset(gx, gy)
                        )
                    }
                }
                VideoEffectPreset.GLOW, VideoEffectPreset.DREAMY -> {
                    val tint = if (fx.preset == VideoEffectPreset.DREAMY) Color(0xFFFFE0B2) else Color.White
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.34f * intensity), Color.Transparent),
                            center = center,
                            radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.HALO_BLUR -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f * intensity)),
                            center = center,
                            radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.NEON_AURA -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF22D3EE).copy(alpha = 0.85f * intensity),
                                Color(0xFFEC4899).copy(alpha = 0.85f * intensity)
                            )
                        ),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 12f * intensity)
                    )
                }
                VideoEffectPreset.SCAN_PULSE -> {
                    val scanY = t * size.height
                    val sy = (scanY - 26f).coerceAtLeast(0f)
                    val ey = (scanY + 26f).coerceAtMost(size.height).coerceAtLeast(sy + 1f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF22D3EE).copy(alpha = 0.55f * intensity), Color.Transparent),
                            startY = sy,
                            endY = ey
                        ),
                        topLeft = Offset(0f, sy),
                        size = Size(size.width, (ey - sy).coerceAtLeast(1f))
                    )
                }
                VideoEffectPreset.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF6B35).copy(alpha = 0.48f * intensity),
                                Color(0xFFFFBE0B).copy(alpha = 0.24f * intensity),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.8f, size.height * 0.7f)
                        )
                    )
                }
                VideoEffectPreset.RGB_SPLIT, VideoEffectPreset.CHROMATIC -> {
                    val alphaVal = if (fx.preset == VideoEffectPreset.CHROMATIC) 0.18f else 0.12f
                    drawRect(Color(0xFF00FFFF).copy(alpha = alphaVal * intensity), topLeft = Offset(-8f * intensity, 0f))
                    drawRect(Color(0xFFFF0055).copy(alpha = alphaVal * intensity), topLeft = Offset(8f * intensity, 0f))
                }
                VideoEffectPreset.PIXELATE -> {
                    val cell = (16f + 16f * intensity)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(Color.Black.copy(alpha = 0.14f * intensity), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += cell
                    }
                }
                else -> Unit
            }
        }

        if (trActive) {
            val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
            val overlay = TransitionMotionEvaluator.resolveOverlayEffect(tr.preset, p)
            val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
            when (overlay.style) {
                TransitionOverlayStyle.BLACK_CURTAIN -> {
                    drawRect(Color.Black.copy(alpha = 0.92f * pulse))
                }
                TransitionOverlayStyle.WHITE_FLASH -> {
                    drawRect(Color.White.copy(alpha = 0.92f * pulse))
                }
                TransitionOverlayStyle.COLOR_WASH -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7))),
                        alpha = 0.72f * pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF8228).copy(alpha = 0.75f * pulse),
                                Color(0xFFFFD25A).copy(alpha = 0.45f * pulse),
                                Color.Transparent
                            )
                        )
                    )
                }
                TransitionOverlayStyle.LENS_FLARE -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color(0xFFFDE047), Color.Transparent),
                            center = Offset(size.width * (0.25f + p * 0.5f), size.height * 0.4f),
                            radius = (size.maxDimension * 0.45f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.FILM_BURN -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFF6B35), Color(0xFFDC2626), Color.Transparent),
                            center = Offset(size.width * (1f - p * 0.5f), size.height * 0.45f),
                            radius = (size.maxDimension * 0.6f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_SWEEP -> {
                    val sx = -size.width * 0.3f + p * size.width * 1.6f
                    val sweepStart = (sx - size.width * 0.2f).coerceAtLeast(0f)
                    val sweepEnd = (sx + size.width * 0.2f).coerceAtLeast(sweepStart + 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * pulse), Color.Transparent),
                            startX = sweepStart,
                            endX = sweepEnd
                        )
                    )
                }
                TransitionOverlayStyle.GLITCH_RGB -> {
                    drawRect(Color(0xFF22D3EE).copy(alpha = 0.55f * pulse), Offset(0f, size.height * 0.2f), Size(size.width, size.height * 0.14f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.55f * pulse), Offset(0f, size.height * 0.62f), Size(size.width, size.height * 0.14f))
                }
                TransitionOverlayStyle.VHS_NOISE -> {
                    val step = (size.height / 18f).coerceAtLeast(10f)
                    var y = (p * step * 3f) % step
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.35f * pulse), Offset(0f, y), Offset(size.width, y), 2f)
                        y += step
                    }
                }
                TransitionOverlayStyle.PIXEL_SORT -> {
                    for (i in 0..7) {
                        val px = size.width * (i / 8f)
                        val bh = size.height * (0.3f + 0.5f * sin(p * 6f + i).coerceIn(0f, 1f))
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.65f * pulse), Offset(px, 0f), Size(size.width * 0.08f, bh))
                    }
                }
                TransitionOverlayStyle.NEON_GLOW -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFEC4899))),
                        style = Stroke(width = 18f * pulse)
                    )
                }
                TransitionOverlayStyle.WIPE_HORIZONTAL -> {
                    drawRect(Color.Black, Offset(size.width * (1f - p), 0f), Size(size.width * p, size.height))
                }
                TransitionOverlayStyle.WIPE_VERTICAL -> {
                    drawRect(Color.Black, Offset(0f, size.height * (1f - p)), Size(size.width, size.height * p))
                }
                TransitionOverlayStyle.WIPE_DIAGONAL -> {
                    val path = Path().apply {
                        val cut = (size.width + size.height) * p
                        moveTo(size.width, size.height)
                        lineTo((size.width - cut).coerceAtLeast(0f), size.height)
                        lineTo(size.width, (size.height - cut).coerceAtLeast(0f))
                        close()
                    }
                    drawPath(path, Color.Black)
                }
                TransitionOverlayStyle.WIPE_CIRCULAR -> {
                    drawCircle(
                        color = Color.Black,
                        radius = (size.maxDimension * 0.55f).coerceAtLeast(1f),
                        style = Stroke(width = (size.maxDimension * p).coerceAtLeast(1f))
                    )
                }
                TransitionOverlayStyle.WIPE_SPLIT_V -> {
                    val sliceW = size.width * 0.5f * p
                    drawRect(Color.Black, Offset(size.width * 0.5f - sliceW, 0f), Size(sliceW * 2f, size.height))
                }
                TransitionOverlayStyle.WIPE_SPLIT_H -> {
                    val sliceH = size.height * 0.5f * p
                    drawRect(Color.Black, Offset(0f, size.height * 0.5f - sliceH), Size(size.width, sliceH * 2f))
                }
                TransitionOverlayStyle.SHUTTER_BLADES -> {
                    val bh = size.height / 5f
                    for (i in 0..4) {
                        drawRect(Color.Black, Offset(0f, i * bh), Size(size.width, bh * p))
                    }
                }
                TransitionOverlayStyle.LIQUID_WAVE -> {
                    drawCircle(Color(0xFF22D3EE).copy(alpha = 0.5f * pulse), radius = size.maxDimension * 0.45f * p, style = Stroke(width = 8f))
                }
                TransitionOverlayStyle.FILM_REEL_STRIP -> {
                    drawRect(Color.Black, Offset.Zero, Size(size.width * 0.08f, size.height))
                    drawRect(Color.Black, Offset(size.width * 0.92f, 0f), Size(size.width * 0.08f, size.height))
                }
                TransitionOverlayStyle.RADIAL_TUNNEL -> {
                    for (i in 1..4) {
                        drawCircle(
                            color = Color(0xFF22D3EE).copy(alpha = 0.6f * pulse),
                            radius = (size.maxDimension * 0.12f * i) * (0.4f + p),
                            style = Stroke(width = 5f)
                        )
                    }
                }
                TransitionOverlayStyle.CUBE_FOLD -> {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.6f * pulse),
                        topLeft = Offset(size.width * (1f - cos(p * PI * 0.5).toFloat()), 0f),
                        size = Size(size.width, size.height)
                    )
                }
                TransitionOverlayStyle.NONE -> Unit
            }
        }

        if (flashLift > 0.01f) {
            drawRect(Color.White.copy(alpha = flashLift.coerceIn(0f, 1f)))
        }
    }
}

@Composable
private fun MaskStageGuideOverlay(
    mask: com.example.domain.model.MaskSettings,
    stageW: Float,
    stageH: Float,
    onDragCenter: (Float, Float) -> Unit
) {
    val dashStroke = remember {
        Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(mask.preset) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragCenter(dragAmount.x / stageW, dragAmount.y / stageH)
                }
            }
            .testTag("mask_stage_guide_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 2f || size.height <= 2f) return@Canvas
            val cx = mask.centerX.coerceIn(0f, 1f) * size.width
            val cy = mask.centerY.coerceIn(0f, 1f) * size.height
            val w = (mask.scaleX.coerceIn(0.1f, 2f) * size.width).coerceAtLeast(1f)
            val h = (mask.scaleY.coerceIn(0.1f, 2f) * size.height).coerceAtLeast(1f)
            drawRect(
                color = Color(0xFF22D3EE).copy(alpha = 0.85f),
                topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f),
                size = Size(w, h),
                style = dashStroke
            )
            drawCircle(
                color = Color(0xFF22D3EE),
                radius = 7.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
private fun ChromaColorPickerOverlay(
    activeClip: VideoClipItem,
    textureView: TextureView?,
    stageW: Float,
    stageH: Float,
    initialColorArgb: Long,
    onColorSampled: (Long) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var loupePos by remember { mutableStateOf(Offset(stageW * 0.5f, stageH * 0.5f)) }
    var previewColor by remember(initialColorArgb) { mutableStateOf(Color(initialColorArgb.toInt())) }
    var cachedSampleBitmap by remember(activeClip.id, activeClip.thumbnailPath) {
        mutableStateOf<Bitmap?>(null)
    }

    fun acquireBitmap(): Bitmap? {
        if (activeClip.mediaType != MediaType.IMAGE && !activeClip.isFrozen && textureView != null && textureView.isAvailable) {
            val tvBmp = runCatching { textureView.getBitmap(180, 180) }.getOrNull()
            if (tvBmp != null) return tvBmp
        }
        if (cachedSampleBitmap != null && cachedSampleBitmap?.isRecycled == false) {
            return cachedSampleBitmap
        }
        val path = activeClip.thumbnailPath ?: activeClip.sourceUri
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val loaded = runCatching {
            if (path.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(path))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(path.removePrefix("file://"), opts)
            }
        }.getOrNull()
        cachedSampleBitmap = loaded
        return loaded
    }

    fun sampleAt(pos: Offset) {
        loupePos = Offset(
            pos.x.coerceIn(0f, stageW),
            pos.y.coerceIn(0f, stageH)
        )
        val bmp = acquireBitmap() ?: return
        val tvW = textureView?.width?.toFloat()?.takeIf { it > 4f } ?: stageW
        val tvH = textureView?.height?.toFloat()?.takeIf { it > 4f } ?: stageH
        val tvLeft = (stageW - tvW) / 2f
        val tvTop = (stageH - tvH) / 2f
        val u = ((loupePos.x - tvLeft) / tvW).coerceIn(0f, 1f)
        val v = ((loupePos.y - tvTop) / tvH).coerceIn(0f, 1f)
        val cx = (u * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
        val cy = (v * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)

        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                val px = (cx + dx).coerceIn(0, bmp.width - 1)
                val py = (cy + dy).coerceIn(0, bmp.height - 1)
                val c = bmp.getPixel(px, py)
                sumR += (c shr 16) and 0xFF
                sumG += (c shr 8) and 0xFF
                sumB += c and 0xFF
                count++
            }
        }
        if (count > 0) {
            val avgArgb = (0xFF shl 24) or ((sumR / count) shl 16) or ((sumG / count) shl 8) or (sumB / count)
            previewColor = Color(avgArgb)
            onColorSampled(avgArgb.toLong() and 0xFFFFFFFFL)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(activeClip.id, stageW, stageH) {
                detectTapGestures { offset -> sampleAt(offset) }
            }
            .pointerInput(activeClip.id, stageW, stageH) {
                detectDragGestures { change, _ ->
                    change.consume()
                    sampleAt(change.position)
                }
            }
            .testTag("chroma_color_picker_overlay")
    ) {
        // CapCut-style floating eyedropper ring
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (loupePos.x - 30.dp.toPx()).roundToInt(),
                        (loupePos.y - 30.dp.toPx()).roundToInt()
                    )
                }
                .size(60.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(6.dp, previewColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
                    .border(1.dp, Color.Black, CircleShape)
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .clickable(onClick = onDone)
                .testTag("chroma_picker_done_pill"),
            shape = RoundedCornerShape(50.dp),
            color = Color.Black.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Colorize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Drag to pick color",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Done picking",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
