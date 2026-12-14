package ascendancy.designsystem

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Global RepublicOS 4.0 interaction preferences propagated down the Compose tree so every
 * button, sheet, switch, and motion transition honors both Android system settings and in-app toggles.
 */
val LocalRepublicMotionEnabled = staticCompositionLocalOf { true }
val LocalRepublicHapticsEnabled = staticCompositionLocalOf { true }

enum class ButtonVisualState {
    NORMAL,
    LOADING,
    SUCCESS,
    ERROR,
}

/**
 * Guard against accidental double-taps on state-mutating commands (orders, commissions, saves).
 * Uses monotonic [SystemClock.elapsedRealtime] so wall-clock adjustments cannot break it.
 */
@Composable
fun rememberDebouncedAction(
    cooldownMs: Long = 320L,
    haptic: Boolean = true,
    onClick: () -> Unit,
): () -> Unit {
    val hapticsEnabled = LocalRepublicHapticsEnabled.current
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    var lastTapMs by remember { mutableLongStateOf(0L) }
    return remember(cooldownMs, haptic, hapticsEnabled, hapticFeedback) {
        {
            val now = SystemClock.elapsedRealtime()
            if (cooldownMs <= 0L || lastTapMs == 0L || now - lastTapMs >= cooldownMs) {
                lastTapMs = now
                if (haptic && hapticsEnabled) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                currentOnClick()
            }
        }
    }
}

@Composable
private fun pressScale(interactionSource: MutableInteractionSource, enabled: Boolean): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = LocalRepublicMotionEnabled.current
    val target = if (pressed && enabled && motion) 0.972f else 1f
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = republicMotion(110),
        label = "PressScale",
    )
    return animated
}

/**
 * 1/10 RepublicOS 4.0 Premium Button Family — Primary CTA.
 * Sculpted luminous sapphire-steel surface, crisp obsidian ink, press-scale animation,
 * double-tap debounce, loading/success/error visual states, and optional disabled lock explanation.
 */
