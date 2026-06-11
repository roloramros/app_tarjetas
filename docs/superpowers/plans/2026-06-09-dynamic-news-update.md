# Dynamic News in Update Dialog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable the display of dynamic "What's New" (novedades) text in the Android update dialog, fetched from the backend database.

**Architecture:** Extend the `AppVersion` table and API schema to include a `novedades` field, update the Android Retrofit model, and modify `MainActivity` to display this text.

**Tech Stack:** Python (SQLAlchemy, Pydantic, FastAPI), Java (Android, Retrofit).

---

### Task 1: Backend - Update Model

**Files:**
- Modify: `api/models.py`

- [ ] **Step 1: Add `novedades` column to `AppVersion`**

```python
class AppVersion(Base):
    __tablename__ = "app_version"
    version = Column(Text, primary_key=True)
    novedades = Column(Text, nullable=True)
```

- [ ] **Step 2: Verify syntax**
Ensure `Column` and `Text` are available (already imported).

---

### Task 2: Backend - Update Schema

**Files:**
- Modify: `api/schemas.py`

- [ ] **Step 1: Update `AppVersionResponse`**

```python
class AppVersionResponse(BaseModel):
    version: str
    novedades: Optional[str] = None
    model_config = ConfigDict(from_attributes=True)
```

- [ ] **Step 2: Verify `Optional` import**
Check if `from typing import Optional` is at the top.

---

### Task 3: Android - Update Data Model

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/api/AppVersionResponse.java`

- [ ] **Step 1: Add `novedades` field and accessors**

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

### Task 4: Android - Update MainActivity UI Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Update `checkVersion()` to pass novedades**

```java
    private void checkVersion() {
        String currentVersion = "1.6"; // Maintain current version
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

- [ ] **Step 2: Refactor `showUpdateDialog()` to use parameters**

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

### Task 5: Final Review

- [ ] **Step 1: Verify all files are updated**
Check `api/models.py`, `api/schemas.py`, `AppVersionResponse.java`, and `MainActivity.java`.
