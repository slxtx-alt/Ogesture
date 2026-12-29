package com.ogesture.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ogesture.R
import com.ogesture.data.GestureSettings
import com.ogesture.data.IndicatorMode
import com.ogesture.data.ZoneId
import com.ogesture.service.OpenApps
import com.ogesture.ui.theme.systemAccent
import rikka.shizuku.Shizuku
import kotlin.math.roundToInt

/** How the gestures look and feel. Changes apply right away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeScreen(onBack: () -> Unit, viewModel: MainViewModel = viewModel()) {
    val settings by viewModel.gestureSettings.collectAsState()
    val update = viewModel::updateGestureSettings

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.customize_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.customize_back),
                        )
                    }
                },
                actions = {
                    ResetButton(settings, update, GestureSettings::withDefaultLook)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                ColorRow(
                    selected = settings.indicatorColor,
                    custom = settings.customColor,
                    onPreset = { v -> update { it.copy(indicatorColor = v) } },
                    onCustom = { v -> update { it.copy(indicatorColor = v, customColor = v) } },
                )
                SliderRow(R.string.customize_opacity, R.string.unit_percent, settings.indicatorOpacityPercent, GestureSettings.PERCENT) { v ->
                    update { it.copy(indicatorOpacityPercent = v) }
                }
                SliderRow(R.string.customize_speed, R.string.unit_percent, settings.animationSpeedPercent, GestureSettings.ANIMATION_SPEED_PERCENT) { v ->
                    update { it.copy(animationSpeedPercent = v) }
                }
                SliderRow(R.string.customize_vibration, R.string.unit_percent, settings.vibrationPercent, GestureSettings.PERCENT) { v ->
                    update { it.copy(vibrationPercent = v) }
                }
            }

            Header(R.string.customize_mode)
            SettingsCard {
                val mode = settings.indicatorMode
                ModeRow(mode) { v -> update { it.copy(indicatorMode = v) } }
                // Each style keeps its own sizes.
                key(mode) {
                    SliderRow(R.string.size_bottom, R.string.unit_percent, settings.bottomSizes.getValue(mode), GestureSettings.INDICATOR_SIZE_PERCENT) { v ->
                        update { it.copy(bottomSizes = it.bottomSizes + (mode to v)) }
                    }
                    SliderRow(R.string.size_side, R.string.unit_percent, settings.sideSizes.getValue(mode), GestureSettings.INDICATOR_SIZE_PERCENT) { v ->
                        update { it.copy(sideSizes = it.sideSizes + (mode to v)) }
                    }
                }
            }
        }
    }
}

/**
 * The main screen's gestures. Each can be turned off, and opens up to its own settings; while
 * it is open, the edge it starts from is tinted, so changes to it can be seen.
 */
@Composable
fun GesturesCard(
    settings: GestureSettings,
    update: ((GestureSettings) -> GestureSettings) -> Unit,
    showZones: (Set<ZoneId>) -> Unit,
) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(section: String) { opened = section.takeIf { opened != section } }

    val openGesture = Gesture.entries.firstOrNull { it.name == opened && it.isOn(settings) }
    val zones = when {
        openGesture != null -> openGesture.zones
        opened == BOTTOM_EDGE -> setOf(ZoneId.BOTTOM)
        else -> emptySet()
    }
    // Only while this screen is in front: the tint must not follow the user into other apps.
    LifecycleResumeEffect(zones) {
        showZones(zones)
        onPauseOrDispose { showZones(emptySet()) }
    }

    SettingsCard {
        for (gesture in Gesture.entries) {
            val on = gesture.isOn(settings)
            val name = stringResource(gesture.label)
            val expanded = gesture == openGesture
            GestureRow(
                gesture,
                enabled = on,
                modifier = Modifier.clickable(enabled = on) { toggle(gesture.name) },
            ) {
                if (on) ExpandArrow(name, expanded)
                Switch(
                    checked = on,
                    onCheckedChange = { v -> update { gesture.turn(v, it) } },
                    modifier = Modifier.semantics { contentDescription = name },
                )
            }
            Expandable(expanded, settings, update, gesture::reset) {
                GestureSliders(gesture, settings, update)
            }
        }
        if (settings.home || settings.recents || settings.switchApps) {
            val expanded = opened == BOTTOM_EDGE
            BottomEdgeRow(modifier = Modifier.clickable { toggle(BOTTOM_EDGE) }) {
                ExpandArrow(stringResource(R.string.bottom_edge_label), expanded)
            }
            Expandable(expanded, settings, update, GestureSettings::withDefaultBottomEdge) {
                SliderRow(R.string.customize_zone_height, R.string.unit_dp, settings.bottomHeightDp, GestureSettings.ZONE_DEPTH_DP) { v ->
                    update { it.copy(bottomHeightDp = v) }
                }
                SliderRow(R.string.customize_zone_width, R.string.unit_percent, settings.bottomWidthPercent, GestureSettings.ZONE_LENGTH_PERCENT) { v ->
                    update { it.copy(bottomWidthPercent = v) }
                }
            }
        }
    }
}

