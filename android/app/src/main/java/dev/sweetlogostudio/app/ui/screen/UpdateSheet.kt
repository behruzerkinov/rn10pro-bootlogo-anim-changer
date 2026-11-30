package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.data.update.ReleaseCatalogItem
import dev.sweetlogostudio.app.data.update.SemverHelper
import dev.sweetlogostudio.app.data.update.UpdateState
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.IosProgress
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import java.io.File

/**
 * Bottom sheet modal displaying update details, changelog, and download/install action.
 */
@Composable
fun UpdateSheet(
    visible: Boolean,
    updateState: UpdateState,
    onDismiss: () -> Unit,
    onStartDownload: (ReleaseCatalogItem) -> Unit,
    onInstall: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current

    val item = when (updateState) {
        is UpdateState.Available -> updateState.item
        is UpdateState.Downloading -> updateState.item
        is UpdateState.ReadyToInstall -> updateState.item
        is UpdateState.Error -> updateState.item
        else -> null
    }

    AppSheet(
        visible = visible && item != null,
        onDismiss = onDismiss,
    ) {
        if (item == null) return@AppSheet

        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
        ) {
            // Header bar with title and close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (updateState is UpdateState.ReadyToInstall) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.SystemUpdate
                            },
                            contentDescription = null,
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Software Update",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                        )
                        Text(
                            text = "${item.tagName} • ${SemverHelper.formatBytes(item.apkSize)}",
                            fontSize = 13.sp,
                            color = palette.textSecondary,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.elevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Version diff pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.elevated)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Current: v${BuildConfig.VERSION_NAME}",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
                Text(
                    text = "→",
                    fontSize = 14.sp,
                    color = palette.textSecondary,
                )
                Text(
                    text = "Latest: ${item.tagName}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Changelog container
            if (item.body.isNotBlank()) {
                Text(
                    text = "Release Notes",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(bottom = 6.dp, start = 4.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.elevated)
                        .border(AppDimens.Hairline, palette.hairline, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = item.body,
                        fontSize = 13.sp,
                        color = palette.ink,
                        lineHeight = 18.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // Progress bar if downloading
            if (updateState is UpdateState.Downloading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.elevated)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IosProgress(
                        progress = updateState.progress,
                        label = "${SemverHelper.formatBytes(updateState.downloadedBytes)} / ${SemverHelper.formatBytes(updateState.totalBytes)} (${(updateState.progress * 100).toInt()}%)",
                    )
                    Text(
                        text = "Download runs in the background. You can close this sheet or leave the app.",
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // Primary action button
            val shape = RoundedCornerShape(14.dp)
            when (updateState) {
                is UpdateState.ReadyToInstall -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(shape)
                            .background(palette.ink)
                            .clickable { onInstall(updateState.file) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Install Update",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.card,
                        )
                    }
                }

                is UpdateState.Downloading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(shape)
                            .background(palette.elevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Downloading... ${(updateState.progress * 100).toInt()}%",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                        )
                    }
                }

                is UpdateState.Available -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(shape)
                            .background(palette.ink)
                            .clickable { onStartDownload(item) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = palette.card,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Download Update (${SemverHelper.formatBytes(item.apkSize)})",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.card,
                            )
                        }
                    }
                }

                is UpdateState.Error -> {
                    Text(
                        text = updateState.message,
                        fontSize = 13.sp,
                        color = palette.destructive,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(shape)
                            .background(palette.elevated)
                            .clickable { onStartDownload(item) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Retry Download",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                        )
                    }
                }

                else -> {}
            }
        }
    }
}
