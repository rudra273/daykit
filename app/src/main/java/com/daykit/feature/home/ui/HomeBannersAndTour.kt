@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.daykit.feature.home.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.ditheredGlow
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.isAppInDarkTheme
import com.daykit.core.designsystem.pressScale
import com.daykit.feature.home.domain.HomeSpotlightCard
import com.daykit.feature.home.domain.SpotlightArt
import com.daykit.feature.home.domain.SpotlightCardStyle
import com.daykit.navigation.Routes
import kotlin.math.abs

private val BentoCardShape = RoundedCornerShape(22.dp)
private val BentoSubTileShape = RoundedCornerShape(14.dp)

private fun accentFor(art: SpotlightArt, dark: Boolean): Color = when (art) {
    SpotlightArt.KeyStore -> if (dark) Color(0xFF7D8BFF) else Color(0xFF4F4CE0)
    SpotlightArt.Focus -> if (dark) Color(0xFFFF5C52) else Color(0xFFE53027)
    SpotlightArt.AutoBackup -> if (dark) Color(0xFF47A1FF) else Color(0xFF0070E0)
    SpotlightArt.Tour -> if (dark) Color(0xFF40C8E0) else Color(0xFF0091B5)
    SpotlightArt.AppLock -> if (dark) Color(0xFF47A1FF) else Color(0xFF0070E0)
    SpotlightArt.Dayflow -> if (dark) Color(0xFF9C84FF) else Color(0xFF5E5CE6)
    SpotlightArt.Notes -> if (dark) Color(0xFF4CE0D2) else Color(0xFF009B8A)
    SpotlightArt.FileVault -> if (dark) Color(0xFFC97BFF) else Color(0xFF9838D1)
    SpotlightArt.Habits -> if (dark) Color(0xFF3FD667) else Color(0xFF1F9E43)
    SpotlightArt.Expenses -> if (dark) Color(0xFFFF5E7E) else Color(0xFFE0244D)
    SpotlightArt.Canvas -> if (dark) Color(0xFF64D2FF) else Color(0xFF0088CC)
    SpotlightArt.Scanner -> if (dark) Color(0xFF47A1FF) else Color(0xFF0070E0)
    SpotlightArt.ImageTool -> if (dark) Color(0xFF4CE0D2) else Color(0xFF009B8A)
    SpotlightArt.Reminders -> if (dark) Color(0xFFFFA929) else Color(0xFFD97706)
    SpotlightArt.DeviceManager -> if (dark) Color(0xFF56CFF2) else Color(0xFF0284C7)
    SpotlightArt.Dns -> if (dark) Color(0xFF45D0E6) else Color(0xFF008FA1)
    SpotlightArt.EventLight -> if (dark) Color(0xFFFFD60A) else Color(0xFFC78A00)
}

/**
 * Full-bleed horizontal peek carousel styled in Linear / Nothing architectural Bento:
 * monochrome precision surface, subtle dot-matrix texture, hairline border,
 * miniature UI preview widget, and a clean inline action link.
 */
