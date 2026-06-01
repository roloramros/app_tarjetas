# Extract JWT Claims Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract `suscripcion_activa` and `suscripcion_hasta` from JWT immediately after successful login and save them using `SessionManager`.

**Architecture:**
- Implement a helper method `extraerYGuardarClaimsJwt(String token)` in `LoginActivity` to decode the JWT payload and update `SessionManager`.
- Call this method in the `onResponse` callback of the login request.

**Tech Stack:**
- Android (Java)
- org.json (for JSON parsing)
- android.util.Base64 (for decoding)

---

### Task 1: Add helper method to LoginActivity

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Add extraerYGuardarClaimsJwt method**

Add the following method before the end of the `LoginActivity` class:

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

- [ ] **Step 2: Verify method addition**

Check that the code compiles (conceptually, as we can't run a full build here, but ensure no obvious syntax errors).

### Task 2: Integrate method call in login flow

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Call extraerYGuardarClaimsJwt after saving token**

In `performLogin()`, within the `onResponse` of the login call, add the call to `extraerYGuardarClaimsJwt(token)` after `sessionManager.saveToken(token)`.

```java
    @Override
    public void onResponse(Call<TokenResponse> call, Response<TokenResponse> response) {
        if (response.isSuccessful() && response.body() != null) {
            String token = response.body().getAccessToken();
            sessionManager.saveToken(token);
            extraerYGuardarClaimsJwt(token); // Add this line
            
            // ... (rest of existing code)
        }
    }
```

- [ ] **Step 2: Commit changes**

```bash
git add app/src/main/java/com/codram/limitx/LoginActivity.java
git commit -m "feat: extract and save subscription claims from JWT on login"
```
