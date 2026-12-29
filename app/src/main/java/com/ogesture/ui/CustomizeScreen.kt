package com.ogesture.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ogesture.R
import com.ogesture.data.GestureSettings
import com.ogesture.tasks.SystemTasks
import com.ogesture.ui.theme.systemAccent
import kotlin.math.roundToInt
import rikka.shizuku.Shizuku

/** Sliders for how gestures are recognised and how they look. Changes apply right away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeScreen(onBack: () -> Unit, viewModel: MainViewModel = viewModel()) {
    val settings by viewModel.gestureSettings.collectAsState()
    val showZones by viewModel.showZones.collectAsState()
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
                    TextButton(onClick = { update { GestureSettings() } }) {
                        Text(stringResource(R.string.customize_reset))
                    }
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
                SwitchRow(R.string.customize_show_zones, R.string.customize_show_zones_desc, showZones) {
                    viewModel.setShowZones(it)
                }
            }

            Header(R.string.customize_home_header)
            SettingsCard {
                SliderRow(R.string.customize_swipe_distance, R.string.unit_dp, settings.homeSwipeDp, GestureSettings.HOME_SWIPE_DP) { v ->
                    update { it.copy(homeSwipeDp = v) }
                }
                SliderRow(R.string.customize_hold_time, R.string.unit_ms, settings.holdMs, GestureSettings.HOLD_MS, step = 10) { v ->
                    update { it.copy(holdMs = v) }
                }
                SliderRow(R.string.customize_hold_movement, R.string.unit_dp, settings.holdMovementDp, GestureSettings.HOLD_MOVEMENT_DP) { v ->
                    update { it.copy(holdMovementDp = v) }
                }
                SliderRow(R.string.customize_zone_height, R.string.unit_dp, settings.bottomHeightDp, GestureSettings.ZONE_DEPTH_DP) { v ->
                    update { it.copy(bottomHeightDp = v) }
                }
                SliderRow(R.string.customize_zone_width, R.string.unit_percent, settings.bottomWidthPercent, GestureSettings.ZONE_LENGTH_PERCENT) { v ->
                    update { it.copy(bottomWidthPercent = v) }
                }
            }

            Header(R.string.customize_switch_header)
            SettingsCard {
                SwitchRow(R.string.customize_switch_apps, R.string.customize_switch_apps_desc, settings.switchApps) { v ->
                    update { it.copy(switchApps = v) }
                }
                if (settings.switchApps) {
                    SliderRow(R.string.customize_swipe_distance, R.string.unit_dp, settings.switchSwipeDp, GestureSettings.SWITCH_SWIPE_DP) { v ->
                        update { it.copy(switchSwipeDp = v) }
                    }
                    SystemTasksRow()
                }
            }

            Header(R.string.gesture_back_label)
            SettingsCard {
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

            Header(R.string.customize_look_header)
            SettingsCard {
                ColorRow(
                    selected = settings.indicatorColor,
                    custom = settings.customColor,
                    onPreset = { v -> update { it.copy(indicatorColor = v) } },
                    onCustom = { v -> update { it.copy(indicatorColor = v, customColor = v) } },
                )
                SliderRow(R.string.customize_size, R.string.unit_percent, settings.indicatorSizePercent, GestureSettings.INDICATOR_SIZE_PERCENT) { v ->
                    update { it.copy(indicatorSizePercent = v) }
                }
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
        }
    }
}

/** Row on the main screen that opens [CustomizeScreen]. */
@Composable
fun CustomizeEntryCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.customize_entry_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

/** Where the list of apps comes from, with a way to allow the better source. */
@Composable
private fun SystemTasksRow() {
    var status by remember { mutableStateOf(SystemTasks.status()) }
    DisposableEffect(Unit) {
        val received = Shizuku.OnBinderReceivedListener { status = SystemTasks.status() }
        val dead = Shizuku.OnBinderDeadListener { status = SystemTasks.status() }
        val answered = Shizuku.OnRequestPermissionResultListener { _, _ -> status = SystemTasks.status() }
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.customize_system_recents),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(
                    when (status) {
                        SystemTasks.Status.READY -> R.string.customize_system_recents_ready
                        SystemTasks.Status.NOT_ALLOWED -> R.string.customize_system_recents_ask
                        SystemTasks.Status.NOT_RUNNING -> R.string.customize_system_recents_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (status == SystemTasks.Status.NOT_ALLOWED) {
            TextButton(onClick = { Shizuku.requestPermission(0) }) {
                Text(stringResource(R.string.reliability_battery_action))
            }
        }
    }
}

@Composable
private fun SwitchRow(
    @StringRes label: Int,
    @StringRes description: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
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
