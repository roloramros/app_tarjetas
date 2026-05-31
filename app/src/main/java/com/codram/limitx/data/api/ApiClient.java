package com.codram.limitx.data.api;

import android.content.Context;
import android.content.Intent;
import com.codram.limitx.LoginActivity;
import com.codram.limitx.data.SessionManager;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {
    // Emulator loopback IP to access host localhost
    private static final String BASE_URL = "http://69.169.102.33:8003/";
    private static ApiService service;
    private static Context appContext;

    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    public static ApiService getService() {
        if (service == null) {
            OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Response response = chain.proceed(chain.request());
                    if (response.code() == 401 && appContext != null) {
                        // Token expirado o inválido — limpiar sesión y redirigir al login
                        new SessionManager(appContext).clearSession();
                        Intent intent = new Intent(appContext, LoginActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        intent.putExtra("SESSION_EXPIRED", true);
                        appContext.startActivity(intent);
                    }
                    return response;
                })
                .build();

            Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

            service = retrofit.create(ApiService.class);
        }
        return service;
    }
}
