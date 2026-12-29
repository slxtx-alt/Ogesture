package com.ogesture.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogesture.R
import com.ogesture.data.GestureSettings
import com.ogesture.data.ZoneId

/** The gestures as the user knows them. */
enum class Gesture(@param:StringRes val label: Int, @param:StringRes val description: Int) {
    BACK(R.string.gesture_back_label, R.string.gesture_back_desc),
    HOME(R.string.gesture_home_label, R.string.gesture_home_desc),
    RECENTS(R.string.gesture_recents_label, R.string.gesture_recents_desc),
    SWITCH_APPS(R.string.gesture_switch_label, R.string.gesture_switch_desc);

    fun isOn(settings: GestureSettings): Boolean = when (this) {
        BACK -> settings.back
        HOME -> settings.home
        RECENTS -> settings.recents
        SWITCH_APPS -> settings.switchApps
    }

    fun turn(on: Boolean, settings: GestureSettings): GestureSettings = when (this) {
        BACK -> settings.copy(back = on)
        HOME -> settings.copy(home = on)
        RECENTS -> settings.copy(recents = on)
        SWITCH_APPS -> settings.copy(switchApps = on)
    }
}

/** The gesture's own settings as they were out of the box. Leaves it on or off as it is. */
fun Gesture.reset(settings: GestureSettings): GestureSettings {
    val d = GestureSettings()
    return when (this) {
        Gesture.BACK -> settings.copy(
            backSwipeDp = d.backSwipeDp,
            sideThicknessDp = d.sideThicknessDp,
            sideLengthPercent = d.sideLengthPercent,
        )
        Gesture.HOME -> settings.copy(homeSwipeDp = d.homeSwipeDp)
        Gesture.RECENTS -> settings.copy(holdMs = d.holdMs, holdMovementDp = d.holdMovementDp)
        Gesture.SWITCH_APPS -> settings.copy(
            switchSwipeDp = d.switchSwipeDp,
            skipClosedApps = d.skipClosedApps,
        )
    }
}

/** The touch zones the gesture starts from. */
val Gesture.zones: Set<ZoneId>
    get() = if (this == Gesture.BACK) setOf(ZoneId.LEFT_EDGE, ZoneId.RIGHT_EDGE) else setOf(ZoneId.BOTTOM)

/** A gesture's icon, name and how to do it, or that it is off. */
@Composable
fun GestureRow(
    gesture: Gesture,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) = IconRow(
    label = gesture.label,
    description = if (enabled) gesture.description else R.string.gesture_off,
    modifier = modifier,
    icon = {
        when (gesture) {
            Gesture.BACK -> BackIcon()
            Gesture.HOME -> HomeIcon()
            Gesture.RECENTS -> RecentsIcon()
            Gesture.SWITCH_APPS -> SwitchAppsIcon()
        }
    },
    trailing = trailing,
)

/** The zone the three bottom gestures share, listed among them. */
@Composable
fun BottomEdgeRow(modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) = IconRow(
    label = R.string.bottom_edge_label,
    description = R.string.bottom_edge_desc,
    modifier = modifier,
    icon = { BottomEdgeIcon() },
    trailing = trailing,
)

@Composable
private fun IconRow(
    @StringRes label: Int,
    @StringRes description: Int,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(label), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing()
    }
}

@Composable
private fun BackIcon() {
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Canvas(modifier = Modifier.size(14.dp)) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        val triangle = Path().apply {
            moveTo(size.width - inset, inset)
            lineTo(size.width - inset, size.height - inset)
            lineTo(inset, size.height / 2)
            close()
        }
        drawPath(
            path = triangle,
            color = color,
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun HomeIcon() {
    Box(
        modifier = Modifier
            .size(15.dp)
            .border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = CircleShape,
            ),
    )
}

@Composable
private fun RecentsIcon() {
    Box(
        modifier = Modifier
            .size(14.dp)
            .border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(2.dp),
            ),
    )
}

@Composable
private fun SwitchAppsIcon() {
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Canvas(modifier = Modifier.size(width = 18.dp, height = 14.dp)) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        val head = 4.dp.toPx()
        val middle = size.height / 2
        val arrows = Path().apply {
            moveTo(inset, middle)
            lineTo(size.width - inset, middle)
            moveTo(inset + head, middle - head)
            lineTo(inset, middle)
            lineTo(inset + head, middle + head)
            moveTo(size.width - inset - head, middle - head)
            lineTo(size.width - inset, middle)
            lineTo(size.width - inset - head, middle + head)
        }
        drawPath(
            path = arrows,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun BottomEdgeIcon() {
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        drawLine(
            color,
            start = Offset(inset, size.height - inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val head = 4.dp.toPx()
        val arrow = Path().apply {
            moveTo(size.width / 2 - head, head + inset)
            lineTo(size.width / 2, inset)
            lineTo(size.width / 2 + head, head + inset)
            moveTo(size.width / 2, inset)
            lineTo(size.width / 2, size.height - 3 * stroke)
        }
        drawPath(arrow, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
