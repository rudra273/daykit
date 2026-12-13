@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.daykit.core.designsystem.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.extendedColors

/** Filled text field: no underline, focused primary border, error state. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    label: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.extendedColors.fieldFill,
        unfocusedContainerColor = MaterialTheme.extendedColors.fieldFill,
        disabledContainerColor = MaterialTheme.extendedColors.fieldFill,
        errorContainerColor = MaterialTheme.extendedColors.fieldFill,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.extendedColors.fieldFill,
        disabledBorderColor = MaterialTheme.extendedColors.fieldFill,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        cursorColor = MaterialTheme.colorScheme.primary,
    )
    if (singleLine) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = placeholder?.let { { Text(it) } },
            label = label?.let { { Text(it) } },
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isError = isError,
            supportingText = supportingText?.let { { Text(it) } },
            singleLine = true,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = MaterialTheme.shapes.small,
            colors = colors,
        )
        return
    }

    // Multiline OutlinedTextField(String) does not call BringIntoView while typing inside
    // a verticalScroll container. Track cursor layout and explicitly bring the active line
    // into the parent scrollable as the user types or moves the cursor.
    val interactionSource = remember { MutableInteractionSource() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    var innerHeightPx by remember { mutableIntStateOf(0) }
    var textFieldValueState by remember { mutableStateOf(TextFieldValue(text = value)) }
    val textFieldValue = if (textFieldValueState.text == value) {
        textFieldValueState
    } else {
        textFieldValueState.copy(
            text = value,
            selection = TextRange(
                start = textFieldValueState.selection.start.coerceIn(0, value.length),
                end = textFieldValueState.selection.end.coerceIn(0, value.length),
            ),
            composition = textFieldValueState.composition?.let {
                TextRange(
                    start = it.start.coerceIn(0, value.length),
                    end = it.end.coerceIn(0, value.length),
                )
            },
        )
    }
    var lastTextValue by remember(value) { mutableStateOf(value) }

    LaunchedEffect(isFocused, textFieldValue.text, textFieldValue.selection, textLayoutResult, innerHeightPx) {
        if (!isFocused) return@LaunchedEffect
        val layout = textLayoutResult ?: return@LaunchedEffect
        val offset = textFieldValue.selection.end.coerceIn(0, layout.layoutInput.text.length)
        val rawRect = layout.getCursorRect(offset)
        val maxY = innerHeightPx.takeIf { it > 0 }?.toFloat()
        val rect = if (maxY != null) {
            Rect(
                left = rawRect.left,
                top = rawRect.top.coerceIn(0f, maxY),
                right = rawRect.right,
                bottom = rawRect.bottom.coerceIn(0f, maxY),
            )
        } else {
            rawRect
        }
        bringIntoViewRequester.bringIntoView(rect)
    }

    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface else colors.disabledTextColor
    val mergedTextStyle = LocalTextStyle.current.merge(TextStyle(color = textColor))
    val shape = MaterialTheme.shapes.small

    BasicTextField(
        value = textFieldValue,
        onValueChange = { updated ->
            textFieldValueState = updated
            val changed = lastTextValue != updated.text
            lastTextValue = updated.text
            if (changed) onValueChange(updated.text)
        },
        modifier = modifier
            .fillMaxWidth()
            .then(if (label != null) Modifier.padding(top = 8.dp) else Modifier)
            .defaultMinSize(
                minWidth = OutlinedTextFieldDefaults.MinWidth,
                minHeight = OutlinedTextFieldDefaults.MinHeight,
            )
            .onFocusChanged { isFocused = it.isFocused },
        enabled = enabled,
        textStyle = mergedTextStyle,
        cursorBrush = SolidColor(if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        singleLine = false,
        onTextLayout = { textLayoutResult = it },
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                visualTransformation = visualTransformation,
                innerTextField = {
                    Box(
                        modifier = Modifier
                            .bringIntoViewRequester(bringIntoViewRequester)
                            .onSizeChanged { innerHeightPx = it.height },
                    ) {
                        innerTextField()
                    }
                },
                placeholder = placeholder?.let { { Text(it) } },
                label = label?.let { { Text(it) } },
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                supportingText = supportingText?.let { { Text(it) } },
                singleLine = false,
                enabled = enabled,
                isError = isError,
                interactionSource = interactionSource,
                colors = colors,
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = isError,
                        interactionSource = interactionSource,
                        colors = colors,
                        shape = shape,
                    )
                },
            )
        },
    )
}

/** Pill-shaped search bar. */
@Composable
fun AppSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                }
            }
        } else null,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.extendedColors.fieldFill,
            unfocusedContainerColor = MaterialTheme.extendedColors.fieldFill,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.extendedColors.fieldFill,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLeadingIconColor = MaterialTheme.extendedColors.textMuted,
            unfocusedLeadingIconColor = MaterialTheme.extendedColors.textMuted,
            cursorColor = MaterialTheme.colorScheme.primary,
        ),
    )
}
