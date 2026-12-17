# Guía de ejecución, pruebas y entrega

## 1. Abrir el proyecto

1. Descomprimir el ZIP; abrir la carpeta `RobotOperationsMonitor` completa en Android Studio (la que contiene `settings.gradle.kts`).
2. Configurar Gradle JDK 17 en Android Studio → Settings → Build, Execution, Deployment → Build Tools → Gradle. Comprobar que Android SDK 34 está instalado. Mantener las versiones y el wrapper de la cátedra.
3. Esperar la sincronización de Gradle. En la terminal integrada, ejecutar `bash gradlew :app:assembleDebug` y comprobar que aparece `BUILD SUCCESSFUL`. La compilación requiere que Gradle y las dependencias estén descargados/cacheados.
4. Seleccionar el emulador o dispositivo y pulsar Run para instalar el build Debug. Esperar que se vea la flota inicial NORMAL. No se requiere levantar un servidor Python: el mock HTTP ya está dentro de la app.
5. Para cambiar los escenarios, dejar la app instalada y abierta. Desde la terminal del proyecto ejecutar `bash cambiar-mock.sh escenarios/normal.json` (en Windows, usar `cambiar-mock.ps1 -Archivo escenarios/normal.json`). Después pulsar Actualizar. No volver a pulsar Run para cada escenario, ni desinstalar la app entre pruebas.

Si `adb` no encuentra el dispositivo, abrir Device Manager y arrancar el emulador; esperar a que Android termine de iniciar. En macOS se puede verificar con `"$HOME/Library/Android/sdk/platform-tools/adb" devices`. Si hay más de un dispositivo conectado, seleccionar uno o establecer `ANDROID_SERIAL` con su identificador.

## 2. Recorrido recomendado de escenarios

La columna «resultado esperado» indica lo que hay que verificar en la ejecución, no resultados ya comprobados. Tomar capturas reales desde el emulador. Desactivar la búsqueda (dejarla vacía) y usar el filtro según se indica. Para las pruebas de operación, actualizar y pulsar el botón antes de los 30 segundos de antigüedad: la telemetría envejece aunque no se pulse nada.

En cada fila, ejecutar `bash cambiar-mock.sh escenarios/NOMBRE.json`, donde NOMBRE es el de la tabla, y pulsar Actualizar. El JSON `operator_mock` se aplica pulsando Consultar operador.

| Evidencia sugerida | Escenario y acción | Resultado esperado |
|---|---|---|
| 01_normal | `normal.json`, filtro apagado | 3 de 3 robots. R01 Atlas IDLE 65%; R02 Nexo IDLE 15%; R03 Orion ERROR 80%. Solo R01 habilitado si su telemetría sigue vigente. |
| 02_filtro | NORMAL, activar Solo críticos | 2 de 3: R02 y R03. R03 cumple por ERROR aunque tenga 80%. |
| 03_rotacion | Con filtro activo, rotar el emulador | Continúa activo el filtro, se mantienen R02/R03. No se envía un GET nuevo solo por rotar. |
| 04_low_battery | `low_battery.json` con filtro activo | 3 de 3 críticos: R01 baja al 10%, R02 15%, R03 ERROR. |
| 05_recovered | `recovered.json` con filtro activo | R03 vuelve a IDLE y queda fuera del filtro; R01 y R02 siguen siendo críticos (2 de 3). |
| 06_threshold | `threshold.json`, filtro activo | Solo R03 (1 de 3). Apagar filtro: R02 tiene 20% y es apto si está IDLE, vigente y sin solicitud en curso. El 20% exacto no es crítico por batería. |
| 07_working | `working.json`, filtro apagado | R01 tiene batería 65% pero estado WORKING, no se puede solicitar operación. |
| 08_stale | `stale.json`, filtro apagado | R01 tiene IDLE y 65%, pero telemetría antigua (aprox. 60 s); botón bloqueado. |
| 09_aceptada | `normal.json`, actualizar y pulsar Solicitar operación en R01 | Muestra en curso, luego aceptada. El texto no afirma ejecución física. |
| 10_rechazada | `operation_rejected.json`, actualizar y solicitar a R01 | Solicitud rechazada explícitamente por gateway. |
| 11_desconocida | `operation_timeout.json`, actualizar y solicitar a R01 | Resultado desconocido, no se reenvía automáticamente; el botón puede habilitarse para una nueva decisión manual si se cumplen las cuatro condiciones. |
| 12_http_error | Primero actualizar NORMAL; luego `http_error.json` | HTTP 503, conserva las tres unidades y avisa que la copia puede estar desactualizada. |
| 13_timeout | Con la flota anterior, `timeout.json` | Error de tiempo de espera, conserva la última copia válida. |
| 14_persistencia | Con TIMEOUT activo, detener la app y abrirla de nuevo sin cambiar escenario | La consulta inicial falla pero Room conserva los tres robots. El filtro vuelve al valor inicial y los resultados de operaciones no se persisten (según consigna). |
| 15_vacia | `empty.json`, Actualizar | Flota vacía confirmada. Robots: 0 de 0; no es un error. |
| 16_operador | `operator_mock.json`, pulsar Consultar operador | Mock local: Operador de laboratorio (demo). No autentica. |

