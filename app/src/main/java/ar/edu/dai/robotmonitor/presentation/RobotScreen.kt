package ar.edu.dai.robotmonitor.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.local.RobotEntity

@Composable
fun RobotScreen(
    state: RobotUiState,
    onRefresh: () -> Unit,
    onSearch: (String) -> Unit,
    onCriticalOnly: (Boolean) -> Unit,
    onRequestOperation: (String) -> Unit,
    onConsultOperator: () -> Unit
) {
    val visible = state.visibleRobots
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("Supervisión de flota · DAI", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        Text("Directorio ficticio · No autentica ni autoriza operaciones.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onConsultOperator, enabled = !state.operatorLoading) {
                            Text("Consultar operador")
                        }
                        if (state.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(value = state.search, onValueChange = onSearch,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.criticalOnly, onCheckedChange = onCriticalOnly)
                    Column {
                        Text("Solo críticos")
                        Text("ERROR o batería menor al 20%", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Button(onClick = onRefresh,
                    enabled = state.localReady && !state.refreshing && state.localError == null,
                    modifier = Modifier.fillMaxWidth()) { Text("Actualizar") }
                if (!state.localReady || state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(fleetMessage(state), style = MaterialTheme.typography.bodyMedium,
                    color = if (state.localError != null || state.refreshStatus is RefreshStatus.Failure)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            item {
                Text("Robots: ${visible.size} de ${state.robots.size}", style = MaterialTheme.typography.titleMedium)
                if (visible.isEmpty() && state.robots.isNotEmpty()) Text("Ningún robot coincide con el filtro o la búsqueda.")
            }
            items(visible, key = { "robot-${it.id}" }) { robot ->
                RobotCard(robot, state, onOperation = { onRequestOperation(robot.id) })
            }
            // Conserva el feedback por identidad incluso si el robot desaparece por un filtro.
            if (state.operations.isNotEmpty()) {
                item { Text("Últimas solicitudes por robot", style = MaterialTheme.typography.titleMedium) }
                items(state.operations.entries.sortedBy { it.key }, key = { "operation-${it.key}" }) { entry ->
                    Text("${entry.key}: ${entry.value.message}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun fleetMessage(state: RobotUiState): String {
    if (state.localError != null) return state.localError
    if (!state.localReady) return "Cargando información local…"
    if (state.refreshing) return if (state.snapshot.lastSuccessAt != null)
        "Actualizando… Se mantiene la última copia guardada." else "Consultando flota por primera vez…"
    return when (val status = state.refreshStatus) {
        is RefreshStatus.Initial -> if (state.snapshot.lastSuccessAt == null) "Sin consultas exitosas"
            else if (state.robots.isEmpty()) "Copia local: flota vacía confirmada" else "Mostrando copia local"
        is RefreshStatus.Loading -> "Actualizando…"
        is RefreshStatus.Success -> if (state.robots.isEmpty())
            "Flota vacía confirmada (consulta exitosa)." else "Flota sincronizada correctamente."
        is RefreshStatus.Failure -> when {
            state.robots.isNotEmpty() -> "${status.reason}. Se conserva la última copia válida; puede estar desactualizada. Reintentar con Actualizar."
            state.snapshot.lastSuccessAt != null -> "${status.reason}. La última copia confirmada estaba vacía. Reintentar con Actualizar."
            else -> "${status.reason}. No hay datos almacenados. Reintentar con Actualizar."
        }
    }
}

@Composable
private fun RobotCard(robot: RobotEntity, state: RobotUiState, onOperation: () -> Unit) {
    val reasons = state.reasons(robot)
    val operation = state.operations[robot.id]
    val age = RobotRules.ageMillis(robot, state.now)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                if (RobotRules.isCritical(robot)) Text("CRÍTICO", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium)
            }
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth())
            Text("Antigüedad: ${age / 1000}.${(age % 1000) / 100} s",
                style = MaterialTheme.typography.bodySmall)
            if (reasons.isNotEmpty()) {
                Text("No disponible: ${reasons.joinToString(" · ")}",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onOperation, enabled = reasons.isEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(if (state.isPending(robot.id)) "Solicitud en curso…" else "Solicitar operación")
            }
            if (state.isPending(robot.id)) LinearProgressIndicator(Modifier.fillMaxWidth())
            operation?.let {
                Text(it.message, style = MaterialTheme.typography.bodyMedium,
                    color = when (it.kind) {
                        OperationKind.UNKNOWN, OperationKind.REJECTED, OperationKind.BLOCKED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    })
            }
        }
    }
}
