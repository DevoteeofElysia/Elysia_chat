package io.github.devoteeofelysia.companion.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.R

/**
 * 水晶花境统一背景：纵向三段柔彩渐变 + 径向柔光晕 + 淡雅水晶菱面/星芒矢量水印。
 */
@Composable
fun ElysiaBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(palette.backdropGradient))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 右上冰蓝/紫微光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.glowBlue, Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.14f),
                    radius = w * 0.65f,
                ),
                center = Offset(w * 0.86f, h * 0.14f),
                radius = w * 0.65f,
            )
            // 左中樱粉柔光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.glowPink, Color.Transparent),
                    center = Offset(w * 0.12f, h * 0.38f),
                    radius = w * 0.72f,
                ),
                center = Offset(w * 0.12f, h * 0.38f),
                radius = w * 0.72f,
            )
            // 右下星海紫光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.glowPurple, Color.Transparent),
                    center = Offset(w * 0.82f, h * 0.78f),
                    radius = w * 0.70f,
                ),
                center = Offset(w * 0.82f, h * 0.78f),
                radius = w * 0.70f,
            )

            // 右上角棱面水晶水印
            rotate(degrees = 14f, pivot = Offset(w * 0.88f, h * 0.16f)) {
                drawCrystalPrism(
                    center = Offset(w * 0.88f, h * 0.16f),
                    radius = 24.dp.toPx(),
                    color = palette.watermarkPink,
                )
            }
            // 左中四角星芒水印
            rotate(degrees = -12f, pivot = Offset(w * 0.08f, h * 0.42f)) {
                drawFourPointStar(
                    center = Offset(w * 0.08f, h * 0.42f),
                    radius = 12.dp.toPx(),
                    color = palette.watermarkBlue,
                )
            }
            // 右下角四角星芒水印
            rotate(degrees = 22f, pivot = Offset(w * 0.89f, h * 0.82f)) {
                drawFourPointStar(
                    center = Offset(w * 0.89f, h * 0.82f),
                    radius = 15.dp.toPx(),
                    color = palette.watermarkPink,
                )
            }
        }
        content()
    }
}

private fun DrawScope.drawCrystalPrism(center: Offset, radius: Float, color: Color) {
    val top = Offset(center.x, center.y - radius)
    val left = Offset(center.x - radius * 0.72f, center.y - radius * 0.22f)
    val right = Offset(center.x + radius * 0.72f, center.y - radius * 0.22f)
    val bottom = Offset(center.x, center.y + radius)
    val mid = Offset(center.x, center.y + radius * 0.05f)

    val path = Path().apply {
        moveTo(top.x, top.y)
        lineTo(right.x, right.y)
        lineTo(bottom.x, bottom.y)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(path, color = color.copy(alpha = color.alpha * 0.65f))
    drawPath(path, color = color, style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round))
    drawLine(color, left, mid, strokeWidth = 1.dp.toPx())
    drawLine(color, mid, right, strokeWidth = 1.dp.toPx())
    drawLine(color, top, bottom, strokeWidth = 0.9.dp.toPx())
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

/** 带粉紫冰蓝虹彩渐变光环的爱莉希雅头像。 */
@Composable
fun ElysiaAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    ringWidth: Dp = 2.dp,
    showOnlineDot: Boolean = false,
) {
    val palette = LocalElysiaPalette.current
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.linearGradient(palette.avatarRingColors))
                .padding(ringWidth)
        ) {
            Image(
                painter = painterResource(R.drawable.avatar),
                contentDescription = "爱莉希雅",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.27f).coerceAtLeast(8.dp))
                    .clip(CircleShape)
                    .background(palette.onlineDot)
                    .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }
    }
}

/** 统一顶部栏：毛玻璃感柔色底 + 居中主副标题 + 两侧圆润按钮槽。 */
@Composable
fun ElysiaTopBar(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    centerContent: (@Composable () -> Unit)? = null,
) {
    val palette = LocalElysiaPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.topBarGlass)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 12.dp)
        ) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                leading?.invoke()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp)
            ) {
                if (centerContent != null) {
                    centerContent()
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing?.invoke()
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.topBarBorder)
    }
}

/** 顶栏圆角图标按钮底槽。 */
@Composable
fun ElysiaIconChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable BoxScope.(Color) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val bg = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        palette.iconChipBg
    }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(palette.iconChipTint)
    }
}

