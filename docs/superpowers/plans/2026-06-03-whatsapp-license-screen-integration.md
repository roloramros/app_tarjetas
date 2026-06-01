# WhatsApp License Screen Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Integrate the new "Mi Licencia" screen into the app's navigation and manifest.

**Architecture:** Update the navigation drawer menu to include a link to the license screen, handle the selection in `MainActivity`, and declare the required image reading permission in the manifest.

**Tech Stack:** Android (Java), XML.

---

### Task 1: Update Navigation Menu

**Files:**
- Modify: `app/src/main/res/menu/nav_menu.xml`

- [ ] **Step 1: Add "Mi Licencia" item**

```xml
<<<<
        <item
            android:id="@+id/nav_admin_users"
            android:icon="@android:drawable/ic_menu_manage"
            android:title="Administrar Usuarios" />
====
        <item
            android:id="@+id/nav_licencia"
            android:icon="@android:drawable/ic_lock_idle_lock"
            android:title="Mi Licencia" />
        <item
            android:id="@+id/nav_admin_users"
            android:icon="@android:drawable/ic_menu_manage"
            android:title="Administrar Usuarios" />
>>>>
```

- [ ] **Step 2: Verify file content**

Ensure the item is placed correctly within the group.

### Task 2: Handle Navigation in MainActivity

**Files:**
- Modify: `app/src/main/java/com/codram/limitx/MainActivity.java`

- [ ] **Step 1: Update navigation listener**

```java
<<<<
            } else if (id == R.id.nav_admin_users) {
                Intent intent = new Intent(MainActivity.this, AdminUsuariosActivity.class);
                startActivity(intent);
            }
====
            } else if (id == R.id.nav_licencia) {
                Intent intent = new Intent(MainActivity.this, SubscriptionExpiredActivity.class);
                startActivity(intent);
            } else if (id == R.id.nav_admin_users) {
                Intent intent = new Intent(MainActivity.this, AdminUsuariosActivity.class);
                startActivity(intent);
            }
>>>>
```

- [ ] **Step 2: Verify compilation**

Ensure `SubscriptionExpiredActivity` and `Intent` are available and no syntax errors were introduced.

### Task 3: Update Android Manifest

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`

- [ ] **Step 1: Add READ_MEDIA_IMAGES permission**

```xml
<<<<
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
====
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />

    <application
>>>>
```

- [ ] **Step 2: Verify manifest structure**

Ensure the permission is placed correctly before the `<application>` tag.
