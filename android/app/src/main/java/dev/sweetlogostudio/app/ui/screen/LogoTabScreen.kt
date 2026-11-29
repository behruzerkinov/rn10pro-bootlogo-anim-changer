package dev.sweetlogostudio.app.ui.screen

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.Slot13Default
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.IosProgress
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

/**
 * Safari iOS-style stacked tab islands for logos.
 * Tapping any island expands it to full screen, with delayed iOS-style big action buttons at the bottom.
 */
@Composable
fun LogoTabScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") active: Boolean = true,
) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    var expandedEntry by remember { mutableStateOf<LogoEntry?>(null) }

    BackHandler(enabled = expandedEntry != null) { expandedEntry = null }

    Box(modifier.fillMaxSize()) {
        SkeletonCrossfade(
            value = if (state.loading) null else state.entries,
            skeleton = {
                Column(
                    Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = AppDimens.PageMargin),
                    verticalArrangement = Arrangement.spacedBy((-64).dp),
                ) {
                    repeat(3) {
                        Skeleton(Modifier.fillMaxWidth().height(230.dp))
                    }
                }
            },
        ) { entries ->
            if (entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
                    Text("No logos yet", fontSize = 16.sp, color = palette.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppDimens.PageMargin,
                        end = AppDimens.PageMargin,
                        top = contentPadding.calculateTopPadding() + 8.dp,
                        bottom = contentPadding.calculateBottomPadding() + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy((-68).dp),
                ) {
                    itemsIndexed(entries, key = { _, e -> e.id }) { index, entry ->
                        SafariLogoIsland(
                            entry = entry,
                            viewModel = viewModel,
                            zOrder = index.toFloat(),
                            cameraDist = 14f * density.density,
                            onClick = { expandedEntry = entry },
                        )
                    }
                }
            }
        }

        // Full-screen expanded view with delayed iOS-styled bottom buttons
        AnimatedVisibility(
            visible = expandedEntry != null,
            enter = fadeIn(iosEaseInOut(240)) + scaleIn(iosEaseInOut(300), initialScale = 0.86f),
            exit = fadeOut(iosEaseInOut(200)) + scaleOut(iosEaseInOut(240), targetScale = 0.88f),
        ) {
            expandedEntry?.let { entry ->
                SafariExpandedOverlay(
                    entry = entry,
                    state = state,
                    viewModel = viewModel,
                    onClose = { expandedEntry = null },
                )
            }
        }
    }
}

@Composable
private fun SafariLogoIsland(
    entry: LogoEntry,
    viewModel: MainViewModel,
    zOrder: Float,
    cameraDist: Float,
    onClick: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = iosEaseInOut(150),
        label = "safari-island-scale",
    )
    val bmp by produceState<Bitmap?>(null, entry.id, entry.imageSha) {
        value = viewModel.loadPreviewBitmap(entry)
    }
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .zIndex(zOrder)
            .fillMaxWidth()
            .height(250.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationX = -11f
                cameraDistance = cameraDist
            }
            .clip(shape)
            .background(palette.card)
            .border(0.75.dp, palette.hairline, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        // Safari-style tab island header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.elevated.copy(alpha = 0.85f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = entry.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (entry.current) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(palette.ink)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("Active", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.onInk)
                }
            } else {
                Text(entry.sourceLabel, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1)
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            bmp?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun SafariExpandedOverlay(
    entry: LogoEntry,
    state: MainUiState,
    viewModel: MainViewModel,
    onClose: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val bmp by produceState<Bitmap?>(null, entry.id, entry.imageSha) {
        value = viewModel.loadPreviewBitmap(entry)
    }
    var buttonsVisible by remember(entry.id) { mutableStateOf(false) }
    LaunchedEffect(entry.id) {
        buttonsVisible = false
        delay(180L)
        buttonsVisible = true
    }

    val applyProgress = state.applyProgress
    val applying = applyProgress != null && applyProgress.running

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = entry.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top-left circular close button
        AppSurface(
            shape = CircleShape,
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = AppDimens.PageMargin, vertical = 10.dp)
                .size(40.dp)
                .align(Alignment.TopStart)
                .clickable(onClick = onClose),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close",
                tint = palette.textPrimary,
                modifier = Modifier.align(Alignment.Center).size(20.dp),
            )
        }

        // Delayed bottom iOS-styled big buttons
        AnimatedVisibility(
            visible = buttonsVisible,
            enter = slideInVertically(iosEaseInOut(280)) { it } + fadeIn(iosEaseInOut(240)),
            exit = slideOutVertically(iosEaseInOut(220)) { it } + fadeOut(iosEaseInOut(180)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppDimens.PageMargin, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (applying && applyProgress != null) {
                    AppSurface(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(Modifier.padding(16.dp)) {
                            IosProgress(
                                progress = applyProgress.progress,
                                label = applyProgress.steps.lastOrNull {
                                    it.status == dev.sweetlogostudio.app.data.model.StepStatus.Running
                                }?.label ?: "Applying logo…",
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppSurface(
                            shape = RoundedCornerShape(percent = 50),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clickable(onClick = onClose),
                        ) {
                            Text(
                                text = "Close",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(palette.ink)
                                .clickable {
                                    viewModel.applyLogo(entry.id, Slot13Default.Entry)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (entry.current) "Re-apply" else "Apply",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onInk,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Built-in · file.png", or just the label when no source file is recorded. */
internal fun sourceLine(logo: LogoEntry?): String = when {
    logo == null -> "No logo"
    logo.sourceFile.isBlank() -> logo.sourceLabel
    else -> "${logo.sourceLabel} · ${logo.sourceFile}"
}
