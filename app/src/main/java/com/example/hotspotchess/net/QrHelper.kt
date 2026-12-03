package com.example.hotspotchess.net

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.client.android.Intents
import com.google.zxing.integration.android.IntentIntegrator
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.CaptureActivity

object QrHelper {
    private const val PAYLOAD_PREFIX = "HOTSPOT_CHESS"
    private val payloadRegex = Regex("^$PAYLOAD_PREFIX:(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d+)$")

    fun buildPayload(ip: String, port: Int = PORT): String = "$PAYLOAD_PREFIX:$ip:$port"

    fun parsePayload(raw: String, expectedPort: Int = PORT): String? {
        val match = payloadRegex.matchEntire(raw.trim()) ?: return null
        if (match.groupValues[2].toIntOrNull() != expectedPort) return null
        return match.groupValues[1]
    }

    fun generateBitmap(ip: String, sizePx: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(buildPayload(ip), BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    @Suppress("DEPRECATION")
    fun launchScanner(activity: Activity) {
        IntentIntegrator(activity)
            .setCaptureActivity(CaptureActivity::class.java)
            .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
            .setPrompt("Scan the host's Passed Pawn QR code")
            .setOrientationLocked(false)
            .setBeepEnabled(false)
            .setBarcodeImageEnabled(false)
            .addExtra(
                Intents.Scan.MISSING_CAMERA_PERMISSION_DIALOG_MESSAGE,
                "Camera permission is required to scan the host QR code."
            )
            .initiateScan()
    }

    /** Returns null if [requestCode] was not from the scanner; otherwise [Result] with parsed IP or empty if canceled. */
    @Suppress("DEPRECATION")
    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?): QrScanOutcome? {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data) ?: return null
        val raw = result.contents ?: return QrScanOutcome.Canceled
        val ip = parsePayload(raw) ?: return QrScanOutcome.Invalid
        return QrScanOutcome.HostIp(ip)
    }
}

sealed class QrScanOutcome {
    data object Canceled : QrScanOutcome()
    data object Invalid : QrScanOutcome()
    data class HostIp(val ip: String) : QrScanOutcome()
}
