package com.dsvpn.app.ui.components

import androidx.compose.runtime.Composable

@Composable
fun DeleteProfilesDialog(
    names: List<String>,
    willDisconnect: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val single = names.singleOrNull()
    ConfirmDialog(
        title = if (single != null) "Delete $single?" else "Delete ${names.size} profiles?",
        text = buildString {
            if (willDisconnect) append("The VPN will disconnect. ")
            append(if (single != null) "Its key is deleted too." else "Their keys are deleted too.")
            append(" This can't be undone.")
        },
        confirmLabel = "Delete",
        dismissLabel = "Cancel",
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
