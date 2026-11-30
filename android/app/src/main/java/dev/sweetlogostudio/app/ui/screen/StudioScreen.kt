package dev.sweetlogostudio.app.ui.screen

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import dev.sweetlogostudio.app.core.anim.FrameSource
import dev.sweetlogostudio.app.core.anim.PlanePool
import dev.sweetlogostudio.app.core.anim.SequentialVideoDecoder
import dev.sweetlogostudio.app.core.anim.VideoFrameSource
import dev.sweetlogostudio.app.core.anim.fitWithin
import dev.sweetlogostudio.app.core.anim.yuvToArgb
import dev.sweetlogostudio.app.core.anim.loopFrameIndexAt
import dev.sweetlogostudio.app.core.codec.BootAnimBuilder
import dev.sweetlogostudio.app.data.model.StepItem
import dev.sweetlogostudio.app.data.model.StepStatus
import dev.sweetlogostudio.app.data.model.StudioEditorState
import dev.sweetlogostudio.app.ui.component.rememberIsStarted
import dev.sweetlogostudio.app.ui.theme.LocalMonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sweetlogostudio.app.data.model.AnimEndMode
import dev.sweetlogostudio.app.data.model.ConversionProgress
import dev.sweetlogostudio.app.data.model.FitMode
import dev.sweetlogostudio.app.ui.component.CanvasIconButton
import dev.sweetlogostudio.app.ui.component.PhoneFramePreview
import dev.sweetlogostudio.app.ui.component.SegmentedBar
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.util.Locale
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.screen.library.PrimaryPillButton
import dev.sweetlogostudio.app.ui.screen.library.SecondaryPillButton
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import kotlin.math.roundToInt

private val BackgroundSwatches = listOf(
    0xFF000000.toInt(),
    0xFF0B0E14.toInt(),
    0xFF121419.toInt(),
    0xFF1E293B.toInt(),
    0xFFFFFFFF.toInt()
)