@Composable
fun PremiumPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    state: ButtonVisualState = ButtonVisualState.NORMAL,
    disabledReason: String? = null,
    cooldownMs: Long = 320L,
) {
    val active = enabled && state != ButtonVisualState.LOADING
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, active)
    val safeClick = rememberDebouncedAction(cooldownMs = cooldownMs, onClick = onClick)

    val topColor by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Raised
            state == ButtonVisualState.SUCCESS -> Republic.Mint
            state == ButtonVisualState.ERROR -> Republic.Red
            else -> Color(0xFF91BCEF)
        },
        animationSpec = republicMotion(160),
        label = "PrimaryTop",
    )
    val bottomColor by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Base
            state == ButtonVisualState.SUCCESS -> Color(0xFF6AB994)
            state == ButtonVisualState.ERROR -> Color(0xFFD9777B)
            else -> Republic.Blue
        },
        animationSpec = republicMotion(160),
        label = "PrimaryBottom",
    )
    val contentColor = if (enabled) Republic.Oled else Republic.Subtle
    val showReason = !enabled && !disabledReason.isNullOrBlank()

    val buttonBox: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .scale(scale)
                .clip(Republic.SmallCorner)
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                .border(
                    width = 0.75.dp,
                    color = if (enabled) Color.White.copy(alpha = 0.24f) else Republic.Hairline,
                    shape = Republic.SmallCorner,
                )
                .clickable(
                    enabled = active,
                    role = Role.Button,
                    interactionSource = interaction,
                    indication = ripple(color = Republic.Oled.copy(alpha = 0.18f)),
                    onClick = safeClick,
                )
                .padding(horizontal = 18.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                when (state) {
                    ButtonVisualState.LOADING -> CircularProgressIndicator(
                        modifier = Modifier.size(17.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                    ButtonVisualState.SUCCESS -> Icon(Glyphs.Check, null, Modifier.size(18.dp), tint = contentColor)
                    ButtonVisualState.ERROR -> Icon(Glyphs.WarningAmber, null, Modifier.size(18.dp), tint = contentColor)
                    ButtonVisualState.NORMAL -> {
                        if (!enabled && disabledReason != null) {
                            Icon(Glyphs.Lock, null, Modifier.size(16.dp), tint = contentColor)
                        } else if (icon != null) {
                            Icon(icon, null, Modifier.size(18.dp), tint = contentColor)
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showReason) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            buttonBox(Modifier)
            Text(
                text = disabledReason.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = Republic.Amber,
            )
        }
    } else {
        buttonBox(modifier)
    }
}

/**
 * 2/10 RepublicOS 4.0 Premium Button Family — Secondary Action.
 * Quiet obsidian-slate surface with subtle titanium hairline; never visually noisy.
 */
@Composable
fun PremiumSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accent: Color = Republic.Blue,
    state: ButtonVisualState = ButtonVisualState.NORMAL,
    disabledReason: String? = null,
    cooldownMs: Long = 240L,
) {
    val active = enabled && state != ButtonVisualState.LOADING
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, active)
    val safeClick = rememberDebouncedAction(cooldownMs = cooldownMs, onClick = onClick)

    val borderTint = when {
        !enabled -> Republic.Hairline
        state == ButtonVisualState.SUCCESS -> Republic.Mint.copy(alpha = 0.6f)
        state == ButtonVisualState.ERROR -> Republic.Red.copy(alpha = 0.65f)
        else -> Republic.Line
    }
    val textColor = when {
        !enabled -> Republic.Subtle
        state == ButtonVisualState.SUCCESS -> Republic.Mint
        state == ButtonVisualState.ERROR -> Republic.Red
        else -> Republic.Paper
    }
    val iconColor = when {
        !enabled -> Republic.Subtle
        state == ButtonVisualState.SUCCESS -> Republic.Mint
        state == ButtonVisualState.ERROR -> Republic.Red
        else -> accent
    }
    val showReason = !enabled && !disabledReason.isNullOrBlank()

    val buttonBox: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .scale(scale)
                .clip(Republic.SmallCorner)
                .background(if (enabled) Republic.Raised.copy(alpha = 0.84f) else Republic.Base.copy(alpha = 0.5f))
                .border(0.85.dp, borderTint, Republic.SmallCorner)
                .clickable(
                    enabled = active,
                    role = Role.Button,
                    interactionSource = interaction,
                    indication = ripple(color = accent.copy(alpha = 0.16f)),
                    onClick = safeClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state) {
                    ButtonVisualState.LOADING -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = iconColor,
                    )
                    ButtonVisualState.SUCCESS -> Icon(Glyphs.Check, null, Modifier.size(17.dp), tint = iconColor)
                    ButtonVisualState.ERROR -> Icon(Glyphs.WarningAmber, null, Modifier.size(17.dp), tint = iconColor)
                    ButtonVisualState.NORMAL -> {
                        if (!enabled && disabledReason != null) {
                            Icon(Glyphs.Lock, null, Modifier.size(15.dp), tint = iconColor)
                        } else if (icon != null) {
                            Icon(icon, null, Modifier.size(17.dp), tint = iconColor)
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showReason) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            buttonBox(Modifier)
            Text(
                text = disabledReason.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = Republic.Amber,
            )
        }
    } else {
        buttonBox(modifier)
    }
}

/**
 * 3/10 RepublicOS 4.0 Premium Button Family — Tertiary / Quiet Action.
 * Borderless low-noise button for minor actions, links, and sheet cancellations so primary actions stay dominant.
 */
@Composable
fun PremiumTertiaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    color: Color = Republic.Blue,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val safeClick = rememberDebouncedAction(cooldownMs = 220L, onClick = onClick)
    val ink = if (enabled) color else Republic.Subtle

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .scale(scale)
            .clip(Republic.SmallCorner)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = ripple(color = color.copy(alpha = 0.14f)),
                onClick = safeClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            icon?.let { Icon(it, null, Modifier.size(16.dp), tint = ink) }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 4/10 RepublicOS 4.0 Premium Button Family — Destructive Action.
 * Reserved for irreversible or severe actions (resign, dismiss, remove portrait, revoke).
 */
