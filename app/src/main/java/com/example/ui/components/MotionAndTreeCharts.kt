package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.CurrencyFormatter
import kotlin.math.roundToInt

data class TreeBranchNode(
    val id: String,
    val label: String,
    val amountPaise: Long,
    val percentage: Float,
    val color: Color,
    val isSelected: Boolean = false
)

/**
 * Smooth Apple-style animated currency counter.
 */
@Composable
fun AnimatedCurrencyText(
    targetPaise: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val targetRupees = (targetPaise / 100L).toInt()
    val animatedRupees by animateIntAsState(
        targetValue = targetRupees,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "currency_counter"
    )
    Text(
        text = CurrencyFormatter.formatPaise(animatedRupees.toLong() * 100L),
        style = style,
        color = color,
        modifier = modifier
    )
}

/**
 * Interactive Horizontal Tree Diagram with animated cubic Bézier curves and flowing motion particles.
 * Branches horizontally from [Root Total Node] on the left to [Category / Mode Nodes] on the right.
 */
@Composable
fun HorizontalExpenseTreeDiagram(
    rootTitle: String,
    rootTotalPaise: Long,
    nodes: List<TreeBranchNode>,
    onNodeClick: (TreeBranchNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayNodes = remember(nodes) { nodes.take(6) }

    var startAnimation by remember { mutableStateOf(false) }
    LaunchedEffect(displayNodes) {
        startAnimation = true
    }

    val branchProgress by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "tree_branch_grow"
    )

    // Subtle flowing pulse along the horizontal tree branches
    val infiniteTransition = rememberInfiniteTransition(label = "tree_flow")
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flow_phase"
    )

    val rowHeight = 46.dp
    val totalHeight = (rowHeight * displayNodes.size.coerceAtLeast(3)).coerceAtLeast(180.dp)

    val rootColor = MaterialTheme.colorScheme.primary
    val branchStrokeColor = MaterialTheme.colorScheme.secondary
    val mutedTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    if (displayNodes.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No activity",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Left Root Node Pill
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .width(104.dp)
                .padding(vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = rootTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                )
                Text(
                    text = CurrencyFormatter.formatCompactPaise(rootTotalPaise),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        // 2. Center Horizontal Cubic Bézier Tree Branches + Flowing Motion Dots
        Canvas(
            modifier = Modifier
                .width(64.dp)
                .fillMaxHeight()
        ) {
            val count = displayNodes.size
            val startX = 0f
            val startY = size.height / 2f
            val endX = size.width * branchProgress.coerceIn(0.05f, 1f)

            val slotHeight = size.height / count.toFloat()

            // Draw root junction dot
            drawCircle(
                color = rootColor,
                radius = 5.dp.toPx(),
                center = Offset(startX + 4.dp.toPx(), startY)
            )

            displayNodes.forEachIndexed { index, node ->
                val targetY = slotHeight * index + slotHeight / 2f
                val currentEndY = startY + (targetY - startY) * branchProgress

                val ctrl1X = size.width * 0.48f
                val ctrl1Y = startY
                val ctrl2X = size.width * 0.52f
                val ctrl2Y = currentEndY

                val path = Path().apply {
                    moveTo(startX + 4.dp.toPx(), startY)
                    cubicTo(ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, endX - 4.dp.toPx(), currentEndY)
                }

                val strokeThickness = if (node.isSelected) {
                    3.5.dp.toPx()
                } else {
                    (1.5f + (node.percentage / 100f) * 2.5f).dp.toPx()
                }

                val lineColor = if (node.isSelected) {
                    rootColor
                } else {
                    branchStrokeColor.copy(alpha = 0.65f)
                }

                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = strokeThickness, cap = StrokeCap.Round)
                )

                // Animated flowing energy particle along the cubic Bézier curve
                val t = ((flowPhase + index * 0.17f) % 1f) * branchProgress
                val u = 1f - t
                val p0x = startX + 4.dp.toPx()
                val p0y = startY
                val p3x = endX - 4.dp.toPx()
                val p3y = currentEndY

                val dotX = (u * u * u * p0x) +
                    (3f * u * u * t * ctrl1X) +
                    (3f * u * t * t * ctrl2X) +
                    (t * t * t * p3x)
                val dotY = (u * u * u * p0y) +
                    (3f * u * u * t * ctrl1Y) +
                    (3f * u * t * t * ctrl2Y) +
                    (t * t * t * p3y)

                drawCircle(
                    color = node.color,
                    radius = if (node.isSelected) 4.dp.toPx() else 2.8.dp.toPx(),
                    center = Offset(dotX, dotY)
                )

                // End leaf node connector dot
                drawCircle(
                    color = if (node.isSelected) rootColor else mutedTrackColor,
                    radius = 3.5.dp.toPx(),
                    center = Offset(p3x, p3y)
                )
            }
        }

        // 3. Right Branch Leaf Bars (Horizontal Proportional Bars)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            displayNodes.forEach { node ->
                TreeLeafNodeRow(
                    node = node,
                    progress = branchProgress,
                    onClick = { onNodeClick(node) }
                )
            }
        }
    }
}

@Composable
private fun TreeLeafNodeRow(
    node: TreeBranchNode,
    progress: Float,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (node.isSelected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "leaf_scale"
    )

    val barWidthFraction = ((node.percentage / 100f).coerceIn(0.08f, 1f) * progress).coerceIn(0.05f, 1f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        color = if (node.isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        shape = RoundedCornerShape(12.dp),
        border = if (node.isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Horizontal proportional fill bar inside the leaf pill
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(barWidthFraction)
                    .background(
                        node.color.copy(alpha = if (node.isSelected) 0.28f else 0.20f)
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(node.color)
                    )
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (node.isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = "${CurrencyFormatter.formatCompactPaise(node.amountPaise)} • ${node.percentage.roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Motion Graphic: Visualizes two incoming notification nodes (UPI + Bank SMS)
 * gliding toward the center and fusing into a single merged transaction orb.
 */
@Composable
fun Merge90sMotionGraphic(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "merge_90s_motion")
    val mergeProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "merge_cycle"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        val centerY = size.height / 2f
        val centerX = size.width / 2f
        val maxSpread = size.width * 0.34f

        // From 0.0 -> 0.65 nodes converge to center; 0.65 -> 1.0 merged pulse radiates
        val convergeT = (mergeProgress / 0.65f).coerceIn(0f, 1f)
        val currentOffset = maxSpread * (1f - convergeT)

        // Left track & Right track guide lines
        drawLine(
            color = tertiaryColor.copy(alpha = 0.35f),
            start = Offset(centerX - maxSpread, centerY),
            end = Offset(centerX + maxSpread, centerY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Left Orb (UPI App)
        drawCircle(
            color = secondaryColor,
            radius = 11.dp.toPx(),
            center = Offset(centerX - currentOffset, centerY)
        )

        // Right Orb (Bank SMS)
        drawCircle(
            color = primaryColor.copy(alpha = 0.75f),
            radius = 11.dp.toPx(),
            center = Offset(centerX + currentOffset, centerY)
        )

        // Center Merged Pulse Ring when fused
        if (mergeProgress >= 0.60f) {
            val pulseT = ((mergeProgress - 0.60f) / 0.40f).coerceIn(0f, 1f)
            drawCircle(
                color = primaryColor.copy(alpha = (1f - pulseT) * 0.45f),
                radius = (14f + pulseT * 22f).dp.toPx(),
                center = Offset(centerX, centerY)
            )
            drawCircle(
                color = primaryColor,
                radius = 15.dp.toPx(),
                center = Offset(centerX, centerY)
            )
        }
    }
}