@Composable
internal fun HomeSpotlightCarousel(
    cards: List<HomeSpotlightCard>,
    onCardClick: (HomeSpotlightCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (cards.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { cards.size })
    val reduceMotion = LocalReduceMotion.current
    val hasMultiple = cards.size > 1

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            key = { index -> cards.getOrNull(index)?.id ?: index },
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = if (hasMultiple) 32.dp else Spacing.lg,
            ),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val card = cards[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val scale = if (reduceMotion) 1f else (1f - 0.025f * abs(pageOffset).coerceIn(0f, 1f))
            val cardModifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            when (card.style) {
                SpotlightCardStyle.ApplePoster -> ApplePosterSpotlightCard(
                    card = card,
                    onClick = { onCardClick(card) },
                    modifier = cardModifier,
                )
                SpotlightCardStyle.LinearBento -> LinearBentoSpotlightCard(
                    card = card,
                    onClick = { onCardClick(card) },
                    modifier = cardModifier,
                )
                SpotlightCardStyle.VibrantGlass -> VibrantGlassSpotlightCard(
                    card = card,
                    onClick = { onCardClick(card) },
                    modifier = cardModifier,
                )
                SpotlightCardStyle.Tonal -> TonalSpotlightCard(
                    card = card,
                    onClick = { onCardClick(card) },
                    modifier = cardModifier,
                )
                SpotlightCardStyle.SplitEditorial -> SplitEditorialSpotlightCard(
                    card = card,
                    onClick = { onCardClick(card) },
                    modifier = cardModifier,
                )
            }
        }

        if (hasMultiple) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cards.indices.forEach { index ->
                    val active = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (active) 18.dp else 5.dp,
                        animationSpec = if (reduceMotion) snap() else tween(200),
                        label = "bentoDotWidth",
                    )
                    val dotColor = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.extendedColors.textTertiary.copy(alpha = 0.35f)
                    }
                    Box(
                        modifier = Modifier
                            .size(width = width, height = 5.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun LinearBentoSpotlightCard(
    card: HomeSpotlightCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isAppInDarkTheme()
    val accent = accentFor(card.art, dark)
    val titleColor = if (dark) Color.White else Color(0xFF111114)
    val subtitleColor = if (dark) Color(0xFFA1A1AA) else Color(0xFF63636A)
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    val cardHeight = 168.dp * fontScale

    LinearBentoSurface(
        accent = accent,
        dark = dark,
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .pressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left column: editorial hook, subtitle & minimal action link
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    val eyebrow = card.tier.eyebrow
                    if (eyebrow != null) {
                        Text(
                            text = eyebrow,
                            color = accent,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = card.title,
                        color = titleColor,
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.35).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = card.subtitle,
                        color = subtitleColor,
                        fontSize = 12.5.sp,
                        lineHeight = 16.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Bottom row: sleek architectural link (zero bulky form buttons)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = card.ctaLabel,
                        color = accent,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Right column: crisp miniature bento widget centered cleanly
            BentoMiniWidget(
                art = card.art,
                accent = accent,
                dark = dark,
            )
        }
    }
}

private data class CardStyleVisual(
    val toolName: String,
    val icon: ImageVector,
    val posterBase: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val lightTint: Color,
    val darkTint: Color,
    val shortCta: String,
)

private fun styleVisualFor(art: SpotlightArt): CardStyleVisual = when (art) {
    SpotlightArt.KeyStore -> CardStyleVisual("Key Store", Icons.Rounded.Key, Color(0xFF16183D), Color(0xFF5E5CE6), Color(0xFF00C0E8), Color(0xFF4C49E8), Color(0xFF06B6D4), Color(0xFFEDEEFF), Color(0xFF232445), "Open")
    SpotlightArt.Focus -> CardStyleVisual("Focus", Icons.Rounded.HourglassTop, Color(0xFF2D1118), Color(0xFFFF453A), Color(0xFFFF9F0A), Color(0xFFFF3B30), Color(0xFFF97316), Color(0xFFFFECEB), Color(0xFF3D1D22), "Try")
    SpotlightArt.AutoBackup -> CardStyleVisual("Backup", Icons.Rounded.CloudUpload, Color(0xFF0E223A), Color(0xFF0A84FF), Color(0xFF00C8B3), Color(0xFF0070E0), Color(0xFF00C8B3), Color(0xFFE7F3FF), Color(0xFF172C42), "Set up")
    SpotlightArt.Tour -> CardStyleVisual("DayKit Tour", Icons.Rounded.Explore, Color(0xFF0C2530), Color(0xFF00C0E8), Color(0xFF30D158), Color(0xFF0088FF), Color(0xFF00C8B3), Color(0xFFE6F8FC), Color(0xFF16303A), "Start")
    SpotlightArt.AppLock -> CardStyleVisual("App Lock", Icons.Rounded.Lock, Color(0xFF102042), Color(0xFF0088FF), Color(0xFF5E5CE6), Color(0xFF0070E0), Color(0xFF5E5CE6), Color(0xFFE8F2FF), Color(0xFF192947), "Lock")
    SpotlightArt.Dayflow -> CardStyleVisual("Dayflow", Icons.Rounded.AutoAwesome, Color(0xFF21173F), Color(0xFF7B61FF), Color(0xFFFF375F), Color(0xFF5E5CE6), Color(0xFFEC4899), Color(0xFFF0ECFF), Color(0xFF2B2147), "Plan")
    SpotlightArt.Notes -> CardStyleVisual("Notes", Icons.Rounded.Description, Color(0xFF0E2924), Color(0xFF00C8B3), Color(0xFF0A84FF), Color(0xFF00A896), Color(0xFF0088FF), Color(0xFFE5F9F6), Color(0xFF17332E), "Open")
    SpotlightArt.FileVault -> CardStyleVisual("File Vault", Icons.Rounded.FolderSpecial, Color(0xFF241236), Color(0xFFBF5AF2), Color(0xFF5E5CE6), Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFFF5EBFF), Color(0xFF321E42), "Vault")
    SpotlightArt.Habits -> CardStyleVisual("Habits", Icons.Rounded.TaskAlt, Color(0xFF0F2A1B), Color(0xFF30D158), Color(0xFF00C8B3), Color(0xFF16A34A), Color(0xFF00C8B3), Color(0xFFE6F7EC), Color(0xFF183624), "Start")
    SpotlightArt.Expenses -> CardStyleVisual("Expenses", Icons.Rounded.AccountBalanceWallet, Color(0xFF301221), Color(0xFFFF375F), Color(0xFFFF9F0A), Color(0xFFE11D48), Color(0xFFF97316), Color(0xFFFFEBF0), Color(0xFF3D1C2B), "Track")
    SpotlightArt.Canvas -> CardStyleVisual("Canvas", Icons.Rounded.Widgets, Color(0xFF111427), Color(0xFF64D2FF), Color(0xFFBF5AF2), Color(0xFF2563EB), Color(0xFF9333EA), Color(0xFFECF4FF), Color(0xFF1C2340), "Explore")
    SpotlightArt.Scanner -> CardStyleVisual("Scanner", Icons.Rounded.DocumentScanner, Color(0xFF102238), Color(0xFF0A84FF), Color(0xFF64D2FF), Color(0xFF0284C7), Color(0xFF06B6D4), Color(0xFFE8F5FF), Color(0xFF182D42), "Scan")
    SpotlightArt.ImageTool -> CardStyleVisual("Image Tool", Icons.Rounded.CropRotate, Color(0xFF0E2927), Color(0xFF00C8B3), Color(0xFF34C759), Color(0xFF0D9488), Color(0xFF22C55E), Color(0xFFE6FAF7), Color(0xFF163632), "Open")
    SpotlightArt.Reminders -> CardStyleVisual("Reminders", Icons.Rounded.NotificationsActive, Color(0xFF2E1E0E), Color(0xFFFF9F0A), Color(0xFFFF453A), Color(0xFFEA580C), Color(0xFFF59E0B), Color(0xFFFFF3E6), Color(0xFF3D2A16), "Add")
    SpotlightArt.DeviceManager -> CardStyleVisual("Device Manager", Icons.Rounded.PhoneAndroid, Color(0xFF0E2430), Color(0xFF00C0E8), Color(0xFF5E5CE6), Color(0xFF0284C7), Color(0xFF6366F1), Color(0xFFE7F7FC), Color(0xFF162F3D), "Check")
    SpotlightArt.Dns -> CardStyleVisual("DNS Manager", Icons.Rounded.Dns, Color(0xFF0E262B), Color(0xFF40C8E0), Color(0xFF30D158), Color(0xFF0891B2), Color(0xFF10B981), Color(0xFFE6F9FB), Color(0xFF15343A), "Set up")
    SpotlightArt.EventLight -> CardStyleVisual("Event Light", Icons.Rounded.LightMode, Color(0xFF2B220C), Color(0xFFFFD60A), Color(0xFFFF9500), Color(0xFFD97706), Color(0xFFEAB308), Color(0xFFFFF8E1), Color(0xFF3B3014), "Try")
}

/** Style 1: Apple App Store Editorial Poster with frosted bottom dock bar. */
@Composable
private fun ApplePosterSpotlightCard(
    card: HomeSpotlightCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vis = remember(card.art) { styleVisualFor(card.art) }
    val dark = isAppInDarkTheme()
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    val cardHeight = 168.dp * fontScale
    val shadowMod = if (!dark) {
        Modifier.shadow(8.dp, BentoCardShape, ambientColor = vis.posterBase.copy(alpha = 0.24f), spotColor = vis.posterBase.copy(alpha = 0.34f))
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .then(shadowMod)
            .clip(BentoCardShape)
            .background(vis.posterBase)
            .ditheredGlow(vis.glowPrimary, alpha = 0.52f, center = Offset(0.88f, 0.14f), radius = 0.82f)
            .ditheredGlow(vis.glowSecondary, alpha = 0.30f, center = Offset(0.14f, 0.96f), radius = 0.68f)
            .border(
                0.75.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f))),
                BentoCardShape,
            )
            .pressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp)) {
                card.tier.eyebrow?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = card.title,
                    color = Color.White,
                    fontSize = 22.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Frosted bottom dock bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Color(0xFF0D0F1A).copy(alpha = 0.52f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(15.dp))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentIconTile(icon = vis.icon, accent = vis.glowPrimary, size = 34.dp, iconSize = 19.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = vis.toolName,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.subtitle,
                        color = Color.White.copy(alpha = 0.74f),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(horizontal = 13.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = vis.shortCta,
                        color = Color(0xFF111322),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Style 3: Vibrant Liquid Gradient + Floating Tilted 3D Glass Squircle. */
@Composable
private fun VibrantGlassSpotlightCard(
    card: HomeSpotlightCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vis = remember(card.art) { styleVisualFor(card.art) }
    val dark = isAppInDarkTheme()
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    val cardHeight = 168.dp * fontScale
    val shadowMod = if (!dark) {
        Modifier.shadow(10.dp, BentoCardShape, ambientColor = vis.gradientStart.copy(alpha = 0.28f), spotColor = vis.gradientStart.copy(alpha = 0.36f))
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .then(shadowMod)
            .clip(BentoCardShape)
            .background(Brush.linearGradient(listOf(vis.gradientStart, vis.gradientEnd)))
            .border(
                0.75.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))),
                BentoCardShape,
            )
            .pressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick),
    ) {
        // Large floating tilted frosted glass squircle on the right
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(88.dp)
                .graphicsLayer { rotationZ = -11f }
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.22f))
                .border(1.dp, Color.White.copy(alpha = 0.44f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = vis.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(42.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 112.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                card.tier.eyebrow?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = card.title,
                    color = Color.White,
                    fontSize = 20.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.35).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = card.subtitle,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.5.sp,
                    lineHeight = 16.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = card.ctaLabel,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/** Style 4: Native Tonal Card (Samsung One UI 7 / Apple Health). */
@Composable
private fun TonalSpotlightCard(
    card: HomeSpotlightCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vis = remember(card.art) { styleVisualFor(card.art) }
    val dark = isAppInDarkTheme()
    val accent = accentFor(card.art, dark)
    val bg = if (dark) vis.darkTint else vis.lightTint
    val fg = if (dark) Color.White else Color(0xFF14141A)
    val muted = if (dark) Color.White.copy(alpha = 0.72f) else Color(0xFF14141A).copy(alpha = 0.68f)
    val border = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.05f)
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    val cardHeight = 168.dp * fontScale

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(24.dp))
            .pressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIconTile(icon = vis.icon, accent = vis.glowPrimary, size = 44.dp, iconSize = 24.dp)
                Column(Modifier.weight(1f)) {
                    card.tier.eyebrow?.let { eyebrow ->
                        Text(
                            text = eyebrow,
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = card.title,
                        color = fg,
                        fontSize = 19.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.35).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = card.subtitle,
                    color = muted,
                    fontSize = 13.sp,
                    lineHeight = 17.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = card.ctaLabel,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Style 5: Two-Tone Split Header Card (Spotify / Notion). */
@Composable
private fun SplitEditorialSpotlightCard(
    card: HomeSpotlightCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vis = remember(card.art) { styleVisualFor(card.art) }
    val dark = isAppInDarkTheme()
    val accent = accentFor(card.art, dark)
    val footerBg = if (dark) Color(0xFF2C2C2E) else Color.White
    val footerMuted = if (dark) Color(0xFFAEAEB2) else Color(0xFF6C6C70)
    val border = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    val cardHeight = 168.dp * fontScale
    val shadowMod = if (!dark) {
        Modifier.shadow(6.dp, BentoCardShape, ambientColor = Color(0xFF243048).copy(alpha = 0.12f), spotColor = Color(0xFF243048).copy(alpha = 0.16f))
    } else Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .then(shadowMod)
            .clip(BentoCardShape)
            .border(0.75.dp, border, BentoCardShape)
            .pressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick),
    ) {
        // Vivid gradient top header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.52f)
                .background(Brush.linearGradient(listOf(vis.gradientStart, vis.gradientEnd)))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color.White.copy(alpha = 0.22f))
                    .border(1.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = vis.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                card.tier.eyebrow?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                    )
                }
                Text(
                    text = card.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Clean native card footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.48f)
                .background(footerBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = card.subtitle,
                color = footerMuted,
                fontSize = 12.5.sp,
                lineHeight = 16.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = vis.shortCta,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/**
 * Architectural Linear/Nothing Bento surface: crisp monochrome card base,
 * subtle micro dot-matrix pattern, quiet top-right accent glow (banding-free),
 * and a precision 1dp hairline border.
 */
@Composable
private fun LinearBentoSurface(
    accent: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
    elevatedShadow: Boolean = !dark,
    content: @Composable BoxScope.() -> Unit,
) {
    val bgColor = if (dark) Color(0xFF252529) else Color.White
    val dotColor = if (dark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.055f)
    val borderBrush = if (dark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.06f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.09f)),
        )
    }

    val shadowMod = if (elevatedShadow) {
        Modifier.shadow(
            elevation = 6.dp,
            shape = BentoCardShape,
            ambientColor = Color(0xFF243048).copy(alpha = 0.12f),
            spotColor = Color(0xFF243048).copy(alpha = 0.16f),
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .clip(BentoCardShape)
            .background(bgColor)
            .drawBehind {
                val spacing = 14.dp.toPx()
                val dotRadius = 0.9.dp.toPx()
                var y = spacing * 0.6f
                while (y < size.height) {
                    var x = spacing * 0.6f
                    while (x < size.width) {
                        drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                        x += spacing
                    }
                    y += spacing
                }
            }
            .ditheredGlow(
                color = accent,
                alpha = if (dark) 0.14f else 0.08f,
                center = Offset(0.92f, 0.18f),
                radius = 0.72f,
            )
            .border(width = 1.dp, brush = borderBrush, shape = BentoCardShape),
        content = content,
    )
}

