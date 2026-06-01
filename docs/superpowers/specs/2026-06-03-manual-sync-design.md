# Design Spec — Sincronización Manual "Upload & Refresh"

La aplicación LimiTx requiere un mecanismo para que los usuarios puedan sincronizar manualmente sus datos locales (Room) con el servidor (API). Esto es especialmente importante para usuarios que han migrado de versiones anteriores o que trabajan frecuentemente en modo offline.

## 1. Objetivo
Implementar un flujo de sincronización manual bloqueante que asegure la integridad de los datos mediante una estrategia de "Subida de cambios pendientes" seguida de una "Recarga total desde el servidor".

## 2. Requerimientos
- **Manual**: El proceso se activa solo cuando el usuario lo solicita desde el menú.
- **Bloqueante**: Se muestra un diálogo de carga que impide usar la app hasta que termine el proceso.
- **Completo**: 
    1. Se procesa la cola de sincronización local (`SyncQueue`).
    2. Se limpian las tablas locales de Room.
    3. Se descarga la versión maestra del servidor.
- **Resiliente**: Debe manejar errores de red y restaurar el estado si la subida falla.

## 3. Arquitectura y Componentes

### 3.1. `LimiTxRepository.java` (Lógica de negocio)
Se añadirá el método `performFullSync(String token, Callback<Void> callback)` que orquestará:
1.  **Push**: Ejecutar secuencialmente las peticiones pendientes en `SyncQueueDao`.
2.  **Clear**: Ejecutar `db.clearAllTables()` o específicamente vaciar `tarjetas` y `transacciones`.
3.  **Pull Tarjetas**: Obtener todas las tarjetas vía `api.getTarjetas()`.
4.  **Pull Transacciones**: Para cada tarjeta obtenida, llamar a `api.getTransacciones()`.
5.  **Save**: Insertar los objetos descargados en la DB local y recalcular saldos.

### 3.2. `MainActivity.java` (Interfaz de Usuario)
- Se añadirá la opción "Sincronizar datos" en el `NavigationView`.
- Al pulsar, se ejecutará:
    ```java
    ProgressDialog progress = new ProgressDialog(this);
    progress.setMessage("Sincronizando con el servidor...");
    progress.setCancelable(false);
    progress.show();
    
    repository.performFullSync(token, new Callback<Void>() {
        @Override
        public void onSuccess(Void result) {
            progress.dismiss();
            loadTarjetas(); // Refrescar UI
        }
        @Override
        public void onError(String error) {
            progress.dismiss();
            showError(error);
        }
    });
    ```

### 3.3. Recursos de Diseño
- **Menú**: Nuevo ítem en `nav_menu.xml` con ID `nav_sync` y el icono `ic_menu_rotate` o similar.
- **Strings**:
    - `menu_sync`: "Sincronizar datos"
    - `sync_loading`: "Sincronizando con el servidor. Por favor, espere..."
    - `sync_success`: "Datos sincronizados correctamente"
    - `sync_error`: "Error al sincronizar datos. Verifique su conexión."

## 4. Consideraciones de Seguridad
- Solo se permite sincronizar si el usuario tiene una sesión activa (Token JWT).
- Si la subida de cambios (Fase 1) falla, el proceso debe detenerse antes de borrar la base de datos local para evitar pérdida de datos no subidos.

## 5. Casos de Prueba
1.  **Sincronización con cola vacía**: Debe descargar los datos del servidor sin errores.
2.  **Sincronización con cambios pendientes**: Debe subir los cambios, borrar lo local, bajar todo y mostrar los saldos correctos.
3.  **Fallo de red a mitad del proceso**: Debe cerrar el diálogo de progreso e informar al usuario sin corromper la DB local (detención temprana).