private const val BOTTOM_EDGE = "BOTTOM_EDGE"

@Composable
private fun ExpandArrow(name: String, expanded: Boolean) {
    val turned by animateFloatAsState(if (expanded) 180f else 0f, label = "arrow")
    Icon(
        Icons.Filled.KeyboardArrowDown,
        contentDescription = stringResource(R.string.customize_gesture_settings, name),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.rotate(turned),
    )
}

/** Settings that unfold straight down below their row, with a way back to the defaults. */
@Composable
private fun Expandable(
    expanded: Boolean,
    settings: GestureSettings,
    update: ((GestureSettings) -> GestureSettings) -> Unit,
    reset: (GestureSettings) -> GestureSettings,
    sliders: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            sliders()
            Box(modifier = Modifier.align(Alignment.End).padding(horizontal = 12.dp)) {
                ResetButton(settings, update, reset)
            }
        }
    }
}

/** Greyed out when there is nothing to put back. */
@Composable
private fun ResetButton(
    settings: GestureSettings,
    update: ((GestureSettings) -> GestureSettings) -> Unit,
    reset: (GestureSettings) -> GestureSettings,
) {
    TextButton(onClick = { update(reset) }, enabled = reset(settings) != settings) {
        Text(stringResource(R.string.customize_reset))
    }
}

@Composable
private fun GestureSliders(
    gesture: Gesture,
    settings: GestureSettings,
    update: ((GestureSettings) -> GestureSettings) -> Unit,
) {
    when (gesture) {
        Gesture.BACK -> {
            SliderRow(R.string.customize_swipe_distance, R.string.unit_dp, settings.backSwipeDp, GestureSettings.BACK_SWIPE_DP) { v ->
                update { it.copy(backSwipeDp = v) }
            }
            SliderRow(R.string.customize_zone_thickness, R.string.unit_dp, settings.sideThicknessDp, GestureSettings.ZONE_DEPTH_DP) { v ->
                update { it.copy(sideThicknessDp = v) }
            }
            SliderRow(R.string.customize_zone_length, R.string.unit_percent, settings.sideLengthPercent, GestureSettings.ZONE_LENGTH_PERCENT) { v ->
                update { it.copy(sideLengthPercent = v) }
            }
        }
        Gesture.HOME ->
            SliderRow(R.string.customize_swipe_distance, R.string.unit_dp, settings.homeSwipeDp, GestureSettings.HOME_SWIPE_DP) { v ->
                update { it.copy(homeSwipeDp = v) }
            }
        Gesture.RECENTS -> {
            SliderRow(R.string.customize_hold_time, R.string.unit_ms, settings.holdMs, GestureSettings.HOLD_MS, step = 10) { v ->
                update { it.copy(holdMs = v) }
            }
            SliderRow(R.string.customize_hold_movement, R.string.unit_dp, settings.holdMovementDp, GestureSettings.HOLD_MOVEMENT_DP) { v ->
                update { it.copy(holdMovementDp = v) }
            }
        }
        Gesture.SWITCH_APPS -> {
            SliderRow(R.string.customize_swipe_distance, R.string.unit_dp, settings.switchSwipeDp, GestureSettings.SWITCH_SWIPE_DP) { v ->
                update { it.copy(switchSwipeDp = v) }
            }
            ShizukuRow(settings.skipClosedApps) { v -> update { it.copy(skipClosedApps = v) } }
        }
    }
}

