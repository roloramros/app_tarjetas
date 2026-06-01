# Licencia offline via JWT Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement a local license verification system in LimiTx using JWT claims, enabling offline subscription checks.

**Architecture:** Extend the JWT payload with subscription info, store it in Android SharedPreferences, and verify it locally upon app launch and during usage.

**Tech Stack:** FastAPI (Python), Java (Android), JWT, SharedPreferences.

---

### Task 1: Backend Updates — JWT Claims and Expiration

**Files:**
- Modify: `api/utils.py`
- Modify: `api/main.py`

- [ ] **Step 1: Increase `ACCESS_TOKEN_EXPIRE_MINUTES` to 10080 (7 days)**

```python
# api/utils.py
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "10080"))
```

- [ ] **Step 2: Update `/login` endpoint to include subscription claims**

```python
# api/main.py (POST /login)
suscripcion_hasta_str = None
if user.suscripcion_hasta:
    suscripcion_hasta_str = user.suscripcion_hasta.strftime("%Y-%m-%dT%H:%M:%S")

token = create_access_token(data={
    "sub": str(user.id),
    "nombre": user.nombre,
    "suscripcion_activa": user.suscripcion_activa,
    "suscripcion_hasta": suscripcion_hasta_str
})
```

---

### Task 2: Android SessionManager Updates

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/SessionManager.java`

- [ ] **Step 1: Add subscription storage and validation methods**

```java
private static final String KEY_SUBSCRIPTION_UNTIL = "subscription_until";

public void saveSubscriptionUntil(long timestampMs) {
    prefs.edit().putLong(KEY_SUBSCRIPTION_UNTIL, timestampMs).apply();
}

public long getSubscriptionUntil() {
    return prefs.getLong(KEY_SUBSCRIPTION_UNTIL, 0L);
}

public boolean isSubscriptionValid() {
    long until = getSubscriptionUntil();
    if (until == 0L) {
        return isSubscriptionActive();
    }
    return System.currentTimeMillis() < until;
}
```

---

### Task 3: Android LoginActivity — JWT Extraction

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Implement `extraerYGuardarClaimsJwt` method**
- [ ] **Step 2: Call the extraction method after saving the token**

```java
private void extraerYGuardarClaimsJwt(String token) {
    try {
        String[] parts = token.split("\\.");
        if (parts.length < 2) return;

        String payloadJson = new String(
            android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING
            )
        );

        org.json.JSONObject payload = new org.json.JSONObject(payloadJson);

        if (payload.has("suscripcion_activa")) {
            sessionManager.setSubscriptionActive(payload.getBoolean("suscripcion_activa"));
        }

        if (payload.has("suscripcion_hasta") && !payload.isNull("suscripcion_hasta")) {
            String fechaStr = payload.getString("suscripcion_hasta");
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
        e.printStackTrace();
    }
}
```

---

### Task 4: Blocking UI — SubscriptionExpiredActivity

**Files:**
- Create: `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`
- Create: `app/src/main/res/layout/activity_subscription_expired.xml`

- [ ] **Step 1: Create the layout for the expired screen**
- [ ] **Step 2: Implement the Activity logic with Logout button**

---

### Task 5: App Protection — Manifest and Startup Guard

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Register `SubscriptionExpiredActivity` in the Manifest**
- [ ] **Step 2: Update `LoginActivity.onCreate` to check license before entering the app**

```java
if (sessionManager.getToken() != null) {
    if (!sessionManager.isSubscriptionValid()) {
        goToSubscriptionExpired();
        return;
    }
    goToMain();
    return;
}
```

---

### Task 6: MainActivity Refactor — Local Subscription Check

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Replace `checkSubscription()` network call with local verification**

```java
private void checkSubscription() {
    boolean valid = new SessionManager(this).isSubscriptionValid();
    if (!valid) {
        Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
        return;
    }
    if (pagerAdapter != null) {
        pagerAdapter.setSubscriptionActive(true);
    }
}
```

---

### Task 7: Verification

- [ ] **Step 1: Verify the project compiles**
- [ ] **Step 2: Commit all changes**

```bash
git add .
git commit -m "feat: implement offline license verification via JWT claims"
```
