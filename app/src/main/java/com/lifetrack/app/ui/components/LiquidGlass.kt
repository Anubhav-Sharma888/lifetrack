package com.lifetrack.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifetrack.app.ui.AlmanacType
import com.lifetrack.app.ui.almanacColors

/** Ambient light halo descriptor for [LiquidGlassCanvas]. Positions are 0..1 relative to viewport. */
data class AmbientOrb(
    val xFraction: Float,
    val yFraction: Float,
    val radiusFraction: Float,
    val color: Color,
    val alphaDark: Float = 0.22f,
    val alphaLight: Float = 0.16f
)

/**
 * Full-bleed OLED Dark / Porcelain Light canvas with soft radial nebula illumination behind
 * translucent Liquid Glass surfaces so cards naturally refract atmospheric color.
 */
@Composable
fun LiquidGlassCanvas(
    modifier: Modifier = Modifier,
    orbs: List<AmbientOrb> = defaultTodayOrbs(),
    content: @Composable BoxScope.() -> Unit
) {
    val almanac = almanacColors()
    val bgColor = MaterialTheme.colorScheme.background
    val isDark = almanac.isDark
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawWithCache {
                // Pre-compute radial nebula brushes once per viewport size / theme / orb change
                // instead of reallocating gradients on every scroll frame.
                val cachedOrbs = orbs.map { orb ->
                    val alpha = if (isDark) orb.alphaDark else orb.alphaLight
                    val center = Offset(size.width * orb.xFraction, size.height * orb.yFraction)
                    val radius = (size.minDimension * orb.radiusFraction).coerceAtLeast(1f)
                    val brush = Brush.radialGradient(
                        colors = listOf(
                            orb.color.copy(alpha = alpha),
                            orb.color.copy(alpha = alpha * 0.35f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    )
                    Triple(brush, center, radius)
                }
                onDrawBehind {
                    for ((brush, center, radius) in cachedOrbs) {
                        drawCircle(brush = brush, radius = radius, center = center)
                    }
                }
            },
        content = content
    )
}

@Composable
fun defaultTodayOrbs(): List<AmbientOrb> {
    val a = almanacColors()
    return listOf(
        AmbientOrb(0.10f, 0.04f, 0.72f, a.emerald, 0.24f, 0.18f),
        AmbientOrb(0.88f, 0.24f, 0.62f, a.sapphire, 0.16f, 0.12f),
        AmbientOrb(0.45f, 0.80f, 0.65f, a.gold, 0.11f, 0.10f)
    )
}

@Composable
fun goalsAmbientOrbs(): List<AmbientOrb> {
    val a = almanacColors()
    return listOf(
        AmbientOrb(0.12f, 0.06f, 0.72f, a.sapphire, 0.24f, 0.17f),
        AmbientOrb(0.88f, 0.34f, 0.64f, a.amethyst, 0.18f, 0.12f),
        AmbientOrb(0.32f, 0.82f, 0.60f, a.emerald, 0.14f, 0.10f)
    )
}

@Composable
fun analyticsAmbientOrbs(): List<AmbientOrb> {
    val a = almanacColors()
    return listOf(
        AmbientOrb(0.14f, 0.05f, 0.72f, a.amethyst, 0.22f, 0.15f),
        AmbientOrb(0.86f, 0.26f, 0.65f, a.emerald, 0.18f, 0.14f),
        AmbientOrb(0.42f, 0.80f, 0.62f, a.sapphire, 0.15f, 0.12f)
    )
}

@Composable
fun activitiesAmbientOrbs(): List<AmbientOrb> {
    val a = almanacColors()
    return listOf(
        AmbientOrb(0.14f, 0.05f, 0.70f, a.gold, 0.22f, 0.16f),
        AmbientOrb(0.88f, 0.34f, 0.62f, a.emerald, 0.16f, 0.12f),
        AmbientOrb(0.35f, 0.80f, 0.62f, a.amethyst, 0.14f, 0.10f)
    )
}

@Composable
fun trophiesAmbientOrbs(): List<AmbientOrb> {
    val a = almanacColors()
    return listOf(
        AmbientOrb(0.16f, 0.06f, 0.74f, a.gold, 0.25f, 0.17f),
        AmbientOrb(0.86f, 0.36f, 0.68f, a.amethyst, 0.20f, 0.13f),
        AmbientOrb(0.34f, 0.84f, 0.60f, a.emerald, 0.15f, 0.10f)
    )
}

/**
 * Tactile Liquid Glass card with frosted translucent body, top-lit gradient specular rim,
 * and optional semantic accent tint/border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    tint: Color? = null,
    rimAccent: Color? = null,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val almanac = almanacColors()
    val container = tint ?: almanac.glassSurface
    val rimBrush = if (rimAccent != null) {
        Brush.verticalGradient(
            listOf(rimAccent.copy(alpha = 0.68f), rimAccent.copy(alpha = 0.24f))
        )
    } else {
        Brush.verticalGradient(
            listOf(almanac.glassRimTop, almanac.glassRimBottom)
        )
    }
    val innerGlowBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (almanac.isDark) 0.07f else 0.55f),
            Color.Transparent
        )
    )
    val baseModifier = modifier
        .clip(shape)
        .background(container, shape)
        .background(innerGlowBrush, shape)
        .border(BorderStroke(borderWidth, rimBrush), shape)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)

    Column(modifier = baseModifier, content = content)
}

/**
 * Studio-lit 3D glass sphere emblem rendered natively on Compose Canvas with:
 * soft ambient aura, off-center 3D radial shading, top-left specular softbox gloss,
 * bottom bounce-light rim, and crisp centered content.
 */
@Composable
fun StudioOrb3D(
    size: Dp,
    topColor: Color,
    midColor: Color,
    deepColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clearAndSetSemantics {}
                .drawWithCache {
                    val r = this.size.minDimension / 2f
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val auraCenter = Offset(center.x, center.y + r * 0.14f)
                    val auraRadius = r * 1.38f
                    val auraBrush = Brush.radialGradient(
                        colors = listOf(midColor.copy(alpha = 0.42f), Color.Transparent),
                        center = auraCenter,
                        radius = auraRadius
                    )
                    val sphereBrush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to topColor,
                            0.55f to midColor,
                            1.0f to deepColor
                        ),
                        center = Offset(center.x - r * 0.28f, center.y - r * 0.30f),
                        radius = r * 1.35f
                    )
                    val bounceBrush = Brush.radialGradient(
                        colors = listOf(topColor.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(center.x + r * 0.12f, center.y + r * 0.62f),
                        radius = r * 0.72f
                    )
                    val glossW = r * 0.96f
                    val glossH = r * 0.48f
                    val glossTopLeft = Offset(center.x - glossW * 0.54f, center.y - r * 0.82f)
                    val glossSize = Size(glossW, glossH)
                    val glossBrush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.70f), Color.Transparent),
                        startY = center.y - r * 0.84f,
                        endY = center.y - r * 0.20f
                    )
                    val rimBrush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.10f))
                    )
                    val rimStroke = Stroke(width = 1.4.dp.toPx())
                    onDrawBehind {
                        drawCircle(brush = auraBrush, radius = auraRadius, center = auraCenter)
                        drawCircle(brush = sphereBrush, radius = r, center = center)
                        drawCircle(brush = bounceBrush, radius = r * 0.94f, center = center)
                        drawOval(brush = glossBrush, topLeft = glossTopLeft, size = glossSize)
                        drawCircle(brush = rimBrush, radius = (r - 1f).coerceAtLeast(1f), center = center, style = rimStroke)
                    }
                }
        )
        content()
    }
}

