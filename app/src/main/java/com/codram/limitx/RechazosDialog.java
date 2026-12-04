package com.codram.limitx;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

import com.codram.limitx.data.LimiTxRepository;
import com.codram.limitx.data.local.entity.SyncQueueEntity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.List;

/** Enseña al usuario los cambios que el servidor no aceptó y le deja reintentar o descartarlos. */
public final class RechazosDialog {

    private static boolean mostrando = false;

    private RechazosDialog() {}

    public static void mostrarSiHay(Activity activity, LimiTxRepository repository) {
        if (mostrando) return;
        repository.obtenerRechazados(new LimiTxRepository.Callback<List<SyncQueueEntity>>() {
            @Override
            public void onSuccess(List<SyncQueueEntity> rechazados) {
                if (rechazados == null || rechazados.isEmpty() || mostrando
                        || activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                mostrando = true;

                StringBuilder sb = new StringBuilder();
                sb.append(rechazados.size() == 1
                        ? "El servidor no aceptó este cambio:\n\n"
                        : "El servidor no aceptó estos " + rechazados.size() + " cambios:\n\n");
                for (SyncQueueEntity item : rechazados) {
                    sb.append("• ").append(describir(item));
                    if (item.errorDetalle != null && !item.errorDetalle.isEmpty()) {
                        sb.append("\n   Motivo: ").append(item.errorDetalle);
                    }
                    sb.append("\n\n");
                }
                sb.append("Si los descartas, el teléfono volverá a mostrar lo que tiene guardado el servidor.");

                new AlertDialog.Builder(activity)
                        .setTitle("Cambios no sincronizados")
                        .setMessage(sb.toString().trim())
                        .setCancelable(false)
                        .setPositiveButton("Reintentar", (d, w) -> repository.reintentarRechazados())
                        .setNegativeButton("Descartar", (d, w) -> repository.descartarRechazados())
                        .setOnDismissListener(d -> mostrando = false)
                        .show();
            }

            @Override
            public void onError(String mensaje) {
                // Nada que enseñar
            }
        });
    }

    /** Texto sencillo de qué cambio era, a partir de lo guardado en la cola. */
    static String describir(SyncQueueEntity item) {
        String op = item.operacion == null ? "" : item.operacion;
        JsonObject datos = null;
        try {
            datos = new JsonParser().parse(item.payload).getAsJsonObject();
        } catch (Exception ignored) {
            // DELETE_* guarda solo el id, no es JSON
        }
        switch (op) {
            case "CREATE_TARJETA":
                return "Crear la tarjeta " + texto(datos, "nombre");
            case "DELETE_TARJETA":
                return "Eliminar una tarjeta";
            case "CREATE_TRANSACCION":
                return "Nuevo movimiento de " + texto(datos, "monto") + detalle(datos);
            case "UPDATE_TRANSACCION":
                return "Editar movimiento a " + texto(datos, "monto") + detalle(datos);
            case "DELETE_TRANSACCION":
                return "Eliminar un movimiento";
            default:
                return "Cambio desconocido";
        }
    }

    private static String texto(JsonObject datos, String campo) {
        if (datos == null || !datos.has(campo) || datos.get(campo).isJsonNull()) return "";
        return datos.get(campo).getAsString();
    }

    private static String detalle(JsonObject datos) {
        String d = texto(datos, "descripcion");
        return d.isEmpty() ? "" : " (" + d + ")";
    }
}
