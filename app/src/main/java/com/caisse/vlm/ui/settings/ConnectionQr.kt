package com.caisse.vlm.ui.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.caisse.vlm.R
import com.caisse.vlm.data.SyncConfig
import com.caisse.vlm.i18n.L10n
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** QR code of [text], black on white, one pixel per module (scaled up without smoothing when drawn). */
private fun qrBitmap(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
    val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565)
    for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
        bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
    return bmp
}

/**
 * Scans a connection QR code with Google Play services (no camera permission needed).
 * [onResult]: the configuration read, or null with a message when it is not a Caisse VLM code / fails.
 */
fun scanConnectionCode(context: Context, onResult: (SyncConfig?, String?) -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    try {
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode ->
                val config = SyncConfig.fromConnectionCode(barcode.rawValue.orEmpty())
                onResult(config, if (config == null) L10n.string(R.string.not_a_connection_code) else null)
            }
            .addOnCanceledListener { onResult(null, null) }
            .addOnFailureListener { e ->
                // First use: Google Play services may still be downloading the scanner.
                val downloading = (e as? MlKitException)?.errorCode == MlKitException.UNAVAILABLE
                onResult(null, L10n.string(if (downloading) R.string.scanner_downloading else R.string.scanner_unavailable))
            }
    } catch (_: Exception) {
        onResult(null, L10n.string(R.string.scanner_unavailable))
    }
}

/** Shows this phone's connection as a QR code, for another committee member to scan. */
@Composable
fun ShareConnectionDialog(config: SyncConfig, onDismiss: () -> Unit) {
    val bitmap = remember(config) { qrBitmap(config.toConnectionCode()).asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_connection)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(bitmap, null, Modifier.size(240.dp), filterQuality = FilterQuality.None)
                Text(
                    stringResource(R.string.share_connection_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
