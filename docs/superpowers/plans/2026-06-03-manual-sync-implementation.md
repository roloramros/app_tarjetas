# Manual Data Synchronization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement a manual "Upload & Refresh" synchronization mechanism that allows users to sync their local Room database with the server, ensuring data integrity by pushing local changes before downloading the master state from the server.

**Architecture:** 
1. **Repository Logic**: A `performFullSync` method that processes the `SyncQueue`, clears local tables, and downloads all cards and transactions.
2. **UI Integration**: A new "Synchronize" option in the navigation drawer that triggers the process with a blocking progress dialog.

**Tech Stack:** Android (Java), Room, Retrofit, Material Design.

---

### Task 1: UI Resources and Menu

**Files:**
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/menu/nav_menu.xml`

- [ ] **Step 1: Add strings for synchronization**

```xml
    <string name="menu_sync">Sincronizar datos</string>
    <string name="sync_loading">Sincronizando con el servidor. Por favor, espere...</string>
    <string name="sync_success">Datos sincronizados correctamente</string>
    <string name="sync_error">Error al sincronizar datos: %s</string>
    <string name="sync_error_push">Error al subir cambios pendientes. Sincronización abortada.</string>
```

- [ ] **Step 2: Add Synchronize item to navigation menu**

```xml
        <item
            android:id="@+id/nav_sync"
            android:icon="@android:drawable/stat_notify_sync"
            android:title="@string/menu_sync" />
```

### Task 2: Repository Synchronization Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/LimiTxRepository.java`

- [ ] **Step 1: Implement `performFullSync` method**

This method will:
1. Process the `SyncQueueDao` (Push).
2. Clear `tarjetaDao` and `transaccionDao` (Clear).
3. Fetch all cards and their transactions (Pull).
4. Save and Recalculate.

