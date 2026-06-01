# Prompt — Sesión persistente automática + JWT 7 días

## Contexto del proyecto

App Android **LimiTx**, Java puro, package `com.codram.limitx`.
API backend en **FastAPI** (Python), configuración JWT en `api/utils.py`.

### Comportamiento actual (a eliminar)
- El login tiene un `CheckBox` "Mantener logueado" (`cbRemember`)
- Solo se mantiene la sesión si el usuario marcó ese checkbox
- `SessionManager` tiene `setKeepLoggedIn(bool)` / `isKeepLoggedIn()` que controlan esto
- El token JWT expira en 1440 minutos (24 horas) por defecto

### Comportamiento deseado
- **Siempre** entrar directo a la app si hay token válido — sin checkbox, sin opción
- La sesión solo se cierra si:
  1. El usuario pulsa "Cerrar sesión" manualmente
  2. El token JWT ha expirado (el servidor devuelve 401)
- El token JWT dura **7 días** (10080 minutos)
- Cuando el token expira y la app recibe un 401, redirige automáticamente al login con un mensaje claro

---

## Cambios a realizar

### 1. API — `api/utils.py`

Cambiar el valor por defecto de `ACCESS_TOKEN_EXPIRE_MINUTES` de `1440` a `10080`:

```python
# ANTES:
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "1440"))

# DESPUÉS:
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "10080"))
```

> Nota: si hay un archivo `.env` en el servidor con `JWT_EXPIRE_MINUTES` definido, actualizarlo también a `10080`. El cambio en `utils.py` es el fallback si no existe la variable de entorno.

---

### 2. Android — `activity_login.xml`

Eliminar completamente el bloque del `CheckBox`:

```xml
<!-- ELIMINAR este bloque completo: -->
<CheckBox
    android:id="@+id/cbRemember"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:layout_marginTop="8dp"
    android:text="Mantener logueado"
    app:layout_constraintStart_toStartOf="parent"
    app:layout_constraintTop_toBottomOf="@id/tilPassword" />
```

Actualizar la constraint del botón `btnEnter` para que quede anclado directamente a `tilPassword`:

```xml
<!-- ANTES: -->
app:layout_constraintTop_toBottomOf="@id/cbRemember"

<!-- DESPUÉS: -->
app:layout_constraintTop_toBottomOf="@id/tilPassword"
```

---

### 3. Android — `LoginActivity.java`

**a) Eliminar** el campo `private CheckBox cbRemember;`

**b) Cambiar la lógica de arranque en `onCreate`:**

```java
// ANTES:
if (sessionManager.isKeepLoggedIn() && sessionManager.getToken() != null) {
    goToMain();
    return;
}

// DESPUÉS:
if (sessionManager.getToken() != null) {
    goToMain();
    return;
}
```

**c) Eliminar** la línea `cbRemember = findViewById(R.id.cbRemember);`

**d) En `performLogin()`, dentro del `onResponse` del login exitoso, eliminar:**
```java
sessionManager.setKeepLoggedIn(cbRemember.isChecked()); // ELIMINAR
```

Y reemplazar con — guardar siempre la sesión sin condición, simplemente continuar con el flujo existente (el token ya se guarda con `sessionManager.saveToken(token)`).

**e) Eliminar** el import de `android.widget.CheckBox` si queda sin usar.

---

### 4. Android — `SessionManager.java`

**Eliminar** los métodos `setKeepLoggedIn` y `isKeepLoggedIn` y su constante:

```java
// ELIMINAR:
private static final String KEY_KEEP_LOGGED_IN = "keep_logged_in";

// ELIMINAR:
public void setKeepLoggedIn(boolean keep) {
    prefs.edit().putBoolean(KEY_KEEP_LOGGED_IN, keep).apply();
}

// ELIMINAR:
public boolean isKeepLoggedIn() {
    return prefs.getBoolean(KEY_KEEP_LOGGED_IN, false);
}
```

---

### 5. Android — Interceptor 401 en `ApiClient.java`