/** 磨砂水晶卡片容器（支持可选左侧渐变强调竖条）。 */
@Composable
fun ElysiaGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val shape = RoundedCornerShape(18.dp)
    val baseModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Surface(
        modifier = baseModifier,
        shape = shape,
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        tonalElevation = 0.dp,
    ) {
        if (accentColor != null) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(accentColor)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(contentPadding),
                    content = content,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/** 胶囊小标签徽章。 */
@Composable
fun ElysiaPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** 粉紫渐变胶囊主按钮（用于顶栏动作、页内主要按钮）。 */
@Composable
fun ElysiaGradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    horizontalPadding: Dp = 14.dp,
    verticalPadding: Dp = 7.dp,
) {
    val brush = if (enabled) {
        Brush.linearGradient(listOf(PinkPrimary, IrisPurple))
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            )
        )
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/** 纯 Compose Canvas 绘制的轻量化矢量图标集，零外部图标库依赖。 */
object ElysiaIcons {

    @Composable
    fun Menu(tint: Color, modifier: Modifier = Modifier.size(19.dp)) {
        Canvas(modifier = modifier) {
            val s = 1.9.dp.toPx()
            drawLine(tint, Offset(size.width * 0.16f, size.height * 0.28f), Offset(size.width * 0.76f, size.height * 0.28f), s, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.16f, size.height * 0.50f), Offset(size.width * 0.60f, size.height * 0.50f), s, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.16f, size.height * 0.72f), Offset(size.width * 0.76f, size.height * 0.72f), s, StrokeCap.Round)
            drawCircle(tint, radius = 1.8.dp.toPx(), center = Offset(size.width * 0.80f, size.height * 0.50f))
        }
    }

    @Composable
    fun Back(tint: Color, modifier: Modifier = Modifier.size(19.dp)) {
        Canvas(modifier = modifier) {
            val path = Path().apply {
                moveTo(size.width * 0.64f, size.height * 0.22f)
                lineTo(size.width * 0.34f, size.height * 0.50f)
                lineTo(size.width * 0.64f, size.height * 0.78f)
            }
            drawPath(path, tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    @Composable
    fun Speaker(enabled: Boolean, tint: Color, modifier: Modifier = Modifier.size(19.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            val body = Path().apply {
                moveTo(size.width * 0.12f, size.height * 0.38f)
                lineTo(size.width * 0.30f, size.height * 0.38f)
                lineTo(size.width * 0.50f, size.height * 0.20f)
                lineTo(size.width * 0.50f, size.height * 0.80f)
                lineTo(size.width * 0.30f, size.height * 0.62f)
                lineTo(size.width * 0.12f, size.height * 0.62f)
                close()
            }
            drawPath(body, tint.copy(alpha = if (enabled) 0.22f else 0.1f))
            drawPath(body, tint, style = Stroke(stroke, join = StrokeJoin.Round))
            if (enabled) {
                drawArc(
                    color = tint,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.44f, size.height * 0.29f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.30f, size.height * 0.42f),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = tint,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.48f, size.height * 0.17f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.42f, size.height * 0.66f),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            } else {
                drawLine(
                    tint,
                    Offset(size.width * 0.64f, size.height * 0.36f),
                    Offset(size.width * 0.88f, size.height * 0.64f),
                    stroke,
                    StrokeCap.Round,
                )
                drawLine(
                    tint,
                    Offset(size.width * 0.88f, size.height * 0.36f),
                    Offset(size.width * 0.64f, size.height * 0.64f),
                    stroke,
                    StrokeCap.Round,
                )
            }
        }
    }

    @Composable
    fun Sparkle(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
        Canvas(modifier = modifier) {
            drawFourPointStar(center, size.minDimension * 0.44f, tint)
        }
    }

    @Composable
    fun Crystal(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
        Canvas(modifier = modifier) {
            drawCrystalPrism(center, size.minDimension * 0.42f, tint)
        }
    }

    @Composable
    fun Chat(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            val path = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.20f)
                lineTo(size.width * 0.78f, size.height * 0.20f)
                quadraticTo(size.width * 0.88f, size.height * 0.20f, size.width * 0.88f, size.height * 0.32f)
                lineTo(size.width * 0.88f, size.height * 0.64f)
                quadraticTo(size.width * 0.88f, size.height * 0.76f, size.width * 0.78f, size.height * 0.76f)
                lineTo(size.width * 0.40f, size.height * 0.76f)
                lineTo(size.width * 0.20f, size.height * 0.88f)
                lineTo(size.width * 0.22f, size.height * 0.76f)
                quadraticTo(size.width * 0.12f, size.height * 0.76f, size.width * 0.12f, size.height * 0.64f)
                lineTo(size.width * 0.12f, size.height * 0.32f)
                quadraticTo(size.width * 0.12f, size.height * 0.20f, size.width * 0.22f, size.height * 0.20f)
                close()
            }
            drawPath(path, tint, style = Stroke(stroke, join = StrokeJoin.Round))
        }
    }

    @Composable
    fun Diary(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            drawRoundRect(
                color = tint,
                topLeft = Offset(size.width * 0.20f, size.height * 0.14f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.62f, size.height * 0.72f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                style = Stroke(stroke),
            )
            drawLine(tint, Offset(size.width * 0.34f, size.height * 0.14f), Offset(size.width * 0.34f, size.height * 0.86f), stroke)
            drawLine(tint, Offset(size.width * 0.46f, size.height * 0.38f), Offset(size.width * 0.70f, size.height * 0.38f), stroke, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.46f, size.height * 0.56f), Offset(size.width * 0.66f, size.height * 0.56f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Bell(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            val path = Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.68f)
                lineTo(size.width * 0.28f, size.height * 0.36f)
                cubicTo(size.width * 0.30f, size.height * 0.18f, size.width * 0.70f, size.height * 0.18f, size.width * 0.72f, size.height * 0.36f)
                lineTo(size.width * 0.76f, size.height * 0.68f)
                lineTo(size.width * 0.84f, size.height * 0.74f)
                lineTo(size.width * 0.16f, size.height * 0.74f)
                close()
            }
            drawPath(path, tint, style = Stroke(stroke, join = StrokeJoin.Round))
            drawLine(tint, Offset(size.width * 0.42f, size.height * 0.84f), Offset(size.width * 0.58f, size.height * 0.84f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Coin(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.6.dp.toPx()
            drawCircle(tint, radius = size.minDimension * 0.38f, style = Stroke(stroke))
            drawLine(tint, Offset(size.width * 0.38f, size.height * 0.36f), Offset(size.width * 0.50f, size.height * 0.50f), stroke, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.62f, size.height * 0.36f), Offset(size.width * 0.50f, size.height * 0.50f), stroke, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.50f, size.height * 0.50f), Offset(size.width * 0.50f, size.height * 0.72f), stroke, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.36f, size.height * 0.56f), Offset(size.width * 0.64f, size.height * 0.56f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Key(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            drawCircle(tint, radius = size.minDimension * 0.18f, center = Offset(size.width * 0.32f, size.height * 0.64f), style = Stroke(stroke))
            drawLine(tint, Offset(size.width * 0.45f, size.height * 0.52f), Offset(size.width * 0.82f, size.height * 0.18f), stroke, StrokeCap.Round)
            drawLine(tint, Offset(size.width * 0.70f, size.height * 0.29f), Offset(size.width * 0.82f, size.height * 0.41f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Settings(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            drawCircle(tint, radius = size.minDimension * 0.15f, style = Stroke(stroke))
            drawCircle(tint, radius = size.minDimension * 0.34f, style = Stroke(stroke))
        }
    }

    @Composable
    fun Info(tint: Color, modifier: Modifier = Modifier.size(17.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.6.dp.toPx()
            drawCircle(tint, radius = size.minDimension * 0.38f, style = Stroke(stroke))
            drawCircle(tint, radius = 1.2.dp.toPx(), center = Offset(size.width * 0.50f, size.height * 0.34f))
            drawLine(tint, Offset(size.width * 0.50f, size.height * 0.46f), Offset(size.width * 0.50f, size.height * 0.68f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Search(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.7.dp.toPx()
            drawCircle(tint, radius = size.minDimension * 0.28f, center = Offset(size.width * 0.44f, size.height * 0.44f), style = Stroke(stroke))
            drawLine(tint, Offset(size.width * 0.64f, size.height * 0.64f), Offset(size.width * 0.86f, size.height * 0.86f), stroke, StrokeCap.Round)
        }
    }

    @Composable
    fun Wave(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
        Canvas(modifier = modifier) {
            val stroke = 1.8.dp.toPx()
            val xs = listOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
            val hs = listOf(0.24f, 0.52f, 0.76f, 0.44f, 0.26f)
            xs.zip(hs).forEach { (x, h) ->
                val half = h * 0.5f
                drawLine(
                    tint,
                    Offset(size.width * x, size.height * (0.5f - half)),
                    Offset(size.width * x, size.height * (0.5f + half)),
                    stroke,
                    StrokeCap.Round,
                )
            }
        }
    }

    @Composable
    fun More(tint: Color, modifier: Modifier = Modifier) {
        Canvas(modifier.size(20.dp)) {
            val r = size.minDimension * 0.095f
            val cy = size.height * 0.5f
            drawCircle(tint, radius = r, center = Offset(size.width * 0.22f, cy))
            drawCircle(tint, radius = r, center = Offset(size.width * 0.50f, cy))
            drawCircle(tint, radius = r, center = Offset(size.width * 0.78f, cy))
        }
    }
}
