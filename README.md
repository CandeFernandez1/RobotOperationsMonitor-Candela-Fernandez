# Robot Operations Monitor — Final práctico DAI

Proyecto adaptado de **Jornadas** (`android.zip`) con el mismo Gradle Wrapper, AGP, Kotlin, compilador Compose, SDK y conjunto de dependencias. Se reemplazó el caso de jornadas por supervisión de robots y se cambió el identificador de aplicación para no sobrescribir Jornadas en el dispositivo. Se configuró Release con minificación para mantener la concordancia con la defensa escrita.

## Abrir y ejecutar

1. Descomprimir en una carpeta nueva y abrir esta carpeta (`RobotOperationsMonitor`) en Android Studio.
2. Seleccionar JDK 17 en Gradle JDK. Android SDK 34 debe estar instalado.
3. Sincronizar Gradle y ejecutar `app` en el emulador/dispositivo. El Wrapper ya está incluido; no ejecutar scripts de instalación ni actualizar versiones.


| Componente | Versión conservada de Jornadas |
|---|---|
| Gradle | 8.7 |
| AGP | 8.5.2 |
| Kotlin y kapt | 1.9.24 |
| Compose Compiler | 1.5.14 |
| Compose BOM | 2024.06.00 |
| Lifecycle | 2.8.3 |
| Room | 2.6.1 |
| Retrofit y converter-gson | 2.11.0 |
| compileSdk / targetSdk | 34 / 34 |
| minSdk / JDK | 26 / 17 |

No se agregaron dependencias directas nuevas. OkHttp y Gson se utilizan a través de las dependencias transitivas ya presentes en Jornadas. Para el ViewModel se puede usar `by viewModels()` de Activity, como en el proyecto anterior.

## Fuentes de datos

- **Flota y operaciones:** cliente Retrofit con interceptor OkHttp local. `GET /robots` y `POST /robots/{id}/operations` producen JSON y errores reproducibles. La URL `https://robot-exam.invalid/` es nominal; nunca se abre una conexión real. No hay servidor ni robot físico. El archivo `mock_config.json` selecciona los escenarios para las próximas llamadas.
- **Directorio ficticio de operadores:** `GET https://jsonplaceholder.typicode.com/users/1`, consulta pública por HTTPS (443), sin token. Muestra nombre y usuario. No se envían datos de flota ni credenciales. El cliente público es independiente del interceptor local y tiene un timeout total configurado de 8 segundos. No es autenticación ni autorización.
- **GET alternativo local:** mismo contrato `OperatorApi`, respuesta local controlada a `/users/1`. Permite probar el caso sin Internet. El origen se muestra explícitamente al obtener una respuesta; no hay fallback automático que oculte un error real. Los contadores GET/POST de flota no incluyen las consultas de directorio.

El GET público es complementario; las cuatro consignas se pueden resolver íntegramente sin conexión después del build. Si la red del aula falla, configurar `operatorSource` en `MOCK`. Las dependencias deben estar cacheadas por separado de la conectividad en ejecución.

## Arquitectura implementada

- `MainActivity.kt` obtiene el ViewModel y observa su `StateFlow` con `collectAsStateWithLifecycle`.
- `presentation/RobotScreen.kt` representa un estado y envía eventos. No accede a Retrofit o Room.
- `presentation/RobotViewModel.kt` administra carga inicial, actualización manual, filtro, búsqueda y resultados por ID. Usa `viewModelScope`; la rotación no genera otra consulta inicial ni reenvía operaciones.
- `presentation/RobotRules.kt` concentra la condición crítica y las cuatro condiciones necesarias para operar. La antigüedad se calcula desde `updatedAt`, sin volver a pedir datos automáticamente; se revalida antes del POST.
- `data/RobotRepository.kt` coordina Retrofit y Room. Valida la respuesta completa antes de reemplazarla mediante `withTransaction`. El GET del operador también queda encapsulado aquí.
- `local/RobotDatabase.kt` expone la flota observable y guarda una marca del último reemplazo exitoso, que permite diferenciar una lista vacía confirmada de una base sin datos. La migración 1 → 2 agrega esa tabla sin eliminar la flota anterior.
- `remote/` y `mock/` conservan los contratos HTTP y el simulador originales. No hay controles para alterar los escenarios desde la UI.

## Comportamientos

Room es la única fuente de verdad de la flota. Un error conserva los datos locales, mientras que una respuesta vacía exitosa reemplaza la flota por cero robots. El filtro y la búsqueda son estado de presentación: se conservan al rotar, pero no se persisten ante la muerte del proceso. Los resultados operativos permanecen en el ViewModel por ID mientras este viva. La aceptación indica que el gateway aceptó la solicitud, no que el robot haya ejecutado una acción física. No se reenvían solicitudes de manera automática. El directorio de operadores es independiente de la autorización y no se persiste.

## Configurar el mock sin interfaz de pruebas

El archivo por defecto es `app/src/main/assets/mock_config.json`. Para cambiarlo en el código, editarlo y volver a ejecutar la app. No se requiere cambiar Kotlin ni Gradle. El mock lee la configuración en cada consulta; la copia privada `files/mock_config.json`, si existe, tiene prioridad sobre el asset. Esto permite modificar un escenario sin recompilar, reiniciar, rotar ni borrar Room.

```json
{
  "fetchMode": "NORMAL",
  "operationMode": "ACCEPTED",
  "operatorSource": "PUBLIC"
}
```

`fetchMode`: NORMAL, LOW_BATTERY, RECOVERED, THRESHOLD, WORKING, EMPTY, HTTP_ERROR, TIMEOUT, STALE o CUSTOM. `operationMode`: ACCEPTED, REJECTED, TIMEOUT. `operatorSource`: PUBLIC o MOCK. Los valores son sensibles a mayúsculas. En CUSTOM, `robots` es una lista de objetos con `id`, `name`, `sector`, `battery`, `status`, `ageSeconds`; ver `escenarios/custom.json`. `ageSeconds` es relativo al momento de la consulta, no un timestamp absoluto. Los datos inválidos producen un error, nunca se reemplazan silenciosamente por el escenario normal. Los presets conservan las flotas de los exámenes.

## Pruebas y entrega

En macOS y Linux se incluye `cambiar-mock.sh`, equivalente al script de Windows provisto por la cátedra. Con la aplicación Debug instalada y el emulador iniciado, ejecutar en la terminal del proyecto:

```bash
bash cambiar-mock.sh escenarios/normal.json
```

Después pulsar **Actualizar** en la aplicación. El script solamente instala el JSON de prueba en la carpeta interna; no borra Room ni reinicia la app. Consultar [GUIA_ENTREGA.md](GUIA_ENTREGA.md) para el recorrido de pruebas con los escenarios suministrados y los resultados esperados. Las capturas deben realizarse durante la ejecución real de las pruebas.

