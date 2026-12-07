package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.WorkStatus
import com.example.ui.theme.Amber500
import com.example.ui.theme.AvatarColors
import com.example.ui.theme.Coral500
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Violet500
import com.example.ui.viewmodel.DashboardMetrics
import com.example.ui.viewmodel.DepartmentProductivity
import com.google.firebase.Timestamp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun workStatusColor(status: WorkStatus): Color = when (status) {
    WorkStatus.FOCUS -> MaterialTheme.colorScheme.primary
    WorkStatus.ONLINE -> MaterialTheme.colorScheme.secondary
    WorkStatus.MEETING -> Violet500
    WorkStatus.BREAK -> Amber500
    WorkStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
}

@Composable
fun LivePulseBadge(
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.live_badge),
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 9f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_radius",
    )

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.size(14.dp)) {
                drawCircle(
                    color = primaryColor.copy(alpha = pulseAlpha * 0.35f),
                    radius = pulseRadius,
                )
                drawCircle(
                    color = primaryColor,
                    radius = 4.dp.toPx(),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ProductivityGaugeCanvas(
    score: Int,
    target: Int,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 240f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "gauge_sweep",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = 14.dp.toPx()
            val arcDiameter = this.size.minDimension - strokeWidth
            val topLeft = Offset(
                (this.size.width - arcDiameter) / 2f,
                (this.size.height - arcDiameter) / 2f,
            )
            val arcSize = Size(arcDiameter, arcDiameter)

            // Background track
            drawArc(
                color = trackColor,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Foreground gradient arc
            if (animatedSweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(secondaryColor, primaryColor, Emerald400),
                    ),
                    startAngle = 150f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }

            // Target notch marker
            val targetAngleRad = Math.toRadians((150.0 + (target.coerceIn(0, 100) / 100.0) * 240.0))
            val radius = arcDiameter / 2f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val innerR = radius - strokeWidth * 0.7f
            val outerR = radius + strokeWidth * 0.7f
            drawLine(
                color = tertiaryColor,
                start = Offset(
                    cx + (innerR * cos(targetAngleRad)).toFloat(),
                    cy + (innerR * sin(targetAngleRad)).toFloat(),
                ),
                end = Offset(
                    cx + (outerR * cos(targetAngleRad)).toFloat(),
                    cy + (outerR * sin(targetAngleRad)).toFloat(),
                ),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${score}%",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = MonoMetricStyle.fontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = onSurface,
            )
            Text(
                text = "Target $target%",
                style = MonoLabelStyle,
                color = if (score >= target) primaryColor else tertiaryColor,
            )
        }
    }
}

@Composable
fun StatusDistributionBar(
    metrics: DashboardMetrics,
    modifier: Modifier = Modifier,
) {
    val total = (metrics.focusCount + metrics.onlineCount + metrics.meetingCount +
        metrics.breakCount + metrics.offlineCount).coerceAtLeast(1)

    val segments = listOf(
        Triple(WorkStatus.FOCUS, metrics.focusCount, MaterialTheme.colorScheme.primary),
        Triple(WorkStatus.ONLINE, metrics.onlineCount, MaterialTheme.colorScheme.secondary),
        Triple(WorkStatus.MEETING, metrics.meetingCount, Violet500),
        Triple(WorkStatus.BREAK, metrics.breakCount, Amber500),
        Triple(WorkStatus.OFFLINE, metrics.offlineCount, MaterialTheme.colorScheme.outline),
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            var startX = 0f
            val gap = 2.dp.toPx()
            val nonZero = segments.filter { it.second > 0 }
            if (nonZero.isEmpty()) {
                drawRoundRect(
                    color = Color.Gray.copy(alpha = 0.25f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            } else {
                nonZero.forEachIndexed { index, (_, count, color) ->
                    val fraction = count.toFloat() / total.toFloat()
                    val segWidth = (size.width * fraction) - if (index < nonZero.lastIndex) gap else 0f
                    if (segWidth > 0f) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX, 0f),
                            size = Size(segWidth, size.height),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                        startX += segWidth + gap
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            segments.forEach { (status, count, color) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    Text(
                        text = "${status.labelId} $count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun DepartmentProductivityChart(
    departments: List<DepartmentProductivity>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        departments.forEach { dept ->
            val animatedFraction by animateFloatAsState(
                targetValue = (dept.averageScore / 100f).coerceIn(0.05f, 1f),
                animationSpec = tween(550, easing = FastOutSlowInEasing),
                label = "dept_${dept.department}",
            )
            val barColor = when {
                dept.averageScore >= 85 -> Emerald500
                dept.averageScore >= 70 -> Cyan400
                else -> Amber500
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${dept.department} (${dept.memberCount} org)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${dept.averageScore}%",
                        style = MonoLabelStyle,
                        color = barColor,
                    )
                }
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                ) {
                    drawRoundRect(
                        color = trackColor,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = barColor,
                        size = Size(size.width * animatedFraction, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
            }
        }
    }
}

@Composable
fun MemberAvatar(
    name: String,
    colorIndex: Int,
    status: WorkStatus,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    val bgColor = AvatarColors[colorIndex.coerceIn(0, AvatarColors.lastIndex)]
    val statusColor = workStatusColor(status)
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "TM" }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(bgColor.copy(alpha = 0.2f))
                .border(1.5.dp, bgColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = bgColor,
            )
        }
        Box(
            modifier = Modifier
                .size(13.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(statusColor),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionContent: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionContent != null) {
                Spacer(modifier = Modifier.height(4.dp))
                actionContent()
            }
        }
    }
}

fun formatFocusDuration(minutes: Int): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return if (hours > 0) "${hours}j ${mins}m" else "${mins}m"
}

fun formatRelativeTime(timestamp: Timestamp?): String {
    val ts = timestamp ?: return "Baru saja"
    val diffSec = ((System.currentTimeMillis() - ts.toDate().time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Baru saja"
        diffSec < 3600L -> "${diffSec / 60L} mnt lalu"
        diffSec < 86400L -> "${diffSec / 3600L} jam lalu"
        else -> "${diffSec / 86400L} hr lalu"
    }
}

fun priorityColor(priority: String): Color = when (priority) {
    "HIGH" -> Coral500
    "MEDIUM" -> Amber500
    else -> Emerald500
}