/** Optional access to which apps were closed in Recents. */
@Composable
private fun ShizukuRow(on: Boolean, onChange: (Boolean) -> Unit) {
    var access by remember { mutableStateOf(OpenApps.access()) }
    DisposableEffect(Unit) {
        val received = Shizuku.OnBinderReceivedListener { access = OpenApps.access() }
        val dead = Shizuku.OnBinderDeadListener { access = OpenApps.access() }
        val answered = Shizuku.OnRequestPermissionResultListener { _, _ -> access = OpenApps.access() }
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(answered)
        onDispose {
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
            Shizuku.removeRequestPermissionResultListener(answered)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.shizuku_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(
                    when (access) {
                        OpenApps.Access.READY -> if (on) R.string.shizuku_ready else R.string.shizuku_turned_off
                        OpenApps.Access.NOT_ALLOWED -> R.string.shizuku_ask
                        OpenApps.Access.NOT_RUNNING -> R.string.shizuku_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when (access) {
            OpenApps.Access.READY -> {
                val name = stringResource(R.string.shizuku_title)
                Switch(
                    checked = on,
                    onCheckedChange = onChange,
                    modifier = Modifier.semantics { contentDescription = name },
                )
            }
            OpenApps.Access.NOT_ALLOWED -> TextButton(
                onClick = {
                    onChange(true)
                    Shizuku.requestPermission(0)
                },
            ) {
                Text(stringResource(R.string.shizuku_allow))
            }
            OpenApps.Access.NOT_RUNNING -> Unit
        }
    }
}

@Composable
private fun Header(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp), content = content)
    }
}

/** Follows the finger locally and saves on release: each save re-creates the touch zones. */
@Composable
private fun SliderRow(
    @StringRes label: Int,
    @StringRes unit: Int,
    value: Int,
    range: IntRange,
    step: Int = 1,
    onChange: (Int) -> Unit,
) {
    var position by remember(value) { mutableFloatStateOf(value.toFloat()) }
    fun rounded() = ((position / step).roundToInt() * step).coerceIn(range)
    val name = stringResource(label)
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(unit, rounded()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = position,
            onValueChange = { position = it },
            // Read on release: a tap changes and releases before the row is redrawn.
            onValueChangeFinished = { onChange(rounded()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.semantics { contentDescription = name },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeRow(selected: IndicatorMode, onSelect: (IndicatorMode) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            IndicatorMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = mode == selected,
                    onClick = { onSelect(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, IndicatorMode.entries.size),
                    // The tick would squeeze the names.
                    icon = {},
                ) {
                    Text(
                        stringResource(
                            when (mode) {
                                IndicatorMode.NORMAL -> R.string.customize_mode_normal
                                IndicatorMode.ISRAEL -> R.string.customize_mode_israel
                                IndicatorMode.HOLY -> R.string.customize_mode_holy
                                IndicatorMode.EVIL -> R.string.customize_mode_evil
                            },
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Preset colours, then one swatch of the user's own. */
@Composable
private fun ColorRow(
    selected: Int,
    custom: Int?,
    onPreset: (Int) -> Unit,
    onCustom: (Int) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val preset = INDICATOR_COLORS.firstOrNull { (argb, _) -> argb == selected }
    val systemColor = systemAccent(LocalContext.current)
    fun shown(argb: Int) = if (argb == GestureSettings.SYSTEM_COLOR) systemColor else argb

    if (picking) {
        ColorPickerDialog(
            initial = custom ?: shown(selected),
            onPick = {
                picking = false
                onCustom(it)
            },
            onDismiss = { picking = false },
        )
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.customize_color), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(preset?.second ?: R.string.color_custom),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            for ((argb, nameRes) in INDICATOR_COLORS) {
                Swatch(
                    name = stringResource(nameRes),
                    fill = SolidColor(Color(shown(argb))),
                    selected = argb == selected,
                    onClick = { onPreset(argb) },
                )
            }
            Swatch(
                name = stringResource(R.string.color_custom),
                fill = custom?.let { SolidColor(Color(it)) } ?: Brush.sweepGradient(HUE_STOPS),
                selected = preset == null,
                onClick = { picking = true },
            ) {
                // Marks the one swatch that opens something, on any colour underneath.
                Icon(
                    imageVector = if (custom == null) Icons.Filled.Add else Icons.Filled.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(18.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                        .padding(3.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.Swatch(
    name: String,
    fill: Brush,
    selected: Boolean,
    onClick: () -> Unit,
    badge: @Composable () -> Unit = {},
) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .sizeIn(maxWidth = 44.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = name }
                .border(
                    width = 3.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = CircleShape,
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize(0.72f)
                    .background(fill, CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) { badge() }
        }
    }
}

private val INDICATOR_COLORS = listOf(
    GestureSettings.SYSTEM_COLOR to R.string.color_system,
    GestureSettings.DARK_COLOR to R.string.color_dark,
    0xFFFFFFFF.toInt() to R.string.color_white,
    0xFF4C8DF6.toInt() to R.string.color_blue,
    0xFF34A871.toInt() to R.string.color_green,
    0xFFF29C38.toInt() to R.string.color_orange,
    0xFFE5588A.toInt() to R.string.color_pink,
)
