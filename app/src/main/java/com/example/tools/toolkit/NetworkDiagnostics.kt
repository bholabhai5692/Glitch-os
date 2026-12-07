package com.example.tools.toolkit

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

data class NetworkDiagnosticResult(
    val connectionType: String,
    val validatedInternet: Boolean,
    val dnsLookupMillis: Long?,
    val httpsResponseCode: Int?,
    val httpsLatencyMillis: Long?,
    val error: String?
)

object NetworkDiagnostics {
    private const val PROBE_HOST = "connectivitycheck.gstatic.com"
    private const val PROBE_URL = "https://connectivitycheck.gstatic.com/generate_204"

    suspend fun run(context: Context, timeoutMillis: Int): NetworkDiagnosticResult =
        withContext(Dispatchers.IO) {
            require(timeoutMillis in 1_000..15_000) { "Timeout must be between 1 and 15 seconds." }

            val connectivityManager =
                context.getSystemService(ConnectivityManager::class.java)
            val activeNetwork = connectivityManager?.activeNetwork
            val capabilities = if (connectivityManager != null && activeNetwork != null) {
                connectivityManager.getNetworkCapabilities(activeNetwork)
            } else {
                null
            }
            val connectionType = when {
                capabilities == null -> "No active network"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Other network"
            }
            val validatedInternet =
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

            var dnsMillis: Long? = null
            var responseCode: Int? = null
            var httpsLatency: Long? = null
            var error: String? = null
            try {
                val dnsStart = System.nanoTime()
                InetAddress.getAllByName(PROBE_HOST)
                dnsMillis = (System.nanoTime() - dnsStart) / 1_000_000L

                val connection = URL(PROBE_URL).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = timeoutMillis
                    connection.readTimeout = timeoutMillis
                    connection.requestMethod = "GET"
                    val requestStart = System.nanoTime()
                    responseCode = connection.responseCode
                    httpsLatency = (System.nanoTime() - requestStart) / 1_000_000L
                } finally {
                    connection.disconnect()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                error = exception.message?.take(180) ?: exception.javaClass.simpleName
            }

            NetworkDiagnosticResult(
                connectionType = connectionType,
                validatedInternet = validatedInternet,
                dnsLookupMillis = dnsMillis,
                httpsResponseCode = responseCode,
                httpsLatencyMillis = httpsLatency,
                error = error
            )
        }
}