@Composable
fun PremiumDestructiveButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Glyphs.WarningAmber,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val safeClick = rememberDebouncedAction(cooldownMs = 360L, onClick = onClick)
    val ink = if (enabled) Republic.Red else Republic.Subtle
    val showReason = !enabled && !disabledReason.isNullOrBlank()

    val buttonBox: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .scale(scale)
                .clip(Republic.SmallCorner)
                .background(if (enabled) Republic.RedDim.copy(alpha = 0.85f) else Republic.Base)
                .border(
                    0.85.dp,
                    if (enabled) Republic.Red.copy(alpha = 0.5f) else Republic.Hairline,
                    Republic.SmallCorner,
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interaction,
                    indication = ripple(color = Republic.Red.copy(alpha = 0.2f)),
                    onClick = safeClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                icon?.let { Icon(it, null, Modifier.size(17.dp), tint = ink) }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showReason) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            buttonBox(Modifier)
            Text(disabledReason.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Republic.Amber)
        }
    } else {
        buttonBox(modifier)
    }
}

/**
 * 5/10 RepublicOS 4.0 Premium Button Family — Tactile Icon Button (48dp touch target).
 */
@Composable
fun PremiumIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    accent: Color = Republic.Blue,
    badgeCount: Int = 0,
    size: Dp = 44.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val safeClick = rememberDebouncedAction(cooldownMs = 200L, onClick = onClick)

    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Base.copy(alpha = 0.45f)
            active -> accent.copy(alpha = 0.18f)
            else -> Republic.Raised.copy(alpha = 0.82f)
        },
        animationSpec = republicMotion(140),
        label = "IconBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Hairline
            active -> accent.copy(alpha = 0.65f)
            else -> Republic.Hairline
        },
        animationSpec = republicMotion(140),
        label = "IconBorder",
    )
    val tint = when {
        !enabled -> Republic.Subtle
        active -> accent
        else -> Republic.Paper
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .scale(scale)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = safeClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(0.75.dp, borderColor, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, Modifier.size(19.dp), tint = tint)
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Republic.Amber),
                )
            }
        }
    }
}

/**
 * 6/10 RepublicOS 4.0 Premium Button Family — Compact Contextual Action Pill.
 * Ideal for dossier headers, quick actions, inline cards, and compact toolbars.
 */
@Composable
fun PremiumActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = Republic.Blue,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val safeClick = rememberDebouncedAction(cooldownMs = 240L, onClick = onClick)

    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Base.copy(alpha = 0.6f)
            selected -> accent.copy(alpha = 0.22f)
            else -> Republic.Raised.copy(alpha = 0.88f)
        },
        animationSpec = republicMotion(140),
        label = "ActionPillBg",
    )
    val border by animateColorAsState(
        targetValue = when {
            !enabled -> Republic.Hairline
            selected -> accent.copy(alpha = 0.7f)
            else -> Republic.Line.copy(alpha = 0.85f)
        },
        animationSpec = republicMotion(140),
        label = "ActionPillBorder",
    )
    val ink = when {
        !enabled -> Republic.Subtle
        selected -> accent
        else -> Republic.Paper
    }

    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .scale(scale)
            .clip(Republic.Pill)
            .background(bg)
            .border(0.75.dp, border, Republic.Pill)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = ripple(color = accent.copy(alpha = 0.16f)),
                onClick = safeClick,
            )
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(15.dp), tint = if (enabled) accent else Republic.Subtle) }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 7/10 RepublicOS 4.0 Premium Button Family — Segmented Control.
 * Refined Apple-inspired capsule switcher with animated active surface and hairline accent.
 */
