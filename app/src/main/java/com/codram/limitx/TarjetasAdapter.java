package com.codram.limitx;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.codram.limitx.data.LimiTxRepository;
import com.codram.limitx.data.SessionManager;
import com.codram.limitx.data.local.entity.TarjetaEntity;
import com.codram.limitx.utils.QRUtils;
import com.codram.limitx.utils.TransactionDialogHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.List;
import java.util.Locale;

public class TarjetasAdapter extends RecyclerView.Adapter<TarjetasAdapter.TarjetaViewHolder> {

    private List<TarjetaEntity> tarjetas;
    private TransactionDialogHelper.OnTransactionAddedListener transactionListener;
    private boolean isSubscriptionActive = true;

    public TarjetasAdapter(List<TarjetaEntity> tarjetas, TransactionDialogHelper.OnTransactionAddedListener transactionListener) {
        this(tarjetas, transactionListener, true);
    }

    public TarjetasAdapter(List<TarjetaEntity> tarjetas, TransactionDialogHelper.OnTransactionAddedListener transactionListener, boolean isSubscriptionActive) {
        this.tarjetas = tarjetas;
        this.transactionListener = transactionListener;
        this.isSubscriptionActive = isSubscriptionActive;
    }

    public void setSubscriptionActive(boolean isActive) {
        this.isSubscriptionActive = isActive;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TarjetaViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tarjeta, parent, false);
        return new TarjetaViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TarjetaViewHolder holder, int position) {
        TarjetaEntity tarjeta = tarjetas.get(position);
        holder.bind(tarjeta);

        boolean isDisabled = !isSubscriptionActive && position > 0;

        if (isDisabled) {
            holder.itemView.setAlpha(0.5f);
            holder.itemView.setOnClickListener(v -> Toast.makeText(v.getContext(), "Requiere suscripción activa", Toast.LENGTH_SHORT).show());
            holder.itemView.setOnLongClickListener(v -> {
                Toast.makeText(v.getContext(), "Requiere suscripción activa", Toast.LENGTH_SHORT).show();
                return true;
            });
        } else {
            holder.itemView.setAlpha(1.0f);
            holder.itemView.setOnClickListener(v -> {
                android.content.Intent intent = new android.content.Intent(v.getContext(), HistorialActivity.class);
                intent.putExtra("TARJETA_ID", tarjeta.id);
                intent.putExtra("TARJETA_NOMBRE", tarjeta.nombre);
                intent.putExtra("TARJETA_SALDO", tarjeta.saldoTarjeta);
                intent.putExtra("TARJETA_MONEDA", tarjeta.moneda);
                v.getContext().startActivity(intent);
            });

            holder.itemView.setOnLongClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) v.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Número de tarjeta", tarjeta.numero);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(v.getContext(), "Número de Tarjeta copiado al portapapeles", Toast.LENGTH_LONG).show();

                PopupMenu popup = new PopupMenu(v.getContext(), v);
                popup.getMenu().add("Añadir Depósito");
                popup.getMenu().add("Añadir Extracción");
                popup.getMenu().add("Mostrar QR");
                popup.getMenu().add("Editar Tarjeta");
                popup.getMenu().add("Ajustar Saldo");
                popup.getMenu().add("Eliminar Tarjeta");
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getTitle().equals("Añadir Depósito") || item.getTitle().equals("Añadir Extracción")) {
                        TransactionDialogHelper.showTransactionDialog(v.getContext(), item.getTitle().toString(), java.util.UUID.fromString(tarjeta.id), tarjeta.nombre, transactionListener);
                        return true;
                    }
                    else if (item.getTitle().equals("Mostrar QR")) {
                        showQRDialog(v.getContext(), tarjeta.numero);
                        return true;
                    }
                    else if (item.getTitle().equals("Ajustar Saldo")) {
                        mostrarDialogAjusteSaldo(v.getContext(), tarjeta, holder);
                        return true;
                    }
                    else if (item.getTitle().equals("Eliminar Tarjeta")) {
                        new MaterialAlertDialogBuilder(v.getContext())
                            .setTitle("Confirmar eliminación")
                            .setMessage("¿Estás seguro de que deseas eliminar esta tarjeta? Esta operación es irreversible y se perderá toda la información relacionada con esta tarjeta del historial del sistema.")
                            .setPositiveButton("Eliminar", (dialog, which) -> {
                                Context context = v.getContext();
                                String token = new SessionManager(context).getToken();
                                LimiTxRepository repo = new LimiTxRepository(context);
                                repo.eliminarTarjeta(tarjeta.id, "Bearer " + token, new LimiTxRepository.Callback<Void>() {
                                    @Override
                                    public void onSuccess(Void result) {
                                        Toast.makeText(context, "Tarjeta eliminada", Toast.LENGTH_SHORT).show();
                                        int pos = holder.getAdapterPosition();
                                        if (pos != RecyclerView.NO_POSITION) {
                                            tarjetas.remove(pos);
                                            notifyItemRemoved(pos);
                                            if (transactionListener != null) transactionListener.onTransactionAdded(); // Refrescar saldo total
                                        }
                                    }
                                    @Override
                                    public void onError(String mensaje) {
                                        Toast.makeText(context, "Error al eliminar", Toast.LENGTH_SHORT).show();
                                    }
                                });
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                    }
                    else {
                        Toast.makeText(v.getContext(), item.getTitle() + " seleccionado", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                });
                popup.show();
                return true;
            });
        }
    }

    public void updateData(List<TarjetaEntity> nuevasTarjetas) {
        this.tarjetas = nuevasTarjetas;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return tarjetas.size();
    }

    static class TarjetaViewHolder extends RecyclerView.ViewHolder {
        private TextView tvCardName, tvCardNumber, tvSaldoTarjeta, tvExtraccionDisponible, tvDepositoDisponible;
        private ImageView ivCardIcon;

        public TarjetaViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCardName = itemView.findViewById(R.id.tvCardName);
            ivCardIcon = itemView.findViewById(R.id.ivCardIcon);
            tvCardNumber = itemView.findViewById(R.id.tvCardNumber);
            tvSaldoTarjeta = itemView.findViewById(R.id.tvSaldoTarjeta);
            tvExtraccionDisponible = itemView.findViewById(R.id.tvExtraccionDisponible);
            tvDepositoDisponible = itemView.findViewById(R.id.tvDepositoDisponible);
        }

        public void bind(TarjetaEntity tarjeta) {
            tvCardName.setText(tarjeta.nombre);
            
            String bancoStr = tarjeta.banco;
            int iconResId = R.drawable.clasica; 
            if (bancoStr != null) {
                String bancoLower = bancoStr.toLowerCase().trim();
                switch (bancoLower) {
                    case "bpa": iconResId = R.drawable.bpa; break;
                    case "metro": iconResId = R.drawable.metro; break;
                    case "bandec": iconResId = R.drawable.bandec; break;
                    case "tropical": iconResId = R.drawable.tropical; break;
                    default: iconResId = R.drawable.clasica; break;
                }
            }
            ivCardIcon.setImageResource(iconResId);

            tvCardNumber.setText(obfuscateCardNumber(tarjeta.numero));

            java.text.DecimalFormat df = (java.text.DecimalFormat) java.text.NumberFormat.getNumberInstance(Locale.US);
            java.text.DecimalFormatSymbols symbols = df.getDecimalFormatSymbols();
            symbols.setGroupingSeparator(' ');
            df.setDecimalFormatSymbols(symbols);
            df.setMaximumFractionDigits(0);

            String moneda = tarjeta.moneda;
            Context context = itemView.getContext();
            tvSaldoTarjeta.setText(context.getString(R.string.saldo_tarjeta_label) + df.format(tarjeta.saldoTarjeta) + " " + moneda);
            tvSaldoTarjeta.setTextColor(Color.BLACK);

            double extraccion = tarjeta.extraccionDisponible;
            double deposito = tarjeta.depositoDisponible;

            String extraccionText = df.format(extraccion);
            String depositoText = df.format(deposito);

            if (deposito < 0) {
                extraccionText += " (" + df.format(Math.abs(deposito)) + ")";
                depositoText = "0";
            }

            tvExtraccionDisponible.setText(context.getString(R.string.extraccion_disponible_label) + extraccionText + " " + moneda);
            tvExtraccionDisponible.setTextColor(Color.DKGRAY);
            tvDepositoDisponible.setText(context.getString(R.string.deposito_disponible_label) + depositoText + " " + moneda);
            tvDepositoDisponible.setTextColor(Color.DKGRAY);

            if (tarjeta.limiteMensual == 0) {
                tvExtraccionDisponible.setVisibility(View.INVISIBLE);
                tvDepositoDisponible.setVisibility(View.INVISIBLE);
            } else {
                tvExtraccionDisponible.setVisibility(View.VISIBLE);
                tvDepositoDisponible.setVisibility(View.VISIBLE);
            }
        }

        private String obfuscateCardNumber(String number) {
            if (number == null || number.length() <= 4) {
                return "****";
            }
            return "**** **** **** " + number.substring(number.length() - 4);
        }
    }

    private void mostrarDialogAjusteSaldo(Context context, TarjetaEntity tarjeta, RecyclerView.ViewHolder holder) {
        // Inflar un layout simple con un campo de texto
        android.widget.EditText etSaldoReal = new android.widget.EditText(context);
        etSaldoReal.setInputType(
                android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        );
        etSaldoReal.setHint("Saldo real en la tarjeta");
        int padding = (int) (16 * context.getResources().getDisplayMetrics().density);
        etSaldoReal.setPadding(padding, padding, padding, padding);

        new MaterialAlertDialogBuilder(context)
                .setTitle("Ajustar saldo — " + tarjeta.nombre)
                .setMessage(String.format(
                        java.util.Locale.US,
                        "Saldo actual en la app: %.0f %s\n\nEscribe el saldo real que tienes en la tarjeta:",
                        tarjeta.saldoTarjeta, tarjeta.moneda))
                .setView(etSaldoReal)
                .setPositiveButton("Ajustar", (dialog, which) -> {
                    String input = etSaldoReal.getText().toString().trim();
                    if (input.isEmpty()) {
                        Toast.makeText(context, "Escribe un monto", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    double saldoReal;
                    try {
                        saldoReal = Double.parseDouble(input);
                    } catch (NumberFormatException e) {
                        Toast.makeText(context, "Monto inválido", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    double diferencia = saldoReal - tarjeta.saldoTarjeta;

                    if (Math.abs(diferencia) < 0.01) {
                        Toast.makeText(context, "El saldo ya es correcto", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    String tipo = diferencia > 0 ? "entrada" : "salida";
                    double monto = Math.abs(diferencia);

                    // Construir TransaccionRequest usando el constructor
                    com.codram.limitx.data.api.TransaccionRequest request = new com.codram.limitx.data.api.TransaccionRequest(
                            java.util.UUID.fromString(tarjeta.id),
                            tipo,
                            new java.math.BigDecimal(monto).setScale(2, java.math.RoundingMode.HALF_UP),
                            "Ajuste de saldo",
                            "ajuste",
                            false,
                            java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    );

                    String token = new SessionManager(context).getToken();
                    LimiTxRepository repo = new LimiTxRepository(context);
                    repo.crearTransaccion(request, "Bearer " + token,
                            new LimiTxRepository.Callback<com.codram.limitx.data.local.entity.TransaccionEntity>() {
                                @Override
                                public void onSuccess(com.codram.limitx.data.local.entity.TransaccionEntity result) {
                                    Toast.makeText(context,
                                            String.format(java.util.Locale.US,
                                                    "Saldo ajustado a %.0f %s", saldoReal, tarjeta.moneda),
                                            Toast.LENGTH_SHORT).show();
                                    if (transactionListener != null) transactionListener.onTransactionAdded();
                                }

                                @Override
                                public void onError(String mensaje) {
                                    Toast.makeText(context, "Error al ajustar saldo", Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showQRDialog(Context context, String cardNumber) {
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_qr_tarjeta, null);
        TextInputEditText etPhoneNumber = dialogView.findViewById(R.id.etPhoneNumber);
        TextInputLayout tilPhoneNumber = dialogView.findViewById(R.id.tilPhoneNumber);
        ImageView ivQRCode = dialogView.findViewById(R.id.ivQRCode);

        SessionManager sessionManager = new SessionManager(context);
        String savedPhone = sessionManager.getPhoneNumber();
        etPhoneNumber.setText(savedPhone);

        updateQRCode(ivQRCode, cardNumber, savedPhone);

        tilPhoneNumber.setEndIconOnClickListener(v -> {
            String newPhone = etPhoneNumber.getText().toString().trim();
            sessionManager.savePhoneNumber(newPhone);
            updateQRCode(ivQRCode, cardNumber, newPhone);
            Toast.makeText(context, R.string.toast_phone_saved, Toast.LENGTH_SHORT).show();
        });

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.title_qr_dialog)
                .setView(dialogView)
                .setPositiveButton(R.string.btn_close, null)
                .show();
    }

    private void updateQRCode(ImageView ivQRCode, String cardNumber, String phoneNumber) {
        String qrContent = String.format("TRANSFERMOVIL_ETECSA,TRANSFERENCIA,%s,%s,", cardNumber, phoneNumber);
        try {
            android.graphics.Bitmap bitmap = QRUtils.generateQRCode(qrContent, 500, 500);
            ivQRCode.setImageBitmap(bitmap);
        } catch (com.google.zxing.WriterException e) {
            e.printStackTrace();
            Toast.makeText(ivQRCode.getContext(), "Error al generar QR", Toast.LENGTH_SHORT).show();
        }
    }
}
