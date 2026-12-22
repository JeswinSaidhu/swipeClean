package com.local.swipeclean.ui.deck

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.SwipeDecision
import com.local.swipeclean.ui.theme.DeleteRed
import com.local.swipeclean.ui.theme.KeepGreen
import kotlinx.coroutines.launch
import kotlin.math.abs

data class ProgrammaticSwipeRequest(
    val cardPath: String,
    val decision: SwipeDecision,
    val nonce: Long = System.nanoTime()
)

@Composable
fun SwipeableCardStack(
    visibleCards: List<FileEntry>,
    programmaticSwipe: ProgrammaticSwipeRequest?,
    onProgrammaticSwipeConsumed: () -> Unit,
    onCommitKeep: () -> Unit,
    onCommitQueueDelete: () -> Unit,
    cardContent: @Composable (entry: FileEntry, isActiveCard: Boolean, onZoomStateChanged: (Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val topCard = visibleCards.firstOrNull() ?: return
    val offsetX = remember(topCard.path) { Animatable(0f) }
    var cardWidthPx by remember { mutableFloatStateOf(1000f) }
    var isTopCardZoomed by remember(topCard.path) { mutableStateOf(false) }
    var isCommitting by remember(topCard.path) { mutableStateOf(false) }

    fun commitSwipe(decision: SwipeDecision) {
        if (isCommitting) return
        isCommitting = true
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        scope.launch {
            val targetX = if (decision == SwipeDecision.KEEP) {
                cardWidthPx * 1.45f
            } else {
                -cardWidthPx * 1.45f
            }
            offsetX.animateTo(
                targetValue = targetX,
                animationSpec = tween(durationMillis = 190)
            )
            if (decision == SwipeDecision.KEEP) {
                onCommitKeep()
            } else {
                onCommitQueueDelete()
            }
        }
    }

    LaunchedEffect(programmaticSwipe?.nonce, topCard.path) {
        val request = programmaticSwipe ?: return@LaunchedEffect
        if (request.cardPath == topCard.path) {
            onProgrammaticSwipeConsumed()
            commitSwipe(request.decision)
        }
    }

    val dragProgress = (abs(offsetX.value) / (cardWidthPx * 0.28f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0) cardWidthPx = size.width.toFloat()
            }
    ) {
        visibleCards.asReversed().forEach { entry ->
            val depth = visibleCards.indexOf(entry)
            val isTop = depth == 0

            key(entry.path) {
                if (isTop) {
                    val rotationDeg = (offsetX.value / cardWidthPx.coerceAtLeast(1f)) * 12f
                    val borderColor = when {
                        offsetX.value > 12f -> KeepGreen.copy(alpha = dragProgress * 0.85f)
                        offsetX.value < -12f -> DeleteRed.copy(alpha = dragProgress * 0.85f)
                        else -> Color.Transparent
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(10f)
                            .graphicsLayer {
                                translationX = offsetX.value
                                rotationZ = rotationDeg
                            }
                            .clip(cardShape)
                            .border(
                                width = if (dragProgress > 0.04f) 2.5.dp else 0.dp,
                                color = borderColor,
                                shape = cardShape
                            )
                            .pointerInput(entry.path, isTopCardZoomed, isCommitting) {
                                if (isTopCardZoomed || isCommitting) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        val threshold = cardWidthPx * 0.27f
                                        when {
                                            offsetX.value >= threshold -> commitSwipe(SwipeDecision.KEEP)
                                            offsetX.value <= -threshold -> commitSwipe(SwipeDecision.QUEUE_DELETE)
                                            else -> scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch {
                                            offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        scope.launch {
                                            offsetX.snapTo(offsetX.value + dragAmount)
                                        }
                                    }
                                )
                            }
                    ) {
                        cardContent(entry, true) { zoomed ->
                            isTopCardZoomed = zoomed
                        }

                        // KEEP stamp overlay (right drag)
                        if (offsetX.value > 16f) {
                            SwipeStampPill(
                                text = "KEEP",
                                icon = Icons.Rounded.Check,
                                color = KeepGreen,
                                rotation = -11f,
                                alpha = dragProgress,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(22.dp)
                            )
                        }

                        // DELETE stamp overlay (left drag)
                        if (offsetX.value < -16f) {
                            SwipeStampPill(
                                text = "DELETE",
                                icon = Icons.Rounded.DeleteOutline,
                                color = DeleteRed,
                                rotation = 11f,
                                alpha = dragProgress,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(22.dp)
                            )
                        }
                    }
                } else {
                    val baseScale = 1f - (depth * 0.045f)
                    val interpolatedScale = baseScale + (0.045f * dragProgress)
                    val baseOffsetY = (depth * 24f)
                    val interpolatedOffsetY = baseOffsetY - (24f * dragProgress)
                    val cardAlpha = (1f - (depth * 0.16f) + (0.16f * dragProgress)).coerceIn(0.55f, 1f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex((10 - depth).toFloat())
                            .graphicsLayer {
                                scaleX = interpolatedScale
                                scaleY = interpolatedScale
                                translationY = interpolatedOffsetY
                                alpha = cardAlpha
                            }
                            .clip(cardShape)
                    ) {
                        cardContent(entry, false) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeStampPill(
    text: String,
    icon: ImageVector,
    color: Color,
    rotation: Float,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .rotate(rotation)
            .alpha(alpha),
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(2.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = text,
                color = color,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp
            )
        }
    }
}
