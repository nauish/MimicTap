package dev.mimictap.app.ui.editor

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.nfc.NfcAdapter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.mimictap.app.R
import dev.mimictap.app.data.CardRepository
import dev.mimictap.app.model.CardFacePreset
import dev.mimictap.app.model.CardFaceStyle
import dev.mimictap.app.model.NfcCard
import dev.mimictap.app.nci.NciConstants.toHexString
import dev.mimictap.app.nci.UidValidationResult
import dev.mimictap.app.nci.UidValidator
import dev.mimictap.app.ui.components.CardFaceView
import java.security.SecureRandom
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardEditorDialog(
    initialCard: NfcCard?,
    repository: CardRepository,
    onDismiss: () -> Unit,
    onSave: (NfcCard) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val cardId = remember(initialCard) { initialCard?.id ?: UUID.randomUUID().toString() }

    var name by remember(initialCard) { mutableStateOf(initialCard?.name ?: "") }
    var uidInput by remember(initialCard) { mutableStateOf(initialCard?.uidHex ?: "") }
    var muteTypeF by remember(initialCard) { mutableStateOf(initialCard?.muteTypeF ?: false) }
    var preset by remember(initialCard) { mutableStateOf(initialCard?.face?.preset ?: CardFacePreset.OCEAN_SLATE) }
    var customImagePath by remember(initialCard) { mutableStateOf(initialCard?.face?.customImagePath) }
    var badgeLabel by remember(initialCard) { mutableStateOf(initialCard?.face?.badgeLabel ?: "NFC-A") }

    var isScanning by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }

    val validation = remember(uidInput) { UidValidator.parse(uidInput) }
    val previewUid = when (validation) {
        is UidValidationResult.Valid -> validation.formatted
        is UidValidationResult.Invalid -> uidInput.ifBlank { "DE:AD:BE:EF" }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            repository.importCardFaceImage(cardId, uri)
                .onSuccess { savedPath ->
                    customImagePath = savedPath
                    scanMessage = null
                }
                .onFailure { err ->
                    scanMessage = context.getString(R.string.editor_image_failed, err.message ?: "")
                }
        }
    }

    // NFC Reader Mode for scanning physical ISO 14443-A cards
    DisposableEffect(isScanning, activity) {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        if (isScanning && activity != null && adapter != null && adapter.isEnabled) {
            adapter.enableReaderMode(
                activity,
                { tag ->
                    val idBytes = tag?.id
                    if (idBytes != null && idBytes.size in UidValidator.ALLOWED_LENGTHS) {
                        val hex = idBytes.toHexString(":")
                        activity.runOnUiThread {
                            uidInput = hex
                            isScanning = false
                            scanMessage = context.getString(R.string.editor_captured_uid, idBytes.size, hex)
                        }
                    } else {
                        activity.runOnUiThread {
                            scanMessage = context.getString(R.string.editor_unsupported_uid_len, idBytes?.size ?: 0)
                        }
                    }
                },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null,
            )
        }
        onDispose {
            if (activity != null && adapter != null) {
                runCatching { adapter.disableReaderMode(activity) }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(
                                if (initialCard == null) R.string.editor_new_card else R.string.editor_edit_card
                            )
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        TextButton(
                            enabled = validation is UidValidationResult.Valid,
                            onClick = {
                                val valid = validation as UidValidationResult.Valid
                                onSave(
                                    NfcCard(
                                        id = cardId,
                                        name = name.trim().ifBlank { "Card" },
                                        uidHex = valid.formatted,
                                        muteTypeF = muteTypeF,
                                        face = CardFaceStyle(
                                            preset = preset,
                                            customImagePath = customImagePath,
                                            badgeLabel = badgeLabel.trim().take(12),
                                        ),
                                        sortOrder = initialCard?.sortOrder ?: 0,
                                        createdAtMillis = initialCard?.createdAtMillis ?: System.currentTimeMillis(),
                                    )
                                )
                            },
                        ) {
                            Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CardFaceView(
                    name = name.ifBlank { stringResource(R.string.editor_default_preview_name) },
                    uidHex = previewUid,
                    face = CardFaceStyle(
                        preset = preset,
                        customImagePath = customImagePath,
                        badgeLabel = badgeLabel.trim().take(12),
                    ),
                    muteTypeF = muteTypeF,
                    isActive = false,
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.editor_card_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it },
                        label = { Text(stringResource(R.string.editor_uid_label)) },
                        placeholder = { Text("DE:AD:BE:EF") },
                        singleLine = true,
                        isError = uidInput.isNotEmpty() && validation is UidValidationResult.Invalid,
                        supportingText = {
                            when {
                                scanMessage != null -> Text(scanMessage!!)
                                uidInput.isNotEmpty() && validation is UidValidationResult.Invalid -> {
                                    Text(validation.reason)
                                }
                                validation is UidValidationResult.Valid -> {
                                    Text(stringResource(R.string.editor_uid_ready, validation.bytes.size))
                                }
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = isScanning,
                            onClick = {
                                val adapter = NfcAdapter.getDefaultAdapter(context)
                                if (adapter == null || !adapter.isEnabled) {
                                    scanMessage = context.getString(R.string.editor_enable_nfc)
                                    isScanning = false
                                } else {
                                    isScanning = !isScanning
                                    scanMessage = if (isScanning) context.getString(R.string.editor_tap_prompt) else null
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(
                                        if (isScanning) R.string.editor_tap_now else R.string.editor_tap_card
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )

                        AssistChip(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                val parsed = UidValidator.parse(clip)
                                if (parsed is UidValidationResult.Valid) {
                                    uidInput = parsed.formatted
                                    scanMessage = null
                                } else {
                                    scanMessage = context.getString(R.string.editor_clipboard_invalid)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.editor_paste),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )

                        AssistChip(
                            onClick = {
                                val bytes = ByteArray(4)
                                SecureRandom().nextBytes(bytes)
                                if (bytes[0] == 0x08.toByte()) bytes[0] = 0x18.toByte()
                                uidInput = bytes.toHexString(":")
                                scanMessage = null
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.editor_random),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )

                        AssistChip(
                            onClick = {
                                uidInput = ""
                                scanMessage = null
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.editor_clear),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.editor_mute_f_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.editor_mute_f_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = muteTypeF, onCheckedChange = { muteTypeF = it })
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.editor_card_face_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CardFacePreset.entries.forEach { item ->
                            val selected = item == preset && customImagePath == null
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(item.startColor, item.endColor)))
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        preset = item
                                        customImagePath = null
                                    },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = { photoPicker.launch("image/*") }) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (customImagePath == null) R.string.editor_custom_photo else R.string.editor_change_photo
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (customImagePath != null) {
                            OutlinedButton(onClick = { customImagePath = null }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.editor_use_gradient),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CardFaceStyle.SUGGESTED_BADGES.forEach { suggestion ->
                            FilterChip(
                                selected = badgeLabel.equals(suggestion, ignoreCase = true),
                                onClick = { badgeLabel = suggestion },
                                label = { Text(suggestion) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = badgeLabel,
                        onValueChange = { if (it.length <= 12) badgeLabel = it },
                        label = { Text(stringResource(R.string.editor_badge_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
