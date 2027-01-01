package com.nuri.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** True on phones/tablets (touch UI), false on TVs (remote UI). */
val LocalIsPhone = compositionLocalOf { false }

/**
 * Nuri TV design system.
 * Beitar black-yellow identity, layered dark surfaces, gold gradient accents.
 * 10-foot UI: focus is a thick gold ring + spring scale-up, readable from the sofa.
 * Motion is lightweight (scale/alpha/color only, no blur or heavy shadows)
 * so low-powered TV hardware stays fast and zapping never waits on animation.
 */
object NuriColors {
    val Background = Color(0xFF070708)
    val BackgroundDeep = Color(0xFF050506)
    val Surface = Color(0xFF151517)
    val SurfaceRaised = Color(0xFF1C1C1F)
    val SurfaceFocused = Color(0xFF26241C)
    val SurfaceSelected = Color(0xFF332B08)
    val Border = Color(0xFF2B2B2E)
    val BorderSoft = Color(0xFF212124)
    val Yellow = Color(0xFFFFD400)
    val Gold = Color(0xFFFFB800)
    val GoldDeep = Color(0xFFB8860B)
    val YellowDim = Color(0xFFB89A00)
    val TextPrimary = Color(0xFFF7F5EE)
    val TextSecondary = Color(0xFFB9B6AC)
    val TextMuted = Color(0xFF8A877E)
    val Error = Color(0xFFFF6B6B)
    val LiveRed = Color(0xFFFF3B30)

    /** Signature gold gradient for accents, badges and progress. */
    val GoldGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFFFE14D), Yellow, Gold)
    )

    /** Subtle vertical wash behind every screen: warm charcoal into black. */
    val ScreenGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF121110), Background, BackgroundDeep)
    )

    /** Hero backdrop: deep black with a warm gold glow from the top corner. */
    val HeroGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF3A3008), Color(0xFF1A180E), Color(0xFF0B0B0C)),
        start = Offset(0f, 0f),
        end = Offset(900f, 500f)
    )

    /** Subtle radial gold glow from the top corner, layered over the screen wash. */
    val GoldGlow = Brush.radialGradient(
        colors = listOf(Color(0x2EFFD400), Color(0x12FFB800), Color.Transparent),
        center = Offset(1650f, -120f),
        radius = 1050f
    )

    /** Bottom scrim for player OSD and poster overlays. */
    val ScrimGradient = Brush.verticalGradient(
        colors = listOf(Color.Transparent, Color(0xB3000000), Color(0xF2000000))
    )
}

object NuriDimens {
    // Delicate 10-foot scale: a 1080p TV is only ~540dp tall, so every
    // size here is tuned to stay elegant while focus stays unmistakable.
    val ScreenPadding = 22.dp
    val CardRadius = 12.dp
    val ButtonRadius = 10.dp
    val PillRadius = 999.dp
    val FocusBorder = 2.dp
    val CardSpacing = 12.dp
    val SectionSpacing = 18.dp
}

object NuriMotion {
    /** Focus scale: snappy spring, slight overshoot, settles fast. */
    val FocusSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val ColorTween = tween<Color>(durationMillis = 180)
    val ScreenTween = tween<Float>(durationMillis = 260)
}

/** Focusable TV card: spring scale-up, animated gold ring, tonal lift on focus. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = NuriMotion.FocusSpring,
        label = "cardScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) NuriColors.Yellow else NuriColors.BorderSoft,
        animationSpec = NuriMotion.ColorTween,
        label = "cardBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused) NuriColors.SurfaceFocused else NuriColors.Surface,
        animationSpec = NuriMotion.ColorTween,
        label = "cardBg"
    )
    val shape = RoundedCornerShape(NuriDimens.CardRadius)
    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (focused) 10.dp else 1.dp,
                shape = shape,
                ambientColor = Color(0x66FFD400),
                spotColor = Color(0x66FFD400)
            )
            .clip(shape)
            .background(bgColor)
            .background(
                Brush.linearGradient(
                    listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x14000000))
                )
            )
            .border(
                width = if (focused) NuriDimens.FocusBorder else 1.dp,
                color = borderColor,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        content()
    }
}

/**
 * Focusable TV button. Focus fills with the gold gradient and dark text;
 * selected (current nav/category) gets a tonal fill plus an animated
 * gold indicator bar at the leading edge.
 */
