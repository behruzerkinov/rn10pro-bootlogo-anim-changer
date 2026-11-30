package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text

/** Thin Miuix progress bar (indeterminate when [progress] is null) plus one line of text. */
@Composable
fun IosProgress(progress: Float?, label: String, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState((progress ?: 0f).coerceIn(0f, 1f), label = "iosProgress")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            progress = if (progress == null) null else animated,
            height = 4.dp,
        )
        Text(
            text = label,
            fontSize = 13.sp,
            color = LocalAppPalette.current.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
