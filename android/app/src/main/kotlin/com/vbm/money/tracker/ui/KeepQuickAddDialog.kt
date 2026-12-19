package com.vbm.money.tracker.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vbm.money.tracker.R

/** Asked once: keep the + Expense / + Income notification? Keeping it is the default answer. */
@Composable
fun KeepQuickAddDialog(onKeep: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.keep_quick_add_title)) },
        text = { Text(stringResource(R.string.keep_quick_add_text)) },
        confirmButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.keep_quick_add_yes)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.keep_quick_add_no)) } },
    )
}
