package dev.sweetlogostudio.app.ui.screen

import android.graphics.Bitmap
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import dev.sweetlogostudio.app.core.anim.FrameSource
import dev.sweetlogostudio.app.core.anim.loopFrameIndexAt
import dev.sweetlogostudio.app.core.codec.BootAnimBuilder
import dev.sweetlogostudio.app.data.model.StepItem
import dev.sweetlogostudio.app.data.model.StepStatus
import dev.sweetlogostudio.app.data.model.StudioEditorState
import dev.sweetlogostudio.app.ui.component.rememberIsStarted
import dev.sweetlogostudio.app.ui.theme.LocalMonoFontFamily
import kotlinx.coroutines.Dispatchers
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
import dev.sweetlogostudio.app.ui.component.GlassIconButton
import dev.sweetlogostudio.app.ui.component.PhoneFramePreview
import dev.sweetlogostudio.app.ui.component.SlidingSegmentedBar
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.util.Locale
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

    val livePreview = rememberStudioPreviewPlayer(studio)
    val displayedPreview = livePreview ?: compositedPreview

    val ctaLabel = when {
        studio.isAnimated && studio.makeBootAnim && studio.applyAsMiLogo -> "Convert & apply both"
        studio.isAnimated && studio.makeBootAnim -> "Convert & save animation"
        studio.applyAsMiLogo -> "Build & apply logo"
        else -> "Save to library"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Text(
                            text = "Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(onClick = { viewModel.resetStudioTransform() }) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset framing")
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = { viewModel.saveAndConvertStudio() },
                        enabled = studio.sourceUri != null || studio.previewFrame != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = ctaLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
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
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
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
                        FilledTonalButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Gallery", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                documentPicker.launch(arrayOf("image/*", "video/*"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Files", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (studio.sourceName.isNotBlank()) {
                        Text(
                            text = "Source: ${studio.sourceName}" +
                                if (studio.width > 0 && studio.height > 0) " (${studio.width}×${studio.height})" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (quickImportMedia.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick pick from /sdcard/SweetLogoStudio/import",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(quickImportMedia, key = { it.path }) { file ->
                                    AssistChip(
                                        onClick = {
                                            viewModel.openStudioFromImportFile(file)
                                        },
                                        label = {
                                            Text(
                                                text = file.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (file.type == "video" || file.type == "gif") {
                                                    Icons.Rounded.Movie
                                                } else {
                                                    Icons.Rounded.PhotoLibrary
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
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
                    GlassIconButton(
                        onClick = { viewModel.setStudioShowGuides(!studio.showGuides) },
                        icon = Icons.Rounded.GridOn,
                        contentDescription = "Toggle guides",
                        active = studio.showGuides
                    )
                    GlassIconButton(
                        onClick = { viewModel.setStudioShowFooter(!studio.showFooter) },
                        icon = Icons.Rounded.Subtitles,
                        contentDescription = "Toggle Powered by android footer",
                        active = studio.showFooter
                    )
                }
            }

            // Video / GIF frame scrubber
            AnimatedVisibility(visible = studio.isAnimated || studio.durationMs > 0L) {
                ElevatedCard(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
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
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${formatDurationMs(studio.frameTimeMs)} / ${formatDurationMs(studio.durationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = LocalMonoFontFamily.current,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = studio.frameTimeMs.toFloat().coerceIn(
                                0f,
                                studio.durationMs.coerceAtLeast(1L).toFloat()
                            ),
                            onValueChange = { viewModel.seekStudioFrame(it.toLong()) },
                            valueRange = 0f..studio.durationMs.coerceAtLeast(1L).toFloat()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.stepStudioFrame(-frameStepMs) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("-1 frame")
                            }
                            OutlinedButton(
                                onClick = { viewModel.stepStudioFrame(frameStepMs) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("+1 frame")
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Framing & Canvas Controls
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Framing & Canvas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    SlidingSegmentedBar(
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
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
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

                    OutlinedTextField(
                        value = studio.logoName,
                        onValueChange = { name -> viewModel.setStudioLogoName(name) },
                        label = { Text("Logo name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Boot Animation options card (shown for video/GIF)
            AnimatedVisibility(visible = studio.isAnimated) {
                ElevatedCard(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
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
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Generates store-mode bootanimation.zip starting from this frame",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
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
                                SlidingSegmentedBar(
                                    options = fpsOptions.map { "$it fps" },
                                    selectedIndex = fpsOptions.indexOf(studio.animFps).coerceAtLeast(1),
                                    onSelect = { idx ->
                                        viewModel.setStudioAnimFps(fpsOptions[idx])
                                    }
                                )

                                SlidingSegmentedBar(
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
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Switch(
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
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Switch(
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

    uiState.conversionProgress?.let { progress ->
        ConversionProgressSheet(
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
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = LocalMonoFontFamily.current,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversionProgressSheet(
    progress: ConversionProgress,
    fallbackBitmap: Bitmap?,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onInspect: (String) -> Unit,
    onReboot: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = {
            if (!progress.running) onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (progress.running) "Encoding…" else if (progress.isSuccess) "Complete" else "Finished",
                style = MaterialTheme.typography.titleLarge,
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.progress.coerceIn(0f, 1f) },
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
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (progress.isSuccess) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (progress.isSuccess) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }
            }

            if (progress.running) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Cancel")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Done")
                    }

                    progress.createdLogoId?.let { logoId ->
                        FilledTonalButton(
                            onClick = { onInspect(logoId) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Inspect")
                        }
                    }

                    if (progress.isSuccess || progress.rebootRecommended) {
                        Button(
                            onClick = onReboot,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Reboot")
                        }
                    }
                }
            }
        }
    }
}

private const val PREVIEW_W = 360
private const val PREVIEW_H = 800

/**
 * Live Studio preview: steps the composited frame at the chosen fps over
 * animStartMs..animStartMs+duration (looping) using a [FrameSource], at low-res 360 px.
 * Returns null (caller shows the static composite) for stills or while the source opens.
 * At most the current frame plus one pending-recycle bitmap are alive.
 */
@Composable
private fun rememberStudioPreviewPlayer(studio: StudioEditorState): Bitmap? {
    val context = LocalContext.current.applicationContext
    val started = rememberIsStarted()
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    val uri = studio.sourceUri
    val active = studio.isAnimated && uri != null && started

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
        try {
            val fps = studio.animFps.coerceAtLeast(1)
            val count = (studio.animDurationSec * fps).toInt().coerceAtLeast(1)
            val t0 = withFrameMillis { it }
            var last = -1
            while (true) {
                val now = withFrameMillis { it }
                graveyard?.let { if (!it.isRecycled) it.recycle() }
                graveyard = null
                val idx = loopFrameIndexAt(now - t0, fps, count, true)
                if (idx == last) continue
                val timeMs = studio.animStartMs + idx * 1000L / fps
                val composed = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = source.frameAt(timeMs)
                        try {
                            BootAnimBuilder.renderComposite(
                                source = raw, width = PREVIEW_W, height = PREVIEW_H,
                                fit = studio.fit, scalePct = studio.scale,
                                offXPct = studio.offsetX, offYPct = studio.offsetY,
                                bgColor = studio.backgroundColor,
                                showFooter = studio.showFooter, showGuides = studio.showGuides
                            )
                        } finally {
                            raw.recycle()
                        }
                    }.getOrNull()
                }
                if (composed != null) {
                    graveyard = frame
                    frame = composed
                    last = idx
                }
            }
        } finally {
            withContext(NonCancellable) { source.close() }
        }
    }
    return frame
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            StepStatus.Running -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            StepStatus.Done -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            StepStatus.Error -> Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = step.label + if (step.note.isNotBlank()) " — ${step.note}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (step.status == StepStatus.Error) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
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
