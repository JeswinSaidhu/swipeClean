package com.local.swipeclean.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.theme.DeleteRed
import com.local.swipeclean.ui.theme.KeepGreen
import com.local.swipeclean.ui.theme.WarningAmber

/**
 * Refined Apple/Google status capsule strip:
 * Uses soft tonal surfaces and crisp status indicator dots instead of heavy bordered boxes.
 */
@Composable
fun StatusPillBar(
    hasAllFilesAccess: Boolean,
    shizukuStatus: ShizukuStatus,
    onRequestAllFilesAccess: () -> Unit,
    onShizukuAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatusCapsule(
            title = "All Files",
            subtitle = if (hasAllFilesAccess) "Granted" else "Tap to grant",
            dotColor = if (hasAllFilesAccess) KeepGreen else WarningAmber,
            isActionNeeded = !hasAllFilesAccess,
            onClick = onRequestAllFilesAccess,
            modifier = Modifier.weight(1f)
        )

        val (shizukuSubtitle, shizukuDot, needsAction) = when (shizukuStatus) {
            ShizukuStatus.CONNECTED -> Triple("Connected", KeepGreen, false)
            ShizukuStatus.BINDING -> Triple("Connecting…", WarningAmber, false)
            ShizukuStatus.PERMISSION_REQUIRED -> Triple("Grant access", WarningAmber, true)
            ShizukuStatus.DISCONNECTED -> Triple("Stopped", DeleteRed, true)
            ShizukuStatus.NOT_RUNNING -> Triple("Not running", DeleteRed, true)
            ShizukuStatus.NOT_INSTALLED -> Triple("Not installed", DeleteRed, true)
        }

        StatusCapsule(
            title = "Shizuku",
            subtitle = shizukuSubtitle,
            dotColor = shizukuDot,
            isActionNeeded = needsAction,
            onClick = onShizukuAction,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatusCapsule(
    title: String,
    subtitle: String,
    dotColor: Color,
    isActionNeeded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isActionNeeded) {
        dotColor.copy(alpha = 0.11f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        tonalElevation = if (isActionNeeded) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActionNeeded) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isActionNeeded) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ShizukuDisconnectedBanner(
    shizukuStatus: ShizukuStatus,
    wasEverConnected: Boolean,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showBanner = (wasEverConnected && shizukuStatus != ShizukuStatus.CONNECTED && shizukuStatus != ShizukuStatus.BINDING) ||
        shizukuStatus == ShizukuStatus.DISCONNECTED

    if (!showBanner) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Shizuku stopped. Standard folders still work; restart Shizuku for Android/data & obb.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onReconnect) {
                Text(
                    text = "Retry",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
