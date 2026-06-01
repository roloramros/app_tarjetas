# Prompt — Fix: parseo robusto de `suscripcion_hasta` en el JWT

## Causa del bug

En `LoginActivity.extraerYGuardarClaimsJwt()`, el parseo de la fecha usa un solo formato:
```java
new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", ...)
```
Si el servidor devuelve la fecha con timezone (`"2024-01-15T10:30:00+00:00"`, `"...Z"`, o cualquier variante), el parseo lanza una excepción silenciosa. El `catch (Exception e)` la atrapa sin hacer nada, `saveSubscriptionUntil` nunca se llama, el valor guardado queda en `0L`, y `isSubscriptionValid()` hace fallback a `isSubscriptionActive()` (que devuelve `true` por defecto). Resultado: la app nunca redirige a la pantalla de renovación, y la fecha mostrada es el epoch unix (31/12/1969 en timezone Cuba).

## Archivos a modificar

### `LoginActivity.java` — reemplazar `extraerYGuardarClaimsJwt` completo

Reemplazar el método entero por esta versión robusta que intenta múltiples formatos:

```java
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
```

### `SubscriptionExpiredActivity.java` — usar el mismo método de parseo para mostrar la fecha

El problema de mostrar `31/12/1969` también puede aparecer en `SubscriptionExpiredActivity` si `getSubscriptionUntil()` devuelve `0`. Agregar una guarda:

Localizar en `renderPantalla()` el bloque donde se formatea `tvFechaVence` y el `tvMensaje` con la fecha. En **ambos bloques** (modo vigente y modo vencida), agregar la guarda:

```java
// ANTES (modo vigente):
String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
    .format(new Date(hasta));
tvFechaVence.setText("Vence el " + fechaStr);
tvFechaVence.setVisibility(View.VISIBLE);

// DESPUÉS (modo vigente):
if (hasta > 0) {
    String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
        .format(new Date(hasta));
    tvFechaVence.setText("Vence el " + fechaStr);
    tvFechaVence.setVisibility(View.VISIBLE);
} else {
    tvFechaVence.setVisibility(View.GONE);
}
```

```java
// ANTES (modo vencida):
if (hasta > 0) {
    String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
        .format(new Date(hasta));
    tvMensaje.setText("Tu licencia venció el " + fechaStr + "...");
    ...
}

// DESPUÉS — ya tiene la guarda `if (hasta > 0)`, no cambiar
```

---

## Cómo verificar que funciona

Después de aplicar el fix, hacer login con un usuario de prueba y revisar en **Logcat** con el filtro `JWT_CLAIMS`:

```
D/JWT_CLAIMS: Payload: {"sub":"...","nombre":"...","suscripcion_activa":false,"suscripcion_hasta":"2024-01-01T00:00:00","exp":...}
D/JWT_CLAIMS: suscripcion_hasta raw: 2024-01-01T00:00:00
D/JWT_CLAIMS: suscripcion_hasta guardada: 1704067200000
```

Si el log muestra `"No se pudo parsear la fecha: ..."` con el valor real, agregar ese formato exacto a la lista `formatos[]`.

---

## Archivos a modificar

- `app/src/main/java/com/codram/limitx/LoginActivity.java` — reemplazar `extraerYGuardarClaimsJwt` y agregar `parsearFechaIso`
- `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java` — agregar guarda `if (hasta > 0)` en el bloque de fecha del modo vigente

## Archivos que NO tocar

- `SessionManager.java`, `ApiClient.java`, layouts, API — no necesitan cambios
