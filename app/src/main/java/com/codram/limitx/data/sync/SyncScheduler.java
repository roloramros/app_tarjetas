package com.codram.limitx.data.sync;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

public class SyncScheduler {

    private static final String SYNC_WORK_NAME = "limitx_sync";

    /**
     * Pide subir la cola al servidor. Se llama al guardar cada cambio y al abrir la app.
     * Si no hay internet, WorkManager espera a que vuelva la conexión y lo hace solo,
     * aunque la app esté cerrada.
     */
    public static void scheduleSync(Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        OneTimeWorkRequest syncRequest = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();

        WorkManager.getInstance(context).enqueueUniqueWork(
                SYNC_WORK_NAME,
                // Si ya hay una subida en marcha, esta se encadena detrás para que
                // también suba el cambio recién guardado
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                syncRequest
        );
    }

    // Cancelar si es necesario (ej: logout)
    public static void cancelSync(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(SYNC_WORK_NAME);
    }
}
