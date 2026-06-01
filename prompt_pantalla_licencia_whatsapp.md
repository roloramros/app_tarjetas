# Prompt — Pantalla de licencia con círculo de días y solicitud por WhatsApp

## Contexto del proyecto

App Android **LimiTx**, Java puro, package `com.codram.limitx`.
La suscripción ya se guarda localmente en `SessionManager` con los métodos:
- `getSubscriptionUntil()` → `long` (timestamp ms de la fecha de vencimiento)
- `getSubscriptionUntil()` → `long`
- `isSubscriptionValid()` → `boolean`
- `getUsername()` → `String`

## Objetivo

Crear `SubscriptionExpiredActivity` que funciona en **dos modos** según si la licencia está vigente o vencida. Es una sola Activity para ambos casos:

- **Modo VIGENTE** (acceso desde el menú lateral): muestra círculo de días restantes, fecha de vencimiento, botón "Solicitar renovación" — puede volver atrás normalmente
- **Modo VENCIDA** (redirección automática): misma UI pero con mensaje de vencimiento, sin posibilidad de volver atrás

El modo se determina internamente con `sessionManager.isSubscriptionValid()`, no por extras del Intent.

---

## Datos de contacto (hardcodeados)

```java
private static final String NUMERO_TARJETA  = "9238 1299 7539 7342";
private static final String WHATSAPP_NUMBER = "5350140609"; // Cuba +53
private static final int    DIAS_SUSCRIPCION = 30;
```

---

## Archivos a crear

### 1. `SubscriptionExpiredActivity.java`

**Ruta:** `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`