@Composable
fun <T> PremiumSegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Republic.Blue,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Republic.SmallCorner)
            .background(Republic.Oled.copy(alpha = 0.78f))
            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            val bg by animateColorAsState(
                targetValue = if (active) Republic.Raised else Color.Transparent,
                animationSpec = republicMotion(160),
                label = "SegmentBg",
            )
            val border by animateColorAsState(
                targetValue = if (active) accent.copy(alpha = 0.45f) else Color.Transparent,
                animationSpec = republicMotion(160),
                label = "SegmentBorder",
            )
            val hapticsEnabled = LocalRepublicHapticsEnabled.current
            val haptic = LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .border(0.75.dp, border, RoundedCornerShape(9.dp))
                    .clickable(role = Role.Tab) {
                        if (!active && hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(option)
                    }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (active) Republic.Paper else Republic.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 8/10 RepublicOS 4.0 Premium Button Family — Compact Filter Chip.
 * Single-line sleek pill with animated accent selection; never wraps onto multiple lines.
 */
@Composable
fun PremiumFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = Republic.Blue,
    count: Int? = null,
) {
    val safeClick = rememberDebouncedAction(cooldownMs = 150L, onClick = onClick)
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.20f) else Republic.Base,
        animationSpec = republicMotion(140),
        label = "ChipBg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.65f) else Republic.Hairline,
        animationSpec = republicMotion(140),
        label = "ChipBorder",
    )
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(Republic.Pill)
            .background(bg)
            .border(0.75.dp, border, Republic.Pill)
            .clickable(role = Role.Tab, onClick = safeClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(14.dp), tint = if (selected) accent else Republic.Muted) }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) Republic.Paper else Republic.Muted,
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else Republic.Subtle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 9/10 RepublicOS 4.0 Premium Button Family — Custom Navigation Item.
 * Bespoke animated destination control for both Bottom Bar (vertical) and Landscape Navigation Rail.
 */
@Composable
fun PremiumNavigationItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    compact: Boolean = false,
) {
    val hapticsEnabled = LocalRepublicHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val pillBg by animateColorAsState(
        targetValue = if (selected) Republic.Blue.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = republicMotion(180),
        label = "NavPillBg",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) Republic.Blue else Republic.Muted,
        animationSpec = republicMotion(180),
        label = "NavTint",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Tab) {
                if (!selected && hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 5.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .width(if (compact) 44.dp else 52.dp)
                .height(if (compact) 28.dp else 30.dp)
                .clip(Republic.Pill)
                .background(pillBg)
                .border(
                    width = if (selected) 0.75.dp else 0.dp,
                    color = if (selected) Republic.Blue.copy(alpha = 0.42f) else Color.Transparent,
                    shape = Republic.Pill,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, Modifier.size(if (compact) 18.dp else 20.dp), tint = tint)
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 8.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Republic.Amber),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 0.2.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) Republic.Paper else Republic.Muted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 10/10 RepublicOS 4.0 Premium Button Family — Floating Contextual Action.
 */
@Composable
fun PremiumFloatingAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    accent: Color = Republic.Blue,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, true)
    val safeClick = rememberDebouncedAction(cooldownMs = 240L, onClick = onClick)
    Surface(
        modifier = modifier.scale(scale).heightIn(min = 50.dp),
        shape = Republic.Pill,
        color = Republic.Elevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        shadowElevation = 6.dp,
        onClick = safeClick,
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label == null) 15.dp else 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription, Modifier.size(19.dp), tint = accent)
            if (label != null) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = Republic.Paper)
            }
        }
    }
}

/**
 * RepublicOS 4.0 clean obsidian text/search field — avoids noisy Material3 boxed inputs.
 */
@Composable
fun PremiumTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(Republic.SmallCorner)
            .background(Republic.Oled.copy(alpha = 0.84f))
            .border(0.85.dp, Republic.Line, Republic.SmallCorner)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leadingIcon?.let { Icon(it, null, Modifier.size(18.dp), tint = Republic.Muted) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Republic.Subtle)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Republic.Paper),
                cursorBrush = SolidColor(Republic.Blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Republic.Raised)
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Glyphs.Close, "Leeren", Modifier.size(14.dp), tint = Republic.Muted)
            }
        }
    }
}

