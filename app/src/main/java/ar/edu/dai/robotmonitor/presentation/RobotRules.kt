package ar.edu.dai.robotmonitor.presentation

import ar.edu.dai.robotmonitor.local.RobotEntity

object RobotRules {
    const val MIN_BATTERY = 20
    const val MAX_AGE_MS = 30_000L

    fun isCritical(robot: RobotEntity): Boolean =
        robot.status == "ERROR" || robot.battery < MIN_BATTERY

    fun ageMillis(robot: RobotEntity, now: Long): Long =
        (now - robot.updatedAt).coerceAtLeast(0L)

    // Una sola regla reutilizada por la UI y la validación de la acción.
    fun blockingReasons(robot: RobotEntity, now: Long, pending: Boolean): List<String> = buildList {
        if (robot.status != "IDLE") add("Estado ${robot.status}: debe estar IDLE")
        if (robot.battery < MIN_BATTERY) add("Batería inferior al 20%")
        if (ageMillis(robot, now) > MAX_AGE_MS) add("Telemetría de más de 30 segundos")
        if (pending) add("Ya hay una solicitud en curso")
    }
}