```java
package com.codram.limitx;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.codram.limitx.data.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class SubscriptionExpiredActivity extends AppCompatActivity {

    private static final String NUMERO_TARJETA  = "9238 1299 7539 7342";
    private static final String WHATSAPP_NUMBER = "5350140609";
    private static final int    DIAS_SUSCRIPCION = 30;

    private SessionManager sessionManager;
    private Uri capturaUri = null;
    private android.app.Dialog dialogRenovacion = null;

    private final androidx.activity.result.ActivityResultLauncher<Intent> pickImageLauncher =
        registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK
                        && result.getData() != null
                        && result.getData().getData() != null) {
                    capturaUri = result.getData().getData();
                    actualizarPreviewCaptura();
                }
            }
        );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription_expired);
        sessionManager = new SessionManager(this);
        renderPantalla();
    }

    private void renderPantalla() {
        boolean vigente = sessionManager.isSubscriptionValid();
        long hasta = sessionManager.getSubscriptionUntil();

        // Referencias a vistas
        TextView tvTitulo         = findViewById(R.id.tvTitulo);
        TextView tvBadge          = findViewById(R.id.tvEstadoBadge);
        View     frameCirculo     = findViewById(R.id.frameCirculo);
        ProgressBar progressCircle = findViewById(R.id.progressCircle);
        TextView tvDiasNumero     = findViewById(R.id.tvDiasNumero);
        TextView tvDiasLabel      = findViewById(R.id.tvDiasLabel);
        TextView tvDiasSubtitulo  = findViewById(R.id.tvDiasSubtitulo);
        TextView tvFechaVence     = findViewById(R.id.tvFechaVence);
        TextView tvMensaje        = findViewById(R.id.tvMensajeEstado);
        MaterialButton btnSolicitar = findViewById(R.id.btnSolicitarRenovacion);
        MaterialButton btnCerrarSesion = findViewById(R.id.btnCerrarSesion);

        if (vigente) {
            // — Modo vigente —
            tvTitulo.setText("Mi Licencia");
            setBadge(tvBadge, "Licencia Activa", "#2E7D32", "#E8F5E9");
            frameCirculo.setVisibility(View.VISIBLE);
            tvMensaje.setVisibility(View.GONE);
            btnCerrarSesion.setVisibility(View.GONE);

            // Calcular días restantes
            long ahora = System.currentTimeMillis();
            long diffMs = hasta - ahora;
            int diasRestantes = diffMs > 0 ? (int) TimeUnit.MILLISECONDS.toDays(diffMs) : 0;

            mostrarCirculo(progressCircle, tvDiasNumero, tvDiasLabel, tvDiasSubtitulo, diasRestantes);

            // Fecha de vencimiento
            String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
                .format(new Date(hasta));
            tvFechaVence.setText("Vence el " + fechaStr);
            tvFechaVence.setVisibility(View.VISIBLE);

        } else {
            // — Modo vencida —
            tvTitulo.setText("Licencia Vencida");
            setBadge(tvBadge, "Vencida", "#B71C1C", "#FFEBEE");
            frameCirculo.setVisibility(View.GONE);
            tvMensaje.setVisibility(View.VISIBLE);
            btnCerrarSesion.setVisibility(View.VISIBLE);

            if (hasta > 0) {
                String fechaStr = new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "ES"))
                    .format(new Date(hasta));
                tvMensaje.setText("Tu licencia venció el " + fechaStr
                    + ".\n\nSolicita la renovación enviando la captura de tu transferencia al administrador.");
                tvFechaVence.setVisibility(View.GONE);
            } else {
                tvMensaje.setText("Tu licencia ha vencido.\n\nContacta al administrador para renovarla.");
                tvFechaVence.setVisibility(View.GONE);
            }

            btnCerrarSesion.setOnClickListener(v -> {
                sessionManager.clearSession();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
            });
        }

        // Botón solicitar renovación — visible en ambos modos
        btnSolicitar.setOnClickListener(v -> mostrarDialogRenovacion());
    }

    private void mostrarCirculo(ProgressBar progressCircle, TextView tvNumero,
                                 TextView tvLabel, TextView tvSubtitulo, int diasRestantes) {
        int progreso = Math.min(100, (diasRestantes * 100) / DIAS_SUSCRIPCION);
        progressCircle.setProgress(progreso);

        String colorHex;
        if (diasRestantes <= 5)       colorHex = "#F44336"; // Rojo
        else if (diasRestantes <= 10) colorHex = "#FF9800"; // Naranja
        else if (diasRestantes <= 15) colorHex = "#2196F3"; // Azul
        else                          colorHex = "#4CAF50"; // Verde

        progressCircle.getProgressDrawable().mutate()
            .setColorFilter(Color.parseColor(colorHex), android.graphics.PorterDuff.Mode.SRC_IN);

        if (diasRestantes == 0) {
            tvNumero.setText("Hoy");
            tvLabel.setVisibility(View.GONE);
            tvSubtitulo.setText("vence");
        } else {
            tvNumero.setText(String.valueOf(diasRestantes));
            tvLabel.setText(diasRestantes == 1 ? "día" : "días");
            tvSubtitulo.setText("restantes");
        }
        tvNumero.setTextColor(Color.parseColor(colorHex));
    }

    private void setBadge(TextView tvBadge, String texto, String textColor, String bgColor) {
        tvBadge.setText(texto);
        tvBadge.setTextColor(Color.parseColor(textColor));
        tvBadge.getBackground().mutate()
            .setColorFilter(Color.parseColor(bgColor), android.graphics.PorterDuff.Mode.SRC_IN);
    }

    private void mostrarDialogRenovacion() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_renovacion_licencia, null);

        TextView tvNumeroTarjeta   = dialogView.findViewById(R.id.tvNumeroTarjeta);
        MaterialButton btnCopiar   = dialogView.findViewById(R.id.btnCopiarTarjeta);
        MaterialCardView cardPreview = dialogView.findViewById(R.id.cardPreviewImagen);
        ImageView ivPreview        = dialogView.findViewById(R.id.ivPreviewCaptura);
        MaterialButton btnQuitar   = dialogView.findViewById(R.id.btnQuitarImagen);
        MaterialButton btnCargar   = dialogView.findViewById(R.id.btnCargarCaptura);
        MaterialButton btnEnviar   = dialogView.findViewById(R.id.btnEnviarWhatsApp);

        tvNumeroTarjeta.setText(NUMERO_TARJETA);

        btnCopiar.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Tarjeta", NUMERO_TARJETA.replace(" ", ""));
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Número copiado", Toast.LENGTH_SHORT).show();
        });

        btnCargar.setOnClickListener(v -> {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                if (androidx.core.content.ContextCompat.checkSelfPermission(this,
                        android.Manifest.permission.READ_MEDIA_IMAGES)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    androidx.core.app.ActivityCompat.requestPermissions(this,
                        new String[]{android.Manifest.permission.READ_MEDIA_IMAGES}, 200);
                    return;
                }
            }
            Intent pickIntent = new Intent(Intent.ACTION_PICK,
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            pickIntent.setType("image/*");
            pickImageLauncher.launch(pickIntent);
        });

        btnQuitar.setOnClickListener(v -> {
            capturaUri = null;
            cardPreview.setVisibility(View.GONE);
            btnEnviar.setEnabled(false);
            btnCargar.setText("📷  Cargar captura de transferencia");
        });

        btnEnviar.setOnClickListener(v -> {
            if (capturaUri == null) {
                Toast.makeText(this, "Primero carga la captura", Toast.LENGTH_SHORT).show();
                return;
            }
            enviarPorWhatsApp(capturaUri);
        });

        dialogRenovacion = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .setNegativeButton("Cerrar", (d, w) -> dialogRenovacion = null)
            .create();

        dialogRenovacion.show();
    }

    private void actualizarPreviewCaptura() {
        if (dialogRenovacion == null || !dialogRenovacion.isShowing() || capturaUri == null) return;

        MaterialCardView cardPreview = dialogRenovacion.findViewById(R.id.cardPreviewImagen);
        ImageView ivPreview          = dialogRenovacion.findViewById(R.id.ivPreviewCaptura);
        MaterialButton btnEnviar     = dialogRenovacion.findViewById(R.id.btnEnviarWhatsApp);
        MaterialButton btnCargar     = dialogRenovacion.findViewById(R.id.btnCargarCaptura);

        if (cardPreview == null || ivPreview == null) return;

        cardPreview.setVisibility(View.VISIBLE);
        // Cargar imagen sin Glide (LimiTx no lo tiene como dep):
        try {
            android.graphics.Bitmap bmp = android.provider.MediaStore.Images.Media
                .getBitmap(getContentResolver(), capturaUri);
            ivPreview.setImageBitmap(bmp);
        } catch (Exception e) {
            ivPreview.setImageURI(capturaUri);
        }
        if (btnEnviar != null) btnEnviar.setEnabled(true);
        if (btnCargar != null) btnCargar.setText("📷  Cambiar captura");
    }

    private void enviarPorWhatsApp(Uri imagenUri) {
        String nombre   = sessionManager.getUsername() != null ? sessionManager.getUsername() : "Usuario";
        String mensaje  = "📋 *Solicitud de Renovación de Licencia — LimiTx*\n\n"
            + "👤 Usuario: " + nombre + "\n\n"
            + "Adjunto captura de la transferencia para su revisión.\n"
            + "Por favor confirmar la renovación de la licencia. ¡Gracias!";

        Intent whatsappIntent = new Intent(Intent.ACTION_SEND);
        whatsappIntent.setType("image/*");
        whatsappIntent.setPackage("com.whatsapp");
        whatsappIntent.putExtra("jid", WHATSAPP_NUMBER + "@s.whatsapp.net");
        whatsappIntent.putExtra(Intent.EXTRA_TEXT, mensaje);
        whatsappIntent.putExtra(Intent.EXTRA_STREAM, imagenUri);
        whatsappIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        if (whatsappIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(whatsappIntent);
        } else {
            // Fallback: WhatsApp Web sin imagen
            try {
                String mensajeCodificado = Uri.encode(mensaje);
                Uri uri = Uri.parse("https://wa.me/" + WHATSAPP_NUMBER + "?text=" + mensajeCodificado);
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
                Toast.makeText(this, "La imagen deberá adjuntarse manualmente en WhatsApp Web.",
                    Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "No se pudo abrir WhatsApp. Instálalo e intenta de nuevo.",
                    Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onBackPressed() {
        // Bloquear retroceso solo si la licencia está vencida
        if (!sessionManager.isSubscriptionValid()) return;
        super.onBackPressed();
    }
}
```

