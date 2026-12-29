package com.sabri.recipes.ui.components

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.decode.DataSource
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size as CoilSize
import com.sabri.recipes.R
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.LocalThemeKey
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.letterTile
import com.sabri.recipes.ui.theme.mainButton
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Shared pieces of the "Cookbook" look (docs/design/cookbook). Screens use these instead of
// styling Material components one by one, so the look stays the same everywhere.

/** One of the app's line icons (res/drawable/ic_*.xml), tinted with the current content color. */
@Composable
fun CookIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(painterResource(icon), contentDescription, modifier.size(size), tint = tint)
}

/**
 * Top bar of the inner screens: back arrow, Fraunces title, optional actions, no own color. The
 * background is drawn here rather than by TopAppBar, which animates its color with a spring: on a
 * color or mode change it would lag behind the rest of the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        navigationIcon = { CookIconButton(onClick = onBack) { CookIcon(R.drawable.ic_back, "Back") } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
}

/** Section heading on Edit and Settings (Fraunces 20). */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun fieldColors(container: Color = MaterialTheme.colorScheme.surface): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = container,
    unfocusedContainerColor = container,
    disabledContainerColor = container,
    errorContainerColor = container,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
)

/**
 * A text field with its label above it (not floating inside) and an optional helper line below,
 * as in the mockups. TalkBack reads the label as the field's name.
 *
 * In dialogs, use [steadyHelper] instead of [helper]: a message that comes and goes while typing.
 * Its line is always laid out, so its space is reserved at every font size and the dialog never
 * changes height or moves. It fades in while [steadyHelperShown] and is invisible otherwise; TalkBack
 * only sees it while it's shown, and reads it out when it appears. With [isError] it is also the
 * field's error, which TalkBack reads with the field.
 *
 * [errorText] is for a field that's too narrow for its hint: only TalkBack gets it here, and a [FieldHint]
 * below shows it.
 */
@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    helper: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    container: Color = MaterialTheme.colorScheme.surface,
    fieldModifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null,
    steadyHelper: String? = null,
    steadyHelperShown: Boolean = false,
    errorText: String? = null,
) {
    val fieldError = errorText ?: steadyHelper?.takeIf { isError && steadyHelperShown }
    Column(modifier) {
        Text(
            label,
            Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Material's field animates its colors itself; keyed on the theme, it takes new colors at once.
        key(LocalThemeKey.current) { OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier.padding(top = 6.dp).fillMaxWidth().semantics {
                contentDescription = label
                if (fieldError != null) error(fieldError)
            },
            placeholder = placeholder?.let { { Text(it) } },
            singleLine = singleLine,
            minLines = minLines,
            isError = isError || errorText != null,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
            shape = MaterialTheme.shapes.small,
            colors = fieldColors(container),
        ) }
        // A steady helper only fades (see SteadyHelper). Otherwise the helper line can be an error
        // message, so it comes and goes the smooth way: a fade while the space opens or closes. A
        // changed text in the same line just replaces the old one.
        if (steadyHelper != null) SteadyHelper(steadyHelper, steadyHelperShown) else AnimatedContent(
            targetState = helper,
            contentKey = { it == null },
            transitionSpec = {
                fadeIn(Motion.tween(Motion.Medium)) togetherWith fadeOut(Motion.tween(Motion.Short)) using
                    SizeTransform(clip = false) { _, _ -> Motion.tween(Motion.Medium) }
            },
            label = "helper",
        ) { shown ->
            if (shown != null) {
                Text(
                    shown,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * What's wrong with a field in the row above it, over the full width. It comes and goes the smooth way
 * for errors: a fade while the space opens or closes. TalkBack reads it out when it appears.
 */
@Composable
fun FieldHint(text: String?, modifier: Modifier = Modifier) {
    // The live region is always there, so TalkBack notices the text that comes into it.
    Box(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                fadeIn(Motion.tween(Motion.Medium)) togetherWith fadeOut(Motion.tween(Motion.Short)) using
                    SizeTransform(clip = false) { _, _ -> Motion.tween(Motion.Medium) }
            },
            label = "hint",
        ) { shown ->
            if (shown == null) Spacer(Modifier.fillMaxWidth())
            else Text(
                shown,
                Modifier.fillMaxWidth().padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * [LabeledField]'s steady helper line. Only its opacity changes (the smooth way for errors: in with
 * Medium, out with Short); the field's outline takes the error color with Material's own 150 ms fade.
 * The live region is on the container, which is always there; the text inside only has semantics
 * while it's shown, so TalkBack reads it when it appears and never finds the invisible one.
 */
@Composable
private fun SteadyHelper(text: String, shown: Boolean) {
    val reduce = LocalReduceMotion.current
    val opacity by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = when {
            reduce -> snap()
            shown -> Motion.tween(Motion.Medium)
            else -> Motion.tween(Motion.Short)
        },
        label = "steadyHelper",
    )
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(
            text,
            Modifier.padding(top = 6.dp)
                .graphicsLayer { alpha = opacity }
                .then(if (shown) Modifier else Modifier.clearAndSetSemantics {}),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The main action of a screen: filled, fully round, 52 dp high, full width. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val press = rememberPress()
    Button(
        onClick = onClick,
        modifier = modifier.squish(press).fillMaxWidth().heightIn(min = 52.dp),
        enabled = enabled,
        shape = CircleShape,
        interactionSource = press,
    ) { Text(text, style = MaterialTheme.typography.mainButton) }
}

/** A second action: outlined, fully round, 48 dp high, full width. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    content: (@Composable RowScope.() -> Unit)? = null,
) {
    val press = rememberPress()
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.squish(press).fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        interactionSource = press,
    ) {
        if (content != null) {
            content()
        } else {
            if (icon != null) {
                CookIcon(icon, null, size = 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A link with an icon in front ("Open in TikTok", "Get a free key"). At least 48 dp high. */
@Composable
fun LinkButton(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = rememberPress()
    TextButton(
        onClick = onClick,
        modifier = modifier.squish(press).heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        interactionSource = press,
    ) {
        CookIcon(icon, null, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline)
    }
}

/** Round 44 dp button in [container] (48 dp touch area): the floating buttons and the servings stepper. */
@Composable
fun RoundIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = MaterialTheme.colorScheme.surface,
    content: Color = MaterialTheme.colorScheme.onSurface,
) {
    val press = rememberPress()
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.squish(press).size(44.dp),
        enabled = enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = content),
        interactionSource = press,
    ) { CookIcon(icon, contentDescription) }
}

/** A plain icon button (48 dp) that squishes when pressed. */
@Composable
fun CookIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val press = rememberPress()
    IconButton(onClick = onClick, modifier = modifier.squish(press), enabled = enabled, interactionSource = press, content = content)
}

/** Light-green card with a short message: the model notice and the "you can leave the app" hint. */
@Composable
fun NoticeCard(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = if (action != null) 4.dp else 16.dp, top = 4.dp, bottom = 4.dp)
                .heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) CookIcon(icon, null)
            Text(
                text,
                Modifier.weight(1f).padding(vertical = if (icon != null) 10.dp else 6.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            action?.invoke()
        }
    }
}

/** One of the "Other ways to add" rows on the Add recipe screen. */
@Composable
fun ActionRow(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CookIcon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(text, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
            CookIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 20.dp)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** First letter of the title on a light-green tile: recipes without a picture, or whose picture failed. */
@Composable
fun LetterTile(title: String, modifier: Modifier = Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.primaryContainer).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
            style = MaterialTheme.typography.letterTile,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/**
 * A recipe's picture, cropped to [shape] (always centered). Falls back to the [LetterTile] when there
 * is none or it can't load. A picture that comes from the network or disk fades in over
 * [Motion.Dialog]; one already in memory just shows, so scrolling doesn't flicker. [onLoaded] is
 * called once the picture is there.
 *
 * [fullSize]: load the picture at its own size instead of the size it's first drawn at, and show the
 * card's smaller copy from memory until then (no fade). The recipe screen uses this: its picture is
 * first drawn at the card's size while it grows, and must stay sharp and keep its crop.
 *
 * [url] is a link or the saved file (`file://…`, see PictureStore.pictureModel). When it changes
 * while the picture is on screen (the link becomes the saved file after an import or the picture
 * sync), the picture shown so far stays up until the new one is there, and it doesn't fade in again.
 * The memory cache key is always [url] itself, so the card and the recipe screen share one entry
 * for files too, like they do for links.
 *
 * A picture that's already in the memory cache (for example loaded by [preloadRecipePictures]) is
 * drawn in the very first frame, as the placeholder until the request itself is done, and doesn't
 * fade in.
 */
@Composable
fun RecipePicture(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    onLoaded: (() -> Unit)? = null,
    fullSize: Boolean = false,
) {
    var failed by remember(url) { mutableStateOf(false) }
    // The last picture this spot showed, and its fade-in (only the first picture fades in).
    var shown by remember { mutableStateOf<String?>(null) }
    val appear = remember { mutableFloatStateOf(1f) }
    val clipped = modifier.clip(shape)
    if (url == null || failed) {
        LetterTile(title, clipped)
    } else {
        val reduce = LocalReduceMotion.current
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        // Already in memory: drawn from the first frame (see the placeholder below), so no fade-in.
        val inMemory = remember(url) { context.imageLoader.memoryCache?.get(MemoryCache.Key(url)) != null }
        val model: ImageRequest = remember(url, fullSize) {
            // Until the new picture is there, show the one before it (link → saved file), or the copy of
            // the same picture that's already in memory (the card's copy, for the recipe screen). Coil
            // shows this placeholder before it even knows the size, so it's there in the first frame.
            val previous = shown?.takeIf { it != url }
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .apply { if (fullSize) size(CoilSize.ORIGINAL) }
                .placeholderMemoryCacheKey(previous ?: url)
                .build()
        }
        Box(clipped.background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                onSuccess = { state ->
                    onLoaded?.invoke()
                    val first = shown == null
                    shown = url
                    if (first && !inMemory && !fullSize && Motion.extras(reduce) && state.result.dataSource != DataSource.MEMORY_CACHE) {
                        appear.floatValue = 0f
                        scope.launch {
                            animate(0f, 1f, animationSpec = Motion.tween(Motion.Dialog, Motion.Enter)) { v, _ -> appear.floatValue = v }
                        }
                    }
                },
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = appear.floatValue },
            )
        }
    }
}

