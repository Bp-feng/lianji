package com.gymlog.app.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.LocalLianjiColors

/*
 * Form parts after openGym's (AGPL-3.0; see NOTICE.md): fields are soft grey rounded boxes with no
 * outline, settings-style rows carry their value (a number to type, a choice, a stepper) on the
 * right, and secondary buttons are a wash of the accent. Redrawn in Compose; no code of openGym's.
 */

private val FieldShape = RoundedCornerShape(10.dp)

/**
 * Grey box, no outline or underline. [container] null: a see-through grey (the search box's), which
 * shows on a card, in a dialog and on the page alike.
 */
@Composable
fun lianjiFieldColors(container: Color? = null): TextFieldColors {
    val c = LocalLianjiColors.current
    val bg = container ?: c.segTrack
    return TextFieldDefaults.colors(
        focusedTextColor = c.label,
        unfocusedTextColor = c.label,
        disabledTextColor = c.label2,
        focusedContainerColor = bg,
        unfocusedContainerColor = bg,
        disabledContainerColor = bg,
        errorContainerColor = bg,
        cursorColor = c.accent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLabelColor = c.accentInk,
        unfocusedLabelColor = c.label2,
        disabledLabelColor = c.label3,
        focusedPlaceholderColor = c.label3,
        unfocusedPlaceholderColor = c.label3,
        focusedSuffixColor = c.label2,
        unfocusedSuffixColor = c.label2,
        focusedPrefixColor = c.label2,
        unfocusedPrefixColor = c.label2,
        focusedSupportingTextColor = c.label2,
        unfocusedSupportingTextColor = c.label2,
        focusedTrailingIconColor = c.label2,
        unfocusedTrailingIconColor = c.label2,
        focusedLeadingIconColor = c.label2,
        unfocusedLeadingIconColor = c.label2,
    )
}

/** The app's text field (in place of Material's outlined one). */
@Composable
fun LianjiField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    container: Color? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = FieldShape,
        colors = lianjiFieldColors(container),
    )
}

/** [LianjiField] for a [TextFieldValue] (when the cursor position matters). */
@Composable
fun LianjiField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    container: Color? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = FieldShape,
        colors = lianjiFieldColors(container),
    )
}

/** A secondary button: a wash of the accent with the accent's text (in place of an outlined one). */
@Composable
fun SoftButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val c = LocalLianjiColors.current
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accentSoft,
            contentColor = c.accentInk,
            disabledContainerColor = c.fill,
            disabledContentColor = c.label3,
        ),
        elevation = null,
        contentPadding = contentPadding,
        content = content,
    )
}

/** One choice of a list (a dialog's or a page's): the text, and a check mark when it is the one picked. */
@Composable
fun ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = false,
) {
    val c = LocalLianjiColors.current
    ListRow(
        title,
        modifier.semantics { this.selected = selected },
        subtitle = subtitle,
        divider = divider,
        onClick = onClick,
        trailing = {
            if (selected) Icon(Icons.Default.Check, contentDescription = tr("已选", "Picked", "Selezionato"), tint = c.accentInk, modifier = Modifier.size(22.dp))
            else Spacer(Modifier.size(22.dp))
        },
    )
}

/** A row with − value + on the right. [onValueClick]: tapping the number (to type one). */
@Composable
fun StepperRow(
    title: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = false,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
    valueWidth: Dp = 56.dp,
) {
    val c = LocalLianjiColors.current
    ListRow(
        title,
        modifier,
        subtitle = subtitle,
        divider = divider,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Icons.Default.Remove, tr("减少", "Less", "Meno"), onMinus, enabled = minusEnabled, container = c.fill, modifier = Modifier.size(32.dp))
                Text(
                    value,
                    color = c.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = valueWidth).padding(horizontal = 4.dp),
                )
                RoundIconButton(Icons.Default.Add, tr("增加", "More", "Più"), onPlus, enabled = plusEnabled, container = c.fill, modifier = Modifier.size(32.dp))
            }
        },
    )
}

/** A row with a number or short text typed in on the right ("年龄  30 岁"). */
@Composable
fun FieldRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    suffix: String? = null,
    subtitle: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    divider: Boolean = false,
    fieldWidth: Dp = 110.dp,
    isError: Boolean = false,
) {
    val c = LocalLianjiColors.current
    val red = Color(0xFFFF3B30)
    ListRow(
        title,
        modifier,
        subtitle = subtitle,
        divider = divider,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(fieldWidth), contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = c.label3, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = TextStyle(color = if (isError) red else c.label, fontSize = 17.sp, textAlign = TextAlign.End),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (suffix != null) Text(suffix, color = c.label2, fontSize = 17.sp, modifier = Modifier.padding(start = 4.dp))
            }
        },
    )
}

/** A row whose value is picked from a short list, shown in a menu at the right. */
@Composable
fun <T> PickerRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = false,
) {
    val c = LocalLianjiColors.current
    var open by remember { mutableStateOf(false) }
    ListRow(
        title,
        modifier,
        subtitle = subtitle,
        divider = divider,
        onClick = { open = true },
        trailing = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label(selected), color = c.label2, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                    Icon(Icons.Default.UnfoldMore, contentDescription = null, tint = c.label3, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    options.forEach { o ->
                        DropdownMenuItem(
                            text = { Text(label(o)) },
                            onClick = { open = false; onPick(o) },
                            trailingIcon = if (o == selected) ({ Icon(Icons.Default.Check, contentDescription = null, tint = c.accentInk) }) else null,
                        )
                    }
                }
            }
        },
    )
}

/** Free text written straight on a card (notes, injuries), with a faint hint while empty. */
@Composable
fun NoteField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 3,
    divider: Boolean = false,
    singleLine: Boolean = false,
    textStyle: TextStyle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
) {
    val c = LocalLianjiColors.current
    Box(
        modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, 16.dp) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, color = c.label3, style = textStyle)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines,
            textStyle = textStyle.copy(color = c.label),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
