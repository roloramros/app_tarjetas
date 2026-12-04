package com.codram.limitx.data;

import com.codram.limitx.data.sync.SyncScheduler;
import com.codram.limitx.data.sync.SyncWorker;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.codram.limitx.data.api.ApiClient;
import com.codram.limitx.data.api.ApiService;
import com.codram.limitx.data.api.TarjetaRequest;
import com.codram.limitx.data.api.TarjetaResponse;
import com.codram.limitx.data.api.TransaccionRequest;
import com.codram.limitx.data.api.TransaccionResponse;
import com.codram.limitx.data.api.TransaccionUpdate;
import com.codram.limitx.data.sync.TransaccionUpdatePayload;
import com.codram.limitx.data.local.AppDatabase;
import com.codram.limitx.data.local.entity.SyncQueueEntity;
import com.codram.limitx.data.local.entity.TarjetaEntity;
import com.codram.limitx.data.local.entity.TransaccionEntity;
import com.google.gson.Gson;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

public class LimiTxRepository {

    private final AppDatabase db;
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final Context context;
    private final Gson gson;

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String mensaje);
    }

    public LimiTxRepository(Context context) {
        this.context = context.getApplicationContext();
        this.db = AppDatabase.getInstance(this.context);
        this.executor = Executors.newFixedThreadPool(3);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.gson = new Gson();
    }

    public void getTarjetas(String usuarioId, String token, Callback<List<TarjetaEntity>> callback) {
        executor.execute(() -> {
            List<TarjetaEntity> cached = db.tarjetaDao().getByUsuario(usuarioId);
            mainHandler.post(() -> callback.onSuccess(cached));
        });
    }

    public void getTransacciones(String tarjetaId, String token, Callback<List<TransaccionEntity>> callback) {
        executor.execute(() -> {
            List<TransaccionEntity> cached = db.transaccionDao().getByTarjeta(tarjetaId);
            mainHandler.post(() -> callback.onSuccess(cached));
        });
    }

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

    public void getTransaccionesEnRango(String tarjetaId, String token,
                                        String desde, String hasta,
                                        Callback<List<TransaccionEntity>> callback) {
        executor.execute(() -> {
            List<TransaccionEntity> result = db.transaccionDao()
                    .getByTarjetaEnRango(tarjetaId, desde, hasta);
            mainHandler.post(() -> callback.onSuccess(result));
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
            request.setId(localId);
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
            request.setId(localId);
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

    public void performFullSync(String token, Callback<Void> callback) {
        executor.execute(() -> {
            synchronized (SyncWorker.SYNC_LOCK) {
                performFullSyncBloqueado(token, callback);
            }
        });
    }

    private void performFullSyncBloqueado(String token, Callback<Void> callback) {
            try {
                ApiService api = ApiClient.getService();
                String authHeader = "Bearer " + token;

                // 0. Recuperar cambios que se quedaron a medio enviar
                db.syncQueueDao().reiniciarEnviando();

                // 1. PUSH: Procesar cola de sincronización
                List<SyncQueueEntity> pendientes = db.syncQueueDao().getPendientes();
                int descartados = 0;
                for (SyncQueueEntity item : pendientes) {
                    int code;
                    try {
                        code = SyncWorker.enviar(api, authHeader, item, gson, db);
                    } catch (java.io.IOException e) {
                        mainHandler.post(() -> callback.onError("Fallo de conexión al subir cambios."));
                        return;
                    } catch (Exception e) {
                        // Datos corruptos en la cola: no se pueden enviar nunca
                        item.errorDetalle = "Los datos guardados en el teléfono están dañados";
                        code = -1;
                    }

                    if (SyncWorker.esExito(item, code)) {
                        db.syncQueueDao().delete(item);
                    } else if (code == -1 || SyncWorker.esErrorPermanente(code)) {
                        // El servidor rechaza este cambio (p. ej. 404/405/422): no bloquear el resto
                        android.util.Log.w("LimiTxSync", "Descartado " + item.operacion + " " + item.localId + " HTTP " + code);
                        item.estado = "ERROR";
                        db.syncQueueDao().update(item);
                        descartados++;
                    } else {
                        final int httpCode = code;
                        mainHandler.post(() -> callback.onError("Error subiendo cambios (HTTP " + httpCode + "). Inténtalo más tarde."));
                        return;
                    }
                }
                if (descartados > 0) {
                    android.util.Log.w("LimiTxSync", descartados + " cambios rechazados por el servidor");
                }

                // 2. PULL: bajar todo del servidor (si falla, el teléfono se queda como estaba)
                try {
                    LimiTxRepository.descargarDelServidor(api, authHeader, db);
                } catch (java.io.IOException e) {
                    mainHandler.post(() -> callback.onError("No se pudieron bajar los datos del servidor. Tus datos en el teléfono no se han tocado.\n\n" + e.getMessage()));
                    return;
                }

                new SessionManager(context).saveLastSync(System.currentTimeMillis());
                com.codram.limitx.data.sync.SyncEventos.notificar();
                mainHandler.post(() -> callback.onSuccess(null));

            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("Error general de sincronización: " + e.getMessage()));
            }
    }

    /** Cambios que el servidor rechazó y aún no se le han enseñado/resuelto al usuario. */
    public void obtenerRechazados(Callback<List<SyncQueueEntity>> callback) {
        executor.execute(() -> {
            List<SyncQueueEntity> lista = db.syncQueueDao().getRechazados();
            mainHandler.post(() -> callback.onSuccess(lista));
        });
    }

    /** Olvida los cambios rechazados; la próxima sincronización deja el teléfono igual que el servidor. */
    public void descartarRechazados() {
        executor.execute(() -> {
            db.syncQueueDao().deleteRechazados();
            SyncScheduler.scheduleSync(context);
        });
    }

    /** Vuelve a poner en cola los cambios rechazados para intentarlo otra vez. */
    public void reintentarRechazados() {
        executor.execute(() -> {
            db.syncQueueDao().reintentarRechazados();
            SyncScheduler.scheduleSync(context);
        });
    }

    public boolean haySincronizacionPendiente() {
        // Esta operación debería ser síncrona según la firma, pero Room no lo permite en UI thread.
        // Como el prompt no especifica cómo llamarlo, se asume que se llama desde background
        // o se requiere un cambio en la firma. Por ahora, implementamos consulta directa.
        try {
            return executor.submit(() -> db.syncQueueDao().countPendientes() > 0).get();
        } catch (Exception e) {
            return false;
        }
    }

    private void queueSync(String op, String payload, String localId) {
        db.syncQueueDao().insert(new SyncQueueEntity(op, payload, localId));
        // Subir al servidor en cuanto se pueda (si no hay red, queda en cola hasta que vuelva)
        SyncScheduler.scheduleSync(context);
    }

    private void recalcularSaldosTarjeta(String tarjetaId) {
        recalcularSaldosTarjeta(db, tarjetaId);
    }

    /**
     * Baja del servidor todas las tarjetas y movimientos y sustituye los del teléfono.
     * Primero lo descarga todo a memoria: si la conexión se corta a mitad, lanza
     * IOException y el teléfono se queda exactamente como estaba.
     * Si hay cambios locales que aún no se han subido, no toca nada para no perderlos
     * (devuelve false y se bajará en la próxima sincronización).
     */
    public static boolean descargarDelServidor(ApiService api, String authHeader, AppDatabase db) throws java.io.IOException {
        Response<List<TarjetaResponse>> cardsRes = api.getTarjetas(authHeader).execute();
        if (!cardsRes.isSuccessful() || cardsRes.body() == null) {
            throw new java.io.IOException("Error descargando tarjetas (HTTP " + cardsRes.code() + ")");
        }
        List<TarjetaEntity> tarjetas = new java.util.ArrayList<>();
        List<TransaccionEntity> transacciones = new java.util.ArrayList<>();
        for (TarjetaResponse tRes : cardsRes.body()) {
            tarjetas.add(TarjetaEntity.fromResponse(tRes));
            Response<List<TransaccionResponse>> txsRes = api.getTransacciones(authHeader, tRes.getId()).execute();
            if (!txsRes.isSuccessful() || txsRes.body() == null) {
                throw new java.io.IOException("Error descargando movimientos (HTTP " + txsRes.code() + ")");
            }
            for (TransaccionResponse txRes : txsRes.body()) {
                transacciones.add(TransaccionEntity.fromResponse(txRes));
            }
        }

        // Sustituir todo de una vez: o se aplica entero o no se aplica nada
        return db.runInTransaction(() -> {
            if (db.syncQueueDao().countSinSubir() > 0) {
                return false;
            }
            db.tarjetaDao().deleteAll();
            db.transaccionDao().deleteAll();
            for (TarjetaEntity t : tarjetas) {
                db.tarjetaDao().insertOrReplace(t);
            }
            for (TransaccionEntity tx : transacciones) {
                db.transaccionDao().insertOrReplace(tx);
            }
            for (TarjetaEntity t : tarjetas) {
                recalcularSaldosTarjeta(db, t.id);
            }
            return true;
        });
    }

    private static void recalcularSaldosTarjeta(AppDatabase db, String tarjetaId) {
        TarjetaEntity tarjeta = db.tarjetaDao().getById(tarjetaId);
        if (tarjeta == null) return;

        List<TransaccionEntity> transacciones = db.transaccionDao().getByTarjeta(tarjetaId);
        
        java.math.BigDecimal saldoTotal = java.math.BigDecimal.ZERO;
        java.math.BigDecimal consumoMesActual = java.math.BigDecimal.ZERO;

        java.util.Calendar cal = java.util.Calendar.getInstance();
        int yearActual = cal.get(java.util.Calendar.YEAR);
        int monthActual = cal.get(java.util.Calendar.MONTH);

        for (TransaccionEntity tx : transacciones) {
            java.math.BigDecimal monto;
            try {
                monto = new java.math.BigDecimal(tx.monto);
            } catch (Exception e) {
                continue;
            }

            if ("entrada".equalsIgnoreCase(tx.tipo)) {
                saldoTotal = saldoTotal.add(monto);
            } else {
                saldoTotal = saldoTotal.subtract(monto);
            }

            if ("salida".equalsIgnoreCase(tx.tipo) && tx.afecta_limite) {
                try {
                    String[] parts = tx.fecha.split("-");
                    int txYear = Integer.parseInt(parts[0]);
                    int txMonth = Integer.parseInt(parts[1]) - 1;
                    
                    if (txYear == yearActual && txMonth == monthActual) {
                        consumoMesActual = consumoMesActual.add(monto);
                    }
                } catch (Exception ignored) {}
            }
        }

        java.math.BigDecimal limite = java.math.BigDecimal.valueOf(tarjeta.limiteMensual);
        tarjeta.saldoTarjeta = saldoTotal.setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
        tarjeta.extraccionDisponible = limite.subtract(consumoMesActual)
                .setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
        tarjeta.depositoDisponible = limite.subtract(saldoTotal).subtract(consumoMesActual)
                .setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();

        db.tarjetaDao().insertOrReplace(tarjeta);
    }
}
