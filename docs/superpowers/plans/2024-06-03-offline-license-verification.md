# Offline License Verification via JWT Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Protect the app by checking the license status on startup and after login in `LoginActivity.java`.

**Architecture:** Use `SessionManager.isSubscriptionValid()` to determine if the user should be redirected to `SubscriptionExpiredActivity`.

**Tech Stack:** Android (Java), JWT.

---

### Task 1: Update LoginActivity Startup Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Add `goToSubscriptionExpired` helper method**

```java
    private void goToSubscriptionExpired() {
        Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
```

- [ ] **Step 2: Update `onCreate` to check subscription status when token exists**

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

### Task 2: Update LoginActivity Login Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/LoginActivity.java`

- [ ] **Step 1: Update `performLogin` success callback to check subscription after extracting claims**

```java
                        @Override
                        public void onResponse(Call<UsuarioResponse> call2, Response<UsuarioResponse> response2) {
                            if (response2.isSuccessful() && response2.body() != null) {
                                sessionManager.saveUserId(response2.body().getId().toString());
                                sessionManager.saveUsername(response2.body().getNombre());
                            } else {
                                sessionManager.saveUsername(user);
                            }
                            
                            if (!sessionManager.isSubscriptionValid()) {
                                goToSubscriptionExpired();
                            } else {
                                goToMain();
                            }
                        }
```

### Task 3: Verification

**Files:**
- N/A

- [ ] **Step 1: Verify `SubscriptionExpiredActivity` is registered in `AndroidManifest.xml` (already verified but good to check again)**

- [ ] **Step 2: Verify `LoginActivity.java` handles both startup and post-login redirection correctly**