/**
 * Apple-Watch-inspired luminous progress ring with soft colored outer glow, gradient arc,
 * rounded stroke caps, and centered mono metric.
 */
@Composable
fun GlowingProgressRing(
    progress: Float,
    startColor: Color,
    endColor: Color,
    centerText: String,
    modifier: Modifier = Modifier,
    size: Dp = 70.dp,
    strokeWidth: Dp = 6.5.dp,
    centerTextColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val almanac = almanacColors()
    val clamped = progress.coerceIn(0f, 1f)
    val isDark = almanac.isDark
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clearAndSetSemantics {}
                .drawWithCache {
                    val strokePx = strokeWidth.toPx()
                    val inset = strokePx / 2f + 2.dp.toPx()
                    val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
                    val topLeft = Offset(inset, inset)
                    val trackColor = if (isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
                    val trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val auraColor = startColor.copy(alpha = if (isDark) 0.34f else 0.22f)
                    val auraStroke = Stroke(width = strokePx * 1.85f, cap = StrokeCap.Round)
                    val arcBrush = Brush.sweepGradient(
                        0.0f to startColor,
                        0.5f to endColor,
                        1.0f to startColor
                    )
                    val sweep = 360f * clamped
                    onDrawBehind {
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = trackStroke
                        )
                        if (clamped > 0.001f) {
                            drawArc(
                                color = auraColor,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = auraStroke
                            )
                            drawArc(
                                brush = arcBrush,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = trackStroke
                            )
                        }
                    }
                }
        )
        Text(
            text = centerText,
            style = AlmanacType.monoData,
            fontWeight = FontWeight.Bold,
            fontSize = if (size >= 68.dp) 16.sp else 12.sp,
            color = centerTextColor
        )
    }
}

