package com.lifetrack.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifetrack.app.domain.OfflineQrEncoder
import com.lifetrack.app.ui.components.LiquidGlassCard

/**
 * Generates an offline scannable QR code (pure Kotlin, zero external libs) for a habit or study
 * session deep link (`lifetrack://checkin/<id>` or `lifetrack://session/<uuid>`), plus optional
 * one-tap NFC NDEF URI sticker writing when NFC hardware is enabled.
 */
@Composable
internal fun NfcQrTriggerDialog(
    title: String,
    deepLinkUri: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val almanac = almanacColors()
    val qrMatrix = remember(deepLinkUri) { runCatching { OfflineQrEncoder.encode(deepLinkUri) }.getOrNull() }
    val nfcAdapter = remember(context) { runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull() }
    val nfcEnabled = nfcAdapter?.isEnabled == true
    var writingNfc by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(writingNfc, nfcAdapter, deepLinkUri) {
        val activity = context as? Activity
        if (writingNfc && activity != null && nfcAdapter != null && nfcEnabled) {
            val callback = NfcAdapter.ReaderCallback { tag ->
                val result = writeNdefUriToTag(tag, deepLinkUri)
                activity.runOnUiThread {
                    writingNfc = false
                    statusMessage = result
                }
            }
            runCatching {
                nfcAdapter.enableReaderMode(
                    activity,
                    callback,
                    NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                    null
                )
            }
            onDispose {
                runCatching { nfcAdapter.disableReaderMode(activity) }
            }
        } else {
            onDispose {}
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(26.dp),
            color = almanac.glassSurface,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("NFC / QR Trigger", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (qrMatrix != null) {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .background(Color.White, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(182.dp)) {
                            val cell = size.width / qrMatrix.size.toFloat()
                            for (y in 0 until qrMatrix.size) {
                                for (x in 0 until qrMatrix.size) {
                                    if (qrMatrix.get(x, y)) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(x * cell, y * cell),
                                            size = Size(cell + 0.5f, cell + 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                LiquidGlassCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        deepLinkUri,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = AlmanacType.monoData,
                        color = almanac.emerald,
                        textAlign = TextAlign.Center
                    )
                }
                statusMessage?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = almanac.gold,
                        textAlign = TextAlign.Center
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("LifeTrack Trigger URI", deepLinkUri))
                            statusMessage = "Link copied to clipboard"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy URI")
                    }
                    Button(
                        enabled = nfcEnabled && !writingNfc,
                        onClick = {
                            writingNfc = true
                            statusMessage = "Hold your phone against a blank NFC sticker…"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Nfc, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (writingNfc) "Tap tag…" else "Write NFC")
                    }
                }
                if (!nfcEnabled) {
                    Text(
                        "NFC is unavailable or turned off. Scan or print the QR code, or copy the URI into any NFC writer app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

private fun writeNdefUriToTag(tag: Tag, uriString: String): String {
    return try {
        val record = NdefRecord.createUri(uriString)
        val message = NdefMessage(arrayOf(record))
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            ndef.connect()
            try {
                if (!ndef.isWritable) return "This NFC tag is read-only."
                if (ndef.maxSize < message.byteArrayLength) return "NFC tag capacity is too small."
                ndef.writeNdefMessage(message)
                "NFC trigger written! Tap anytime to launch offline."
            } finally {
                runCatching { ndef.close() }
            }
        } else {
            val formattable = NdefFormatable.get(tag) ?: return "Unsupported NFC tag format."
            formattable.connect()
            try {
                formattable.format(message)
                "NFC sticker formatted and trigger written!"
            } finally {
                runCatching { formattable.close() }
            }
        }
    } catch (_: Exception) {
        "Could not write NFC tag. Keep the phone steady and try again."
    }
}
