package ar.edu.dai.robotmonitor.data

import android.content.Context
import androidx.room.withTransaction
import ar.edu.dai.robotmonitor.local.FleetSyncEntity
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.OperationReply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class FleetSnapshot(
    val robots: List<RobotEntity> = emptyList(),
    val lastSuccessAt: Long? = null
)

class RobotRepository(context: Context) {
    private val database = RobotDatabase.get(context)
    private val dao = database.robotDao()
    private val client = ApiClient(MockSettings(context))

    // Room es la única fuente de verdad de la flota, también después de un GET.
    val fleet = dao.observarFlota().map { rows ->
        FleetSnapshot(rows.mapNotNull { it.robot }, rows.firstOrNull()?.lastSuccessAt)
    }

    suspend fun refresh(): Long = withContext(Dispatchers.IO) {
        val remote = client.api.obtenerRobots()
        // Validar la representación completa antes de modificar la última copia válida.
        require(remote.map { it.id }.distinct().size == remote.size) { "IDs duplicados" }
        val rows = remote.map {
            require(it.id.isNotBlank() && it.battery in 0..100 &&
                it.status in setOf("IDLE", "WORKING", "ERROR") && it.updatedAt > 0L) {
                "Telemetría inválida para ${it.id}"
            }
            RobotEntity(it.id, it.name, it.sector, it.battery, it.status, it.updatedAt)
        }
        val committedAt = System.currentTimeMillis()
        database.withTransaction {
            dao.eliminarTodos()
            // También se confirma una lista vacía; no se confunde con un error.
            if (rows.isNotEmpty()) dao.insertarTodos(rows)
            dao.guardarSincronizacion(FleetSyncEntity(lastSuccessAt = committedAt))
        }
        committedAt
    }

    suspend fun findRobot(id: String): RobotEntity? = dao.buscarRobot(id)

    suspend fun requestOperation(id: String): OperationReply = client.api.solicitarOperacion(id)

    suspend fun consultOperator(): String = withContext(Dispatchers.IO) {
        val isPublic = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (isPublic) client.publicOperator else client.mockOperator
        val operator = api.consultarOperador()
        val source = if (isPublic) "HTTPS público" else "Mock local"
        "$source: ${operator.name} (${operator.username})"
    }
}
