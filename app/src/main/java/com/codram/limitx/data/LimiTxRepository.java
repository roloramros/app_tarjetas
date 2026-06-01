package com.codram.limitx.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.codram.limitx.data.api.TarjetaRequest;
import com.codram.limitx.data.api.TransaccionRequest;
import com.codram.limitx.data.api.TransaccionUpdate;
import com.codram.limitx.data.sync.TransaccionUpdatePayload;
import com.codram.limitx.data.local.AppDatabase;
import com.codram.limitx.data.local.entity.SyncQueueEntity;
import com.codram.limitx.data.local.entity.TarjetaEntity;
import com.codram.limitx.data.local.entity.TransaccionEntity;
import com.google.gson.Gson;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    }

    private void recalcularSaldosTarjeta(String tarjetaId) {
        TarjetaEntity tarjeta = db.tarjetaDao().getById(tarjetaId);
        if (tarjeta == null) return;

        List<TransaccionEntity> transacciones = db.transaccionDao().getByTarjeta(tarjetaId);
        
        double saldoTotal = 0;
        double consumoMesActual = 0;

        java.util.Calendar cal = java.util.Calendar.getInstance();
        int yearActual = cal.get(java.util.Calendar.YEAR);
        int monthActual = cal.get(java.util.Calendar.MONTH);

        for (TransaccionEntity tx : transacciones) {
            double monto = Double.parseDouble(tx.monto);
            
            if ("entrada".equalsIgnoreCase(tx.tipo)) {
                saldoTotal += monto;
            } else {
                saldoTotal -= monto;
            }

            if ("salida".equalsIgnoreCase(tx.tipo) && tx.afecta_limite) {
                try {
                    String[] parts = tx.fecha.split("-");
                    int txYear = Integer.parseInt(parts[0]);
                    int txMonth = Integer.parseInt(parts[1]) - 1;
                    
                    if (txYear == yearActual && txMonth == monthActual) {
                        consumoMesActual += monto;
                    }
                } catch (Exception ignored) {}
            }
        }

        tarjeta.saldoTarjeta = saldoTotal;
        tarjeta.extraccionDisponible = tarjeta.limiteMensual - consumoMesActual;
        tarjeta.depositoDisponible = tarjeta.limiteMensual - saldoTotal - consumoMesActual;

        db.tarjetaDao().insertOrReplace(tarjeta);
    }
}
