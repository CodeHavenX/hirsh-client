package com.cramsan.hirsh.ui.screens.serversetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.network.ProbeResult
import com.cramsan.hirsh.network.ServerProbe
import com.cramsan.hirsh.network.isUnencrypted
import com.cramsan.hirsh.network.serverCandidates
import com.cramsan.hirsh.repository.ServerRepository
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerSetupUiState(
    val address: String = "",
    val error: String? = null,
    val isChecking: Boolean = false,
    /** A HISS server found over plain HTTP, waiting for the user to accept that. */
    val unencryptedOrigin: String? = null,
    val connected: Boolean = false,
)

internal const val INVALID_ADDRESS_ERROR = "Escribe la direccion del servidor, por ejemplo hiss.hospital.local o 10.0.0.5:8080"
internal const val UNREACHABLE_ERROR =
    "No se pudo conectar. Revisa la direccion y que este equipo este conectado a la red del hospital"
internal const val NOT_HISS_ERROR = "Hay un servidor en esa direccion, pero no es el de HISS"
internal fun offLimitsError(pageOrigin: String): String {
    val page = Url(pageOrigin)
    return "Esta pagina solo puede usar un servidor en ${page.protocol.name}://${page.host}, en cualquier puerto. " +
        "Para usar otro, abre HISS desde la direccion de ese servidor"
}
internal const val SAVE_ERROR = "No se pudo guardar la direccion en este equipo"

/** Asks which backend to use, and only accepts an address where one really answers. */
class ServerSetupViewModel(
    private val serverRepository: ServerRepository,
    private val probe: ServerProbe,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerSetupUiState())
    val uiState: StateFlow<ServerSetupUiState> = _uiState.asStateFlow()
    private var job: Job? = null

    /** Starts over from the current address each time the screen opens. */
    fun open() {
        job?.cancel()
        _uiState.value = ServerSetupUiState(address = serverRepository.server.value?.origin.orEmpty())
    }

    fun onAddressChange(value: String) {
        job?.cancel()
        _uiState.value = ServerSetupUiState(address = value)
    }

    fun connect() {
        if (_uiState.value.isChecking) return
        val candidates = serverCandidates(_uiState.value.address)
        if (candidates.isEmpty()) {
            _uiState.update { it.copy(error = INVALID_ADDRESS_ERROR) }
            return
        }
        _uiState.update { it.copy(isChecking = true, error = null, unencryptedOrigin = null) }
        job = viewModelScope.launch {
            val failures = mutableListOf<ProbeResult>()
            for (candidate in candidates) {
                when (val result = probe.check(candidate)) {
                    is ProbeResult.Found -> {
                        if (isUnencrypted(result.origin)) {
                            _uiState.update { it.copy(isChecking = false, unencryptedOrigin = result.origin) }
                        } else {
                            use(result.origin)
                        }
                        return@launch
                    }
                    else -> failures += result
                }
            }
            _uiState.update { it.copy(isChecking = false, error = describe(failures)) }
        }
    }

    /** Says what was learned from the address that got the furthest. */
    private fun describe(failures: List<ProbeResult>): String {
        val offLimits = failures.filterIsInstance<ProbeResult.OffLimits>()
        return when {
            ProbeResult.NotHiss in failures -> NOT_HISS_ERROR
            offLimits.isNotEmpty() && offLimits.size == failures.size -> offLimitsError(offLimits.first().pageOrigin)
            else -> UNREACHABLE_ERROR
        }
    }

    fun acceptUnencrypted() {
        val origin = _uiState.value.unencryptedOrigin ?: return
        if (_uiState.value.isChecking) return
        _uiState.update { it.copy(isChecking = true) }
        job = viewModelScope.launch { use(origin) }
    }

    private suspend fun use(origin: String) {
        try {
            serverRepository.use(origin)
            _uiState.update { it.copy(isChecking = false, connected = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(isChecking = false, unencryptedOrigin = null, error = SAVE_ERROR) }
        }
    }
}
