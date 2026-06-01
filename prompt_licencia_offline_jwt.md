# Prompt — Licencia offline via JWT claim (`suscripcion_hasta`)

## Contexto del proyecto

App Android **LimiTx**, Java puro, package `com.codram.limitx`.
Backend **FastAPI** (Python), JWT con `python-jose`.
La app opera 100% offline. La verificación de licencia debe funcionar sin llamadas a la API.

### Estado actual
- El login devuelve un `TokenResponse` con solo `access_token` y `token_type`
- `MainActivity` llama a `getMe` para verificar la suscripción — eso requiere red
- `SessionManager` tiene `setSubscriptionActive(bool)` / `isSubscriptionActive()` pero no guarda la fecha de expiración
- El JWT actual solo tiene los claims `sub` (userId), `nombre` y `exp`

### Objetivo
1. El servidor incluye `suscripcion_hasta` como claim en el JWT al hacer login
2. La app extrae ese claim del token y lo guarda en `SessionManager`
3. Al abrir la app, compara `suscripcion_hasta` con la fecha actual del dispositivo
4. Si la suscripción expiró → mostrar pantalla de aviso, bloquear acceso
5. Sin llamadas extra a la API para nada de esto

---

## Cambios a realizar

### 1. API — `api/utils.py`

Cambiar `ACCESS_TOKEN_EXPIRE_MINUTES` a 7 días (si aún está en 1440):
```python
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "10080"))
```

No hay cambios en `create_access_token` ni `decode_token` — ya reciben un `dict` genérico, cualquier claim extra que se pase en `data` se incluye automáticamente en el token.

---

### 2. API — `api/main.py`, endpoint `POST /login`

En el endpoint de login, incluir `suscripcion_hasta` en el payload del JWT.

Localizar este bloque (línea ~79):
```python
token = create_access_token(data={"sub": str(user.id), "nombre": user.nombre})
return TokenResponse(access_token=token)
```

Reemplazar con:
```python
# Serializar suscripcion_hasta como string ISO 8601 para incluirlo en el JWT
suscripcion_hasta_str = None
if user.suscripcion_hasta:
    suscripcion_hasta_str = user.suscripcion_hasta.strftime("%Y-%m-%dT%H:%M:%S")

token = create_access_token(data={
    "sub": str(user.id),
    "nombre": user.nombre,
    "suscripcion_activa": user.suscripcion_activa,
    "suscripcion_hasta": suscripcion_hasta_str
})
return TokenResponse(access_token=token)
```

> **Importante:** `suscripcion_hasta` se serializa como string ISO 8601, no como objeto `datetime`, porque JWT solo soporta tipos primitivos en los claims.

---

### 3. Android — `SessionManager.java`

Agregar constante y métodos para guardar y leer `suscripcion_hasta` como `long` (timestamp Unix en milisegundos):

```java
private static final String KEY_SUBSCRIPTION_UNTIL = "subscription_until"; // NUEVO

// NUEVO
public void saveSubscriptionUntil(long timestampMs) {
    prefs.edit().putLong(KEY_SUBSCRIPTION_UNTIL, timestampMs).apply();
}

// NUEVO
public long getSubscriptionUntil() {
    return prefs.getLong(KEY_SUBSCRIPTION_UNTIL, 0L);
}

// NUEVO — verifica localmente si la suscripción sigue vigente
public boolean isSubscriptionValid() {
    long until = getSubscriptionUntil();
    if (until == 0L) {
        // No hay fecha guardada — asumir activa (usuario antiguo o primera vez)
        return isSubscriptionActive();
    }
    return System.currentTimeMillis() < until;
}
```

Mantener `setSubscriptionActive` e `isSubscriptionActive` existentes — se siguen usando como fallback.

---

### 4. Android — `LoginActivity.java`

Después de un login exitoso, extraer `suscripcion_hasta` del JWT y guardarlo en `SessionManager`.

El JWT es un string con formato `header.payload.signature`. El payload es Base64url. Para decodificarlo en Java sin librería externa:

```java
private void extraerYGuardarClaimsJwt(String token) {
    try {
        // El JWT tiene 3 partes separadas por "."
        String[] parts = token.split("\\.");
        if (parts.length < 2) return;

        // Decodificar el payload (segunda parte) de Base64url
        String payloadJson = new String(
            android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING
            )
        );

        // Parsear el JSON manualmente con JSONObject (ya disponible en Android, sin deps extra)
        org.json.JSONObject payload = new org.json.JSONObject(payloadJson);

        // Guardar suscripcion_activa
        if (payload.has("suscripcion_activa")) {
            sessionManager.setSubscriptionActive(payload.getBoolean("suscripcion_activa"));
        }

        // Guardar suscripcion_hasta como timestamp en ms
        if (payload.has("suscripcion_hasta") && !payload.isNull("suscripcion_hasta")) {
            String fechaStr = payload.getString("suscripcion_hasta");
            // Parsear ISO 8601: "2025-08-01T12:00:00"
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                "yyyy-MM-dd'T'HH:mm:ss",
                java.util.Locale.getDefault()
            );
            java.util.Date fecha = sdf.parse(fechaStr);
            if (fecha != null) {
                sessionManager.saveSubscriptionUntil(fecha.getTime());
            }
        }

    } catch (Exception e) {
        // Si falla el parseo, no bloquear el login — el fallback en isSubscriptionValid() lo maneja
        e.printStackTrace();
    }
}
```