---

### 2. `activity_subscription_expired.xml`

**Ruta:** `app/src/main/res/layout/activity_subscription_expired.xml`

Layout con Toolbar + ScrollView. Estructura:

```xml
<?xml version="1.0" encoding="utf-8"?>
<androidx.coordinatorlayout.widget.CoordinatorLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#F5F5F5">

    <com.google.android.material.appbar.AppBarLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content">

        <com.google.android.material.appbar.MaterialToolbar
            android:id="@+id/toolbar"
            android:layout_width="match_parent"
            android:layout_height="?attr/actionBarSize"
            app:title="Mi Licencia"
            app:navigationIcon="@drawable/ic_arrow_back" />

    </com.google.android.material.appbar.AppBarLayout>

    <androidx.core.widget.NestedScrollView
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        app:layout_behavior="@string/appbar_scrolling_view_behavior">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:padding="24dp"
            android:gravity="center_horizontal">

            <!-- Badge de estado -->
            <TextView
                android:id="@+id/tvEstadoBadge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:paddingStart="20dp"
                android:paddingEnd="20dp"
                android:paddingTop="6dp"
                android:paddingBottom="6dp"
                android:text="ACTIVA"
                android:textSize="12sp"
                android:textStyle="bold"
                android:textAllCaps="true"
                android:letterSpacing="0.08"
                android:background="@drawable/bg_badge_estado" />

            <!-- Título dinámico -->
            <TextView
                android:id="@+id/tvTitulo"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="8dp"
                android:text="Mi Licencia"
                android:textSize="20sp"
                android:textStyle="bold"
                android:textColor="#212121" />

            <!-- Círculo de progreso (modo vigente) -->
            <FrameLayout
                android:id="@+id/frameCirculo"
                android:layout_width="220dp"
                android:layout_height="220dp"
                android:layout_marginTop="32dp">

                <!-- Track gris de fondo -->
                <ProgressBar
                    android:id="@+id/progressCircleTrack"
                    style="?android:attr/progressBarStyleHorizontal"
                    android:layout_width="220dp"
                    android:layout_height="220dp"
                    android:layout_gravity="center"
                    android:indeterminate="false"
                    android:progress="100"
                    android:progressDrawable="@drawable/circle_track"
                    android:rotation="-90" />

                <!-- Progreso real -->
                <ProgressBar
                    android:id="@+id/progressCircle"
                    style="?android:attr/progressBarStyleHorizontal"
                    android:layout_width="220dp"
                    android:layout_height="220dp"
                    android:layout_gravity="center"
                    android:indeterminate="false"
                    android:progress="100"
                    android:max="100"
                    android:progressDrawable="@drawable/circle_progress"
                    android:rotation="-90" />

                <!-- Texto central -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="match_parent"
                    android:orientation="vertical"
                    android:gravity="center">

                    <TextView
                        android:id="@+id/tvDiasNumero"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="--"
                        android:textSize="56sp"
                        android:textStyle="bold"
                        android:textColor="#212121" />

                    <TextView
                        android:id="@+id/tvDiasLabel"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="días"
                        android:textSize="14sp"
                        android:textColor="#757575" />

                    <TextView
                        android:id="@+id/tvDiasSubtitulo"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="2dp"
                        android:text="restantes"
                        android:textSize="12sp"
                        android:textColor="#757575" />

                </LinearLayout>

            </FrameLayout>

            <!-- Fecha de vencimiento -->
            <TextView
                android:id="@+id/tvFechaVence"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="12dp"
                android:text="Vence el --/--/----"
                android:textSize="13sp"
                android:textColor="#757575"
                android:visibility="gone" />

            <!-- Mensaje de estado (modo vencida) -->
            <TextView
                android:id="@+id/tvMensajeEstado"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="24dp"
                android:gravity="center"
                android:textSize="15sp"
                android:textColor="#757575"
                android:lineSpacingMultiplier="1.4"
                android:visibility="gone" />

            <!-- Botón solicitar renovación -->
            <com.google.android.material.button.MaterialButton
                android:id="@+id/btnSolicitarRenovacion"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="32dp"
                android:text="Solicitar renovación"
                android:textSize="15sp"
                app:cornerRadius="14dp"
                app:icon="@android:drawable/ic_menu_send"
                app:iconGravity="textStart"
                app:iconSize="18dp" />

            <!-- Botón cerrar sesión (solo modo vencida) -->
            <com.google.android.material.button.MaterialButton
                android:id="@+id/btnCerrarSesion"
                style="@style/Widget.Material3.Button.OutlinedButton"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="12dp"
                android:text="Cerrar sesión"
                android:textSize="15sp"
                app:cornerRadius="14dp"
                android:visibility="gone" />

            <View
                android:layout_width="match_parent"
                android:layout_height="32dp" />

        </LinearLayout>

    </androidx.core.widget.NestedScrollView>

</androidx.coordinatorlayout.widget.CoordinatorLayout>
```

