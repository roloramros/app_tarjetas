# Licencia Offline — SessionManager Updates Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement local storage and validation for subscription expiration in `SessionManager.java`.

**Architecture:** Use `SharedPreferences` to store the subscription expiration timestamp and compare it with the current system time.

**Tech Stack:** Java (Android).

---

### Task 1: Add Constant and Basic Methods

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/SessionManager.java`

- [ ] **Step 1: Add `KEY_SUBSCRIPTION_UNTIL` constant**

```java
private static final String KEY_SUBSCRIPTION_UNTIL = "subscription_until";
```

- [ ] **Step 2: Add `saveSubscriptionUntil(long timestampMs)` method**

```java
public void saveSubscriptionUntil(long timestampMs) {
    prefs.edit().putLong(KEY_SUBSCRIPTION_UNTIL, timestampMs).apply();
}
```

- [ ] **Step 3: Add `getSubscriptionUntil()` method**

```java
public long getSubscriptionUntil() {
    return prefs.getLong(KEY_SUBSCRIPTION_UNTIL, 0L);
}
```

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/codram/limitx/data/SessionManager.java
git commit -m "feat(session): add subscription until storage methods"
```

---

### Task 2: Add Validation Logic

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/data/SessionManager.java`

- [ ] **Step 1: Add `isSubscriptionValid()` method**

```java
public boolean isSubscriptionValid() {
    long until = getSubscriptionUntil();
    if (until == 0L) {
        // Fallback for older users or initial states
        return isSubscriptionActive();
    }
    return System.currentTimeMillis() < until;
}
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/codram/limitx/data/SessionManager.java
git commit -m "feat(session): add isSubscriptionValid validation logic"
```

---

### Task 3: Verification

- [ ] **Step 1: Verify file content and compilation**

Run: `./gradlew :app:assembleDebug` (or similar build command if available)
Expected: BUILD SUCCESSFUL
