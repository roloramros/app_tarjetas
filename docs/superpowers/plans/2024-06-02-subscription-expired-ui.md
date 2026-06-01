# Subscription Expired UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Create a blocking UI for when a user's subscription has expired, preventing further app usage until they logout or renew.

**Architecture:** A new Activity (`SubscriptionExpiredActivity`) with a layout that displays expiration info and a logout button. It overrides `onBackPressed` to ensure the block is effective.

**Tech Stack:** Android (Java), XML Layout, Material Components.

---

### Task 1: Create Subscription Expired Layout

**Files:**
- Create: `app/src/main/res/layout/activity_subscription_expired.xml`

- [x] **Step 1: Create the XML layout file**

```xml
<?xml version="1.0" encoding="utf-8"?>
<androidx.constraintlayout.widget.ConstraintLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:padding="32dp">

    <ImageView
        android:id="@+id/ivIcono"
        android:layout_width="80dp"
        android:layout_height="80dp"
        android:src="@drawable/logo_app"
        app:layout_constraintEnd_toEndOf="parent"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintTop_toTopOf="parent"
        android:layout_marginTop="64dp"/>

    <TextView
        android:id="@+id/tvTitulo"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="32dp"
        android:text="Suscripción vencida"
        android:textSize="24sp"
        android:textStyle="bold"
        android:gravity="center"
        app:layout_constraintTop_toBottomOf="@id/ivIcono"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <TextView
        android:id="@+id/tvMensaje"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="16dp"
        android:text="Tu licencia de LimiTx ha expirado. Contacta al administrador para renovarla."
        android:textSize="15sp"
        android:gravity="center"
        android:textColor="#666666"
        app:layout_constraintTop_toBottomOf="@id/tvTitulo"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <TextView
        android:id="@+id/tvFechaExpiracion"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="12dp"
        android:textSize="13sp"
        android:gravity="center"
        android:textColor="#999999"
        app:layout_constraintTop_toBottomOf="@id/tvMensaje"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

    <com.google.android.material.button.MaterialButton
        android:id="@+id/btnCerrarSesion"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="48dp"
        android:text="Cerrar sesión"
        app:layout_constraintTop_toBottomOf="@id/tvFechaExpiracion"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"/>

</androidx.constraintlayout.widget.ConstraintLayout>
```

- [x] **Step 2: Verify the file exists**

Run: `ls app/src/main/res/layout/activity_subscription_expired.xml`

### Task 2: Create Subscription Expired Activity

**Files:**
- Create: `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

- [x] **Step 1: Create the Java Activity file**

```java
package com.codram.limitx;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import com.codram.limitx.data.SessionManager;

public class SubscriptionExpiredActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription_expired);

        SessionManager sessionManager = new SessionManager(this);

        TextView tvFecha = findViewById(R.id.tvFechaExpiracion);
        long until = sessionManager.getSubscriptionUntil();
        if (until > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            tvFecha.setText("Tu suscripción venció el " + sdf.format(new Date(until)));
        }

        // Botón para cerrar sesión y volver al login
        findViewById(R.id.btnCerrarSesion).setOnClickListener(v -> {
            sessionManager.clearSession();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    // No permitir volver atrás
    @Override
    public void onBackPressed() {
        // No hacer nada — el usuario debe cerrar sesión explícitamente
    }
}
```

- [x] **Step 2: Verify the file exists and has correct package/imports**

Run: `cat app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

### Task 3: Register Activity in AndroidManifest.xml

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`

- [x] **Step 1: Read AndroidManifest.xml**

- [x] **Step 2: Add the Activity declaration**

```xml
<activity
    android:name=".SubscriptionExpiredActivity"
    android:exported="false"
    android:screenOrientation="portrait" />
```

- [x] **Step 3: Verify the modification**

Run: `grep "SubscriptionExpiredActivity" app/src/main/AndroidManifest.xml`

### Task 4: Final Verification

- [x] **Step 1: Verify project compiles (optional but recommended if environment supports it)**

Run: `./gradlew assembleDebug` (This might be slow or fail in some environments, so manual check of file contents is the minimum).
