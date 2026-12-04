package com.codram.limitx.data.sync;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Avisa a la pantalla que esté abierta de que terminó una sincronización,
 * para que recargue los datos y enseñe los cambios rechazados si los hay.
 */
public final class SyncEventos {

    private static final CopyOnWriteArrayList<Runnable> oyentes = new CopyOnWriteArrayList<>();
    private static final Handler main = new Handler(Looper.getMainLooper());

    private SyncEventos() {}

    public static void registrar(Runnable oyente) {
        oyentes.addIfAbsent(oyente);
    }

    public static void quitar(Runnable oyente) {
        oyentes.remove(oyente);
    }

    /** Se puede llamar desde cualquier hilo; los oyentes se ejecutan en el hilo principal. */
    public static void notificar() {
        main.post(() -> {
            for (Runnable r : oyentes) r.run();
        });
    }
}
