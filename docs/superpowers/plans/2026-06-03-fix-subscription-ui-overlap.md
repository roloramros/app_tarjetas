# Fix SubscriptionExpiredActivity UI Overlap Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the UI issue where `SubscriptionExpiredActivity` appears behind the system status bar by enabling proper window insets handling and matching the app's edge-to-edge convention.

**Architecture:** 
1. Enable edge-to-edge display in `SubscriptionExpiredActivity`.
2. Apply `fitsSystemWindows="true"` to the root layout.
3. Handle window insets in code to ensure the `CoordinatorLayout` has proper padding.

**Tech Stack:** Android (Java), Material Components, WindowInsetsCompat.

---

### Task 1: Update Activity Layout

**Files:**
- Modify: `app/src/main/res/layout/activity_subscription_expired.xml`

- [ ] **Step 1: Add ID and `fitsSystemWindows` to the root `CoordinatorLayout`**

```xml
<androidx.coordinatorlayout.widget.CoordinatorLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:id="@+id/main"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:fitsSystemWindows="true"
    android:background="#F5F5F5">
```

### Task 2: Update Activity Code

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

- [ ] **Step 1: Add imports and enable edge-to-edge**

Add:
```java
import androidx.core.view.WindowCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.graphics.Insets;
```

Modify `onCreate`:
```java
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription_expired);
        
        handleWindowInsets();
        
        sessionManager = new SessionManager(this);
        renderPantalla();
    }
```

- [ ] **Step 2: Add `handleWindowInsets` method**

```java
    private void handleWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }
```

### Task 3: Refine Toolbar Interaction

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

- [ ] **Step 1: Setup Toolbar back button**

In `renderPantalla`:
```java
        // Referencias a vistas
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        TextView tvTitulo         = findViewById(R.id.tvTitulo);
```

---