```java
    public void performFullSync(String token, Callback<Void> callback) {
        executor.execute(() -> {
            try {
                com.codram.limitx.data.api.ApiService api = com.codram.limitx.data.api.ApiClient.getService();
                String authHeader = "Bearer " + token;

                // 1. PUSH: Procesar cola de sincronización
                List<SyncQueueEntity> pendientes = db.syncQueueDao().getPendientes();
                for (SyncQueueEntity item : pendientes) {
                    boolean success = false;
                    try {
                        // Lógica de subida similar a SyncWorker pero síncrona
                        if ("CREATE_TARJETA".equals(item.operacion)) {
                            com.codram.limitx.data.api.TarjetaRequest req = gson.fromJson(item.payload, com.codram.limitx.data.api.TarjetaRequest.class);
                            retrofit2.Response<com.codram.limitx.data.api.TarjetaResponse> res = api.createTarjeta(authHeader, req).execute();
                            if (res.isSuccessful()) success = true;
                        } else if ("DELETE_TARJETA".equals(item.operacion)) {
                            retrofit2.Response<Void> res = api.eliminarTarjeta(authHeader, UUID.fromString(item.payload)).execute();
                            if (res.isSuccessful()) success = true;
                        } else if ("CREATE_TRANSACCION".equals(item.operacion)) {
                            com.codram.limitx.data.api.TransaccionRequest req = gson.fromJson(item.payload, com.codram.limitx.data.api.TransaccionRequest.class);
                            retrofit2.Response<Void> res = api.crearTransaccion(authHeader, req).execute();
                            if (res.isSuccessful()) success = true;
                        } else if ("UPDATE_TRANSACCION".equals(item.operacion)) {
                            TransaccionUpdatePayload p = gson.fromJson(item.payload, TransaccionUpdatePayload.class);
                            com.codram.limitx.data.api.TransaccionUpdate u = new com.codram.limitx.data.api.TransaccionUpdate(new java.math.BigDecimal(p.monto), p.descripcion, p.fecha);
                            retrofit2.Response<com.codram.limitx.data.api.TransaccionResponse> res = api.actualizarTransaccion(authHeader, UUID.fromString(item.localId), u).execute();
                            if (res.isSuccessful()) success = true;
                        } else if ("DELETE_TRANSACCION".equals(item.operacion)) {
                            retrofit2.Response<Void> res = api.eliminarTransaccion(authHeader, UUID.fromString(item.payload)).execute();
                            if (res.isSuccessful()) success = true;
                        }

                        if (success) {
                            db.syncQueueDao().delete(item);
                        } else {
                            mainHandler.post(() -> callback.onError("Error subiendo cambios. Sincronización abortada."));
                            return;
                        }
                    } catch (Exception e) {
                        mainHandler.post(() -> callback.onError("Fallo de conexión al subir cambios."));
                        return;
                    }
                }

                // 2. CLEAR: Limpiar tablas locales
                db.tarjetaDao().deleteAll();
                db.transaccionDao().deleteAll();

                // 3. PULL: Descargar todo del servidor
                retrofit2.Response<List<com.codram.limitx.data.api.TarjetaResponse>> cardsRes = api.getTarjetas(authHeader).execute();
                if (cardsRes.isSuccessful() && cardsRes.body() != null) {
                    for (com.codram.limitx.data.api.TarjetaResponse tRes : cardsRes.body()) {
                        TarjetaEntity tEntity = TarjetaEntity.fromResponse(tRes);
                        db.tarjetaDao().insertOrReplace(tEntity);

                        // Descargar transacciones de esta tarjeta
                        retrofit2.Response<List<com.codram.limitx.data.api.TransaccionResponse>> txsRes = api.getTransacciones(authHeader, tRes.getId()).execute();
                        if (txsRes.isSuccessful() && txsRes.body() != null) {
                            for (com.codram.limitx.data.api.TransaccionResponse txRes : txsRes.body()) {
                                db.transaccionDao().insertOrReplace(TransaccionEntity.fromResponse(txRes));
                            }
                        }
                        // Recalcular saldos localmente (asegura consistencia con lógica local)
                        recalcularSaldosTarjeta(tEntity.id);
                    }
                } else {
                    mainHandler.post(() -> callback.onError("Error descargando datos del servidor."));
                    return;
                }

                mainHandler.post(() -> callback.onSuccess(null));

            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("Error general de sincronización: " + e.getMessage()));
            }
        });
    }
```

*Note: Ensure `TarjetaDao` has `deleteAll()` and `TransaccionDao` has `deleteAll()`.*

### Task 3: DAO Updates

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/local/dao/TarjetaDao.java`
- Modify: `app/src/main/java/com/codram/limitx/data/local/dao/TransaccionDao.java`

- [ ] **Step 1: Add `deleteAll` to `TarjetaDao`**

```java
    @Query("DELETE FROM tarjetas")
    void deleteAll();
```

- [ ] **Step 2: Add `deleteAll` to `TransaccionDao`**

```java
    @Query("DELETE FROM transacciones")
    void deleteAll();
```

### Task 4: UI Integration in MainActivity

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Handle `nav_sync` click**

```java
            } else if (id == R.id.nav_sync) {
                iniciarSincronizacionManual();
```

- [ ] **Step 2: Implement `iniciarSincronizacionManual`**

```java
    private void iniciarSincronizacionManual() {
        String token = sessionManager.getToken();
        if (token == null) return;

        android.app.ProgressDialog progress = new android.app.ProgressDialog(this);
        progress.setMessage(getString(R.string.sync_loading));
        progress.setCancelable(false);
        progress.show();

        repository.performFullSync(token, new LimiTxRepository.Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                progress.dismiss();
                android.widget.Toast.makeText(MainActivity.this, R.string.sync_success, android.widget.Toast.LENGTH_SHORT).show();
                loadTarjetas(); // Refrescar UI
            }

            @Override
            public void onError(String mensaje) {
                progress.dismiss();
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Error de Sincronización")
                        .setMessage(mensaje)
                        .setPositiveButton("Aceptar", null)
                        .show();
            }
        });
    }
```

---
