# Prompt — Modo 100% offline: Room como única fuente de verdad

## Contexto del proyecto

App Android **LimiTx**, Java puro, package `com.codram.limitx`.
La app ya tiene Room operativo y una `SyncQueue`. Actualmente el Repository intenta la API en cada operación y solo cae a Room si falla. Queremos invertir eso: **Room es la única fuente de verdad**, la API no se toca en ninguna operación de datos. La `SyncQueue` sigue acumulando operaciones para una sincronización futura que se implementará por separado.

---

## Objetivo

Eliminar toda lógica de conectividad y llamadas a la API de los métodos de datos del Repository. Cada operación (leer, crear, editar, eliminar) trabaja exclusivamente con Room y encola en `SyncQueue`. La app nunca espera red para funcionar.

---

## Cambios a realizar

### 1. `LimiTxRepository.java` — reescribir todos los métodos

Eliminar el import de `ConnectivityHelper` y todas las referencias a `isOnline`. Eliminar los bloques `if (ConnectivityHelper.isOnline(...))` y sus `catch IOException` asociados a llamadas de red. La lógica de cada método queda así:

---

**`getTarjetas`** — solo Room:
```java
public void getTarjetas(String usuarioId, String token, Callback<List<TarjetaEntity>> callback) {
    executor.execute(() -> {
        List<TarjetaEntity> cached = db.tarjetaDao().getByUsuario(usuarioId);
        mainHandler.post(() -> callback.onSuccess(cached));
    });
}
```

---

**`getTransacciones`** — solo Room:
```java
public void getTransacciones(String tarjetaId, String token, Callback<List<TransaccionEntity>> callback) {
    executor.execute(() -> {
        List<TransaccionEntity> cached = db.transaccionDao().getByTarjeta(tarjetaId);
        mainHandler.post(() -> callback.onSuccess(cached));
    });
}
```

---

**`getTransaccionesMes`** — solo Room, filtrado por mes actual:
```java
public void getTransaccionesMes(String tarjetaId, String token, Callback<List<TransaccionEntity>> callback) {
    executor.execute(() -> {
        // Calcular primer día del mes actual en formato ISO 8601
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

**`crearTransaccion`** — guardar en Room + encolar en SyncQueue:
```java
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
```

---

**`eliminarTransaccion`** — borrar de Room + encolar:
```java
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
```

---

**`actualizarTransaccion`** — actualizar en Room + encolar:
```java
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

**`crearTarjeta`** — guardar en Room + encolar:
```java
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
```

---

**`eliminarTarjeta`** — borrar de Room + encolar:
```java
public void eliminarTarjeta(String tarjetaId, String token, Callback<Void> callback) {
    executor.execute(() -> {
        db.tarjetaDao().deleteById(tarjetaId);
        db.transaccionDao().deleteByTarjeta(tarjetaId);
        queueSync("DELETE_TARJETA", tarjetaId, tarjetaId);
        mainHandler.post(() -> callback.onSuccess(null));
    });
}
```

> **Nota:** al eliminar una tarjeta también se eliminan sus transacciones locales con `deleteByTarjeta` — esto evita datos huérfanos en Room.

---

**`haySincronizacionPendiente`** — mantener igual, se usará cuando implementemos la sync.

**`queueSync`** y **`recalcularSaldosTarjeta`** — mantener exactamente igual, no tocar.

**Imports a eliminar** del Repository:
```java
import com.codram.limitx.utils.ConnectivityHelper;  // ELIMINAR
import java.io.IOException;                           // ELIMINAR (ya no hay try/catch de red)
```

**Imports que pueden quedar** aunque no se usen aún (los necesitará el SyncWorker en el futuro):
- `ApiService`, `ApiClient` — eliminarlos del Repository si el compilador lo permite sin errores. Si algún método residual los usa, dejarlos.

---

### 2. `MainActivity.java` — eliminar todo lo relacionado con el banner y sync automática

**Eliminar el campo:**
```java
private TextView tvOfflineBanner; // ELIMINAR
```

**Eliminar en `onCreate`:**
```java
tvOfflineBanner = findViewById(R.id.tvOfflineBanner); // ELIMINAR
```

**Eliminar la llamada en `loadTarjetas` o donde aparezca:**
```java
actualizarBannerConectividad(); // ELIMINAR
```

**Eliminar el método completo `actualizarBannerConectividad()`.**

**En `onResume` o donde se dispare la sync automática**, eliminar cualquier bloque que llame a `SyncScheduler.scheduleSync(this)` o `WorkManager.getInstance(...)`.

**Eliminar imports que queden sin usar:**
```java
import androidx.work.WorkInfo;           // ELIMINAR
import androidx.work.WorkManager;        // ELIMINAR
import com.codram.limitx.data.sync.SyncScheduler; // ELIMINAR
import com.codram.limitx.utils.ConnectivityHelper; // ELIMINAR
```

---

### 3. `LoginActivity.java` — eliminar disparo de sync tras login

Eliminar la línea:
```java
SyncScheduler.scheduleSync(this); // ELIMINAR — estaba al final de goToMain()
```

Eliminar el import:
```java
import com.codram.limitx.data.sync.SyncScheduler; // ELIMINAR
```

---

### 4. `activity_main.xml` — eliminar el banner

Eliminar el bloque completo del `TextView` con id `tvOfflineBanner`:
```xml
<!-- ELIMINAR este bloque completo: -->
<TextView
    android:id="@+id/tvOfflineBanner"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:background="#FFC107"
    android:text="Sin conexión — mostrando datos guardados"
    android:textColor="#000000"
    android:gravity="center"
    android:padding="6dp"
    android:textSize="12sp"
    android:visibility="gone" />
```

Actualizar la constraint del elemento que estaba anclado al banner para que quede anclado al elemento anterior (normalmente el `AppBarLayout` o el elemento raíz superior).

---

## Archivos que NO tocar

- `SyncWorker.java` — se activa en el futuro, dejarlo intacto
- `SyncScheduler.java` — ídem
- `SyncQueueEntity.java`, `SyncQueueDao.java` — la cola sigue funcionando
- `ConnectivityHelper.java` — dejarlo aunque ya no se use (se reutilizará en la sync)
- `AppDatabase.java`, entidades Room, DAOs — no tocar nada
- `ApiClient.java`, `ApiService.java` — no tocar
- `TarjetasAdapter.java`, `HistorialActivity.java`, `TransaccionesAdapter.java` — no tocar
- Cualquier archivo no mencionado explícitamente

---

## Resultado esperado

1. El proyecto compila sin errores ni warnings de imports no usados
2. La app abre, muestra tarjetas e historial desde Room sin intentar ninguna llamada de red en operaciones de datos
3. Crear, editar y eliminar tarjetas y transacciones funciona instantáneamente sin esperar red
4. La `SyncQueue` acumula todas las operaciones correctamente para sincronización futura
5. No hay banner offline ni ningún indicador de conectividad en la UI
6. El primer login sigue necesitando red (eso no cambia — es la autenticación, no datos)
