package com.ogesture.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ogesture.R
import com.ogesture.data.formatHexColor
import com.ogesture.data.parseHexColor
import com.ogesture.ui.overlay.IndicatorStyle

/** Picks any opaque colour by hue, saturation and brightness, or by hex code. */
@Composable
fun ColorPickerDialog(initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val start = remember(initial) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) }
    }
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    var hex by rememberSaveable { mutableStateOf(formatHexColor(initial)) }

    fun picked() = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    val hexValid = parseHexColor(hex) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.color_picker_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HandlePreview(picked())
                GradientSlider(
                    label = R.string.color_picker_hue,
                    value = hue,
                    range = 0f..360f,
                    colors = HUE_STOPS,
                ) { hue = it; hex = formatHexColor(picked()) }
                GradientSlider(
                    label = R.string.color_picker_saturation,
                    value = saturation,
                    range = 0f..1f,
                    colors = listOf(Color.hsv(hue, 0f, brightness), Color.hsv(hue, 1f, brightness)),
                ) { saturation = it; hex = formatHexColor(picked()) }
                GradientSlider(
                    label = R.string.color_picker_brightness,
                    value = brightness,
                    range = 0f..1f,
                    colors = listOf(Color.Black, Color.hsv(hue, saturation, 1f)),
                ) { brightness = it; hex = formatHexColor(picked()) }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { typed ->
                        hex = typed.trim().removePrefix("#").take(6).uppercase()
                        parseHexColor(hex)?.let { argb ->
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(argb, hsv)
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                        }
                    },
                    label = { Text(stringResource(R.string.color_picker_hex)) },
                    prefix = { Text("#") },
                    isError = !hexValid,
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                // The typed code is exact; going through HSV can be off by one.
                onClick = { parseHexColor(hex)?.let(onPick) },
                enabled = hexValid,
            ) { Text(stringResource(R.string.color_picker_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.color_picker_cancel)) }
        },
    )
}

/** The back arrow and the bar, in the picked colour. */
@Composable
private fun HandlePreview(argb: Int) {
    val contrast = Color(IndicatorStyle(color = argb).contrastColor)
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.shapes.large)
            .padding(vertical = 18.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).background(Color(argb), CircleShape),
        ) {
            Text("‹", color = contrast, style = MaterialTheme.typography.titleLarge)
        }
        Box(Modifier.size(width = 108.dp, height = 5.dp).background(Color(argb), CircleShape))
    }
}

/** The app's usual slider, with the track showing what each position gives. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradientSlider(
    @StringRes label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: List<Color>,
    onChange: (Float) -> Unit,
) {
    val name = stringResource(label)
    Column {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = name },
            track = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(Brush.horizontalGradient(colors), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
            },
        )
    }
}

/** Once around the colour wheel. */
internal val HUE_STOPS = List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }
