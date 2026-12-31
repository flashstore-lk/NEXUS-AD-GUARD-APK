package com.nexus.adguard.monitor

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

data class NetworkUiState(
    val networkType: String = "Checking…",
    val downlinkKbps: Int? = null,
    val uplinkKbps: Int? = null,
    val signalDbm: Int? = null,
    val latencyText: String = "Not tested",
    val testing: Boolean = false,
    val error: String? = null
)

class NetworkViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(NetworkUiState())
    val state: StateFlow<NetworkUiState> = _state.asStateFlow()

    fun refresh() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let(cm::getNetworkCapabilities)
        val type = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        _state.value = _state.value.copy(networkType = type,
            downlinkKbps = caps?.linkDownstreamBandwidthKbps,
            uplinkKbps = caps?.linkUpstreamBandwidthKbps, error = null)
    }

    fun runLatencyTest() {
        if (_state.value.testing) return
        _state.value = _state.value.copy(testing = true, error = null, latencyText = "Measuring…")
        viewModelScope.launch(Dispatchers.IO) {
            var c: HttpURLConnection? = null
            try {
                val start = System.nanoTime()
                c = URL("https://www.gstatic.com/generate_204").openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 6000
                val code = c.responseCode
                val ms = (System.nanoTime() - start) / 1_000_000
                _state.value = _state.value.copy(testing = false, latencyText = if (code in 200..399) "$ms ms" else "HTTP $code")
            } catch (e: Exception) {
                _state.value = _state.value.copy(testing = false, latencyText = "Test failed", error = e.message ?: "Diagnostic failed")
            } finally { c?.disconnect() }
        }
    }
}
