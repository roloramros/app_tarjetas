package com.codram.limitx.data.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.ListenableWorker;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.codram.limitx.data.SessionManager;
import com.codram.limitx.data.api.ApiClient;
import com.codram.limitx.data.api.ApiService;
import com.codram.limitx.data.api.TarjetaRequest;
import com.codram.limitx.data.api.TarjetaResponse;
import com.codram.limitx.data.api.TransaccionRequest;
import com.codram.limitx.data.api.TransaccionResponse;
import com.codram.limitx.data.api.TransaccionUpdate;
import com.codram.limitx.data.local.AppDatabase;
import com.codram.limitx.data.local.entity.SyncQueueEntity;
import com.codram.limitx.data.local.entity.TarjetaEntity;
import com.codram.limitx.data.local.entity.TransaccionEntity;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import retrofit2.Response;

public class SyncWorker extends Worker {

    private final Gson gson;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
        this.gson = new GsonBuilder()
                .registerTypeAdapter(UUID.class, (JsonDeserializer<UUID>)
                        (json, type, ctx) -> UUID.fromString(json.getAsString()))
                .create();
    }

    /**
     * Candado compartido con la sincronización manual: así nunca se suben
     * los mismos cambios dos veces a la vez.
     */
    public static final Object SYNC_LOCK = new Object();

    @NonNull
    @Override
    public ListenableWorker.Result doWork() {
        synchronized (SYNC_LOCK) {
            return subirPendientes();
        }
    }

    private ListenableWorker.Result subirPendientes() {
        AppDatabase db = AppDatabase.getInstance(getApplicationContext());
        SessionManager sessionManager = new SessionManager(getApplicationContext());
        String token = sessionManager.getToken();

        if (token == null) {
            // Sin sesión no se puede subir; los cambios siguen en la cola
            return ListenableWorker.Result.failure();
        }

        // Si la app se cerró a mitad de un envío, ese cambio quedó en "ENVIANDO": devolverlo a la cola
        db.syncQueueDao().reiniciarEnviando();

        List<SyncQueueEntity> pendientes = db.syncQueueDao().getPendientes();
        if (pendientes.isEmpty()) {
            return ListenableWorker.Result.success();
        }

        ApiService api = ApiClient.getService();
        String authHeader = "Bearer " + token;
        boolean todoOk = true;

        for (SyncQueueEntity item : pendientes) {
            item.estado = "ENVIANDO";
            db.syncQueueDao().update(item);

            int code;
            try {
                code = enviar(api, authHeader, item, gson, db);
            } catch (IOException e) {
                // Sin conexión: se queda en la cola y WorkManager reintenta cuando haya red
                item.estado = "PENDIENTE";
                db.syncQueueDao().update(item);
                return ListenableWorker.Result.retry();
            } catch (Exception e) {
                code = -1;
            }

            if (esExito(item, code)) {
                db.syncQueueDao().delete(item);
            } else if (code == -1 || esErrorPermanente(code)) {
                // El servidor rechaza este cambio para siempre: apartarlo y seguir con el resto
                todoOk = false;
                item.estado = "ERROR";
                db.syncQueueDao().update(item);
            } else {
                // Error pasajero (servidor caído, sesión caducada...): no se descarta nunca.
                // Se para aquí para respetar el orden y se reintenta más tarde, esperando cada vez más.
                item.intentos++;
                item.estado = "PENDIENTE";
                db.syncQueueDao().update(item);
                return ListenableWorker.Result.retry();
            }
        }

        if (todoOk) {
            // Todos los cambios pendientes llegaron al servidor
            sessionManager.saveLastSync(System.currentTimeMillis());
        }
        return ListenableWorker.Result.success();
    }

    /** Envía un elemento de la cola al servidor y devuelve el código HTTP. */
    public static int enviar(ApiService api, String authHeader, SyncQueueEntity item, Gson gson, AppDatabase db) throws IOException {
        switch (item.operacion) {
            case "CREATE_TARJETA": {
                TarjetaRequest req = gson.fromJson(item.payload, TarjetaRequest.class);
                Response<TarjetaResponse> res = api.createTarjeta(authHeader, req).execute();
                if (res.isSuccessful() && res.body() != null && !res.body().getId().toString().equals(item.localId)) {
                    // Tarjeta antigua sin id del cliente: sustituir la local por la del servidor
                    db.tarjetaDao().deleteById(item.localId);
                    db.tarjetaDao().insertOrReplace(TarjetaEntity.fromResponse(res.body()));
                }
                return res.code();
            }
            case "DELETE_TARJETA":
                return api.eliminarTarjeta(authHeader, UUID.fromString(item.payload)).execute().code();
            case "CREATE_TRANSACCION": {
                TransaccionRequest req = gson.fromJson(item.payload, TransaccionRequest.class);
                return api.crearTransaccion(authHeader, req).execute().code();
            }
            case "UPDATE_TRANSACCION": {
                TransaccionUpdatePayload p = gson.fromJson(item.payload, TransaccionUpdatePayload.class);
                TransaccionUpdate u = new TransaccionUpdate(new BigDecimal(p.monto), p.descripcion, p.fecha);
                Response<TransaccionResponse> res = api.actualizarTransaccion(authHeader, UUID.fromString(item.localId), u).execute();
                if (res.isSuccessful() && res.body() != null) {
                    db.transaccionDao().insertOrReplace(TransaccionEntity.fromResponse(res.body()));
                }
                return res.code();
            }
            case "DELETE_TRANSACCION":
                return api.eliminarTransaccion(authHeader, UUID.fromString(item.payload)).execute().code();
            default:
                return -1;
        }
    }

    /** Un borrado que devuelve 404 cuenta como hecho: ya no existe en el servidor. */
    public static boolean esExito(SyncQueueEntity item, int code) {
        if (code >= 200 && code < 300) return true;
        return code == 404 && item.operacion != null && item.operacion.startsWith("DELETE_");
    }

    /** Errores 4xx que no se arreglan reintentando (salvo sesión caducada, timeout o exceso de peticiones). */
    public static boolean esErrorPermanente(int code) {
        return code >= 400 && code < 500 && code != 401 && code != 408 && code != 429;
    }
}