Llamar a este método justo después de guardar el token, dentro del `onResponse` del login exitoso, antes de llamar `goToMain()`:

```java
// Justo después de: sessionManager.saveToken(token);
extraerYGuardarClaimsJwt(token);
// Luego continúa el flujo normal hacia getMe y goToMain()
```

---

### 5. Android — Crear `SubscriptionExpiredActivity.java`

**Ruta:** `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

Pantalla simple que informa al usuario que su suscripción venció:

```java
package com.codram.limitx;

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
        });
    }

    // No permitir volver atrás
    @Override
    public void onBackPressed() {
        // No hacer nada — el usuario debe cerrar sesión explícitamente
    }
}
```

---

### 6. Android — Crear `activity_subscription_expired.xml`

**Ruta:** `app/src/main/res/layout/activity_subscription_expired.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<androidx.constraintlayout.widget.ConstraintLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:padding="32dp">

    <ImageView
        android:id="@+id/ivIcono"
        android:layout_width="80dp"
        android:layout_height="80dp"
        android:src="@drawable/logo_app"
        app:layout_constraintEnd_toEndOf="parent"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintTop_toTopOf="parent"
        android:layout_marginTop="64dp"/>

    <TextView
        android:id="@+id/tvTitulo"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="32dp"
        android:text="Suscripción vencida"
        android:textSize="24sp"
        android:textStyle="bold"
        android:gravity="center"
        app:layout_constraintTop_toBottomOf="@id/ivIcono"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <TextView
        android:id="@+id/tvMensaje"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="16dp"
        android:text="Tu licencia de LimiTx ha expirado. Contacta al administrador para renovarla."
        android:textSize="15sp"
        android:gravity="center"
        android:textColor="#666666"
        app:layout_constraintTop_toBottomOf="@id/tvTitulo"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <TextView
        android:id="@+id/tvFechaExpiracion"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="12dp"
        android:textSize="13sp"
        android:gravity="center"
        android:textColor="#999999"
        app:layout_constraintTop_toBottomOf="@id/tvMensaje"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <com.google.android.material.button.MaterialButton
        android:id="@+id/btnCerrarSesion"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="48dp"
        android:text="Cerrar sesión"
        app:layout_constraintTop_toBottomOf="@id/tvFechaExpiracion"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

</androidx.constraintlayout.widget.ConstraintLayout>
```

---

### 7. Android — Registrar `SubscriptionExpiredActivity` en `AndroidManifest.xml`

```xml
<activity
    android:name=".SubscriptionExpiredActivity"
    android:exported="false" />
```

---

### 8. Android — `LoginActivity.java` — verificar suscripción al arrancar

En `onCreate`, cuando hay token guardado y se va directo a `MainActivity`, verificar primero si la suscripción es válida:

```java
// ANTES:
if (sessionManager.getToken() != null) {
    goToMain();
    return;
}

// DESPUÉS:
if (sessionManager.getToken() != null) {
    if (!sessionManager.isSubscriptionValid()) {
        goToSubscriptionExpired();
        return;
    }
    goToMain();
    return;
}
```

Agregar el método:
```java
private void goToSubscriptionExpired() {
    Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    startActivity(intent);
    finish();
}
```

---

### 9. Android — `MainActivity.java` — reemplazar `checkSubscription()` con verificación local

El método `checkSubscription()` actualmente llama a `getMe` por red. Reemplazarlo completamente por una verificación local:

```java
private void checkSubscription() {
    boolean valid = new SessionManager(this).isSubscriptionValid();
    if (!valid) {
        // Redirigir a pantalla de suscripción vencida
        Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
        return;
    }
    // Suscripción vigente — aplicar al pagerAdapter
    if (pagerAdapter != null) {
        pagerAdapter.setSubscriptionActive(true);
    }
}
```

Eliminar los imports de `Callback`, `UsuarioResponse` y `Call` si quedan sin usar tras este cambio (verificar que no los use otro método).

---

## Archivos a crear

- `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`
- `app/src/main/res/layout/activity_subscription_expired.xml`

## Archivos a modificar

- `api/utils.py` — expiración JWT a 10080 minutos
- `api/main.py` — incluir `suscripcion_activa` y `suscripcion_hasta` en el JWT
- `app/src/main/java/com/codram/limitx/data/SessionManager.java` — agregar `saveSubscriptionUntil`, `getSubscriptionUntil`, `isSubscriptionValid`
- `app/src/main/java/com/codram/limitx/LoginActivity.java` — extraer claims del JWT + verificar suscripción al arrancar
- `app/src/main/java/com/codram/limitx/MainActivity.java` — reemplazar `checkSubscription()` por verificación local
- `app/src/main/AndroidManifest.xml` — registrar `SubscriptionExpiredActivity`

## Archivos que NO tocar

- Todo el stack de Room, Repository, SyncQueue
- `ApiClient.java`, `ApiService.java`
- Adapters, Fragments, otras Activities

---

## Resultado esperado

1. El proyecto compila sin errores
2. Al hacer login, el JWT incluye `suscripcion_hasta` y la app lo guarda localmente
3. Al abrir la app con token válido pero suscripción vencida → pantalla de aviso, sin acceso a la app
4. Al abrir la app con suscripción vigente → entra directo a `MainActivity` sin llamadas de red
5. `MainActivity` verifica la suscripción localmente al cargar, sin llamar a `getMe`
6. El usuario solo puede salir de la pantalla de vencimiento cerrando sesión
