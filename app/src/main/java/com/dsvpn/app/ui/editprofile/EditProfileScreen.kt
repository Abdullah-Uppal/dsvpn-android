package com.dsvpn.app.ui.editprofile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.R
import com.dsvpn.app.ui.components.ConfirmDialog
import com.dsvpn.app.ui.components.DeleteProfilesDialog
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.DsvpnPageTopBar
import com.dsvpn.app.ui.components.DsvpnSection
import com.dsvpn.app.ui.components.ProfileBadge
import com.dsvpn.app.ui.components.ShapedIcon
import com.dsvpn.app.ui.components.topBarBlur

@Composable
fun EditProfileRoute(
    profileId: String?,
    onOpenVpnApps: () -> Unit,
    isCurrentScreen: Boolean,
    onSaved: (needsReconnect: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditProfileViewModel = hiltViewModel()
) {
    LaunchedEffect(profileId) { viewModel.initialize(profileId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isInUse by viewModel.isInUse.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isSaved) { if (uiState.isSaved) onSaved(uiState.needsReconnect) }

    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsStateWithLifecycle()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // This screen is still shown while it slides away under the app list, which handles back itself.
    BackHandler(enabled = isCurrentScreen && hasUnsavedChanges) { confirmDiscard = true }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard changes?",
            text = "Your changes to this profile haven't been saved.",
            confirmLabel = "Discard",
            dismissLabel = "Keep editing",
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
            onDismiss = { confirmDiscard = false }
        )
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importKeyFile)
    }

    EditProfileScreen(
        uiState = uiState,
        isInUse = isInUse,
        onNameChange = viewModel::onNameChange,
        onAddressChange = viewModel::onServerAddressChange,
        onPortChange = viewModel::onPortChange,
        onLocalTunIpChange = viewModel::onLocalTunIpChange,
        onRemoteTunIpChange = viewModel::onRemoteTunIpChange,
        onDnsServersChange = viewModel::onDnsServersChange,
        onOpenVpnApps = onOpenVpnApps,
        onImportKeyText = viewModel::importKeyText,
        onImportKeyFile = { filePicker.launch(arrayOf("*/*")) },
        onSaveClick = viewModel::save,
        onDeleteClick = {
            viewModel.delete()
            onClose()
        },
        onCloseClick = { if (hasUnsavedChanges) confirmDiscard = true else onClose() },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    uiState: EditProfileUiState,
    isInUse: Boolean,
    onNameChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onLocalTunIpChange: (String) -> Unit,
    onRemoteTunIpChange: (String) -> Unit,
    onDnsServersChange: (String) -> Unit,
    onOpenVpnApps: () -> Unit,
    onImportKeyText: (String) -> Unit,
    onImportKeyFile: () -> Unit,
    onSaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) {
        DeleteProfilesDialog(
            names = listOf(uiState.name.ifBlank { "this profile" }),
            willDisconnect = isInUse,
            onConfirm = {
                confirmDelete = false
                onDeleteClick()
            },
            onDismiss = { confirmDelete = false }
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollState = rememberScrollState()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = DsvpnDefaults.pageColor,
        topBar = {
            DsvpnPageTopBar(
                title = if (uiState.isNewProfile) "New profile" else "Edit profile",
                onBack = onCloseClick,
                scrollBehavior = scrollBehavior,
                actions = {
                    Button(
                        onClick = onSaveClick,
                        shapes = ButtonDefaults.shapes(),
                        enabled = uiState.isSaveEnabled
                    ) {
                        Text("Save")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .topBarBlur(padding.calculateTopPadding(), scrollState)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            ProfileHeader(uiState)

            FormSection(title = "Server") {
                ProfileField(uiState.name, onNameChange, "Profile name")
                ProfileField(uiState.serverAddress, onAddressChange, "Server address", KeyboardType.Uri)
                ProfileField(uiState.port, onPortChange, "Port", KeyboardType.Number, uiState.portError)
            }

            DsvpnSection(title = "Apps") {
                SegmentedListItem(
                    onClick = onOpenVpnApps,
                    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                    colors = DsvpnDefaults.itemColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = { ShapedIcon(R.drawable.ic_apps) },
                    supportingContent = {
                        Text(
                            text = uiState.vpnAppsError ?: uiState.vpnAppsSummary,
                            color = if (uiState.vpnAppsError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Unspecified
                            }
                        )
                    },
                    trailingContent = {
                        Icon(painterResource(R.drawable.ic_chevron_right_outlined), contentDescription = null)
                    }
                ) {
                    Text("Apps using the VPN")
                }
            }

            FormSection(title = "Tunnel") {
                ProfileField(uiState.localTunIp, onLocalTunIpChange, "Local tunnel IP", error = uiState.localTunIpError)
                ProfileField(uiState.remoteTunIp, onRemoteTunIpChange, "Peer tunnel IP", error = uiState.remoteTunIpError)
                ProfileField(uiState.dnsServers, onDnsServersChange, "DNS servers", error = uiState.dnsServersError)
            }

            FormSection(title = "Key") {
                KeyStatus(uiState.keyFingerprint)
                KeyPasteField(keyError = uiState.keyError, onImportKeyText = onImportKeyText)
                LargeActionButton(
                    text = "Import key file",
                    icon = R.drawable.ic_upload_outlined,
                    onClick = onImportKeyFile
                )
                Text(
                    text = "Accepts a raw 32-byte vpn.key, or its base64/hex export",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!uiState.isNewProfile) {
                LargeActionButton(
                    text = "Delete profile",
                    icon = R.drawable.ic_delete,
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                )
            }
        }
    }
}

@Composable
private fun ProfileHeader(uiState: EditProfileUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ProfileBadge(profileId = uiState.profileId.orEmpty(), name = uiState.name, size = 104.dp)
        Column {
            Text(
                text = uiState.name.ifBlank { "Your server" },
                style = MaterialTheme.typography.headlineMediumEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (uiState.serverAddress.isBlank()) {
                    "Name it and add its address"
                } else {
                    "${uiState.serverAddress}:${uiState.port}"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FormSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    DsvpnSection(title = title) {
        Surface(
            color = DsvpnDefaults.itemColor,
            shape = MaterialTheme.shapes.largeIncreased,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun ProfileField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeyStatus(fingerprint: String?) {
    val colors = MaterialTheme.colorScheme
    val hasKey = fingerprint != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ShapedIcon(
            icon = if (hasKey) R.drawable.ic_check else R.drawable.ic_key_outlined,
            shape = if (hasKey) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Pentagon.toShape(),
            containerColor = if (hasKey) colors.primaryContainer else colors.errorContainer,
            contentColor = if (hasKey) colors.onPrimaryContainer else colors.onErrorContainer
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasKey) "Key loaded" else "No key imported yet",
                style = MaterialTheme.typography.titleMediumEmphasized
            )
            if (fingerprint != null) {
                Text(
                    text = "SHA256: $fingerprint",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KeyPasteField(keyError: String?, onImportKeyText: (String) -> Unit) {
    // Not saveable: saved state would hand the raw key to the system.
    var pastedKey by remember { mutableStateOf("") }
    OutlinedTextField(
        value = pastedKey,
        onValueChange = { pastedKey = it },
        label = { Text("Paste key (base64 or hex)") },
        isError = keyError != null,
        supportingText = keyError?.let { { Text(it) } },
        // Stops the keyboard from learning or suggesting the key.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        shape = MaterialTheme.shapes.large,
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
        trailingIcon = {
            TextButton(
                onClick = {
                    onImportKeyText(pastedKey)
                    pastedKey = ""
                },
                shapes = ButtonDefaults.shapes(),
                enabled = pastedKey.isNotBlank()
            ) {
                Text("Use")
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LargeActionButton(
    text: String,
    icon: Int,
    onClick: () -> Unit,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors()
) {
    val height = ButtonDefaults.MediumContainerHeight
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(height),
        colors = colors,
        contentPadding = ButtonDefaults.contentPaddingFor(height),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = height)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
        )
        Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(height)))
        Text(text = text, style = ButtonDefaults.textStyleFor(height))
    }
}