@Composable
fun TvButton(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    dashedBorder: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = NuriMotion.FocusSpring,
        label = "buttonScale"
    )
    val textColor by animateColorAsState(
        targetValue = if (focused) Color(0xFF141200) else NuriColors.TextPrimary,
        animationSpec = NuriMotion.ColorTween,
        label = "buttonText"
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(220),
        label = "buttonIndicator"
    )
    val shape = RoundedCornerShape(NuriDimens.ButtonRadius)
    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(
                when {
                    focused -> NuriColors.GoldGradient
                    selected -> Brush.linearGradient(
                        listOf(NuriColors.SurfaceSelected, NuriColors.SurfaceRaised)
                    )
                    else -> Brush.linearGradient(
                        listOf(NuriColors.SurfaceRaised, NuriColors.Surface)
                    )
                }
            )
            .then(
                if (dashedBorder && !focused) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = Color(0xB3FFD400),
                            style = Stroke(
                                width = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(NuriDimens.ButtonRadius.toPx())
                        )
                    }
                } else {
                    Modifier.border(
                        width = if (focused) NuriDimens.FocusBorder else 1.dp,
                        color = when {
                            focused -> NuriColors.Yellow
                            selected -> NuriColors.YellowDim
                            else -> NuriColors.BorderSoft
                        },
                        shape = shape
                    )
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Selected indicator: slim gold bar that fades/slides in.
            Box(
                modifier = Modifier
                    .alpha(indicatorAlpha)
                    .offset(x = if (indicatorAlpha > 0.5f) 0.dp else (-4).dp)
                    .size(width = 3.dp, height = 15.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(NuriColors.GoldGradient)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                color = textColor,
                fontSize = 14.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.1.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

/** Screen title: large, tight, with a short gold rule underneath. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text,
            color = NuriColors.TextPrimary,
            fontSize = 25.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(NuriColors.GoldGradient)
        )
    }
}

/** Section title with a gold accent bar at the leading edge. */
@Composable
fun SectionTitle(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = NuriDimens.SectionSpacing, bottom = 9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 19.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(NuriColors.GoldGradient)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text,
            color = NuriColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
}

/** LIVE badge with a softly pulsing dot. Cheap alpha animation only. */
@Composable
fun LiveBadge(text: String = "LIVE") {
    val transition = rememberInfiniteTransition(label = "livePulse")
    val dotAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveDot"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(NuriDimens.PillRadius))
            .background(NuriColors.GoldGradient)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(dotAlpha)
                .scale(0.75f + dotAlpha * 0.35f)
                .clip(CircleShape)
                .background(Color(0xFF141200))
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text,
            color = Color(0xFF141200),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp
        )
    }
}

/** Slim gold progress bar (EPG programme progress, continue watching). */
@Composable
fun NuriProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 5.dp) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Color(0xFF2E2C26))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(NuriColors.GoldGradient)
        )
    }
}

/** Shimmering skeleton block for loading states. Alpha/offset only, no blur. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, radius: Dp = NuriDimens.CardRadius) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(NuriColors.Surface)
            .border(1.dp, NuriColors.BorderSoft, RoundedCornerShape(radius))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .fillMaxHeight()
                .offset(x = (shift * 220).dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0x14FFD400), Color.Transparent)
                    )
                )
        )
    }
}

/** Row of skeleton cards shown while content loads. */
@Composable
fun SkeletonRow(cards: Int = 3, cardHeight: Dp = 78.dp) {
    Row(modifier = Modifier.fillMaxWidth()) {
        repeat(cards) { index ->
            ShimmerBox(
                modifier = Modifier
                    .weight(1f)
                    .height(cardHeight)
            )
            if (index < cards - 1) Spacer(Modifier.width(NuriDimens.CardSpacing))
        }
    }
}

/** Gold gradient text style for the wordmark. */
val GoldTextStyle: TextStyle
    get() = TextStyle(
        brush = NuriColors.GoldGradient,
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.4).sp,
        textDirection = TextDirection.Ltr
    )

/**
 * Premium wordmark: "Nuri" in gold extra-bold, "TV" in warm white light
 * with wide tracking, thin gold rule. Always left-to-right, even inside
 * the Hebrew RTL UI, so it never reads "TV Nuri". No emoji.
 */
@Composable
fun NuriWordmark(fontSize: androidx.compose.ui.unit.TextUnit = 22.sp) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nuri", style = GoldTextStyle, fontSize = fontSize, maxLines = 1)
                Spacer(Modifier.width(7.dp))
                Text(
                    "TV",
                    color = NuriColors.TextPrimary,
                    fontSize = fontSize,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 3.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(NuriColors.GoldGradient)
            )
        }
    }
}
