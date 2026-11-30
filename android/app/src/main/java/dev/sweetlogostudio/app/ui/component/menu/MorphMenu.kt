package dev.sweetlogostudio.app.ui.component.menu

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.component.kit.appSurface
import dev.sweetlogostudio.app.ui.component.kit.isDark
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

private val MenuRadius = 22.dp
private const val MenuTintAlpha = 0.88f
private val RowHeight = 48.dp

/** One row of a morph menu. [startsSection] draws the thick separator above it. */
data class MorphMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val checked: Boolean = false,
    val destructive: Boolean = false,
    val startsSection: Boolean = false,
    val onClick: () -> Unit,
)

internal class MorphMenuRequest(
    val owner: Any,
    val anchor: Rect,
    val icon: ImageVector,
    val iconTint: Color,
    val items: List<MorphMenuItem>,
)

/** The one open menu. The button that opened it stays hidden while the menu is made of it. */
@Stable
class MorphMenuState {
    internal var request by mutableStateOf<MorphMenuRequest?>(null)
        private set
    internal var opened by mutableStateOf(false)
        private set

    /** True from the tap until the menu has poured back into its button. */
    val isShowing: Boolean get() = request != null

    internal fun open(request: MorphMenuRequest) {
        this.request = request
        opened = true
    }

    fun close() {
        opened = false
    }

    internal fun finish() {
        request = null
        opened = false
    }

    internal fun isOwnedBy(owner: Any): Boolean = request?.owner === owner
}

val LocalMorphMenu = staticCompositionLocalOf<MorphMenuState?> { null }

