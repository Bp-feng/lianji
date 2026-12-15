package com.gymlog.app.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * A number field for tight rows (a kcal next to a food, a distance next to the set
 * buttons). The standard OutlinedTextField keeps 16 dp inside on each side, which in a narrow
 * field leaves the number almost no room: here it is 8 dp, so the number shows in full. Drawn like
 * [LianjiField]: a grey rounded box, no outline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    suffix: String? = null,
    decimal: Boolean = false,
    keyboardType: KeyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = lianjiFieldColors()
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = textAlign),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        interactionSource = interaction,
    ) { inner ->
        TextFieldDefaults.DecorationBox(
            value = value,
            innerTextField = inner,
            enabled = true,
            singleLine = true,
            visualTransformation = VisualTransformation.None,
            interactionSource = interaction,
            label = label?.let { { Text(it, maxLines = 1) } },
            suffix = suffix?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
            colors = colors,
            shape = shape,
            contentPadding = if (label != null) {
                TextFieldDefaults.contentPaddingWithLabel(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            } else {
                TextFieldDefaults.contentPaddingWithoutLabel(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            },
            container = {
                TextFieldDefaults.Container(enabled = true, isError = false, interactionSource = interaction, colors = colors, shape = shape)
            },
        )
    }
}
