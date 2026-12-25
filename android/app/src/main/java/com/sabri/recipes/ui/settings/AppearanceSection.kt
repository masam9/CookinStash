package com.sabri.recipes.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.domain.AppColor
import com.sabri.recipes.domain.AppMode
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.LocalThemeReveal
import com.sabri.recipes.ui.components.SectionHeading
import com.sabri.recipes.ui.components.SegmentedControl
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.theme.LocalAppDarkTheme
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.appColorScheme

private const val PerRow = 5

/** Room above and below each color, inside the area I can tap. */
private val OptionPadding = 6.dp

/**
 * Settings → Appearance: the mode (System / Light / Dark) and the color. Both are saved and
 * applied the moment they are tapped; the Save button further down is only for the Gemini fields.
 * The new colors spread out in a circle from the tapped circle or segment (ThemeReveal), for another
 * color with that color along the edge, like paint. Choosing
 * what's already selected, or a mode that doesn't change the colors, has no circle. While [arriving]
 * (the settings sheet coming up), the heading, the mode and the colors rise in as sections 0 to 2 and
 * the circles pop in one after another.
 *
 * Nothing here may change its size or place with the color. The circle shows the old and the new screen
 * at once, and they have to line up.
 */
@Composable
fun AppearanceSection(
    color: AppColor,
    mode: AppMode,
    onColor: (AppColor) -> Unit,
    onMode: (AppMode) -> Unit,
    arriving: Boolean = false,
) {
    val reveal = LocalThemeReveal.current
    val dark = LocalAppDarkTheme.current
    val systemDark = isSystemInDarkTheme()
    fun change(from: Offset?, paint: Color?, apply: () -> Unit) = reveal?.change(from, paint, apply) ?: apply()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Appearance", Modifier.sheetRise(arriving, 0))

        Section(arriving, 1) {
            GroupLabel("Mode")
            val modes = AppMode.entries
            val modeControl = remember { arrayOfNulls<LayoutCoordinates>(1) }
            SegmentedControl(
                selected = modes.indexOf(mode),
                labels = modes.map { it.label },
                onSelect = { i ->
                    val next = modes[i]
                    when {
                        next == mode -> Unit
                        // "System" while the phone already has the same mode: the colors stay, no circle.
                        next.isDark(systemDark) == dark -> onMode(next)
                        else -> change(segmentCenter(modeControl[0], i, modes.size), paint = null) { onMode(next) }
                    }
                },
                modifier = Modifier.onPlaced { modeControl[0] = it },
                role = Role.RadioButton,
                checkMark = true,
            )
        }

        Section(arriving, 2) {
            GroupLabel("Color")
            ColorGrid(
                AppColor.entries,
                selected = color,
                onSelect = { option, from, paint -> if (option != color) change(from, paint) { onColor(option) } },
                arriving = arriving,
            )
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Circles in a grid, five per row, like "Wallpaper & style" on Pixel phones. One group where exactly
 * one option is selected, so TalkBack reads e.g. "Rose water, selected, 3 of 9". The grid ends at the
 * last names: the padding below them isn't counted, so the next section is as far away as everywhere else.
 */
@Composable
private fun ColorGrid(colors: List<AppColor>, selected: AppColor, onSelect: (AppColor, Offset?, Color) -> Unit, arriving: Boolean) {
    val dark = LocalAppDarkTheme.current
    val withoutPadding = Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height - OptionPadding.roundToPx()) { placeable.place(0, 0) }
    }
    Column(withoutPadding.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.chunked(PerRow).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEachIndexed { i, option ->
                    val scheme = appColorScheme(option, dark)
                    ColorOption(
                        option = option,
                        scheme = scheme,
                        selected = option == selected,
                        // The paint is this color's own primary: the theme still has the old one now.
                        onClick = { from -> onSelect(option, from, scheme.primary) },
                        modifier = Modifier.weight(1f),
                        circleModifier = Modifier.sheetPop(arriving, rowIndex * PerRow + i),
                    )
                }
                // Keep the circles of a short last row the same width as above.
                repeat(PerRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * A circle with the option's colors and its name below. Selected: ring, check mark and bold name;
 * the ring and the check pop in. [onClick] gets the circle's center (root coordinates).
 */
@Composable
private fun ColorOption(
    option: AppColor,
    scheme: ColorScheme,
    selected: Boolean,
    onClick: (Offset?) -> Unit,
    modifier: Modifier,
    circleModifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val press = rememberPress()
    val circle = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val ring by animateFloatAsState(if (selected) 1f else 0f, Motion.popOrTween(reduce), label = "ring")
    val ringColor = MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = selected,
                interactionSource = press,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = { onClick(circle[0]?.takeIf { it.isAttached }?.boundsInRoot()?.center) },
            )
            .heightIn(min = 48.dp)
            .padding(vertical = OptionPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            circleModifier.size(60.dp)
                .onPlaced { circle[0] = it }
                .squish(press)
                .drawBehind {
                    if (ring > 0.01f) {
                        val stroke = 2.dp.toPx()
                        val radius = (size.minDimension / 2 - stroke / 2) * (0.85f + 0.15f * ring)
                        drawCircle(ringColor.copy(alpha = ring.coerceIn(0f, 1f)), radius = radius, style = Stroke(stroke))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Swatch(scheme)
            // Called by its full name: inside this Box the Column's AnimatedVisibility doesn't apply.
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = scaleIn(Motion.popOrTween(reduce)) + fadeIn(Motion.tween(Motion.Short)),
                exit = scaleOut(Motion.tween(Motion.Short)) + fadeOut(Motion.tween(Motion.Short)),
                label = "check",
            ) {
                Box(
                    Modifier.size(24.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { CookIcon(R.drawable.ic_check, null, tint = MaterialTheme.colorScheme.onSurface, size = 16.dp) }
            }
        }
        Spacer(Modifier.size(6.dp))
        // The name may wrap onto two lines ("Rose water" on narrow phones); never shortened with dots.
        // A single long word ("CookinStash" with a large font) is hyphenated instead of cut anywhere.
        val name = @Composable { bold: Boolean, nameModifier: Modifier ->
            Text(
                option.label,
                nameModifier,
                style = MaterialTheme.typography.labelSmall.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            // Bold is wider and can need one more line. An invisible bold copy keeps that room, so
            // selecting a color never makes the row taller.
            name(true, Modifier.alpha(0f).clearAndSetSemantics {})
            name(selected, Modifier)
        }
    }
}

/**
 * 52 dp circle: the top half `primary`, the bottom left quarter `tertiaryContainer`, the bottom right
 * quarter `primaryContainer` (or `surfaceVariant` where those two are the same color).
 */
@Composable
private fun Swatch(scheme: ColorScheme) {
    val bottomRight = if (scheme.primaryContainer == scheme.tertiaryContainer) scheme.surfaceVariant else scheme.primaryContainer
    Canvas(Modifier.size(52.dp).clearAndSetSemantics {}) {
        // Angles start at 3 o'clock and run clockwise.
        drawArc(scheme.primary, startAngle = 180f, sweepAngle = 180f, useCenter = true)
        drawArc(scheme.tertiaryContainer, startAngle = 90f, sweepAngle = 90f, useCenter = true)
        drawArc(bottomRight, startAngle = 0f, sweepAngle = 90f, useCenter = true)
    }
}

/** The middle of segment [index] of [count] in the control at [coordinates] (root coordinates). */
private fun segmentCenter(coordinates: LayoutCoordinates?, index: Int, count: Int): Offset? {
    val bounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: return null
    return Offset(bounds.left + bounds.width * (index + 0.5f) / count, bounds.center.y)
}
