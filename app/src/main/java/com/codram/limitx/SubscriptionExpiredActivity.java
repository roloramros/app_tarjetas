package com.codram.limitx;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.codram.limitx.data.LimiTxRepository;
import com.codram.limitx.data.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.navigation.NavigationView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class SubscriptionExpiredActivity extends AppCompatActivity {

    private static final String NUMERO_TARJETA  = "9238 1299 7539 7342";
    private static final String WHATSAPP_NUMBER = "5350140609";
    private static final int    DIAS_SUSCRIPCION = 30;

    private SessionManager sessionManager;
    private LimiTxRepository repository;
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private Uri capturaUri = null;
    private android.app.Dialog dialogRenovacion = null;

    private final androidx.activity.result.ActivityResultLauncher<Intent> pickImageLauncher =
        registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK
                        && result.getData() != null
                        && result.getData().getData() != null) {
                    capturaUri = result.getData().getData();
                    actualizarPreviewCaptura();
                }
            }
        );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription_expired);
        
        sessionManager = new SessionManager(this);
        repository = new LimiTxRepository(this);
        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        
        handleWindowInsets();
        renderPantalla();
    }

    private void handleWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.navigationView), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void renderPantalla() {
        boolean vigente = sessionManager.isSubscriptionValid();
        long hasta = sessionManager.getSubscriptionUntil();

        // Referencias a vistas
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawerLayout, toolbar,
                R.string.navigation_drawer_open,
                R.string.navigation_drawer_close);
        drawerLayout.addDrawerListener(toggle);

        if (vigente) {
            toggle.syncState();
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);
        } else {
            toolbar.setNavigationIcon(null);
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        }

        setupNavigationMenu();

        TextView tvTitulo         = findViewById(R.id.tvTitulo);
        TextView tvBadge          = findViewById(R.id.tvEstadoBadge);
        View     frameCirculo     = findViewById(R.id.frameCirculo);
        ProgressBar progressCircle = findViewById(R.id.progressCircle);
        TextView tvDiasNumero     = findViewById(R.id.tvDiasNumero);
        TextView tvDiasLabel      = findViewById(R.id.tvDiasLabel);
        TextView tvDiasSubtitulo  = findViewById(R.id.tvDiasSubtitulo);
        TextView tvFechaVence     = findViewById(R.id.tvFechaVence);
        TextView tvMensaje        = findViewById(R.id.tvMensajeEstado);
        MaterialButton btnSolicitar = findViewById(R.id.btnSolicitarRenovacion);
        MaterialButton btnCerrarSesion = findViewById(R.id.btnCerrarSesion);

        if (vigente) {
            // — Modo vigente —
            tvTitulo.setText("Mi Licencia");
            setBadge(tvBadge, "Licencia Activa", "#2E7D32", "#E8F5E9");
            frameCirculo.setVisibility(View.VISIBLE);
            tvMensaje.setVisibility(View.GONE);
            btnCerrarSesion.setVisibility(View.GONE);

            // Calcular días restantes
            long ahora = System.currentTimeMillis();
            long diffMs = hasta - ahora;
            int diasRestantes = diffMs > 0 ? (int) TimeUnit.MILLISECONDS.toDays(diffMs) : 0;

            mostrarCirculo(progressCircle, tvDiasNumero, tvDiasLabel, tvDiasSubtitulo, diasRestantes);

            // Fecha de vencimiento
            if (hasta > 0) {
                String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
                    .format(new Date(hasta));
                tvFechaVence.setText("Vence el " + fechaStr);
                tvFechaVence.setVisibility(View.VISIBLE);
            } else {
                tvFechaVence.setVisibility(View.GONE);
            }

        } else {
            // — Modo vencida —
            tvTitulo.setText("Licencia Vencida");
            setBadge(tvBadge, "Vencida", "#B71C1C", "#FFEBEE");
            frameCirculo.setVisibility(View.GONE);
            tvMensaje.setVisibility(View.VISIBLE);
            btnCerrarSesion.setVisibility(View.VISIBLE);

            if (hasta > 0) {
                String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
                    .format(new Date(hasta));
                tvMensaje.setText("Tu licencia venció el " + fechaStr
                    + ".\n\nPara continuar usando la aplicación debe solicitar la renovación usando el botón de abajo y seguir los pasos que ahí aparecen.");
                tvFechaVence.setVisibility(View.GONE);
            } else {
                tvMensaje.setText("Tu licencia ha vencido.\n\nContacta al administrador para renovarla.");
                tvFechaVence.setVisibility(View.GONE);
            }

            btnCerrarSesion.setOnClickListener(v -> {
                sessionManager.clearSession();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            });
        }

        // Botón solicitar renovación — visible en ambos modos
        btnSolicitar.setOnClickListener(v -> mostrarDialogRenovacion());
    }

    private void mostrarCirculo(ProgressBar progressCircle, TextView tvNumero,
                                 TextView tvLabel, TextView tvSubtitulo, int diasRestantes) {
        int progreso = Math.min(100, (diasRestantes * 100) / DIAS_SUSCRIPCION);
        progressCircle.setProgress(progreso);

        String colorHex;
        if (diasRestantes <= 5)       colorHex = "#F44336"; // Rojo
        else if (diasRestantes <= 10) colorHex = "#FF9800"; // Naranja
        else if (diasRestantes <= 15) colorHex = "#2196F3"; // Azul
        else                          colorHex = "#4CAF50"; // Verde

        progressCircle.getProgressDrawable().mutate()
            .setColorFilter(Color.parseColor(colorHex), android.graphics.PorterDuff.Mode.SRC_IN);

        if (diasRestantes == 0) {
            tvNumero.setText("Hoy");
            tvLabel.setVisibility(View.GONE);
            tvSubtitulo.setText("vence");
        } else {
            tvNumero.setText(String.valueOf(diasRestantes));
            tvLabel.setText(diasRestantes == 1 ? "día" : "días");
            tvSubtitulo.setText("restantes");
        }
        tvNumero.setTextColor(Color.parseColor(colorHex));
    }

    private void setBadge(TextView tvBadge, String texto, String textColor, String bgColor) {
        tvBadge.setText(texto);
        tvBadge.setTextColor(Color.parseColor(textColor));
        tvBadge.getBackground().mutate()
            .setColorFilter(Color.parseColor(bgColor), android.graphics.PorterDuff.Mode.SRC_IN);
    }

    private void mostrarDialogRenovacion() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_renovacion_licencia, null);

        TextView tvNumeroTarjeta   = dialogView.findViewById(R.id.tvNumeroTarjeta);
        MaterialButton btnCopiar   = dialogView.findViewById(R.id.btnCopiarTarjeta);
        MaterialButton btnCargar   = dialogView.findViewById(R.id.btnCargarCaptura);
        MaterialButton btnEnviar   = dialogView.findViewById(R.id.btnEnviarWhatsApp);
        MaterialButton btnQuitar   = dialogView.findViewById(R.id.btnQuitarImagen);
        MaterialCardView cardPreview = dialogView.findViewById(R.id.cardPreviewImagen);

        tvNumeroTarjeta.setText(NUMERO_TARJETA);

        btnCopiar.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Tarjeta", NUMERO_TARJETA.replace(" ", ""));
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Número copiado", Toast.LENGTH_SHORT).show();
        });

        btnCargar.setOnClickListener(v -> {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                if (androidx.core.content.ContextCompat.checkSelfPermission(this,
                        android.Manifest.permission.READ_MEDIA_IMAGES)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    androidx.core.app.ActivityCompat.requestPermissions(this,
                        new String[]{android.Manifest.permission.READ_MEDIA_IMAGES}, 200);
                    return;
                }
            }
            Intent pickIntent = new Intent(Intent.ACTION_PICK,
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            pickIntent.setType("image/*");
            pickImageLauncher.launch(pickIntent);
        });

        btnQuitar.setOnClickListener(v -> {
            capturaUri = null;
            cardPreview.setVisibility(View.GONE);
            btnEnviar.setEnabled(false);
            btnCargar.setText("📷  Cargar captura de transferencia");
        });

        btnEnviar.setOnClickListener(v -> {
            if (capturaUri == null) {
                Toast.makeText(this, "Primero carga la captura", Toast.LENGTH_SHORT).show();
                return;
            }
            enviarPorWhatsApp(capturaUri);
        });

        dialogRenovacion = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .create();

        dialogRenovacion.show();
    }

    private void actualizarPreviewCaptura() {
        if (dialogRenovacion == null || !dialogRenovacion.isShowing() || capturaUri == null) return;

        MaterialCardView cardPreview = dialogRenovacion.findViewById(R.id.cardPreviewImagen);
        ImageView ivPreview          = dialogRenovacion.findViewById(R.id.ivPreviewCaptura);
        MaterialButton btnEnviar     = dialogRenovacion.findViewById(R.id.btnEnviarWhatsApp);
        MaterialButton btnCargar     = dialogRenovacion.findViewById(R.id.btnCargarCaptura);

        if (cardPreview == null || ivPreview == null) return;

        cardPreview.setVisibility(View.VISIBLE);
        try {
            android.graphics.Bitmap bmp = android.provider.MediaStore.Images.Media
                .getBitmap(getContentResolver(), capturaUri);
            ivPreview.setImageBitmap(bmp);
        } catch (Exception e) {
            ivPreview.setImageURI(capturaUri);
        }
        if (btnEnviar != null) btnEnviar.setEnabled(true);
        if (btnCargar != null) btnCargar.setText("📷  Cambiar captura");
    }

    private void enviarPorWhatsApp(Uri imagenUri) {
        String nombre   = sessionManager.getUsername() != null ? sessionManager.getUsername() : "Usuario";
        String mensaje  = "📋 *Solicitud de Renovación de Licencia — LimiTx*\n\n"
            + "👤 Usuario: " + nombre + "\n\n"
            + "Adjunto captura de la transferencia para su revisión.\n"
            + "Por favor confirmar la renovación de la licencia. ¡Gracias!";

        Intent whatsappIntent = new Intent(Intent.ACTION_SEND);
        whatsappIntent.setType("image/*");
        whatsappIntent.setPackage("com.whatsapp");
        whatsappIntent.putExtra("jid", WHATSAPP_NUMBER + "@s.whatsapp.net");
        whatsappIntent.putExtra(Intent.EXTRA_TEXT, mensaje);
        whatsappIntent.putExtra(Intent.EXTRA_STREAM, imagenUri);
        whatsappIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivity(whatsappIntent);
        } catch (Exception e) {
            // Fallback: WhatsApp Web sin imagen
            try {
                String mensajeCodificado = Uri.encode(mensaje);
                Uri uri = Uri.parse("https://wa.me/" + WHATSAPP_NUMBER + "?text=" + mensajeCodificado);
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
                Toast.makeText(this, "La imagen deberá adjuntarse manualmente en WhatsApp Web.",
                    Toast.LENGTH_LONG).show();
            } catch (Exception ex) {
                Toast.makeText(this, "No se pudo abrir WhatsApp. Instálalo e intenta de nuevo.",
                    Toast.LENGTH_LONG).show();
            }
        }
    }

    private void setupNavigationMenu() {
        if (navigationView == null) return;

        // Logout footer
        View footerLogout = findViewById(R.id.nav_footer_logout);
        if (footerLogout != null) {
            footerLogout.setOnClickListener(v -> {
                sessionManager.clearSession();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                drawerLayout.closeDrawer(GravityCompat.START);
            });
        }

        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                finish(); // Volver a MainActivity
            } else if (id == R.id.nav_add_card) {
                AddTarjetaBottomSheet bottomSheet = new AddTarjetaBottomSheet();
                bottomSheet.show(getSupportFragmentManager(), "AddTarjetaBottomSheet");
            } else if (id == R.id.nav_sync) {
                iniciarSincronizacionManual();
            } else if (id == R.id.nav_admin_users) {
                Intent intent = new Intent(this, AdminUsuariosActivity.class);
                startActivity(intent);
            }
            drawerLayout.closeDrawer(GravityCompat.START);
            return true;
        });

        setupAdminMenu();
        SyncStatusMenu.instalar(this, drawerLayout, navigationView);
    }

    private void setupAdminMenu() {
        String username = sessionManager.getUsername();
        if (navigationView != null) {
            Menu menu = navigationView.getMenu();
            MenuItem adminItem = menu.findItem(R.id.nav_admin_users);
            if (adminItem != null) {
                boolean isAdmin = "Rolo".equalsIgnoreCase(username);
                adminItem.setVisible(isAdmin);
            }
        }
    }

    private void iniciarSincronizacionManual() {
        String token = sessionManager.getToken();
        if (token == null) return;

        android.app.ProgressDialog progress = new android.app.ProgressDialog(this);
        progress.setMessage(getString(R.string.sync_loading));
        progress.setCancelable(false);
        progress.show();

        repository.performFullSync(token, new LimiTxRepository.Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                progress.dismiss();
                Toast.makeText(SubscriptionExpiredActivity.this, R.string.sync_success, Toast.LENGTH_SHORT).show();
                SyncStatusMenu.actualizar(SubscriptionExpiredActivity.this, navigationView);
            }

            @Override
            public void onError(String mensaje) {
                progress.dismiss();
                new androidx.appcompat.app.AlertDialog.Builder(SubscriptionExpiredActivity.this)
                        .setTitle("Error de Sincronización")
                        .setMessage(mensaje)
                        .setPositiveButton("Aceptar", null)
                        .show();
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (!sessionManager.isSubscriptionValid()) return;
        super.onBackPressed();
    }
}
