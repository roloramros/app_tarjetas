# WhatsApp License Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Transform `SubscriptionExpiredActivity` into a dual-mode screen (active/expired) with a visual countdown and WhatsApp renewal request.

**Architecture:** Use `SessionManager` to determine the screen mode. Implement a circular progress bar for remaining days and a custom dialog for WhatsApp integration.

**Tech Stack:** Java, Android, Material Design, XML Layouts.

---

### Task 1: Resources and Assets

**Files:**
- Create: `app/src/main/res/drawable/circle_track.xml`
- Create: `app/src/main/res/drawable/circle_progress.xml`
- Create: `app/src/main/res/drawable/bg_badge_estado.xml`
- Modify: `app/src/main/res/values/strings.xml`

- [x] **Step 1: Create `circle_track.xml`**

```xml
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="ring"
    android:innerRadiusRatio="2.5"
    android:thicknessRatio="25.0"
    android:useLevel="false">
    <solid android:color="#EEEEEE" />
</shape>
```

- [x] **Step 2: Create `circle_progress.xml`**

```xml
<rotate xmlns:android="http://schemas.android.com/apk/res/android"
    android:fromDegrees="270"
    android:toDegrees="270">
    <shape
        android:innerRadiusRatio="2.5"
        android:shape="ring"
        android:thicknessRatio="25.0"
        android:useLevel="true">
        <solid android:color="#4CAF50" />
    </shape>
</rotate>
```

- [x] **Step 3: Create `bg_badge_estado.xml`**

```xml
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#E8F5E9" />
    <corners android:radius="20dp" />
</shape>
```

---

### Task 2: Layout Implementation

**Files:**
- Modify: `app/src/main/res/layout/activity_subscription_expired.xml`
- Create: `app/src/main/res/layout/dialog_renovacion_licencia.xml`

- [ ] **Step 1: Rewrite `activity_subscription_expired.xml` using `CoordinatorLayout`**
- [ ] **Step 2: Create `dialog_renovacion_licencia.xml` for the renewal request**

---

### Task 3: Activity Logic Refactor

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

- [ ] **Step 1: Implement dual-mode rendering logic in `renderPantalla()`**
- [ ] **Step 2: Implement `mostrarDialogRenovacion()` and image picking**
- [ ] **Step 3: Implement `enviarPorWhatsApp()` and back button protection**

---

### Task 4: Navigation and Integration

**Files:**
- Modify: `app/src/main/res/menu/nav_menu.xml`
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`
- Modify: `app/src/main/AndroidManifest.xml`

- [ ] **Step 1: Add "Mi Licencia" item to `nav_menu.xml`**
- [ ] **Step 2: Handle menu click in `MainActivity.java`**
- [ ] **Step 3: Add `READ_MEDIA_IMAGES` permission to `AndroidManifest.xml`**

---

### Task 5: Verification

- [ ] **Step 1: Verify project compiles**
- [ ] **Step 2: Verify activity renders correctly in both modes**
- [ ] **Step 3: Commit all changes**

```bash
git add .
git commit -m "feat: complete dual-mode license screen with WhatsApp renewal"
```
