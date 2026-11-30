package dev.sweetlogostudio.app.ui.screen

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.PlayArrow
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/**
 * Apple Games-inspired Home showcase: Hero 2-page slider (Page 0: Active Logo, Page 1: Active
 * Boot Animation) with bottom dotted pagination, plus Libraries quick links below.
 */
@Composable
fun HomeScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    onOpenLogo: () -> Unit = {},
    onOpenAnim: () -> Unit = {},
) {
    val palette = LocalAppPalette.current
    val home = remember(state.entries, state.anims, state.activeAnimId) { homeStateOf(state) }

    SkeletonCrossfade(
        value = if (state.loading) null else home,
        skeleton = {
            Column(
                modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = AppDimens.PageMargin),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Skeleton(Modifier.fillMaxWidth().height(360.dp))
                Skeleton(Modifier.fillMaxWidth().height(90.dp))
            }
        },
    ) { h ->
        val heroPagerState = rememberPagerState(initialPage = 0) { 2 }
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.PageMargin,
                end = AppDimens.PageMargin,
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Hero Spotlight Slider (Page 0 = Active Logo, Page 1 = Active Boot Animation)
            item(key = "hero") {
                val heroShape = RoundedCornerShape(28.dp)
                val heroGradient = if (palette.page == Color.Black) {
                    Brush.verticalGradient(
                        listOf(Color(0xFF3A1219), Color(0xFF1F0A0F), palette.card)
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFEFEF), Color(0xFFF7E4E6), palette.card)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appearOnce(0)
                        .clip(heroShape)
                        .background(heroGradient)
                        .border(AppDimens.Hairline, palette.hairline, heroShape)
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(
                        state = heroPagerState,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (page == 0) onOpenLogo() else onOpenAnim() }
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (page == 0) {
                                LogoShowcase(
                                    logo = h.logo,
                                    viewModel = viewModel,
                                    modifier = Modifier.width(104.dp).aspectRatio(9f / 20f),
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = if (h.logoActive) "ACTIVE BOOTLOADER SPLASH" else "STOCK BOOTLOADER SPLASH",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                    color = palette.textSecondary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = h.logo?.name ?: "Original Logo",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = sourceLine(h.logo),
                                    fontSize = 14.sp,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(16.dp))
                                HeroPillButton(text = "Browse Logos", onClick = onOpenLogo)
                            } else {
                                AnimShowcase(
                                    anim = h.anim,
                                    viewModel = viewModel,
                                    modifier = Modifier.width(104.dp).aspectRatio(9f / 20f),
                                    playing = active && heroPagerState.currentPage == 1,
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = if (h.animActive) "ACTIVE BOOT ANIMATION" else "STOCK BOOT ANIMATION",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                    color = palette.textSecondary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = h.anim?.name ?: "Stock animation",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (h.anim != null) "${h.anim.fps} fps · ${h.anim.frames} frames" else "ROM default plays at boot",
                                    fontSize = 14.sp,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(16.dp))
                                HeroPillButton(text = "Browse Animations", onClick = onOpenAnim)
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    // Bottom dotted pagination
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(2) { idx ->
                            val selected = heroPagerState.currentPage == idx
                            val dotWidth by animateDpAsState(
                                targetValue = if (selected) 18.dp else 6.dp,
                                animationSpec = iosEaseInOut(220),
                                label = "hero-dot-width",
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) palette.ink else palette.textSecondary.copy(alpha = 0.4f)),
                            )
                        }
                    }
                }
            }

            // Quick Links
            item(key = "quick-links") {
                Column(
                    modifier = Modifier.fillMaxWidth().appearOnce(1),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Libraries",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        color = palette.textPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        QuickLibCard(
                            title = "Logos",
                            count = "${state.entries.size}",
                            icon = Icons.Rounded.Brush,
                            onClick = onOpenLogo,
                            modifier = Modifier.weight(1f),
                        )
                        QuickLibCard(
                            title = "Animations",
                            count = "${state.anims.size}",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = onOpenAnim,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroPillButton(text: String, onClick: () -> Unit) {
    val palette = LocalAppPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(palette.ink.copy(alpha = 0.14f))
            .border(AppDimens.Hairline, palette.hairline, RoundedCornerShape(percent = 50))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
    }
}

@Composable
private fun QuickLibCard(
    title: String,
    count: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(palette.card)
            .border(AppDimens.Hairline, palette.hairline, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.elevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.ink, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text("$count items", fontSize = 12.sp, color = palette.textSecondary)
        }
    }
}