> **Nota drawables:** Este layout usa `@drawable/circle_track`, `@drawable/circle_progress` y `@drawable/bg_badge_estado`. Copiarlos del proyecto teBusco (`app/src/main/res/drawable/`) ya que son idénticos. Si el drawable `ic_arrow_back` no existe, usar `@android:drawable/ic_media_previous` o cualquier ícono de retroceso disponible en el proyecto.

---

### 3. `dialog_renovacion_licencia.xml`

**Ruta:** `app/src/main/res/layout/dialog_renovacion_licencia.xml`

Copiar **exactamente** el contenido de `dialog_recarga.xml` del proyecto teBusco, con estos dos cambios:
- El título cambia de `"¿Cómo Recargar tu Fondo?"` a `"Solicitar Renovación de Licencia"`
- La descripción cambia de `"Realiza una transferencia..."` a `"Realiza una transferencia al siguiente número de tarjeta para renovar tu licencia de LimiTx:"`

El resto del layout (card del número de tarjeta, preview de imagen, botones) es idéntico.

---

## Archivos a modificar

### 4. `nav_menu.xml` — agregar ítem de licencia

Agregar dentro del `<group>` existente, antes del ítem de admin:

```xml
<item
    android:id="@+id/nav_licencia"
    android:icon="@android:drawable/ic_lock_idle_lock"
    android:title="Mi Licencia" />
```