/** Sleek pill progress bar with horizontal luminous gradient fill. */
@Composable
fun LuminousProgressBar(
    progress: Float,
    startColor: Color,
    endColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val almanac = almanacColors()
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(if (almanac.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f))
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped.coerceAtLeast(0.03f))
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(startColor, endColor)))
            )
        }
    }
}

/** Translucent tinted Liquid Glass pill badge with matching hairline rim. */
@Composable
fun GlassPillBadge(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val almanac = almanacColors()
    Surface(
        modifier = modifier.heightIn(min = 24.dp),
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = if (almanac.isDark) 0.17f else 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f))
    ) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = AlmanacType.monoCaption,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Compact floating glass pill container for top-bar contextual icon utilities. */
@Composable
fun GlassUtilityPill(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val almanac = almanacColors()
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(almanac.glassSurfaceElevated, shape)
            .border(
                BorderStroke(1.dp, Brush.verticalGradient(listOf(almanac.glassRimTop, almanac.glassRimBottom))),
                shape
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

data class GlassNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color
)

/**
 * Floating 5-tab Liquid Glass Pill Dock inspired by Kole Jain's floating glass navigation:
 * rounded capsule suspended cleanly above the system navigation bar with specular top rim
 * and glowing active glass lens behind the selected tab.
 */
@Composable
fun FloatingLiquidGlassDock(
    destinations: List<GlassNavDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val almanac = almanacColors()
    val dockShape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = dockShape,
            color = almanac.glassDock,
            shadowElevation = if (almanac.isDark) 12.dp else 8.dp,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(almanac.glassRimTop, almanac.glassRimBottom))
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { dest ->
                    val isSelected = currentRoute == dest.route
                    val pillShape = RoundedCornerShape(999.dp)
                    val activeBg = if (isSelected) {
                        if (almanac.isDark) Color.White.copy(alpha = 0.13f) else dest.accent.copy(alpha = 0.14f)
                    } else Color.Transparent
                    val iconTint = if (isSelected) dest.accent else MaterialTheme.colorScheme.onSurfaceVariant
                    val textTint = if (isSelected) {
                        if (almanac.isDark) Color.White else dest.accent
                    } else MaterialTheme.colorScheme.onSurfaceVariant

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(pillShape)
                            .background(activeBg, pillShape)
                            .then(
                                if (isSelected) Modifier.border(
                                    BorderStroke(
                                        1.dp,
                                        Brush.verticalGradient(listOf(almanac.glassRimTop, Color.Transparent))
                                    ),
                                    pillShape
                                ) else Modifier
                            )
                            .semantics(mergeDescendants = true) {
                                this.selected = isSelected
                                contentDescription = dest.label
                            }
                            .clickable(role = Role.Tab) { onSelect(dest.route) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