Luego volver a NORMAL para dejar el proyecto en un escenario inicial demostrable. Si hay Internet, se puede probar también Consultar operador con `normal.json`, que usa HTTPS público. Si no hay red, el error debe ser visible y no se realiza un fallback oculto.

## 3. Pruebas adicionales y defensa

- **Doble toque:** en NORMAL, actualizar y tocar rápidamente dos veces Solicitar operación en R01. Durante los 1,8 segundos de demora del mock, la solicitud se bloquea por ID. En Logcat, filtrar `tag:RobotMock` y comprobar que solo aumenta una vez el contador POST para esa acción. Rotar durante una solicitud o minimizar y regresar; el resultado permanece disponible mientras viva el ViewModel, sin otro POST. Se puede tomar una captura de Logcat.
- **Antigüedad dinámica:** con NORMAL recién actualizado, R01 está habilitado. Esperar más de 30 s desde `updatedAt` sin actualizar; se deshabilita solo por antigüedad, sin un GET. Actualizar y comprobar que vuelve a habilitarse si las demás condiciones siguen válidas.
- **Sin datos y error:** como prueba separada en una instalación nueva (no borrar datos de la evidencia de persistencia), configurar `HTTP_ERROR` en `app/src/main/assets/mock_config.json` antes de la primera ejecución. Debe aparecer error sin datos almacenados. Restaurar el asset original después. Otra opción es usar un segundo emulador limpio.
- **Lote inválido:** opcionalmente copiar `escenarios/custom.json` a un archivo nuevo y asignar batería 145 a un robot; instalar ese JSON y actualizar con datos previos. El mock original rechaza la configuración y la app conserva la flota. El repositorio valida también las respuestas antes de grabarlas.

## 4. Qué entregar

La consigna exige el código fuente completo, scripts de build y demostración de los escenarios. No fija nombres de capturas ni exige un APK aparte en el archivo de consignas; respetar instrucciones adicionales que dé el docente o la plataforma de entrega. Se recomienda:

1. ZIP de la carpeta del proyecto con `app/src`, los archivos Gradle, wrapper, `escenarios/`, README, CONSIGNA y scripts de configuración. No incluir `local.properties`, `.gradle`, `.idea`, `app/build` ni otros archivos generados o específicos de tu computadora.
2. Capturas reales, numeradas según las pruebas realizadas (por ejemplo `evidencia01_normal.png`, `evidencia02_filtro.png`). Pueden estar en una carpeta `evidencias/` dentro del ZIP o adjuntas según indique la plataforma. Tomar también una captura del `BUILD SUCCESSFUL`.
3. Si el docente solicita una demostración en vivo, conservar el emulador y los comandos de escenarios a mano. No afirmar pruebas que no se ejecutaron. Si falla alguna funcionalidad, declarar la limitación en la defensa.

## 5. Ideas para responder el teórico

- Room es la fuente única de la flota y emite cambios observables. El ViewModel administra estado de pantalla; Compose representa ese estado y envía eventos.
- Un GET exitoso vacío es una respuesta completa válida; se eliminan los robots anteriores dentro de la transacción. Un error de comunicación no es una lista vacía y no borra la copia local.
- El filtro de críticos usa OR, no AND. El límite es estrictamente menor al 20%; para solicitar una operación la batería debe ser mayor o igual al 20% y se exigen las otras tres condiciones.
- La validación visual no alcanza: se vuelve a comprobar en el ViewModel, se reserva el ID antes de suspender y se revalida contra Room antes del POST.
- La edad se calcula desde la fecha de la muestra, no desde la hora de recepción o renderizado; el reloj actualiza la pantalla, sin consultas de red repetidas.
- Un POST con timeout puede haber llegado al gateway aunque no recibamos respuesta. Resultado desconocido no significa rechazo y no habilita un reintento automático. Aceptación no implica ejecución física.
- Rotación conserva ViewModel, filtro y solicitudes. La muerte del proceso solo conserva la flota y la marca del último reemplazo local. Se hace una carga inicial nueva al abrir y no se reenvía un POST anterior.
- La consulta de operador solo obtiene datos ficticios; no es autenticación ni autorización, ya sea por HTTPS público o mock local.