### 5. `MainActivity.java` — manejar navegación al nuevo ítem

En el `setNavigationItemSelectedListener`, agregar el caso para `nav_licencia`:

```java
} else if (id == R.id.nav_licencia) {
    Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
    startActivity(intent);
}
```

También agregar el import:
```java
import com.codram.limitx.SubscriptionExpiredActivity;
```

### 6. `LoginActivity.java` — redirigir a SubscriptionExpiredActivity si vencida

Localizar el bloque en `onCreate` que ya verifica el token:

```java
// ANTES:
if (sessionManager.getToken() != null) {
    if (!sessionManager.isSubscriptionValid()) {
        goToSubscriptionExpired();
        return;
    }
    goToMain();
    return;
}
```

Agregar el método si no existe:
```java
private void goToSubscriptionExpired() {
    Intent intent = new Intent(this, SubscriptionExpiredActivity.class);
    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    startActivity(intent);
    finish();
}
```

### 7. `MainActivity.java` — `checkSubscription()` redirige a SubscriptionExpiredActivity

```java
private void checkSubscription() {
    if (!new SessionManager(this).isSubscriptionValid()) {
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

### 8. `AndroidManifest.xml` — registrar Activity

```xml
<activity
    android:name=".SubscriptionExpiredActivity"
    android:exported="false" />
```

---

## Drawables a copiar de teBusco

Copiar los siguientes archivos desde `/teBusco_app/app/src/main/res/drawable/` a `/app_tarjetas/app/src/main/res/drawable/`:

- `circle_track.xml` — track gris del círculo
- `circle_progress.xml` — arco de progreso del círculo
- `bg_badge_estado.xml` — fondo del badge de estado

Si alguno ya existe en LimiTx, no sobreescribir.

---

## Permiso en `AndroidManifest.xml`

Agregar si no está:
```xml
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
```

---

## Archivos que NO tocar

- Todo el stack de Room, Repository, SyncQueue
- `ApiClient.java`, `ApiService.java`
- `SessionManager.java` — ya tiene los métodos necesarios
- Adapters, Fragments, otras Activities no mencionadas

---

## Resultado esperado

1. El proyecto compila sin errores
2. En el menú lateral aparece "Mi Licencia" — al pulsarlo abre la pantalla con el círculo de días restantes y la fecha de vencimiento
3. Al pulsar "Solicitar renovación" abre un dialog con el número de tarjeta (copiable), selector de imagen de galería y botón de WhatsApp
4. Al seleccionar una imagen aparece el preview; el botón de WhatsApp se habilita y al pulsarlo abre WhatsApp con el mensaje pre-escrito y la imagen adjunta
5. Si WhatsApp no está instalado, abre el navegador con WhatsApp Web y avisa que la imagen debe adjuntarse manualmente
6. Si la licencia está vencida, la misma pantalla bloquea el botón atrás y muestra el botón "Cerrar sesión"
7. La pantalla de suscripción vencida sigue siendo el destino automático cuando el token está guardado pero la licencia expiró
