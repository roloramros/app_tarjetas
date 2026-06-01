package com.codram.limitx;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.codram.limitx.data.SessionManager;
import com.codram.limitx.data.api.ApiClient;
import com.codram.limitx.data.api.LoginRequest;
import com.codram.limitx.data.api.TokenResponse;
import com.codram.limitx.data.api.UsuarioResponse;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {
    private SessionManager sessionManager;
    private TextInputEditText etUser, etPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);

        if (sessionManager.getToken() != null) {
            if (!sessionManager.isSubscriptionValid()) {
                goToSubscriptionExpired();
                return;
            }
            goToMain();
            return;
        }

        setContentView(R.layout.activity_login);

        // Mostrar aviso si fue redirigido por token expirado
        if (getIntent().getBooleanExtra("SESSION_EXPIRED", false)) {
            Toast.makeText(this, "Tu sesión ha expirado. Inicia sesión de nuevo.", Toast.LENGTH_LONG).show();
        }

        etUser = findViewById(R.id.etUser);
        etPassword = findViewById(R.id.etPassword);
        MaterialButton btnEnter = findViewById(R.id.btnEnter);
        TextView tvGoToRegister = findViewById(R.id.tvGoToRegister);

        btnEnter.setOnClickListener(v -> performLogin());

        tvGoToRegister.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });
    }

    private void performLogin() {
        String user = etUser.getText().toString().trim();
        String pass = etPassword.getText().toString().trim();

        if (user.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Completa todos los campos", Toast.LENGTH_SHORT).show();
            return;
        }

        ApiClient.getService().login(new LoginRequest(user, pass)).enqueue(new Callback<TokenResponse>() {
            @Override
            public void onResponse(Call<TokenResponse> call, Response<TokenResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    String token = response.body().getAccessToken();
                    sessionManager.saveToken(token);
                    extraerYGuardarClaimsJwt(token);

                    // Obtener datos del usuario para guardar el ID
                    ApiClient.getService().getMe("Bearer " + token).enqueue(new Callback<UsuarioResponse>() {
                        @Override
                        public void onResponse(Call<UsuarioResponse> call2, Response<UsuarioResponse> response2) {
                            if (response2.isSuccessful() && response2.body() != null) {
                                sessionManager.saveUserId(response2.body().getId().toString());
                                sessionManager.saveUsername(response2.body().getNombre());
                            } else {
                                sessionManager.saveUsername(user);
                            }
                            if (!sessionManager.isSubscriptionValid()) {
                                goToSubscriptionExpired();
                            } else {
                                goToMain();
                            }
                        }

                        @Override
                        public void onFailure(Call<UsuarioResponse> call2, Throwable t) {
                            sessionManager.saveUsername(user); 
                            if (!sessionManager.isSubscriptionValid()) {
                                goToSubscriptionExpired();
                            } else {
                                goToMain();
                            }
                        }
                    });
                } else {
                    Toast.makeText(LoginActivity.this, "Credenciales inválidas", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<TokenResponse> call, Throwable t) {
                Toast.makeText(LoginActivity.this, "Error de red", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void goToSubscriptionExpired() {
        Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void extraerYGuardarClaimsJwt(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) return;

            // Decodificar payload Base64url
            byte[] decodedBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING
            );
            String payloadJson = new String(decodedBytes, "UTF-8");

            android.util.Log.d("JWT_CLAIMS", "Payload: " + payloadJson);

            org.json.JSONObject payload = new org.json.JSONObject(payloadJson);

            // Guardar suscripcion_activa
            if (payload.has("suscripcion_activa") && !payload.isNull("suscripcion_activa")) {
                sessionManager.setSubscriptionActive(payload.getBoolean("suscripcion_activa"));
            }

            // Guardar suscripcion_hasta — intentar múltiples formatos
            if (payload.has("suscripcion_hasta") && !payload.isNull("suscripcion_hasta")) {
                String fechaStr = payload.getString("suscripcion_hasta");
                android.util.Log.d("JWT_CLAIMS", "suscripcion_hasta raw: " + fechaStr);

                long timestampMs = parsearFechaIso(fechaStr);
                if (timestampMs > 0) {
                    sessionManager.saveSubscriptionUntil(timestampMs);
                    android.util.Log.d("JWT_CLAIMS", "suscripcion_hasta guardada: " + timestampMs);
                } else {
                    android.util.Log.e("JWT_CLAIMS", "No se pudo parsear la fecha: " + fechaStr);
                }
            }

        } catch (Exception e) {
            android.util.Log.e("JWT_CLAIMS", "Error extrayendo claims: " + e.getMessage());
        }
    }

    /**
     * Intenta parsear una fecha ISO 8601 con múltiples formatos.
     * Devuelve el timestamp en milisegundos, o 0 si ningún formato funciona.
     */
    private long parsearFechaIso(String fechaStr) {
        if (fechaStr == null || fechaStr.isEmpty()) return 0;

        // Lista de formatos a intentar en orden
        String[] formatos = {
            "yyyy-MM-dd'T'HH:mm:ss",           // "2024-01-15T10:30:00"
            "yyyy-MM-dd'T'HH:mm:ssZ",           // "2024-01-15T10:30:00+0000"
            "yyyy-MM-dd'T'HH:mm:ssXXX",         // "2024-01-15T10:30:00+00:00"
            "yyyy-MM-dd'T'HH:mm:ss.SSS",        // "2024-01-15T10:30:00.000"
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",       // "2024-01-15T10:30:00.000+0000"
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",     // "2024-01-15T10:30:00.000+00:00"
            "yyyy-MM-dd"                         // "2024-01-15" fallback mínimo
        };

        // Normalizar "Z" al final → "+0000" para compatibilidad con SimpleDateFormat
        String fechaNormalizada = fechaStr.endsWith("Z")
            ? fechaStr.replace("Z", "+0000")
            : fechaStr;

        for (String formato : formatos) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    formato, java.util.Locale.getDefault());
                sdf.setLenient(false);
                java.util.Date fecha = sdf.parse(fechaNormalizada);
                if (fecha != null) {
                    return fecha.getTime();
                }
            } catch (Exception ignored) {
                // Intentar el siguiente formato
            }
        }
        return 0;
    }
}
