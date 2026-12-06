package com.example.hotspotchess.net

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

object QrHelper {
    private const val PAYLOAD_PREFIX = "HOTSPOT_CHESS"
    private val payloadRegex = Regex("^$PAYLOAD_PREFIX:(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d+)$")
    private val ipv4Regex = Regex("^(\\d{1,3})(?:\\.(\\d{1,3})){3}$")

    fun buildPayload(ip: String, port: Int = PORT): String = "$PAYLOAD_PREFIX:$ip:$port"

    fun isValidIpv4(ip: String): Boolean {
        val trimmed = ip.trim()
        val parts = trimmed.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.all { it.isDigit() } && (part.toIntOrNull() in 0..255)
        }
    }

    fun parsePayload(raw: String, expectedPort: Int = PORT): String? {
        val trimmed = raw.trim()
        val match = payloadRegex.matchEntire(trimmed)
        if (match != null) {
            if (match.groupValues[2].toIntOrNull() != expectedPort) return null
            val ip = match.groupValues[1]
            return ip.takeIf { isValidIpv4(it) }
        }
        return if (ipv4Regex.matches(trimmed) && isValidIpv4(trimmed)) trimmed else null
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
}
