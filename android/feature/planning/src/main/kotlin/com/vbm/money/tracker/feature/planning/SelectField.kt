package com.vbm.money.tracker.feature.planning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons

/** One choice in a [SelectField]. */
data class SelectOption<T>(val value: T, val label: String, val leading: (@Composable () -> Unit)? = null)

/** A read-only field that opens a menu of choices. */
@Composable
fun <T> SelectField(
    label: String,
    shown: String,
    options: List<SelectOption<T>>,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ScribbleIcon(ScribbleIcons.ChevronRight, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // The text field ignores taps when read-only; this layer opens the menu instead.
        Box(Modifier.matchParentSize().clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = label) { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.label) },
                    leadingIcon = o.leading,
                    onClick = {
                        onPick(o.value)
                        open = false
                    },
                )
            }
        }
    }
}
