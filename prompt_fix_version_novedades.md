# Prompt — Fix: mensaje de novedades dinámico en el dialog de actualización

## Contexto

La tabla `app_version` ya tiene la columna `novedades TEXT` agregada manualmente.
El endpoint `/app-version` actualmente solo devuelve `{"version": "1.4"}`.
El dialog de actualización en Android tiene el mensaje hardcodeado en el código Java.

## Cambios a realizar

### 1. `api/models.py` — agregar campo `novedades`

Localizar la clase `AppVersion`:
```python
class AppVersion(Base):
    __tablename__ = "app_version"
    version = Column(Text, primary_key=True)
```

Agregar el campo:
```python
class AppVersion(Base):
    __tablename__ = "app_version"
    version = Column(Text, primary_key=True)
    novedades = Column(Text, nullable=True)
```

---

### 2. `api/schemas.py` — agregar campo `novedades`

Localizar:
```python
class AppVersionResponse(BaseModel):
    version: str
```

Reemplazar por:
```python
class AppVersionResponse(BaseModel):
    version: str
    novedades: Optional[str] = None
```

Verificar que `Optional` esté importado — si no, agregar `from typing import Optional` al inicio del archivo si no está ya.

---

### 3. `app/src/main/java/com/codram/limitx/data/api/AppVersionResponse.java`

Agregar el campo `novedades`:

```java
package com.codram.limitx.data.api;

public class AppVersionResponse {
    private String version;
    private String novedades;

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }

    public String getNovedades() { return novedades; }
    public void setNovedades(String novedades) { this.novedades = novedades; }
}
```

---

### 4. `MainActivity.java` — pasar `novedades` al dialog

**En `checkVersion()`**, pasar el cuerpo completo de la respuesta a `showUpdateDialog`:

```java
private void checkVersion() {
    String currentVersion = "1.4";
    ApiClient.getService().getAppVersion().enqueue(new Callback<AppVersionResponse>() {
        @Override
        public void onResponse(Call<AppVersionResponse> call, Response<AppVersionResponse> response) {
            if (response.isSuccessful() && response.body() != null) {
                String latestVersion = response.body().getVersion();
                String novedades = response.body().getNovedades();
                if (!currentVersion.equals(latestVersion)) {
                    showUpdateDialog(latestVersion, novedades);
                }
            }
        }

        @Override
        public void onFailure(Call<AppVersionResponse> call, Throwable t) {
            // Silently ignore
        }
    });
}
```

**Reemplazar `showUpdateDialog()`** para recibir los parámetros dinámicos:

```java
private void showUpdateDialog(String nuevaVersion, String novedades) {
    String mensaje = "Hay una nueva versión disponible: LimiTx v" + nuevaVersion + ".";
    if (novedades != null && !novedades.isEmpty()) {
        mensaje += "\n\n📌 Novedades:\n" + novedades;
    }

    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle("Actualización disponible")
        .setMessage(mensaje)
        .setPositiveButton("Actualizar", (dialog, which) -> {
            android.content.Intent intent = new android.content.Intent(
                android.content.Intent.ACTION_VIEW);
            intent.setData(android.net.Uri.parse("https://t.me/codram_software/10"));
            startActivity(intent);
        })
        .setNegativeButton("Cerrar", null)
        .show();
}
```

---

## Archivos a modificar

- `api/models.py` — agregar `novedades` al modelo `AppVersion`
- `api/schemas.py` — agregar `novedades` al schema `AppVersionResponse`
- `app/src/main/java/com/codram/limitx/data/api/AppVersionResponse.java` — agregar campo `novedades`
- `app/src/main/java/com/codram/limitx/MainActivity.java` — `checkVersion` y `showUpdateDialog`

## Archivos que NO tocar

- El endpoint `/app-version` en `main.py` no necesita cambios — SQLAlchemy ya leerá el campo nuevo automáticamente
- Todo lo demás
