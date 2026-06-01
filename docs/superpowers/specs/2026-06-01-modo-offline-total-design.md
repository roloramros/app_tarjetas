# Design Spec — Modo 100% offline: Room como única fuente de verdad

## Contexto y Objetivo
La aplicación LimiTx actualmente intenta realizar operaciones de red (API) de forma prioritaria y utiliza Room como fallback. Este diseño busca invertir esa lógica para que **Room sea la única fuente de verdad** (Single Source of Truth) en todas las operaciones de datos. La aplicación funcionará de manera instantánea e independiente de la red, encolando los cambios en una `SyncQueue` para su posterior sincronización.

## Arquitectura de Datos
1.  **Lectura**: Todas las consultas (`getTarjetas`, `getTransacciones`, etc.) se realizarán exclusivamente contra la base de datos local Room.
2.  **Escritura**: Las operaciones de creación, edición y eliminación se aplicarán inmediatamente en Room y se registrarán en la tabla `SyncQueue`.
3.  **Identificadores**: Se utilizarán UUIDs generados localmente para las nuevas entidades creadas offline.
4.  **Cálculos**: El repositorio se encargará de recalcular saldos localmente tras cada cambio.

## Cambios en Componentes

### 1. `LimiTxRepository.java`
- Eliminar lógica de `ConnectivityHelper.isOnline`.
- Eliminar bloques `try-catch` de red y llamadas a la API mediante `Retrofit`.
- Los métodos de obtención de datos solo consultarán DAOs.
- Los métodos de escritura actualizarán el DAO correspondiente, recalcularán saldos e invocarán `queueSync`.

### 2. `MainActivity.java`
- Eliminar el banner de estado offline (`tvOfflineBanner`).
- Eliminar la lógica de observación de `WorkManager` para actualizaciones automáticas de UI tras sincronización.
- Eliminar la programación automática de tareas de sincronización (`SyncScheduler.scheduleSync`).

### 3. `LoginActivity.java`
- Eliminar el disparo de sincronización tras el inicio de sesión.

### 4. `activity_main.xml`
- Eliminar el `TextView` con ID `tvOfflineBanner`.

## Interfaz de Sincronización
La `SyncQueue` seguirá funcionando de la siguiente manera:
- `CREATE_TRANSACCION`: Envía el `TransaccionRequest` completo.
- `UPDATE_TRANSACCION`: Envía un `TransaccionUpdatePayload` con los campos modificados.
- `DELETE_TRANSACCION`: Envía el ID de la transacción.
- `CREATE_TARJETA`: Envía el `TarjetaRequest` completo.
- `DELETE_TARJETA`: Envía el ID de la tarjeta.

## Estrategia de Pruebas y Validación
1.  **Compilación**: Verificación de que no existan errores de sintaxis tras la eliminación de imports y métodos.
2.  **Funcionalidad**: Validar que al crear una transacción, el saldo de la tarjeta se actualice instantáneamente en la UI.
3.  **Persistencia**: Cerrar y abrir la app para confirmar que los datos se recuperan correctamente de Room.
4.  **Cola de Sincronización**: Inspeccionar mediante logs o depuración que las entradas en `SyncQueue` se generen con el formato esperado.

## Archivos Afectados
- `app/src/main/java/com/codram/limitx/data/LimiTxRepository.java`
- `app/src/main/java/com/codram/limitx/MainActivity.java`
- `app/src/main/java/com/codram/limitx/LoginActivity.java`
- `app/src/main/res/layout/activity_main.xml`