/** A round button whose own shape stretches into the menu of [items]. */
@Composable
fun MorphMenuButton(
    items: () -> List<MorphMenuItem>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.MoreHoriz,
    size: Dp = AppDimens.IconButton,
    /** Draw the round glass behind the icon; off for the bare "..." of a list row. */
    surface: Boolean = true,
    fill: Color? = null,
    tint: Color? = null,
) {
    val state = LocalMorphMenu.current
    val palette = LocalAppPalette.current
    val mode = LocalSurfaceMode.current
    val backdrop = dev.sweetlogostudio.app.ui.component.kit.LocalBlurBackdrop.current
    val iconTint = tint ?: palette.textPrimary
    val owner = remember { Any() }
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier
            .size(size)
            .onGloballyPositioned { coordinates[0] = it }
            .graphicsLayer {
                alpha = when {
                    state?.isOwnedBy(owner) == true -> 0f
                    pressed -> 0.7f
                    else -> 1f
                }
                scaleX = if (pressed) 0.94f else 1f
                scaleY = scaleX
            }
            .then(
                when {
                    fill != null -> Modifier.background(fill, CircleShape)
                    surface -> Modifier.appSurface(CircleShape, mode, palette, backdrop, palette.card)
                    else -> Modifier
                },
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                val at = coordinates[0]?.takeIf { it.isAttached } ?: return@clickable
                // The unscaled layout box, not the pressed one.
                state?.open(MorphMenuRequest(owner, Rect(at.positionInRoot(), at.size.toSize()), icon, iconTint, items()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(22.dp))
    }
}

/**
 * Draws the open menu above everything it is placed over. [backdrop] must record content strictly
 * below this host; null renders the menu solid.
 */
@Composable
fun MorphMenuHost(state: MorphMenuState, backdrop: Backdrop?, modifier: Modifier = Modifier) {
    val request = state.request ?: return
    val palette = LocalAppPalette.current
    val mode = LocalSurfaceMode.current
    val density = LocalDensity.current

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    var hostSize by remember { mutableStateOf(IntSize.Zero) }
    var menuSize by remember(request) { mutableStateOf(IntSize.Zero) }
    var width by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(0f) }
    var wobble by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = state.opened) { state.close() }

    val ready = menuSize != IntSize.Zero && hostSize != IntSize.Zero
    LaunchedEffect(request, state.opened, ready) {
        if (!ready) return@LaunchedEffect
        // Follow the system animation scale, as Telegram does.
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        val opening = state.opened
        val from = max(width, height).coerceIn(0f, 1f)
        val duration = if (opening) MorphOpenSeconds else MorphSettleSeconds
        wobble = 0f
        val start = withFrameNanos { it }
        var t = 0f
        while (t <= duration) {
            val now = withFrameNanos { it }
            t = if (scale <= 0f) duration + 1f else (now - start) / 1_000_000_000f / scale
            val progress = if (opening) morphOpen(from, t) else morphClose(from, t)
            width = progress.width
            height = progress.height
            if (!opening) wobble = morphWobble(from, t)
        }
        wobble = 0f
        if (!opening) state.finish()
    }

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                hostOrigin = it.positionInRoot()
                hostSize = it.size
            }
            .then(
                if (state.opened) {
                    Modifier.pointerInput(state) { detectTapGestures { state.close() } }
                } else {
                    Modifier
                },
            )
            .graphicsLayer { }
            .background(Color.Black.copy(alpha = 0.10f * max(width, height).coerceIn(0f, 1f))),
    ) {
        val anchor = request.anchor.translate(-hostOrigin.x, -hostOrigin.y)
        val margin = with(density) { 8.dp.toPx() }
        val end = morphMenuBounds(
            anchor.left, anchor.top, anchor.right, anchor.bottom,
            menuSize.width.toFloat(), menuSize.height.toFloat(),
            hostSize.width.toFloat(), hostSize.height.toFloat(), margin,
        )
        val progress = max(width, height).coerceIn(0f, 1f)

        fun shapeRect(): Rect {
            val rect = Rect(
                lerp(anchor.left, end.left, width),
                lerp(anchor.top, end.top, height),
                lerp(anchor.right, end.right, width),
                lerp(anchor.bottom, end.bottom, height),
            )
            val halfW = rect.width / 2f * (1f + wobble * 0.5f)
            val halfH = rect.height / 2f * (1f - wobble)
            return Rect(rect.center.x - halfW, rect.center.y - halfH, rect.center.x + halfW, rect.center.y + halfH)
        }
        val shape = shapeRect()
        val radiusPx = min(
            min(shape.width, shape.height) / 2f,
            lerp(anchor.height / 2f, with(density) { MenuRadius.toPx() }, height.coerceIn(0f, 1f)),
        ).coerceAtLeast(0f)

        Box(
            Modifier
                .layout { measurable, _ ->
                    val w = shape.width.roundToInt().coerceAtLeast(0)
                    val h = shape.height.roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(IntOffset(shape.left.roundToInt(), shape.top.roundToInt())) }
                }
                .appSurface(
                    RoundedCornerShape(with(density) { radiusPx.toDp() }),
                    mode,
                    palette,
                    backdrop,
                    if (palette.isDark) palette.card else palette.page,
                    tintAlpha = MenuTintAlpha,
                )
                // Taps on the menu's own padding must not close it.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            // The rows are laid out at full size and grow with the width from the button's corner.
            Box(
                Modifier
                    .wrapContentSize(Alignment.TopEnd, unbounded = true)
                    .onSizeChanged { menuSize = it }
                    .graphicsLayer {
                        alpha = if (ready) morphContentAlpha(progress, state.opened) else 0f
                        val scale = if (end.width > 0f) max(0.3f, shape.width / end.width) else 1f
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(1f, 0f)
                    },
            ) {
                MenuRows(request.items) { item ->
                    if (state.opened) {
                        state.close()
                        item.onClick()
                    }
                }
            }
        }

        // The button's icon, fading and shrinking away inside the shape.
        val iconAlpha = morphIconAlpha(progress, state.opened)
        if (iconAlpha > 0f) {
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val w = anchor.width.roundToInt()
                        val h = anchor.height.roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) { placeable.place(IntOffset(anchor.left.roundToInt(), anchor.top.roundToInt())) }
                    }
                    .graphicsLayer {
                        alpha = iconAlpha
                        val s = 1f - 0.15f * (progress / 0.3f).coerceIn(0f, 1f)
                        scaleX = s * (1f + wobble * 0.5f)
                        scaleY = s * (1f - wobble)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(request.icon, contentDescription = null, tint = request.iconTint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun MenuRows(items: List<MorphMenuItem>, onPick: (MorphMenuItem) -> Unit) {
    val palette = LocalAppPalette.current
    val hasChecks = items.any { it.checked }
    Column(Modifier.widthIn(min = 220.dp, max = 280.dp).width(IntrinsicSize.Max).padding(vertical = 6.dp)) {
        items.forEachIndexed { index, item ->
            if (item.startsSection && index > 0) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).background(palette.textPrimary.copy(alpha = 0.06f)))
                Spacer(Modifier.height(4.dp))
            }
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val color = if (item.destructive) palette.destructive else palette.textPrimary
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(RowHeight)
                    .background(if (pressed) palette.textPrimary.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onPick(item) }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.icon != null) {
                    Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(16.dp))
                }
                Text(
                    item.label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hasChecks) {
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(20.dp)) {
                        if (item.checked) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = palette.tint, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
