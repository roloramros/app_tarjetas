# Modo 100% offline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Transition LimiTx to a 100% offline-first application where Room is the single source of truth and the API is not used for data operations.

**Architecture:** Refactor the Repository to eliminate connectivity checks and direct API calls. Remove connectivity-aware UI elements and automatic synchronization triggers.

**Tech Stack:** Java, Android, Room, XML Layouts.

---

### Task 1: Repository Refactor — Data Reading Methods

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/LimiTxRepository.java`

- [ ] **Step 1: Update imports and remove `ConnectivityHelper` usage in `getTarjetas`**
- [ ] **Step 2: Update `getTransacciones` and `getTransaccionesMes` to use Room exclusively**

```java
// LimiTxRepository.java

// Update getTarjetas
public void getTarjetas(String usuarioId, String token, Callback<List<TarjetaEntity>> callback) {
    executor.execute(() -> {
        List<TarjetaEntity> cached = db.tarjetaDao().getByUsuario(usuarioId);
        mainHandler.post(() -> callback.onSuccess(cached));
    });
}

// Update getTransacciones
public void getTransacciones(String tarjetaId, String token, Callback<List<TransaccionEntity>> callback) {
    executor.execute(() -> {
        List<TransaccionEntity> cached = db.transaccionDao().getByTarjeta(tarjetaId);
        mainHandler.post(() -> callback.onSuccess(cached));
    });
}

// Update getTransaccionesMes
public void getTransaccionesMes(String tarjetaId, String token, Callback<List<TransaccionEntity>> callback) {
    executor.execute(() -> {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
        String desde = String.format("%04d-%02d-%02d",
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            1);

        List<TransaccionEntity> resultado = db.transaccionDao().getByTarjetaDesde(tarjetaId, desde);
        mainHandler.post(() -> callback.onSuccess(resultado));
    });
}
```

---

### Task 2: Repository Refactor — Transaction Write Methods

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/LimiTxRepository.java`

- [ ] **Step 1: Rewrite `crearTransaccion` to save to Room and queue sync**
- [ ] **Step 2: Rewrite `eliminarTransaccion` to delete from Room and queue sync**
- [ ] **Step 3: Rewrite `actualizarTransaccion` to update Room and queue sync**

```java
// LimiTxRepository.java

public void crearTransaccion(TransaccionRequest request, String token, Callback<TransaccionEntity> callback) {
    executor.execute(() -> {
        String localId = UUID.randomUUID().toString();
        TransaccionEntity entity = new TransaccionEntity();
        entity.id = localId;
        entity.tarjetaId = request.getTarjetaId().toString();
        entity.tipo = request.getTipo();
        entity.monto = request.getMonto().toString();
        entity.descripcion = request.getDescripcion();
        entity.subtipo = request.getSubtipo();
        entity.afecta_limite = request.isAfectaLimite();
        entity.fecha = request.getFecha();
        entity.fechaCreacion = String.valueOf(System.currentTimeMillis());

        db.transaccionDao().insertOrReplace(entity);
        recalcularSaldosTarjeta(entity.tarjetaId);
        queueSync("CREATE_TRANSACCION", gson.toJson(request), localId);

        mainHandler.post(() -> callback.onSuccess(entity));
    });
}

public void eliminarTransaccion(String transaccionId, String token, Callback<Void> callback) {
    executor.execute(() -> {
        TransaccionEntity localTx = db.transaccionDao().getById(transaccionId);
        if (localTx != null) {
            db.transaccionDao().deleteById(transaccionId);
            recalcularSaldosTarjeta(localTx.tarjetaId);
        }
        queueSync("DELETE_TRANSACCION", transaccionId, transaccionId);
        mainHandler.post(() -> callback.onSuccess(null));
    });
}

public void actualizarTransaccion(String transaccionId, TransaccionUpdate update, String token, Callback<TransaccionEntity> callback) {
    executor.execute(() -> {
        TransaccionEntity localTx = db.transaccionDao().getById(transaccionId);
        if (localTx == null) {
            mainHandler.post(() -> callback.onError("Transacción no encontrada"));
            return;
        }

        db.transaccionDao().actualizarCampos(
            transaccionId,
            update.getMonto().toString(),
            update.getDescripcion(),
            update.getFecha()
        );
        recalcularSaldosTarjeta(localTx.tarjetaId);

        TransaccionUpdatePayload payload = new TransaccionUpdatePayload();
        payload.monto = update.getMonto().toString();
        payload.descripcion = update.getDescripcion();
        payload.fecha = update.getFecha();
        queueSync("UPDATE_TRANSACCION", gson.toJson(payload), transaccionId);

        TransaccionEntity updated = db.transaccionDao().getById(transaccionId);
        mainHandler.post(() -> callback.onSuccess(updated));
    });
}
```

---

### Task 3: Repository Refactor — Card Write Methods and Final Cleanup

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/LimiTxRepository.java`

- [ ] **Step 1: Rewrite `crearTarjeta` to save to Room and queue sync**
- [ ] **Step 2: Rewrite `eliminarTarjeta` to delete from Room and queue sync**
- [ ] **Step 3: Remove unused imports (`ConnectivityHelper`, `IOException`, etc.)**

```java
// LimiTxRepository.java

public void crearTarjeta(TarjetaRequest request, String usuarioId, String token, Callback<TarjetaEntity> callback) {
    executor.execute(() -> {
        String localId = UUID.randomUUID().toString();
        TarjetaEntity entity = new TarjetaEntity();
        entity.id = localId;
        entity.usuarioId = usuarioId;
        entity.nombre = request.getNombre();
        entity.numero = request.getNumero();
        entity.banco = request.getBanco();
        entity.moneda = request.getMoneda();
        entity.limiteMensual = request.getLimiteMensual();
        entity.activa = request.isActiva();
        entity.saldoTarjeta = 0;
        entity.extraccionDisponible = request.getLimiteMensual();
        entity.depositoDisponible = request.getLimiteMensual();

        db.tarjetaDao().insertOrReplace(entity);
        queueSync("CREATE_TARJETA", gson.toJson(request), localId);

        mainHandler.post(() -> callback.onSuccess(entity));
    });
}

public void eliminarTarjeta(String tarjetaId, String token, Callback<Void> callback) {
    executor.execute(() -> {
        db.tarjetaDao().deleteById(tarjetaId);
        db.transaccionDao().deleteByTarjeta(tarjetaId);
        queueSync("DELETE_TARJETA", tarjetaId, tarjetaId);
        mainHandler.post(() -> callback.onSuccess(null));
    });
}
```

---

### Task 4: MainActivity Cleanup

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Remove `tvOfflineBanner` field and its initialization in `onCreate`**
- [ ] **Step 2: Remove `actualizarBannerConectividad()` method and its calls**
- [ ] **Step 3: Remove `dispararSyncSiHayPendientes()` and automatic sync logic**
- [ ] **Step 4: Remove unused imports**

---

### Task 5: LoginActivity Cleanup

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Remove `SyncScheduler.scheduleSync(this)` from `goToMain()`**
- [ ] **Step 2: Remove `import com.codram.limitx.data.sync.SyncScheduler;`**

---

### Task 6: Layout Cleanup

**Files:**
- Modify: `app/src/main/res/layout/activity_main.xml`

- [ ] **Step 1: Delete the `TextView` with id `tvOfflineBanner`**

---

### Task 7: Verification

- [ ] **Step 1: Verify project compiles**
- [ ] **Step 2: Verify all connectivity-related warnings are gone**
- [ ] **Step 3: Commit all changes**

```bash
git add .
git commit -m "feat: implement 100% offline mode with Room as single source of truth"
```