/**
 * Framed miniature bento sub-widget showing a crisp, recognizable micro-UI
 * preview of each DayKit tool inside the Linear Bento card.
 */
@Composable
private fun BentoMiniWidget(
    art: SpotlightArt,
    accent: Color,
    dark: Boolean,
) {
    val subBg = if (dark) Color.White.copy(alpha = 0.055f) else accent.copy(alpha = 0.07f)
    val subBorder = if (dark) Color.White.copy(alpha = 0.12f) else accent.copy(alpha = 0.18f)
    val ink = if (dark) Color.White else Color(0xFF14141A)
    val mutedInk = if (dark) Color.White.copy(alpha = 0.58f) else Color(0xFF14141A).copy(alpha = 0.58f)

    Box(
        modifier = Modifier
            .width(104.dp)
            .height(86.dp)
            .clip(BentoSubTileShape)
            .background(subBg)
            .border(1.dp, subBorder, BentoSubTileShape)
            .padding(8.dp),
    ) {
        when (art) {
            SpotlightArt.KeyStore -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 18.dp, height = 12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accent.copy(alpha = 0.85f)),
                        )
                        Text(
                            text = "AES-256",
                            color = mutedInk,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Column {
                        Text(
                            text = "•••• 4291",
                            color = ink,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                        Text(
                            text = "Hardware bound",
                            color = mutedInk,
                            fontSize = 9.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            SpotlightArt.Focus -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val strokePx = 3.5.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - strokePx, size.height - strokePx)
                            val stroke = Stroke(strokePx, cap = StrokeCap.Round)
                            drawCircle(color = accent.copy(alpha = 0.22f), radius = arcSize.minDimension / 2f, style = stroke)
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = 245f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = stroke,
                            )
                        }
                        Text(
                            text = "25:00",
                            color = ink,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Shorts blocked",
                        color = accent,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            SpotlightArt.AutoBackup -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "3 copies",
                            color = mutedInk,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Zero-knowledge",
                            color = ink,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF30D158)),
                            )
                            Text(
                                text = "Encrypted Drive",
                                color = mutedInk,
                                fontSize = 9.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            SpotlightArt.Tour -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BentoMiniSquircle(Color(0xFF5E5CE6), Icons.Rounded.Key, Modifier.weight(1f).fillMaxHeight())
                        BentoMiniSquircle(Color(0xFFFF453A), Icons.Rounded.HourglassTop, Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BentoMiniSquircle(Color(0xFF30D158), Icons.Rounded.TaskAlt, Modifier.weight(1f).fillMaxHeight())
                        BentoMiniSquircle(Color(0xFFBF5AF2), Icons.Rounded.Widgets, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            SpotlightArt.AppLock -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(3) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (idx == 1) accent else ink.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (idx == 1) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    Column {
                        Text(
                            text = "PIN + Biometric",
                            color = ink,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = "App Shield",
                            color = mutedInk,
                            fontSize = 9.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            SpotlightArt.Dayflow -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "TOMORROW",
                        color = accent,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(Color(0xFF64D2FF) to 0.92f, Color(0xFF30D158) to 0.72f, accent to 0.84f).forEach { (dot, frac) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                                Box(
                                    Modifier
                                        .fillMaxWidth(frac)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(ink.copy(alpha = 0.25f)),
                                )
                            }
                        }
                    }
                }
            }

            SpotlightArt.Notes -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.fillMaxWidth(0.70f).height(4.5.dp).clip(CircleShape).background(accent))
                        Box(Modifier.fillMaxWidth(0.95f).height(3.5.dp).clip(CircleShape).background(ink.copy(alpha = 0.22f)))
                        Box(Modifier.fillMaxWidth(0.82f).height(3.5.dp).clip(CircleShape).background(ink.copy(alpha = 0.18f)))
                        Box(Modifier.fillMaxWidth(0.55f).height(3.5.dp).clip(CircleShape).background(ink.copy(alpha = 0.14f)))
                    }
                    Text(
                        text = "MSK Locked",
                        color = accent,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            SpotlightArt.FileVault -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Brush.linearGradient(listOf(accent, Color(0xFF5E5CE6)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFFFF375F).copy(alpha = 0.72f), accent.copy(alpha = 0.75f)))),
                        )
                    }
                    Text(
                        text = "Chunked AES",
                        color = accent,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            SpotlightArt.Habits -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val strokePx = 3.5.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - strokePx, size.height - strokePx)
                            val stroke = Stroke(strokePx, cap = StrokeCap.Round)
                            drawCircle(color = accent.copy(alpha = 0.22f), radius = arcSize.minDimension / 2f, style = stroke)
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = 290f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = stroke,
                            )
                        }
                        Text(
                            text = "7d",
                            color = ink,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(5) { i ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (i < 4) accent else ink.copy(alpha = 0.16f)),
                            )
                        }
                    }
                }
            }

            SpotlightArt.Expenses -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        listOf(0.45f, 0.72f, 0.56f, 1.0f, 0.68f).forEachIndexed { idx, frac ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(frac)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (idx == 3) accent else ink.copy(alpha = 0.18f)),
                            )
                        }
                    }
                    Text(
                        text = "Local ledger",
                        color = mutedInk,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            SpotlightArt.Canvas -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF0A0D1A)),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val r = size.width * 0.72f
                        val c = Offset(size.width * 0.55f, size.height + r * 0.52f)
                        listOf(
                            Offset(0.18f, 0.22f),
                            Offset(0.42f, 0.16f),
                            Offset(0.76f, 0.28f),
                            Offset(0.28f, 0.44f),
                        ).forEach { pos ->
                            drawCircle(Color.White.copy(alpha = 0.8f), 1.2.dp.toPx(), Offset(size.width * pos.x, size.height * pos.y))
                        }
                        drawCircle(accent.copy(alpha = 0.55f), r + 2.5.dp.toPx(), c)
                        drawCircle(Color(0xFF0A0D1A), r, c)
                        drawCircle(Color.White.copy(alpha = 0.75f), r, c, style = Stroke(1.2.dp.toPx()))
                    }
                    Text(
                        text = "LIVE",
                        color = accent,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    )
                }
            }

            SpotlightArt.Scanner -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Canvas(Modifier.size(42.dp)) {
                        val b = 9.dp.toPx()
                        val pad = 1.5.dp.toPx()
                        val st = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val p = Path().apply {
                            moveTo(pad, pad + b); lineTo(pad, pad); lineTo(pad + b, pad)
                            moveTo(size.width - pad - b, pad); lineTo(size.width - pad, pad); lineTo(size.width - pad, pad + b)
                            moveTo(pad, size.height - pad - b); lineTo(pad, size.height - pad); lineTo(pad + b, size.height - pad)
                            moveTo(size.width - pad - b, size.height - pad); lineTo(size.width - pad, size.height - pad); lineTo(size.width - pad, size.height - pad - b)
                        }
                        drawPath(p, ink.copy(alpha = 0.75f), style = st)
                        drawLine(accent, Offset(4.dp.toPx(), size.height / 2f), Offset(size.width - 4.dp.toPx(), size.height / 2f), 2.dp.toPx(), StrokeCap.Round)
                    }
                    Text(
                        text = "Offline PDF",
                        color = accent,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            SpotlightArt.ImageTool -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CropRotate, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Text("EXIF 0", color = accent, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("GPS stripped", color = ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("Resize · WebP", color = mutedInk, fontSize = 9.sp)
                    }
                }
            }

            SpotlightArt.Reminders -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("08:30", color = ink, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .size(width = 20.dp, height = 11.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Box(Modifier.padding(1.5.dp).size(8.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                    Text("Local alarm", color = mutedInk, fontSize = 9.5.sp)
                }
            }

            SpotlightArt.DeviceManager -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Canvas(Modifier.size(44.dp)) {
                        val strokePx = 4.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val stroke = Stroke(strokePx, cap = StrokeCap.Round)
                        drawCircle(ink.copy(alpha = 0.14f), radius = arcSize.minDimension / 2f, style = stroke)
                        drawArc(accent, -90f, 150f, false, Offset(inset, inset), arcSize, style = stroke)
                        drawArc(Color(0xFF5E5CE6), 75f, 80f, false, Offset(inset, inset), arcSize, style = stroke)
                        drawArc(Color(0xFF30D158), 170f, 55f, false, Offset(inset, inset), arcSize, style = stroke)
                    }
                    Text("Storage & apps", color = mutedInk, fontSize = 9.sp, maxLines = 1)
                }
            }

            SpotlightArt.Dns -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF30D158)))
                    }
                    Column {
                        Text("Private DNS", color = ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("DoT · Ad block", color = mutedInk, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            SpotlightArt.EventLight -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (dark) Color(0xFF14120B) else Color(0xFF1E1A0E))
                        .border(2.5.dp, accent, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.LightMode, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.height(3.dp))
                        Text("Ring light", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoMiniSquircle(
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
    }
}

// ---- Interactive Tour of Utils Sheet ----

private data class TourToolChip(
    val label: String,
    val route: String,
    val icon: ImageVector,
    val accent: Color,
)

private data class TourStep(
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val art: SpotlightArt,
    val highlights: List<String>,
    val quickLinks: List<TourToolChip>,
)

/**
 * Interactive 6-step Tour of DayKit's utilities with matching Linear Bento
 * hero cards, Skip buttons on every step, and one-tap deep links into each tool.
 */
@Composable
internal fun UtilsTourSheet(
    onDismiss: () -> Unit,
    onSkipTour: () -> Unit,
    onFinishTour: () -> Unit,
    onTryTool: (route: String) -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val dark = isAppInDarkTheme()
    val reduceMotion = LocalReduceMotion.current
    val steps = listOf(
        TourStep(
            eyebrow = "WELCOME",
            title = "Meet your 16 tools",
            subtitle = "Private, offline-first toolkit",
            description = "DayKit replaces a dozen ad-filled utility apps with one clean, zero-knowledge toolkit encrypted on your device.",
            art = SpotlightArt.Tour,
            highlights = listOf(
                "Zero-knowledge encryption under your master key",
                "Works offline (except optional Drive backup & weather)",
                "Tap any tool chip on the next steps to try it right away",
            ),
            quickLinks = emptyList(),
        ),
        TourStep(
            eyebrow = "SECURITY SUITE",
            title = "Vaults & App Lock",
            subtitle = "Hardware-bound AES-256 protection",
            description = "Keep passwords, cards, notes, private photos, and sensitive apps protected behind your master key.",
            art = SpotlightArt.KeyStore,
            highlights = listOf(
                "Key Store — passwords, cards, IDs, recovery codes & expiry alerts",
                "App Lock — guard banking, chat & gallery apps behind your PIN",
                "Secure Notes & File Vault — encrypted notes, images, photos & videos",
            ),
            quickLinks = listOf(
                TourToolChip("Key Store", Routes.TOOL_KEYSTORE, Icons.Rounded.Key, accents.indigo),
                TourToolChip("App Lock", Routes.TOOL_APPLOCK, Icons.Rounded.Lock, accents.blue),
                TourToolChip("Notes", Routes.TOOL_NOTES, Icons.Rounded.Description, accents.mint),
                TourToolChip("File Vault", Routes.TOOL_FILEVAULT, Icons.Rounded.FolderSpecial, accents.purple),
            ),
        ),
        TourStep(
            eyebrow = "FOCUS",
            title = "Silence distractions",
            subtitle = "Reclaim your screen time",
            description = "Combine strict lock-ins, daily app limits, weekday routines, a focus timer, and the Short Video Blocker for Reels & Shorts.",
            art = SpotlightArt.Focus,
            highlights = listOf(
                "Lock now — strict irreversible focus sessions when willpower fades",
                "Short Video Blocker — cap or block YouTube Shorts & Instagram Reels",
                "Daily limits & Routines — automatic weekday schedules for app sets",
            ),
            quickLinks = listOf(
                TourToolChip("Open Focus", Routes.TOOL_FOCUS, Icons.Rounded.HourglassTop, accents.red),
            ),
        ),
        TourStep(
            eyebrow = "DAILY FLOW",
            title = "Plan & track your day",
            subtitle = "Today tab + dedicated trackers",
            description = "Plan tomorrow, check in on daily habits, log moods and expenses, and stay ahead of every reminder.",
            art = SpotlightArt.Dayflow,
            highlights = listOf(
                "Dayflow — plan tomorrow, journal, log moods & wellness trackers",
                "Habits — build streaks with reminders & home screen check-in widgets",
                "Expenses & Reminders — track monthly bills & local full-screen alarms",
            ),
            quickLinks = listOf(
                TourToolChip("Dayflow", Routes.TOOL_DAYFLOW, Icons.Rounded.AutoAwesome, accents.indigo),
                TourToolChip("Habits", Routes.TOOL_HABITS, Icons.Rounded.TaskAlt, accents.green),
                TourToolChip("Expenses", Routes.TOOL_EXPENSES, Icons.Rounded.AccountBalanceWallet, accents.pink),
                TourToolChip("Reminders", Routes.TOOL_REMINDERS, Icons.Rounded.NotificationsActive, accents.orange),
            ),
        ),
        TourStep(
            eyebrow = "UTILITIES",
            title = "Smart everyday tools",
            subtitle = "Canvas, Scanner, Image Tool & more",
            description = "Customize your home screen with Glass widgets and live wallpapers, scan receipts to PDF offline, and scrub photo GPS metadata.",
            art = SpotlightArt.Canvas,
            highlights = listOf(
                "Canvas — Glass Weather, Bento Agenda widgets & Orbital Horizon",
                "Document Scanner & Image Tool — offline PDFs, compress & strip EXIF",
                "Device Manager, Editor, DNS Manager & Event Light — always offline",
            ),
            quickLinks = listOf(
                TourToolChip("Canvas", Routes.TOOL_CANVAS, Icons.Rounded.Widgets, accents.purple),
                TourToolChip("Scanner", Routes.TOOL_SCANNER, Icons.Rounded.DocumentScanner, accents.blue),
                TourToolChip("Image Tool", Routes.TOOL_IMAGE, Icons.Rounded.CropRotate, accents.mint),
                TourToolChip("Device", Routes.TOOL_DEVICE_MANAGER, Icons.Rounded.PhoneAndroid, accents.cyan),
                TourToolChip("DNS", Routes.TOOL_DNS, Icons.Rounded.Dns, accents.teal),
                TourToolChip("Event Light", Routes.TOOL_EVENTLIGHT, Icons.Rounded.LightMode, accents.yellow),
            ),
        ),
        TourStep(
            eyebrow = "BACKUP & SECURITY",
            title = "Stay safely backed up",
            subtitle = "Zero-knowledge recovery ready",
            description = "Set up Automatic Encrypted Backup in 3 quick steps and review how DayKit protects every byte on your device.",
            art = SpotlightArt.AutoBackup,
            highlights = listOf(
                "Automatic Backup — encrypts on-device and syncs to Drive on unlock",
                "How Secure Is DayKit? — inspect live security posture in Settings",
                "Replay this tour anytime from the Home ⋮ menu",
            ),
            quickLinks = listOf(
                TourToolChip("Backup & Restore", Routes.SETTINGS_BACKUP, Icons.Rounded.CloudUpload, accents.blue),
                TourToolChip("How Secure Is DayKit?", Routes.SETTINGS_HOW_SECURE, Icons.Rounded.VerifiedUser, accents.green),
            ),
        ),
    )

    var currentIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[currentIndex]
    val stepAccent = accentFor(step.art, dark)
    val isFirst = currentIndex == 0
    val isLast = currentIndex == steps.lastIndex

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Step ${currentIndex + 1} of ${steps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                )
                AppTextButton(
                    text = "Skip tour",
                    color = MaterialTheme.extendedColors.textMuted,
                    onClick = onSkipTour,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                steps.indices.forEach { index ->
                    val active = index <= currentIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) stepAccent else MaterialTheme.extendedColors.divider,
                            )
                            .clickable { currentIndex = index },
                    )
                }
            }

            AnimatedContent(
                targetState = currentIndex,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    }
                },
                label = "tourStepContent",
            ) { index ->
                val page = steps[index]
                val accent = accentFor(page.art, dark)
                val titleColor = if (dark) Color.White else Color(0xFF111114)
                val subColor = if (dark) Color(0xFFA1A1AA) else Color(0xFF63636A)

                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    LinearBentoSurface(
                        accent = accent,
                        dark = dark,
                        elevatedShadow = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = page.eyebrow,
                                    color = accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = page.title,
                                    color = titleColor,
                                    fontSize = 19.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.35).sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = page.subtitle,
                                    color = subColor,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                )
                            }
                            BentoMiniWidget(art = page.art, accent = accent, dark = dark)
                        }
                    }

                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extendedColors.textMuted,
                    )

                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(Spacing.md),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            page.highlights.forEach { line ->
                                Text(
                                    text = "• $line",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    if (page.quickLinks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = "Jump right in",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.extendedColors.textMuted,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                page.quickLinks.forEach { link ->
                                    TourQuickChip(
                                        chip = link,
                                        onClick = { onTryTool(link.route) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (isFirst) {
                    SecondaryButton(
                        text = "Skip",
                        modifier = Modifier.weight(1f),
                        onClick = onSkipTour,
                    )
                } else {
                    SecondaryButton(
                        text = "Back",
                        modifier = Modifier.weight(1f),
                        onClick = { currentIndex = (currentIndex - 1).coerceAtLeast(0) },
                    )
                }
                PrimaryButton(
                    text = when {
                        isFirst -> "Start tour"
                        isLast -> "Finish"
                        else -> "Next"
                    },
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (isLast) {
                            onFinishTour()
                        } else {
                            currentIndex = (currentIndex + 1).coerceAtMost(steps.lastIndex)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TourQuickChip(
    chip: TourToolChip,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(chip.accent.asAccentContainer())
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = chip.icon,
            contentDescription = null,
            tint = chip.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = chip.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
