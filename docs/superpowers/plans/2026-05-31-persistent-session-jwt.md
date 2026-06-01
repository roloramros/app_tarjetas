# Persistent Session and 7-day JWT Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement automatic persistent sessions and extend JWT expiration to 7 days, with automatic redirection to login on 401 errors.

**Architecture:** 
- Backend: Update JWT expiration fallback in `utils.py`.
- Android: Remove "Remember me" checkbox, update `SessionManager` to always keep session, and add an OkHttp interceptor to `ApiClient` to handle session expiration (401) globally.

**Tech Stack:** FastAPI (Python), Android (Java), Retrofit/OkHttp.

---

### Task 1: Backend - Update JWT Expiration

**Files:**
- Modify: `api/utils.py`

- [ ] **Step 1: Update `ACCESS_TOKEN_EXPIRE_MINUTES` fallback**

```python
# api/utils.py
<<<<
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "1440"))
====
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "10080"))
>>>>
```

- [ ] **Step 2: Commit backend changes**

```bash
git add api/utils.py
git commit -m "feat(backend): extend default JWT expiration to 7 days"
```

---

### Task 2: Android - Remove CheckBox from UI

**Files:**
- Modify: `app/src/main/res/layout/activity_login.xml`

- [ ] **Step 1: Remove `cbRemember` and update `btnEnter` constraints**

```xml
<!-- app/src/main/res/layout/activity_login.xml -->
<<<<
    <CheckBox
        android:id="@+id/cbRemember"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:text="Mantener logueado"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintTop_toBottomOf="@id/tilPassword" />

    <com.google.android.material.button.MaterialButton
        android:id="@+id/btnEnter"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="24dp"
        android:padding="12dp"
        android:text="ENTRAR"
        app:layout_constraintTop_toBottomOf="@id/cbRemember" />
====
    <com.google.android.material.button.MaterialButton
        android:id="@+id/btnEnter"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="24dp"
        android:padding="12dp"
        android:text="ENTRAR"
        app:layout_constraintTop_toBottomOf="@id/tilPassword" />
>>>>
```

- [ ] **Step 2: Commit UI changes**

```bash
git add app/src/main/res/layout/activity_login.xml
git commit -m "ui(android): remove remember me checkbox from login"
```

---

### Task 3: Android - Refactor SessionManager

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/SessionManager.java`

- [ ] **Step 1: Remove `keep_logged_in` related code**

```java
// app/src/main/java/com/codram/limitx/data/SessionManager.java
// Remove:
// private static final String KEY_KEEP_LOGGED_IN = "keep_logged_in";
// public void setKeepLoggedIn(boolean keep) { ... }
// public boolean isKeepLoggedIn() { ... }
```

- [ ] **Step 2: Commit refactor**

```bash
git add app/src/main/java/com/codram/limitx/data/SessionManager.java
git commit -m "refactor(android): remove keepLoggedIn from SessionManager"
```

---

### Task 4: Android - Update LoginActivity Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Update auto-login check and remove CheckBox references**

```java
// app/src/main/java/com/codram/limitx/LoginActivity.java
// 1. Remove private CheckBox cbRemember;
// 2. Change onCreate check:
if (sessionManager.getToken() != null) {
    goToMain();
    return;
}
// 3. Remove cbRemember = findViewById(R.id.cbRemember);
// 4. Remove sessionManager.setKeepLoggedIn(cbRemember.isChecked()); from performLogin()
```

- [ ] **Step 2: Add session expired message**

```java
// In onCreate, after setContentView:
if (getIntent().getBooleanExtra("SESSION_EXPIRED", false)) {
    Toast.makeText(this, "Tu sesión ha expirado. Inicia sesión de nuevo.", Toast.LENGTH_LONG).show();
}
```

- [ ] **Step 3: Remove unused CheckBox import**

- [ ] **Step 4: Commit activity changes**

```bash
git add app/src/main/java/com/codram/limitx/LoginActivity.java
git commit -m "feat(android): simplify login logic and handle session expiration message"
```

---

### Task 5: Android - Update ApiClient with 401 Interceptor

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/api/ApiClient.java`

- [ ] **Step 1: Add `init(Context)` and 401 interceptor**

```java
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

- [ ] **Step 2: Commit networking changes**

```bash
git add app/src/main/java/com/codram/limitx/data/api/ApiClient.java
git commit -m "feat(android): add 401 interceptor for global session handling"
```

---

### Task 6: Android - Global Application Initialization

**Files:**
- Create: `app/src/main/java/com/codram/limitx/LimiTxApp.java`
- Modify: `app/src/main/AndroidManifest.xml`

- [ ] **Step 1: Create `LimiTxApp` class**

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

- [ ] **Step 2: Register `LimiTxApp` in `AndroidManifest.xml`**

```xml
<!-- app/src/main/AndroidManifest.xml -->
<application
    android:name=".LimiTxApp"
    ...
```

- [ ] **Step 3: Commit application changes**

```bash
git add app/src/main/java/com/codram/limitx/LimiTxApp.java app/src/main/AndroidManifest.xml
git commit -m "feat(android): add custom Application class and register it"
```

---

### Task 7: Final Verification

- [ ] **Step 1: Verify compilation**
Run a build to ensure no references to removed methods/fields remain.

- [ ] **Step 2: Manual Check (if possible)**
Confirm that the logic for automatic login works by checking the `LoginActivity` code again.
Confirm that 401 handling is correctly implemented in `ApiClient`.
