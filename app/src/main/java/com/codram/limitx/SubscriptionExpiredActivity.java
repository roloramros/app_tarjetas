package com.codram.limitx;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import com.codram.limitx.data.SessionManager;

public class SubscriptionExpiredActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription_expired);

        SessionManager sessionManager = new SessionManager(this);

        TextView tvFecha = findViewById(R.id.tvFechaExpiracion);
        long until = sessionManager.getSubscriptionUntil();
        if (until > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            tvFecha.setText("Tu suscripción venció el " + sdf.format(new Date(until)));
        }

        // Botón para cerrar sesión y volver al login
        findViewById(R.id.btnCerrarSesion).setOnClickListener(v -> {
            sessionManager.clearSession();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    // No permitir volver atrás
    @Override
    public void onBackPressed() {
        // No hacer nada — el usuario debe cerrar sesión explícitamente
    }
}
