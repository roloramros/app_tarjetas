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
import com.codram.limitx.data.sync.SyncScheduler;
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
                            goToMain();
                        }

                        @Override
                        public void onFailure(Call<UsuarioResponse> call2, Throwable t) {
                            sessionManager.saveUsername(user); 
                            goToMain();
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
        SyncScheduler.scheduleSync(this);
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }
}