/**
 * Loads recipe pictures into Coil's memory cache at the size a card shows them ([width] × [height] px,
 * cropped), under the same key [RecipePicture] uses (the model string itself). A card that's composed
 * afterwards draws its picture in its first frame. Failures are ignored: the card just loads it itself.
 */
suspend fun preloadRecipePictures(context: Context, models: List<String>, width: Int, height: Int) {
    if (width <= 0 || height <= 0) return
    val loader = context.imageLoader
    coroutineScope {
        models.distinct().map { model ->
            async {
                runCatching {
                    loader.execute(
                        ImageRequest.Builder(context)
                            .data(model)
                            .memoryCacheKey(model)
                            .size(width, height)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .build(),
                    )
                }
            }
        }.awaitAll()
    }
}

/**
 * A segmented control (Ingredients / Steps, System / Light / Dark): a track in surfaceVariant, the
 * selected part raised in the surface color and bold. The raised part slides to the tapped segment
 * and stretches on the way. [role] is what TalkBack calls each part ([Role.Tab] for tabs,
 * [Role.RadioButton] for a choice); [checkMark] adds a check to the selected part (it pops in), so
 * it isn't marked by color and weight alone.
 */
@Composable
fun SegmentedControl(
    selected: Int,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Tab,
    checkMark: Boolean = false,
) {
    val reduce = LocalReduceMotion.current
    val count = labels.size
    val position = remember { Animatable(selected.toFloat()) }
    // Where the thumb was when this selection started, to know how far it has travelled.
    val from = remember(selected) { Snapshot.withoutReadObservation { position.value } }
    LaunchedEffect(selected) { position.animateTo(selected.toFloat(), Motion.tween(Motion.Medium, Motion.Standard)) }
    val thumbShape = RoundedCornerShape(10.dp)
    val thumbColor = MaterialTheme.colorScheme.surface
    Box(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        Box(
            Modifier.matchParentSize().layout { measurable, constraints ->
                val gap = 4.dp.roundToPx()
                val width = ((constraints.maxWidth - gap * (count - 1)) / count).coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val p = position.value
                    val travel = selected - from
                    val travelled = if (travel == 0f) 1f else (p - from) / travel
                    placeable.placeWithLayer(((width + gap) * p).roundToInt(), 0) {
                        scaleX = Motion.thumbStretch(travelled, reduce)
                    }
                }
            },
        ) { Box(Modifier.fillMaxSize().shadow(1.dp, thumbShape).background(thumbColor, thumbShape)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { i, label ->
                val isSelected = i == selected
                // The selection animates, the colors come from the theme as they are, so a color or
                // mode change never makes the labels lag behind.
                val on by animateFloatAsState(if (isSelected) 1f else 0f, Motion.tween(Motion.Short), label = "segment")
                val color = lerp(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.onSurface, on)
                Row(
                    Modifier.weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(thumbShape)
                        .selectable(selected = isSelected, role = role, onClick = { onSelect(i) })
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (checkMark) {
                        // Reserve the check mark's width whether or not this segment is
                        // selected (#102): expanding it only on selection took 24.dp from
                        // the label, which could wrap and change the control's height.
                        // The mark now only fades/scales inside its fixed slot, so the
                        // label always has the same room and nothing below moves.
                        Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(Motion.tween(Motion.Short)) + scaleIn(Motion.popOrTween(reduce)),
                                exit = fadeOut(Motion.tween(Motion.Short)),
                                label = "check",
                            ) {
                                CookIcon(R.drawable.ic_check, null, tint = color, size = 18.dp)
                            }
                        }
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = color,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
