package com.noor.launcher.feature.widgets

import android.appwidget.AppWidgetHostView
import android.graphics.drawable.Drawable
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetPreview
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.SmartWidget
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Another app's widget, drawn by its app through Android (RemoteViews in an AppWidgetHostView).
 * NOOR tells it the space it has, rounds its corners like NOOR's own, and shows its own card when
 * the widget is gone. While arranging ([interactive] false) the widget takes no touches. When its
 * app is locked in NOOR, NOOR's lock card stands in its place: nothing the app draws shows, and
 * a tap ([onOpenLocked]) opens the app through the lock.
 */
@Composable
internal fun AppWidgetCard(
    widget: SmartWidget.App,
    info: AppWidgetInfo?,
    host: WidgetHost,
    widthDp: Float,
    heightDp: Float,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    onOpenLocked: () -> Unit = {},
) {
    if (info?.locked == true) {
        LockedWidget(info.appLabel ?: info.label, onOpen = onOpenLocked.takeIf { interactive }, modifier = modifier)
        return
    }
    val context = LocalContext.current
    val view = remember(widget.appWidgetId, host) { host.createView(context, widget.appWidgetId) }
    if (view == null) {
        UnavailableWidget(info?.label, modifier)
        return
    }
    // Each new size is one call to the app, which lays the widget out again.
    LaunchedEffect(view, widthDp, heightDp) { host.updateSize(view, widthDp, heightDp) }
    // TalkBack reads the widget's name and offers the arranging actions; the app's own views follow.
    val stackActions = LocalStackActions.current
    val name = info?.label ?: stringResource(R.string.tools_app_widget)
    Box(
        modifier
            .fillMaxSize()
            .clip(NoorShapes.large)
            .semantics {
                contentDescription = name
                if (stackActions.isNotEmpty()) customActions = stackActions
            },
    ) {
        AndroidView(
            factory = { view.also { (it.parent as? ViewGroup)?.removeView(it) } },
            modifier = Modifier.fillMaxSize(),
        )
        if (!interactive) Box(Modifier.matchParentSize().pointerInput(Unit) { })
    }
}

/** A locked app's widget: NOOR's lock in its place, and a tap opens the app through the lock. */
@Composable
internal fun LockedWidget(appLabel: String?, onOpen: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val title = stringResource(R.string.tools_locked)
    val open = stringResource(R.string.tools_locked_open)
    WidgetSurface(
        modifier,
        islamic = false,
        description = listOfNotNull(appLabel, title).joinToString(". "),
        onClick = onOpen,
        clickLabel = open,
    ) {
        Column(Modifier.fillMaxSize()) {
            Icon(NoorIcons.Lock, contentDescription = null, tint = colors.accentGlow, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (appLabel != null) Text(appLabel, style = Noor.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, style = Noor.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onOpen != null) Text(open, style = Noor.type.caption, color = colors.accentGlow, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A widget whose app was removed, or that its app no longer offers: say so, never a blank. */
@Composable
internal fun UnavailableWidget(label: String?, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val title = stringResource(R.string.tools_unavailable)
    val body = stringResource(R.string.tools_unavailable_body)
    WidgetSurface(modifier, islamic = false, description = listOfNotNull(label, title, body).joinToString(". "), onClick = null) {
        Column(Modifier.fillMaxSize()) {
            Icon(NoorIcons.Widgets, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (label != null) Text(label, style = Noor.type.label, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, style = Noor.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(body, style = Noor.type.caption, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How the gallery shows another app's widget before it is added. */
@Immutable
sealed interface GalleryPreview {
    /** The app's live preview layout, or Android 15's generated one. */
    data class Live(val preview: WidgetPreview.Layout) : GalleryPreview

    /** A picture: the preview the app ships ([icon] false) or, failing that, its icon. */
    data class Picture(val bitmap: ImageBitmap, val icon: Boolean) : GalleryPreview

    data object Nothing : GalleryPreview
}

/** A drawable as a bitmap no larger than [maxPx] on its longer side (previews can be screen-sized). */
internal fun Drawable.toPreviewBitmap(maxPx: Int): ImageBitmap {
    val w = intrinsicWidth.takeIf { it > 0 } ?: maxPx
    val h = intrinsicHeight.takeIf { it > 0 } ?: maxPx
    val scale = maxPx.toFloat() / max(w, h)
    val factor = if (scale < 1f) scale else 1f
    return toBitmap((w * factor).roundToInt().coerceAtLeast(1), (h * factor).roundToInt().coerceAtLeast(1)).asImageBitmap()
}

/** The gallery's picture of [provider]'s widget at the chosen size. */
@Composable
internal fun AppWidgetPreview(provider: WidgetProvider, preview: GalleryPreview?, host: WidgetHost, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val description = stringResource(R.string.gallery_preview, provider.label)
    Box(
        modifier.clip(NoorShapes.large).glass(colors, NoorShapes.large).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when (preview) {
            is GalleryPreview.Live -> LivePreview(provider, preview.preview, host)
            is GalleryPreview.Picture -> Image(
                preview.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = if (preview.icon) Modifier.size(56.dp) else Modifier.fillMaxSize().padding(NoorSpacing.sm),
            )
            GalleryPreview.Nothing, null -> Icon(NoorIcons.Widgets, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun LivePreview(provider: WidgetProvider, preview: WidgetPreview.Layout, host: WidgetHost) {
    val context = LocalContext.current
    val view: AppWidgetHostView? = remember(provider, preview) { runCatching { host.createPreviewView(context, provider, preview) }.getOrNull() }
    if (view == null) {
        Icon(NoorIcons.Widgets, contentDescription = null, tint = Noor.colors.textTertiary, modifier = Modifier.size(32.dp))
        return
    }
    DisposableEffect(view) { onDispose { (view.parent as? ViewGroup)?.removeView(view) } }
    AndroidView(factory = { view.also { (it.parent as? ViewGroup)?.removeView(it) } }, modifier = Modifier.fillMaxSize())
}