Este es el cambio más importante. Agregar un interceptor OkHttp que capture cualquier respuesta `401` de la API y redirija automáticamente al login, sin importar desde qué Activity se hizo la llamada.

Modificar `ApiClient.java` para agregar el interceptor:

```java
public class ApiClient {
    private static final String BASE_URL = "..."; // mantener la URL actual
    private static ApiService service;
    private static Context appContext; // NUEVO

    // NUEVO: inicializar con contexto de aplicación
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
```

Agregar los imports necesarios:
```java
import android.content.Context;
import android.content.Intent;
import okhttp3.OkHttpClient;
import okhttp3.Response;
```

> **Importante:** el interceptor recibe `okhttp3.Response`, no `retrofit2.Response`. Son clases distintas — asegurarse de importar la correcta (`okhttp3.Response`).

---

### 6. Android — Inicializar `ApiClient` en `Application`

Para que `ApiClient.init(context)` se llame una sola vez al arrancar la app, crear una clase `Application` personalizada si no existe, o agregarle el init si ya existe:

**Crear `app/src/main/java/com/codram/limitx/LimiTxApp.java`:**

```java
package com.codram.limitx;

import android.app.Application;
import com.codram.limitx.data.api.ApiClient;

public class LimiTxApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ApiClient.init(this);
    }
}
```

**Registrar en `AndroidManifest.xml`**, agregar `android:name` en el tag `<application>`:

```xml
<!-- ANTES: -->
<application
    android:icon="@mipmap/ic_launcher"
    ...>

<!-- DESPUÉS: -->
<application
    android:name=".LimiTxApp"
    android:icon="@mipmap/ic_launcher"
    ...>
```

---

### 7. Android — Mostrar mensaje en `LoginActivity` cuando la sesión expiró

En `LoginActivity.onCreate`, después de `setContentView`, agregar:

```java
// Mostrar aviso si fue redirigido por token expirado
if (getIntent().getBooleanExtra("SESSION_EXPIRED", false)) {
    Toast.makeText(this, "Tu sesión ha expirado. Inicia sesión de nuevo.", Toast.LENGTH_LONG).show();
}
```

---

## Archivos a modificar

| Archivo | Cambio |
|---|---|
| `api/utils.py` | Cambiar expiración por defecto a `10080` |
| `app/src/main/res/layout/activity_login.xml` | Eliminar `CheckBox`, reanchar `btnEnter` |
| `app/src/main/java/com/codram/limitx/LoginActivity.java` | Quitar toda referencia a `cbRemember` y `keepLoggedIn` |
| `app/src/main/java/com/codram/limitx/data/SessionManager.java` | Eliminar métodos y constante `keepLoggedIn` |
| `app/src/main/java/com/codram/limitx/data/api/ApiClient.java` | Agregar interceptor 401 + método `init(Context)` |
| `app/src/main/java/com/codram/limitx/AndroidManifest.xml` | Registrar `LimiTxApp` |

## Archivos a crear

| Archivo | Descripción |
|---|---|
| `app/src/main/java/com/codram/limitx/LimiTxApp.java` | Clase Application para inicializar ApiClient |

## Archivos que NO tocar

- `MainActivity.java` — el logout ya llama `sessionManager.clearSession()` correctamente, no necesita cambios
- Todo el stack de Room, Repository, SyncWorker
- Cualquier otro archivo no mencionado

---

## Resultado esperado

1. El login ya no muestra el checkbox "Mantener logueado"
2. Al iniciar la app con token guardado, entra directo a `MainActivity` sin pasar por login
3. Si el token expiró (después de 7 días), cualquier llamada a la API devuelve 401, la app limpia la sesión automáticamente y redirige al login con el mensaje "Tu sesión ha expirado"
4. El usuario solo ve el login si: es la primera vez, cerró sesión manualmente, o el token expiró
5. El proyecto compila sin errores y sin referencias a `cbRemember`, `isKeepLoggedIn` ni `setKeepLoggedIn`
