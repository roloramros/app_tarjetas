# Refactor MainActivity Subscription Check Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Refactor `MainActivity.java` to use local subscription verification via JWT claims stored in `SessionManager`.

**Architecture:** Replace the asynchronous API call in `checkSubscription()` with a synchronous check using `SessionManager.isSubscriptionValid()`. If the subscription is invalid, redirect the user to `SubscriptionExpiredActivity`.

**Tech Stack:** Android (Java), SharedPreferences.

---

### Task 1: Refactor checkSubscription in MainActivity.java

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Replace checkSubscription method**

```java
    private void checkSubscription() {
        boolean valid = sessionManager.isSubscriptionValid();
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

- [ ] **Step 2: Clean up unused imports**

Remove:
- `import retrofit2.Call;` (if not used elsewhere)
- `import retrofit2.Callback;` (if not used elsewhere)
- `import retrofit2.Response;` (if not used elsewhere)

*Wait: `checkVersion()` and `loadTarjetas()` also use Retrofit.*
Actually, `checkVersion` uses `Call`, `Callback`, `Response`. `loadTarjetas` uses them too.
So I should NOT remove them if they are still used.

Let's re-check `MainActivity.java` usage of Retrofit.
`checkVersion()` uses: `Call`, `Callback`, `Response`.
`loadTarjetas()` uses: `Callback`, `Response` (via `ApiClient.getService().getMe(token).enqueue(...)` fallback).

So only `retrofit2.Call` might be unused in some places, but `checkVersion` clearly uses it: `ApiClient.getService().getAppVersion().enqueue(new Callback<AppVersionResponse>() { ... })`.

Wait, `enqueue` takes a `Callback<T>`. The `onResponse` method takes `Call<T>` and `Response<T>`.
So all 3 are used.

However, `com.codram.limitx.data.api.UsuarioResponse` was used in `checkSubscription`.
Is it used elsewhere?
Yes, in `loadTarjetas()` fallback:
```java
ApiClient.getService().getMe(token).enqueue(new Callback<com.codram.limitx.data.api.UsuarioResponse>() { ... }
```
So I can't remove that import either, or rather it is fully qualified there.

Let's check if there are ANY unused imports.
The user's prompt said: "Remove unused imports like `retrofit2.Call`, `retrofit2.Callback`, `retrofit2.Response`, and any API response models that were only used in the old `checkSubscription` (like `UsuarioResponse` if not used elsewhere)."

If I keep the fallback in `loadTarjetas`, `UsuarioResponse` is still used.

Wait, if I'm doing "Offline Mode", maybe I should also refactor `loadTarjetas`?
The prompt ONLY mentions `checkSubscription`.

Let's stick to the prompt.

- [ ] **Step 3: Verify the changes**

### Task 2: Manual Verification (since I can't run the app)

- [ ] **Step 1: Verify code compiles (mentally)**
- [ ] **Step 2: Verify logic flow**