@Composable
fun StudioScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit
) {
    val studio by viewModel.studioState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.openStudioSource(uri, null, true)
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openStudioSource(uri, null, true)
        }
    }

    val quickImportMedia = remember(uiState.importFiles) {
        uiState.importFiles.filter {
            it.type in setOf("png", "jpg", "webp", "gif", "video", "image")
        }
    }

    val compositedPreview = remember(
        studio.previewFrame,
        studio.fit,
        studio.scale,
        studio.offsetX,
        studio.offsetY,
        studio.backgroundColor,
        studio.showGuides,
        studio.showFooter
    ) {
        viewModel.renderStudioPreview(540, 1200) ?: studio.previewFrame
    }

    val frameStepMs = if (studio.animFps == 24) 42L else 33L

    val livePreview = rememberStudioPreviewPlayer(studio, paused = uiState.conversionProgress?.running == true)
    val displayedPreview = livePreview ?: compositedPreview

    val ctaLabel = when {
        studio.isAnimated && studio.makeBootAnim && studio.applyAsMiLogo -> "Convert & apply both"
        studio.isAnimated && studio.makeBootAnim -> "Convert & save animation"
        studio.applyAsMiLogo -> "Build & apply logo"
        else -> "Save to library"
    }

    val palette = LocalAppPalette.current
    Scaffold(
        containerColor = palette.page,
        // Popups belong to the app-root Scaffold.
        popupHost = {},
        topBar = {
            SmallTopAppBar(
                title = "Studio",
                color = palette.page,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetStudioTransform() }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset framing")
                    }
                },
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.page)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                PrimaryPillButton(
                    text = ctaLabel,
                    onClick = { viewModel.saveAndConvertStudio() },
                    enabled = studio.sourceUri != null || studio.previewFrame != null,
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Source picker + quick chips from /sdcard/SweetLogoStudio/import
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconTextButton(
                            text = "Gallery",
                            icon = Icons.Rounded.PhotoLibrary,
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        IconTextButton(
                            text = "Files",
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { documentPicker.launch(arrayOf("image/*", "video/*")) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (studio.sourceName.isNotBlank()) {
                        Text(
                            text = "Source: ${studio.sourceName}" +
                                if (studio.width > 0 && studio.height > 0) " (${studio.width}×${studio.height})" else "",
                            fontSize = 13.sp,
                            color = LocalAppPalette.current.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (quickImportMedia.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick pick from /sdcard/SweetLogoStudio/import",
                                fontSize = 12.sp,
                                color = LocalAppPalette.current.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(quickImportMedia, key = { it.path }) { file ->
                                    IconTextButton(
                                        text = file.name,
                                        icon = if (file.type == "video" || file.type == "gif") {
                                            Icons.Rounded.Movie
                                        } else {
                                            Icons.Rounded.PhotoLibrary
                                        },
                                        onClick = { viewModel.openStudioFromImportFile(file) },
                                        modifier = Modifier.widthIn(max = 220.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live 9:20 AMOLED PhoneFramePreview with floating glass toggles
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF050608))
                    .padding(vertical = 20.dp, horizontal = 16.dp)
            ) {
                PhoneFramePreview(
                    bitmap = displayedPreview,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(166.dp)
                        .aspectRatio(9f / 20f)
                )

                Column(
                    modifier = Modifier.align(Alignment.TopEnd),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    CanvasIconButton(
                        onClick = { viewModel.setStudioShowGuides(!studio.showGuides) },
                        icon = Icons.Rounded.GridOn,
                        contentDescription = "Toggle guides",
                        active = studio.showGuides
                    )
                    CanvasIconButton(
                        onClick = { viewModel.setStudioShowFooter(!studio.showFooter) },
                        icon = Icons.Rounded.Subtitles,
                        contentDescription = "Toggle Powered by android footer",
                        active = studio.showFooter
                    )
                }
            }

            // Video / GIF frame scrubber
            AnimatedVisibility(visible = studio.isAnimated || studio.durationMs > 0L) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Frame scrubber",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${formatDurationMs(studio.frameTimeMs)} / ${formatDurationMs(studio.durationMs)}",
                                fontSize = 13.sp,
                                fontFamily = LocalMonoFontFamily.current,
                                color = LocalAppPalette.current.ink
                            )
                        }

                        Slider(
                            value = studio.frameTimeMs.toFloat().coerceIn(
                                0f,
                                studio.durationMs.coerceAtLeast(1L).toFloat()
                            ),
                            onValueChange = { viewModel.seekStudioFrame(it.toLong()) },
                            valueRange = 0f..studio.durationMs.coerceAtLeast(1L).toFloat(),
                            hapticEffect = SliderDefaults.SliderHapticEffect.None
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconTextButton(
                                text = "-1 frame",
                                icon = Icons.Rounded.SkipPrevious,
                                onClick = { viewModel.stepStudioFrame(-frameStepMs) },
                                modifier = Modifier.weight(1f),
                            )
                            IconTextButton(
                                text = "+1 frame",
                                icon = Icons.Rounded.SkipNext,
                                onClick = { viewModel.stepStudioFrame(frameStepMs) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Framing & Canvas Controls
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Framing & Canvas",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    SegmentedBar(
                        options = FitMode.entries.map { it.label },
                        selectedIndex = FitMode.entries.indexOf(studio.fit).coerceAtLeast(0),
                        onSelect = { idx ->
                            viewModel.setStudioFit(FitMode.entries[idx])
                        }
                    )

                    LabeledSlider(
                        label = "Scale",
                        valueText = "${studio.scale.roundToInt()}%",
                        value = studio.scale,
                        valueRange = 25f..300f,
                        onValueChange = { v -> viewModel.setStudioScale(v) }
                    )

                    LabeledSlider(
                        label = "Horizontal",
                        valueText = "${studio.offsetX.roundToInt()}",
                        value = studio.offsetX,
                        valueRange = -100f..100f,
                        onValueChange = { x -> viewModel.setStudioOffset(x, studio.offsetY) }
                    )

                    LabeledSlider(
                        label = "Vertical",
                        valueText = "${studio.offsetY.roundToInt()}",
                        value = studio.offsetY,
                        valueRange = -100f..100f,
                        onValueChange = { y -> viewModel.setStudioOffset(studio.offsetX, y) }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Background color",
                            fontSize = 15.sp,
                            color = LocalAppPalette.current.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BackgroundSwatches.forEach { argb ->
                                val selected = studio.backgroundColor == argb
                                val swatchColor = Color(argb)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) {
                                                LocalAppPalette.current.ink
                                            } else {
                                                LocalAppPalette.current.hairline
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            viewModel.setStudioBackgroundColor(argb)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = if (swatchColor.luminance() > 0.5f) {
                                                Color.Black
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    TextField(
                        value = studio.logoName,
                        onValueChange = { name: String -> viewModel.setStudioLogoName(name) },
                        label = "Logo name",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Boot Animation options card (shown for video/GIF)
            AnimatedVisibility(visible = studio.isAnimated) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create boot animation",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Generates store-mode bootanimation.zip starting from this frame",
                                    fontSize = 13.sp,
                                    color = LocalAppPalette.current.textSecondary
                                )
                            }
                            AppSwitch(
                                checked = studio.makeBootAnim,
                                onCheckedChange = { viewModel.setStudioMakeBootAnim(it) }
                            )
                        }

                        AnimatedVisibility(visible = studio.makeBootAnim) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                val maxClipSec = studio.animMaxSec
                                val steps = ((maxClipSec - studio.animMinSec) / 0.5f).toInt().coerceAtLeast(1) - 1
                                LabeledSlider(
                                    label = "Duration",
                                    valueText = "${String.format(Locale.US, "%.1f", studio.animDurationSec.coerceIn(studio.animMinSec, maxClipSec))} s",
                                    value = studio.animDurationSec.coerceIn(studio.animMinSec, maxClipSec),
                                    valueRange = studio.animMinSec..maxClipSec,
                                    steps = steps,
                                    onValueChange = { viewModel.setStudioAnimDuration(it) }
                                )

                                val fpsOptions = listOf(24, 30, 60, 120)
                                SegmentedBar(
                                    options = fpsOptions.map { "$it fps" },
                                    selectedIndex = fpsOptions.indexOf(studio.animFps).coerceAtLeast(1),
                                    onSelect = { idx ->
                                        viewModel.setStudioAnimFps(fpsOptions[idx])
                                    }
                                )

                                SegmentedBar(
                                    options = AnimEndMode.entries.map { it.label },
                                    selectedIndex = AnimEndMode.entries.indexOf(studio.animEndMode)
                                        .coerceAtLeast(0),
                                    onSelect = { idx ->
                                        viewModel.setStudioAnimEndMode(AnimEndMode.entries[idx])
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Set as boot animation",
                                        fontSize = 15.sp
                                    )
                                    AppSwitch(
                                        checked = studio.setAsBootAnim,
                                        onCheckedChange = { viewModel.setStudioSetAsBootAnim(it) }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Apply frame as Mi logo",
                                        fontSize = 15.sp
                                    )
                                    AppSwitch(
                                        checked = studio.applyAsMiLogo,
                                        onCheckedChange = { viewModel.setStudioApplyAsMiLogo(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    // Keeps the last progress while the sheet animates out.
    var lastProgress by remember { mutableStateOf<ConversionProgress?>(null) }
    uiState.conversionProgress?.let { lastProgress = it }
    lastProgress?.let { progress ->
        ConversionProgressSheet(
            visible = uiState.conversionProgress != null,
            progress = progress,
            fallbackBitmap = compositedPreview,
            onCancel = { viewModel.cancelConversion() },
            onDismiss = { viewModel.clearConversionProgress() },
            onInspect = { logoId ->
                viewModel.clearConversionProgress()
                onOpenDetail(logoId)
            },
            onReboot = { viewModel.rebootDevice() }
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                color = LocalAppPalette.current.textSecondary
            )
            Text(
                text = valueText,
                fontSize = 13.sp,
                fontFamily = LocalMonoFontFamily.current,
                color = LocalAppPalette.current.ink
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            hapticEffect = SliderDefaults.SliderHapticEffect.None
        )
    }
}

@Composable
private fun ConversionProgressSheet(
    visible: Boolean,
    progress: ConversionProgress,
    fallbackBitmap: Bitmap?,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onInspect: (String) -> Unit,
    onReboot: () -> Unit
) {
    AppSheet(
        visible = visible,
        onDismiss = { if (!progress.running) onDismiss() },
        allowDismiss = !progress.running,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin)
                .padding(bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (progress.running) "Encoding…" else if (progress.isSuccess) "Complete" else "Finished",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhoneFramePreview(
                    bitmap = progress.previewBitmap ?: fallbackBitmap,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .width(74.dp)
                        .aspectRatio(9f / 20f)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (progress.statusText.isNotBlank()) {
                        Text(
                            text = progress.statusText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    LinearProgressIndicator(
                        progress = progress.progress.coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        progress.steps.forEach { step ->
                            StepChecklistRow(step = step)
                        }
                    }
                }
            }

            progress.resultMessage?.let { msg ->
                val palette = LocalAppPalette.current
                Text(
                    text = msg,
                    fontSize = 15.sp,
                    color = if (progress.isSuccess) palette.textPrimary else palette.destructive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.elevated)
                        .padding(14.dp)
                )
            }

            if (progress.running) {
                SecondaryPillButton(text = "Cancel", onClick = onCancel)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryPillButton(text = "Done", onClick = onDismiss, modifier = Modifier.weight(1f))

                    progress.createdLogoId?.let { logoId ->
                        SecondaryPillButton(text = "Inspect", onClick = { onInspect(logoId) }, modifier = Modifier.weight(1f))
                    }

                    if (progress.isSuccess || progress.rebootRecommended) {
                        PrimaryPillButton(text = "Reboot", onClick = onReboot, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Grey Miuix button with a leading icon. */
@Composable
private fun IconTextButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(color = palette.elevated, contentColor = palette.textPrimary),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val PREVIEW_W = 360
private const val PREVIEW_H = 800

/**
 * Live looping preview of the exact composite while an animated source is loaded: cycles
 * animStartMs..animStartMs+duration (looping), at low-res 360 px. A video plays through the
 * sequential hardware decoder; GIF, WebP and videos it cannot read go through a [FrameSource].
 * Returns null (caller shows the static composite) for stills or while the source opens.
 * At most the current frame plus one pending-recycle bitmap are alive.
 */
@Composable
private fun rememberStudioPreviewPlayer(studio: StudioEditorState, paused: Boolean): Bitmap? {
    val context = LocalContext.current.applicationContext
    val started = rememberIsStarted()
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    val uri = studio.sourceUri
    // Paused while encoding: the build needs the decoder and every core.
    val active = studio.isAnimated && uri != null && started && !paused

    LaunchedEffect(
        uri, active, studio.animStartMs, studio.animDurationSec, studio.animFps,
        studio.fit, studio.scale, studio.offsetX, studio.offsetY,
        studio.backgroundColor, studio.showGuides, studio.showFooter
    ) {
        if (!active || uri == null) {
            frame = null
            return@LaunchedEffect
        }
        val source = withContext(Dispatchers.IO) {
            runCatching { FrameSource.open(context, uri, studio.sourceName) }.getOrNull()
        } ?: return@LaunchedEffect
        var graveyard: Bitmap? = null
        /** Puts [next] on screen on a frame boundary; the one it replaces is freed a frame later. */
        suspend fun show(next: Bitmap) = withContext(Dispatchers.Main.immediate) {
            withFrameMillis { }
            graveyard?.let { if (!it.isRecycled) it.recycle() }
            graveyard = frame
            frame = next
        }
        fun compose(picture: Bitmap): Bitmap = BootAnimBuilder.renderComposite(
            source = picture, width = PREVIEW_W, height = PREVIEW_H,
            fit = studio.fit, scalePct = studio.scale,
            offXPct = studio.offsetX, offYPct = studio.offsetY,
            bgColor = studio.backgroundColor,
            showFooter = studio.showFooter, showGuides = studio.showGuides
        )
        try {
            val fps = studio.animFps.coerceAtLeast(1)
            val count = (studio.animDurationSec * fps).toInt().coerceAtLeast(1)
            if (source is VideoFrameSource) {
                try {
                    playVideoPreview(context, uri, studio.animStartMs, fps, count, ::compose, ::show)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("StudioPreview", "Fast decoder not usable for the preview", e)
                }
            }
            val t0 = withFrameMillis { it }
            var last = -1
            while (true) {
                val now = withFrameMillis { it }
                val idx = loopFrameIndexAt(now - t0, fps, count, true)
                if (idx == last) continue
                val timeMs = studio.animStartMs + idx * 1000L / fps
                val composed = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = source.frameAt(timeMs)
                        try {
                            compose(raw)
                        } finally {
                            raw.recycle()
                        }
                    }.getOrNull()
                }
                if (composed != null) {
                    show(composed)
                    last = idx
                }
            }
        } finally {
            withContext(NonCancellable) { source.close() }
        }
    }
    return frame
}

/** Plays the clip over and over, one decoder pass per loop. Returns only by throwing. */
private suspend fun playVideoPreview(
    context: Context,
    uri: Uri,
    startMs: Long,
    fps: Int,
    count: Int,
    compose: (Bitmap) -> Bitmap,
    show: suspend (Bitmap) -> Unit
) = withContext(Dispatchers.IO) {
    SequentialVideoDecoder(context, uri).use { decoder ->
        val targetsUs = LongArray(count) { startMs * 1000L + it * 1_000_000L / fps }
        val pool = PlanePool()
        val turned = decoder.rotation == 90 || decoder.rotation == 270
        var pixels = IntArray(0)
        while (true) {
            val loopStart = SystemClock.elapsedRealtime()
            decoder.decode(targetsUs, pool, beforeCopy = {}) { picture, color, outputs ->
                val (width, height) = fitWithin(
                    if (turned) picture.height else picture.width,
                    if (turned) picture.width else picture.height,
                    PREVIEW_W,
                    PREVIEW_H
                )
                if (pixels.size < width * height) pixels = IntArray(width * height)
                yuvToArgb(picture, color, decoder.rotation, width, height, pixels)
                pool.give(picture)
                val small = Bitmap.createBitmap(pixels, 0, width, width, height, Bitmap.Config.ARGB_8888)
                val composed = try {
                    compose(small)
                } finally {
                    small.recycle()
                }
                delay(outputs.first * 1000L / fps - (SystemClock.elapsedRealtime() - loopStart))
                show(composed)
            }
            delay(count * 1000L / fps - (SystemClock.elapsedRealtime() - loopStart))
        }
    }
}

@Composable
private fun StepChecklistRow(step: StepItem) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (step.status) {
            StepStatus.Pending -> Icon(
                imageVector = Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = LocalAppPalette.current.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            StepStatus.Running -> InfiniteProgressIndicator(
                color = LocalAppPalette.current.ink,
                size = 16.dp
            )
            StepStatus.Done -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = LocalAppPalette.current.ink,
                modifier = Modifier.size(16.dp)
            )
            StepStatus.Error -> Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = LocalAppPalette.current.destructive,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = step.label + if (step.note.isNotBlank()) " — ${step.note}" else "",
            fontSize = 13.sp,
            color = if (step.status == StepStatus.Error) {
                LocalAppPalette.current.destructive
            } else {
                LocalAppPalette.current.textPrimary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000.0).coerceAtLeast(0.0)
    val mins = (totalSec / 60).toInt()
    val secs = totalSec - (mins * 60)
    return if (mins > 0) {
        String.format(java.util.Locale.US, "%d:%04.1f", mins, secs)
    } else {
        String.format(java.util.Locale.US, "%.2fs", secs)
    }
}
