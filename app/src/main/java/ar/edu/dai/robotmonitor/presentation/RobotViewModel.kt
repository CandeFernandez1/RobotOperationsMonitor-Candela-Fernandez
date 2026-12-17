package ar.edu.dai.robotmonitor.presentation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.FleetSnapshot
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.local.RobotEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.net.SocketTimeoutException
import java.io.IOException

sealed interface RefreshStatus {
    object Initial : RefreshStatus
    object Loading : RefreshStatus
    data class Success(val committedAt: Long) : RefreshStatus
    data class Failure(val reason: String) : RefreshStatus
}

enum class OperationKind { PENDING, ACCEPTED, REJECTED, UNKNOWN, BLOCKED }
data class OperationStatus(val kind: OperationKind, val message: String)

data class RobotUiState(
    val snapshot: FleetSnapshot = FleetSnapshot(),
    val localReady: Boolean = false,
    val localError: String? = null,
    val refreshStatus: RefreshStatus = RefreshStatus.Initial,
    val criticalOnly: Boolean = false,
    val search: String = "",
    val now: Long = System.currentTimeMillis(),
    val operations: Map<String, OperationStatus> = emptyMap(),
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
) {
    val robots: List<RobotEntity> get() = snapshot.robots
    val visibleRobots: List<RobotEntity> get() = robots.filter { robot ->
        (!criticalOnly || RobotRules.isCritical(robot)) &&
            (robot.name.contains(search, ignoreCase = true) || robot.id.contains(search, ignoreCase = true))
    }

    // No anuncia éxito hasta que la versión confirmada esté visible desde Room.
    val refreshing: Boolean get() = refreshStatus == RefreshStatus.Loading ||
        (refreshStatus is RefreshStatus.Success && snapshot.lastSuccessAt != refreshStatus.committedAt && localError == null)

    fun isPending(id: String) = operations[id]?.kind == OperationKind.PENDING
    fun reasons(robot: RobotEntity) = RobotRules.blockingReasons(robot, now, isPending(robot.id))
}

class RobotViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RobotRepository(application)
    private val mutableState = MutableStateFlow(RobotUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.fleet.collect { snapshot ->
                    val initial = !mutableState.value.localReady
                    mutableState.update { it.copy(snapshot = snapshot, localReady = true, localError = null) }
                    if (initial) refresh()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                mutableState.update { it.copy(localReady = true, localError = "No se pudo leer la base local.",
                    refreshStatus = RefreshStatus.Failure("Error de almacenamiento local")) }
            }
        }
        // Solo actualiza la antigüedad en memoria; no consulta la red ni la base.
        viewModelScope.launch {
            while (isActive) {
                mutableState.update { it.copy(now = System.currentTimeMillis()) }
                delay(250L)
            }
        }
    }

    fun setCriticalOnly(enabled: Boolean) = mutableState.update { it.copy(criticalOnly = enabled) }
    fun setSearch(query: String) = mutableState.update { it.copy(search = query) }

    fun refresh() {
        val current = mutableState.value
        if (!current.localReady || current.refreshing || current.localError != null) return
        // Se marca antes de lanzar: impide solicitudes GET paralelas por doble toque.
        mutableState.update { it.copy(refreshStatus = RefreshStatus.Loading) }
        viewModelScope.launch {
            try {
                val committedAt = repository.refresh()
                mutableState.update { it.copy(refreshStatus = RefreshStatus.Success(committedAt)) }
            } catch (cancel: CancellationException) {
                mutableState.update { it.copy(refreshStatus = RefreshStatus.Initial) }
                throw cancel
            } catch (error: Exception) {
                mutableState.update { it.copy(refreshStatus = RefreshStatus.Failure(describe(error))) }
            }
        }
    }

    fun requestOperation(id: String) {
        val current = mutableState.value
        if (current.isPending(id)) return
        val robot = current.robots.firstOrNull { it.id == id }
        if (robot == null) {
            publishOperation(id, OperationKind.BLOCKED, "El robot ya no existe en la flota.")
            return
        }
        val reasons = RobotRules.blockingReasons(robot, System.currentTimeMillis(), pending = false)
        if (reasons.isNotEmpty()) {
            publishOperation(id, OperationKind.BLOCKED, reasons.joinToString(". "))
            return
        }
        // Reserva por ID antes de cualquier suspensión: no depende del botón ni de Compose.
        publishOperation(id, OperationKind.PENDING, "Enviando solicitud…")
        viewModelScope.launch {
            try {
                // Revalidar contra la copia local más reciente y el reloj real antes del POST.
                val latest = repository.findRobot(id)
                val blockers = latest?.let {
                    RobotRules.blockingReasons(it, System.currentTimeMillis(), pending = false)
                } ?: listOf("El robot ya no existe en la flota.")
                if (blockers.isNotEmpty()) {
                    publishOperation(id, OperationKind.BLOCKED, blockers.joinToString(". "))
                    return@launch
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                publishOperation(id, OperationKind.BLOCKED, "No se pudo verificar la telemetría local. No se envió la solicitud.")
                return@launch
            }
            try {
                val reply = repository.requestOperation(id)
                if (reply.accepted) {
                    publishOperation(id, OperationKind.ACCEPTED,
                        "Solicitud aceptada: ${reply.detail}. No confirma ejecución física.")
                } else {
                    publishOperation(id, OperationKind.REJECTED, "Solicitud rechazada: ${reply.detail}")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                publishOperation(id, OperationKind.UNKNOWN,
                    "Resultado desconocido: ${describe(error)}. No se reenviará automáticamente.")
            }
        }
    }

    fun consultOperator() {
        if (mutableState.value.operatorLoading) return
        mutableState.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador…") }
        viewModelScope.launch {
            try {
                val message = repository.consultOperator()
                mutableState.update { it.copy(operatorMessage = message) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                mutableState.update { it.copy(operatorMessage = "No se pudo consultar el operador: ${describe(error)}") }
            } finally {
                mutableState.update { it.copy(operatorLoading = false) }
            }
        }
    }

    private fun publishOperation(id: String, kind: OperationKind, message: String) {
        mutableState.update { it.copy(operations = it.operations + (id to OperationStatus(kind, message))) }
    }

    private fun describe(error: Exception): String = when (error) {
        is HttpException -> "Error HTTP ${error.code()}"
        is SocketTimeoutException -> "Tiempo de espera agotado (timeout)"
        is IOException -> "Error de comunicación o configuración"
        is IllegalArgumentException -> "Datos inválidos: ${error.message.orEmpty()}"
        else -> "No se pudo completar la consulta"
    }
}
