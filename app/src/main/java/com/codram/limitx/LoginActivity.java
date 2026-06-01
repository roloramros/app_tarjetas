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
        android.util.Log.d("JWT_CLAIMS", "LoginActivity onCreate iniciado");

        sessionManager = new SessionManager(this);

        if (sessionManager.getToken() != null) {
            android.util.Log.d("JWT_CLAIMS", "Token encontrado, procesando claims...");
            extraerYGuardarClaimsJwt(sessionManager.getToken());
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
                Object fechaObj = payload.get("suscripcion_hasta");
                long timestampMs = 0;

                if (fechaObj instanceof Number) {
                    timestampMs = ((Number) fechaObj).longValue();
                } else {
                    String fechaStr = String.valueOf(fechaObj);
                    android.util.Log.d("JWT_CLAIMS", "suscripcion_hasta raw: " + fechaStr);
                    timestampMs = parsearFechaIso(fechaStr);
                }

                if (timestampMs > 0) {
                    sessionManager.saveSubscriptionUntil(timestampMs);
                    android.util.Log.d("JWT_CLAIMS", "suscripcion_hasta guardada: " + timestampMs);
                } else {
                    android.util.Log.e("JWT_CLAIMS", "No se pudo parsear la fecha: " + fechaObj);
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
        if (fechaStr == null || fechaStr.trim().isEmpty()) return 0;

        String limpia = fechaStr.trim().replace("\"", "");

        // 1. Intentar java.time (API 26+) - Más robusto para ISO 8601
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            try {
                String normalizada = limpia.replace(" ", "T");
                if (normalizada.length() == 10) normalizada += "T00:00:00";
                
                if (normalizada.contains("+") || normalizada.endsWith("Z") || (normalizada.length() > 10 && normalizada.substring(10).contains("-"))) {
                    // Tiene offset o Z (la detección de '-' es para casos como 2024-01-01T10:00:00-05:00)
                    return java.time.OffsetDateTime.parse(normalizada).toInstant().toEpochMilli();
                } else {
                    // Local (como envía el backend de LimiTx)
                    return java.time.LocalDateTime.parse(normalizada)
                            .atZone(java.time.ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli();
                }
            } catch (Exception e) {
                android.util.Log.d("JWT_CLAIMS", "java.time falló: " + e.getMessage());
            }
        }

        // 2. Fallback a SimpleDateFormat (formatos variados)
        String normalizada = limpia.replace(" ", "T");
        if (normalizada.endsWith("Z")) normalizada = normalizada.replace("Z", "+0000");

        String[] formatos = {
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS",    // Microsegundos (como el de la BD del usuario)
            "yyyy-MM-dd'T'HH:mm:ss.SSS",       // Milisegundos
            "yyyy-MM-dd'T'HH:mm:ss",           // Estándar
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd HH:mm:ss.SSSSSS",      // Con espacio y microsegundos
            "yyyy-MM-dd HH:mm:ss",             // Con espacio
            "yyyy-MM-dd"
        };

        for (String formato : formatos) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(formato, java.util.Locale.US);
                sdf.setLenient(false);
                java.util.Date fecha = sdf.parse(limpia); // Intentar con la original primero
                if (fecha == null) fecha = sdf.parse(normalizada); // Luego con la normalizada
                
                if (fecha != null) {
                    android.util.Log.d("JWT_CLAIMS", "Parseado exitoso con formato: " + formato);
                    return fecha.getTime();
                }
            } catch (Exception ignored) {}
        }

        return 0;
    }
}
