package com.example.tools.toolkit

import java.net.URI

enum class QrContentType { TEXT, WEB_LINK, EMAIL, PHONE, WIFI }

data class QrContent(
    val type: QrContentType,
    val value: String,
    val secondaryValue: String = "",
    val wifiSecurity: String = "WPA",
    val wifiHidden: Boolean = false
)

enum class LinkSafety { HTTPS, INSECURE_HTTP, REVIEW_REQUIRED, INVALID }

fun buildQrPayload(content: QrContent): String? {
    val value = content.value.trim()
    if (value.isBlank()) return null
    return when (content.type) {
        QrContentType.TEXT -> value
        QrContentType.WEB_LINK -> {
            val candidate = if ("://" in value) value else "https://$value"
            val uri = runCatching { URI(candidate) }.getOrNull()
            candidate.takeIf {
                uri != null &&
                    uri.scheme?.lowercase() in setOf("http", "https") &&
                    !uri.host.isNullOrBlank() &&
                    uri.rawUserInfo == null
            }
        }
        QrContentType.EMAIL -> value.takeIf { EMAIL_PATTERN.matches(it) }?.let { "mailto:$it" }
        QrContentType.PHONE -> value.takeIf { PHONE_PATTERN.matches(it) }?.let { "tel:$it" }
        QrContentType.WIFI -> {
            val security = content.wifiSecurity.takeIf { it in setOf("WPA", "WEP", "nopass") }
                ?: return null
            if (security != "nopass" && content.secondaryValue.isBlank()) return null
            "WIFI:T:$security;S:${escapeWifiValue(value)};" +
                (if (security == "nopass") "" else "P:${escapeWifiValue(content.secondaryValue)};") +
                (if (content.wifiHidden) "H:true;" else "") + ";"
        }
    }
}

fun classifyLinkSafety(value: String): LinkSafety {
    val candidate = value.trim()
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return LinkSafety.INVALID
    if (uri.scheme?.lowercase() !in setOf("http", "https") ||
        uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null
    ) return LinkSafety.INVALID
    if (uri.scheme.equals("http", ignoreCase = true)) return LinkSafety.INSECURE_HTTP
    val host = uri.host.lowercase()
    return if (
        host.startsWith("xn--") ||
        host.split('.').any { it.startsWith("xn--") } ||
        uri.port !in setOf(-1, 443)
    ) {
        LinkSafety.REVIEW_REQUIRED
    } else {
        LinkSafety.HTTPS
    }
}

fun scaledImageSize(width: Int, height: Int, maxDimension: Int): Pair<Int, Int> {
    require(width > 0 && height > 0) { "Image dimensions must be positive." }
    require(maxDimension > 0) { "Maximum dimension must be positive." }
    val scale = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
    return (width * scale).toInt().coerceAtLeast(1) to
        (height * scale).toInt().coerceAtLeast(1)
}

private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
private val PHONE_PATTERN = Regex("^\\+?[0-9][0-9 ()-]{2,24}$")

private fun escapeWifiValue(value: String): String = buildString {
    value.forEach { character ->
        if (character in charArrayOf('\\', ';', ',', ':', '"')) append('\\')
        append(character)
    }
}
