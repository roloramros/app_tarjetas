package com.codram.limitx;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.codram.limitx.data.local.entity.TransaccionEntity;
import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import java.text.NumberFormat;
import java.util.Locale;

public class TransaccionesAdapter extends RecyclerView.Adapter<TransaccionesAdapter.ViewHolder> {
    public interface OnItemClickListener {
        void onItemClick(TransaccionEntity transaccion);
    }

    private List<TransaccionEntity> transacciones;
    private OnItemClickListener listener;
    private final DateTimeFormatter inputFormatter = DateTimeFormatter.ISO_DATE_TIME;
    private final DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("dd/MM");
    private final String moneda;

    public TransaccionesAdapter(List<TransaccionEntity> transacciones, OnItemClickListener listener) {
        this(transacciones, null, listener);
    }

    public TransaccionesAdapter(List<TransaccionEntity> transacciones, String moneda, OnItemClickListener listener) {
        this.transacciones = transacciones;
        this.moneda = moneda;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_transaccion_columna, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TransaccionEntity t = transacciones.get(position);

        // Formatear fecha con posible asterisco o marca de ajuste
        String fechaFormateada = "";
        try {
            LocalDateTime dateTime = LocalDateTime.parse(t.fecha, inputFormatter);
            fechaFormateada = "(" + dateTime.format(outputFormatter) + ")";
            if ("ajuste".equals(t.subtipo)) {
                fechaFormateada += "ᵃ";   // superíndice Unicode para ajustes
            } else if (t.descripcion != null && !t.descripcion.isEmpty()) {
                fechaFormateada += "*";    // asterisco para transacciones con descripción
            }
        } catch (Exception e) {
            fechaFormateada = "(??/??)";
        }

        // Formatear monto
        String montoFormateado;
        try {
            montoFormateado = com.codram.limitx.utils.MoneyUtils.format(new BigDecimal(t.monto), moneda);
        } catch (Exception e) {
            montoFormateado = t.monto;
        }

        holder.tvMonto.setText(montoFormateado);
        holder.tvFecha.setText(fechaFormateada);

        // Color para el tema claro (Gris oscuro mate)
        int colorTexto = Color.parseColor("#424242");
        holder.tvMonto.setTextColor(colorTexto);
        holder.tvFecha.setTextColor(colorTexto);

        // Lógica de clic para editar la transacción
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(t);
            }
        });
    }

    @Override
    public int getItemCount() {
        return transacciones.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvMonto, tvFecha;
        public ViewHolder(View itemView) {
            super(itemView);
            tvMonto = itemView.findViewById(R.id.tvMonto);
            tvFecha = itemView.findViewById(R.id.tvFecha);
        }
    }
}