/**
 * RepublicOS 4.0 clean toggle row with tactile switch feedback.
 */
@Composable
fun PremiumSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = Republic.Blue,
) {
    val hapticsEnabled = LocalRepublicHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Republic.SmallCorner)
            .clickable(role = Role.Switch) {
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (checked) accent.copy(alpha = 0.16f) else Republic.Raised),
                contentAlignment = Alignment.Center,
            ) {
                Icon(it, null, Modifier.size(18.dp), tint = if (checked) accent else Republic.Muted)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            Caption(subtitle)
        }
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(next)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Republic.Oled,
                checkedTrackColor = accent,
                uncheckedThumbColor = Republic.Muted,
                uncheckedTrackColor = Republic.Raised,
                uncheckedBorderColor = Republic.Line,
            ),
        )
    }
}

/**
 * RepublicOS 4.0 Slider row with crisp tabular value readout.
 */
@Composable
fun PremiumSliderRow(
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Republic.Blue,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Republic.Paper)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Republic.Raised,
            ),
        )
    }
}

/**
 * Standardized single-layer RepublicOS 4.0 Decision Sheet shell.
 * Used for high-impact decisions: commissioning ships, appointing personnel, founding organizations,
 * and executing personal interactions. Never nested inside another bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumDecisionSheet(
    eyebrow: String,
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmDisabledReason: String? = null,
    confirmIcon: ImageVector? = Glyphs.Check,
    destructive: Boolean = false,
    eyebrowColor: Color = Republic.Blue,
    cancelLabel: String = "Abbrechen",
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Republic.Base,
        contentColor = Republic.Paper,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(Republic.Pill)
                    .background(Republic.Line),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Republic.Inset)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow(eyebrow, eyebrowColor)
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
            }
            content()
            RepublicHairline()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (destructive) {
                    PremiumDestructiveButton(
                        label = confirmLabel,
                        onClick = onConfirm,
                        icon = confirmIcon,
                        enabled = confirmEnabled,
                        disabledReason = confirmDisabledReason,
                    )
                } else {
                    PremiumPrimaryButton(
                        label = confirmLabel,
                        onClick = onConfirm,
                        icon = confirmIcon,
                        enabled = confirmEnabled,
                        disabledReason = confirmDisabledReason,
                    )
                }
                PremiumTertiaryButton(
                    label = cancelLabel,
                    onClick = onDismiss,
                    color = Republic.Muted,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Single-action descriptor for [PremiumQuickActionSheet] triggered via long-press on key entities.
 */
data class QuickActionOption(
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector,
    val tint: Color = Republic.Blue,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * Contextual long-press action menu sheet for rapid 1-tap navigation & commands.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumQuickActionSheet(
    eyebrow: String,
    title: String,
    subtitle: String?,
    actions: List<QuickActionOption>,
    onDismiss: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Republic.Base,
        contentColor = Republic.Paper,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(Republic.Pill)
                    .background(Republic.Line),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Republic.Inset)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                leading?.invoke()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Eyebrow(eyebrow)
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) Caption(subtitle, maxLines = 1)
                }
            }
            RepublicHairline()
            actions.forEach { option ->
                val ink = if (option.enabled) Republic.Paper else Republic.Subtle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(Republic.SmallCorner)
                        .background(Republic.Oled.copy(alpha = 0.52f))
                        .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
                        .clickable(enabled = option.enabled, role = Role.Button) {
                            onDismiss()
                            option.onClick()
                        }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background((if (option.enabled) option.tint else Republic.Subtle).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(option.icon, null, Modifier.size(18.dp), tint = if (option.enabled) option.tint else Republic.Subtle)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall, color = ink)
                        option.subtitle?.let { Caption(it, maxLines = 1) }
                    }
                    Icon(Glyphs.ChevronRight, null, Modifier.size(16.dp), tint = Republic.Subtle)
                }
            }
        }
    }
}
