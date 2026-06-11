# Prompt — Nueva pantalla: Historial completo de transacciones por mes

## Contexto del proyecto

App Android **LimiTx**, Java puro, package `com.codram.limitx`.
- La app es 100% offline, datos en Room
- `TransaccionDao` tiene `getByTarjeta(tarjetaId)` (todo el historial) y `getByTarjetaDesde(tarjetaId, desde)` (desde una fecha)
- `TransaccionesAdapter` ya existe y muestra monto + fecha en dos columnas (depositos | extracciones)
- El layout de item es `item_transaccion_columna.xml` con `tvMonto` y `tvFecha`
- La tarjeta seleccionada se obtiene del `SessionManager` o se pasa como extra

---

## Objetivo

Crear `HistorialCompletoActivity` — una nueva pantalla accesible desde el menú lateral que muestra **todas las transacciones** de **todas las tarjetas del usuario**, organizadas por mes, con navegación hacia atrás y adelante entre meses.

---

## Diseño de la pantalla

```
┌─────────────────────────────────┐
│  ←  Historial Completo          │  ← Toolbar con back
├─────────────────────────────────┤
│  [Spinner: Todas las tarjetas ▼]│  ← Filtro por tarjeta
├─────────────────────────────────┤
│   < Enero 2025 >                │  ← Navegación mes (botones anterior/siguiente)
├────────────────┬────────────────┤
│   Depósitos    │  Extracciones  │
├────────────────┼────────────────┤
│   RecyclerView │  RecyclerView  │  ← sincronizados (igual que HistorialActivity)
│                │                │
│                │                │
├────────────────┴────────────────┤
│  Total depósitos: 5 000 CUP     │
│  Total extracciones: 2 500 CUP  │  ← Resumen del mes
│  Balance del mes: +2 500 CUP    │
└─────────────────────────────────┘
```

---

## Archivos a crear

### 1. `HistorialCompletoActivity.java`

**Ruta:** `app/src/main/java/com/codram/limitx/HistorialCompletoActivity.java`

```java
package com.codram.limitx;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.codram.limitx.data.LimiTxRepository;
import com.codram.limitx.data.SessionManager;
import com.codram.limitx.data.local.entity.TarjetaEntity;
import com.codram.limitx.data.local.entity.TransaccionEntity;
import com.google.android.material.button.MaterialButton;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class HistorialCompletoActivity extends AppCompatActivity {

    private RecyclerView rvEntradas, rvSalidas;
    private TextView tvMesActual, tvTotalDepositos, tvTotalExtracciones, tvBalanceMes;
    private Spinner spinnerTarjetas;
    private MaterialButton btnMesAnterior, btnMesSiguiente;

    private LimiTxRepository repository;
    private SessionManager sessionManager;

    private List<TarjetaEntity> tarjetas = new ArrayList<>();
    private List<TransaccionEntity> entradas = new ArrayList<>();
    private List<TransaccionEntity> salidas = new ArrayList<>();

    // Mes y año actuales para la navegación
    private int mesActual;   // 1-12
    private int anioActual;

    // Tarjeta seleccionada (null = todas)
    private TarjetaEntity tarjetaSeleccionada = null;

    // Formato de números igual que el resto de la app
    private DecimalFormat numberFormat;

    private static final String[] NOMBRES_MESES = {
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_historial_completo);

        repository = new LimiTxRepository(this);
        sessionManager = new SessionManager(this);

        // Inicializar formateador de números
        DecimalFormat nf = (DecimalFormat) DecimalFormat.getNumberInstance(Locale.US);
        DecimalFormatSymbols symbols = nf.getDecimalFormatSymbols();
        symbols.setGroupingSeparator(' ');
        nf.setDecimalFormatSymbols(symbols);
        nf.setMaximumFractionDigits(0);
        numberFormat = nf;

        // Toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        // Window insets
        View root = findViewById(R.id.rootLayout);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsetsCompat.CONSUMED;
            });
        }

        // Vistas
        rvEntradas        = findViewById(R.id.rvEntradas);
        rvSalidas         = findViewById(R.id.rvSalidas);
        tvMesActual       = findViewById(R.id.tvMesActual);
        tvTotalDepositos  = findViewById(R.id.tvTotalDepositos);
        tvTotalExtracciones = findViewById(R.id.tvTotalExtracciones);
        tvBalanceMes      = findViewById(R.id.tvBalanceMes);
        spinnerTarjetas   = findViewById(R.id.spinnerTarjetas);
        btnMesAnterior    = findViewById(R.id.btnMesAnterior);
        btnMesSiguiente   = findViewById(R.id.btnMesSiguiente);

        // RecyclerViews
        rvEntradas.setLayoutManager(new LinearLayoutManager(this));
        rvSalidas.setLayoutManager(new LinearLayoutManager(this));

        // Sincronizar scroll igual que HistorialActivity
        rvEntradas.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                rvSalidas.scrollBy(dx, dy);
            }
        });
        rvSalidas.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                rvEntradas.scrollBy(dx, dy);
            }
        });

        // Mes actual como punto de partida
        Calendar cal = Calendar.getInstance();
        mesActual  = cal.get(Calendar.MONTH) + 1; // 1-12
        anioActual = cal.get(Calendar.YEAR);

        // Navegación de meses
        btnMesAnterior.setOnClickListener(v -> {
            mesActual--;
            if (mesActual < 1) { mesActual = 12; anioActual--; }
            actualizarTituloMes();
            cargarTransacciones();
        });

        btnMesSiguiente.setOnClickListener(v -> {
            mesActual++;
            if (mesActual > 12) { mesActual = 1; anioActual++; }
            actualizarTituloMes();
            cargarTransacciones();
        });

        // Cargar tarjetas y luego datos
        cargarTarjetas();
    }

    private void actualizarTituloMes() {
        tvMesActual.setText(NOMBRES_MESES[mesActual - 1] + " " + anioActual);
    }

    private void cargarTarjetas() {
        String usuarioId = sessionManager.getUserId();
        String token = "Bearer " + sessionManager.getToken();

        repository.getTarjetas(usuarioId, token, new LimiTxRepository.Callback<List<TarjetaEntity>>() {
            @Override
            public void onSuccess(List<TarjetaEntity> result) {
                tarjetas.clear();
                tarjetas.addAll(result);
                configurarSpinner();
                actualizarTituloMes();
                cargarTransacciones();
            }
            @Override public void onError(String mensaje) {
                actualizarTituloMes();
                cargarTransacciones();
            }
        });
    }

    private void configurarSpinner() {
        // Primera opción: "Todas las tarjetas"
        List<String> nombres = new ArrayList<>();
        nombres.add("Todas las tarjetas");
        for (TarjetaEntity t : tarjetas) {
            nombres.add(t.nombre + " (" + t.moneda + ")");
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, nombres);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTarjetas.setAdapter(adapter);

        spinnerTarjetas.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                tarjetaSeleccionada = (position == 0) ? null : tarjetas.get(position - 1);
                cargarTransacciones();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void cargarTransacciones() {
        String token = "Bearer " + sessionManager.getToken();

        // Calcular rango del mes: primer día y primer día del mes siguiente
        String desde = String.format("%04d-%02d-01T00:00:00", anioActual, mesActual);
        int mesSig = mesActual == 12 ? 1 : mesActual + 1;
        int anioSig = mesActual == 12 ? anioActual + 1 : anioActual;
        String hasta = String.format("%04d-%02d-01T00:00:00", anioSig, mesSig);

        if (tarjetaSeleccionada != null) {
            // Una sola tarjeta
            cargarTransaccionesDeTarjeta(tarjetaSeleccionada.id, token, desde, hasta,
                null, null);
        } else {
            // Todas las tarjetas — acumular resultados
            List<TransaccionEntity> todasEntradas = new ArrayList<>();
            List<TransaccionEntity> todasSalidas  = new ArrayList<>();
            final int[] pendientes = {tarjetas.size()};

            if (tarjetas.isEmpty()) {
                mostrarResultados(todasEntradas, todasSalidas);
                return;
            }

            for (TarjetaEntity tarjeta : tarjetas) {
                cargarTransaccionesDeTarjeta(tarjeta.id, token, desde, hasta,
                    todasEntradas, todasSalidas);
                // Nota: como Room es síncrono en el executor, los callbacks llegan
                // de forma ordenada. Para simplificar, usar un contador de pendientes:
                pendientes[0]--;
                if (pendientes[0] == 0) {
                    mostrarResultados(todasEntradas, todasSalidas);
                }
            }
        }
    }

    /**
     * Carga transacciones de una tarjeta en el rango [desde, hasta).
     * Si acumuladores son null, muestra resultado directamente.
     * Si acumuladores no son null, agrega a ellos (modo "todas las tarjetas").
     */
    private void cargarTransaccionesDeTarjeta(String tarjetaId, String token,
            String desde, String hasta,
            List<TransaccionEntity> acumEntradas,
            List<TransaccionEntity> acumSalidas) {

        repository.getTransaccionesEnRango(tarjetaId, token, desde, hasta,
            new LimiTxRepository.Callback<List<TransaccionEntity>>() {
                @Override
                public void onSuccess(List<TransaccionEntity> result) {
                    List<TransaccionEntity> ents = new ArrayList<>();
                    List<TransaccionEntity> sals = new ArrayList<>();
                    for (TransaccionEntity t : result) {
                        if ("entrada".equals(t.tipo)) ents.add(t);
                        else sals.add(t);
                    }

                    if (acumEntradas == null) {
                        // Una sola tarjeta — mostrar directamente
                        mostrarResultados(ents, sals);
                    } else {
                        // Acumular
                        acumEntradas.addAll(ents);
                        acumSalidas.addAll(sals);
                    }
                }
                @Override public void onError(String mensaje) {}
            });
    }

    private void mostrarResultados(List<TransaccionEntity> ents, List<TransaccionEntity> sals) {
        entradas.clear(); entradas.addAll(ents);
        salidas.clear();  salidas.addAll(sals);

        rvEntradas.setAdapter(new TransaccionesAdapter(entradas, null)); // Solo lectura, sin click de edición
        rvSalidas.setAdapter(new TransaccionesAdapter(salidas, null));

        // Calcular totales
        BigDecimal totalEnt = BigDecimal.ZERO;
        for (TransaccionEntity t : entradas) {
            try { totalEnt = totalEnt.add(new BigDecimal(t.monto)); } catch (Exception ignored) {}
        }
        BigDecimal totalSal = BigDecimal.ZERO;
        for (TransaccionEntity t : salidas) {
            try { totalSal = totalSal.add(new BigDecimal(t.monto)); } catch (Exception ignored) {}
        }
        BigDecimal balance = totalEnt.subtract(totalSal);

        // Determinar moneda para el resumen
        String moneda = "";
        if (tarjetaSeleccionada != null) moneda = tarjetaSeleccionada.moneda;

        tvTotalDepositos.setText("Depósitos: " + numberFormat.format(totalEnt) + (moneda.isEmpty() ? "" : " " + moneda));
        tvTotalExtracciones.setText("Extracciones: " + numberFormat.format(totalSal) + (moneda.isEmpty() ? "" : " " + moneda));

        String signo = balance.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
        tvBalanceMes.setText("Balance: " + signo + numberFormat.format(balance) + (moneda.isEmpty() ? "" : " " + moneda));

        int colorBalance = balance.compareTo(BigDecimal.ZERO) >= 0
            ? android.graphics.Color.parseColor("#2E7D32")
            : android.graphics.Color.parseColor("#B71C1C");
        tvBalanceMes.setTextColor(colorBalance);
    }
}
```

---

### 2. Agregar `getTransaccionesEnRango` al Repository

**En `LimiTxRepository.java`**, agregar el método:

```java
public void getTransaccionesEnRango(String tarjetaId, String token,
        String desde, String hasta,
        Callback<List<TransaccionEntity>> callback) {
    executor.execute(() -> {
        List<TransaccionEntity> result = db.transaccionDao()
            .getByTarjetaEnRango(tarjetaId, desde, hasta);
        mainHandler.post(() -> callback.onSuccess(result));
    });
}
```

### 3. Agregar query al `TransaccionDao`

```java
@Query("SELECT * FROM transacciones WHERE tarjetaId = :tarjetaId " +
       "AND fecha >= :desde AND fecha < :hasta ORDER BY fecha DESC")
List<TransaccionEntity> getByTarjetaEnRango(String tarjetaId, String desde, String hasta);
```

---

### 4. `activity_historial_completo.xml`

**Ruta:** `app/src/main/res/layout/activity_historial_completo.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<androidx.coordinatorlayout.widget.CoordinatorLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:id="@+id/rootLayout"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <com.google.android.material.appbar.AppBarLayout
        android:id="@+id/appBarLayout"
        android:layout_width="match_parent"
        android:layout_height="wrap_content">

        <com.google.android.material.appbar.MaterialToolbar
            android:id="@+id/toolbar"
            android:layout_width="match_parent"
            android:layout_height="?attr/actionBarSize"
            app:title="Historial Completo" />

    </com.google.android.material.appbar.AppBarLayout>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:orientation="vertical"
        app:layout_behavior="@string/appbar_scrolling_view_behavior">

        <!-- Spinner de tarjetas -->
        <Spinner
            android:id="@+id/spinnerTarjetas"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_margin="12dp"
            android:background="@android:drawable/btn_dropdown"
            android:padding="8dp" />

        <!-- Navegación de mes -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="horizontal"
            android:gravity="center_vertical"
            android:paddingStart="8dp"
            android:paddingEnd="8dp"
            android:paddingBottom="8dp">

            <com.google.android.material.button.MaterialButton
                android:id="@+id/btnMesAnterior"
                style="@style/Widget.Material3.Button.IconButton"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="&lt;"
                android:textSize="18sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/tvMesActual"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:gravity="center"
                android:text="Enero 2025"
                android:textSize="16sp"
                android:textStyle="bold" />

            <com.google.android.material.button.MaterialButton
                android:id="@+id/btnMesSiguiente"
                style="@style/Widget.Material3.Button.IconButton"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="&gt;"
                android:textSize="18sp"
                android:textStyle="bold" />

        </LinearLayout>

        <!-- Cabeceras -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="horizontal">

            <TextView
                android:layout_width="0dp"
                android:layout_weight="1"
                android:layout_height="wrap_content"
                android:text="Depósitos"
                android:gravity="center"
                android:padding="8dp"
                android:textSize="16sp"
                android:textStyle="bold" />

            <TextView
                android:layout_width="0dp"
                android:layout_weight="1"
                android:layout_height="wrap_content"
                android:text="Extracciones"
                android:gravity="center"
                android:padding="8dp"
                android:textSize="16sp"
                android:textStyle="bold" />

        </LinearLayout>

        <!-- RecyclerViews lado a lado -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_weight="1"
            android:orientation="horizontal">

            <androidx.recyclerview.widget.RecyclerView
                android:id="@+id/rvEntradas"
                android:layout_width="0dp"
                android:layout_weight="1"
                android:layout_height="match_parent" />

            <View
                android:layout_width="1dp"
                android:layout_height="match_parent"
                android:background="#DDDDDD" />

            <androidx.recyclerview.widget.RecyclerView
                android:id="@+id/rvSalidas"
                android:layout_width="0dp"
                android:layout_weight="1"
                android:layout_height="match_parent" />

        </LinearLayout>

        <!-- Resumen del mes -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:padding="12dp"
            android:background="#F5F5F5">

            <TextView
                android:id="@+id/tvTotalDepositos"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Depósitos: --"
                android:textSize="13sp"
                android:textColor="#2E7D32" />

            <TextView
                android:id="@+id/tvTotalExtracciones"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Extracciones: --"
                android:textSize="13sp"
                android:textColor="#B71C1C"
                android:layout_marginTop="2dp" />

            <TextView
                android:id="@+id/tvBalanceMes"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Balance: --"
                android:textSize="14sp"
                android:textStyle="bold"
                android:layout_marginTop="4dp" />

        </LinearLayout>

    </LinearLayout>

</androidx.coordinatorlayout.widget.CoordinatorLayout>
```

---

## Archivos a modificar

### 5. `nav_menu.xml` — agregar ítem

```xml
<item
    android:id="@+id/nav_historial_completo"
    android:icon="@android:drawable/ic_menu_recent_history"
    android:title="Historial completo" />
```

Agregarlo después del ítem `nav_add_card`, antes de `nav_admin_users`.

### 6. `MainActivity.java` — manejar el nuevo ítem del menú

En `setNavigationItemSelectedListener`, agregar:

```java
} else if (id == R.id.nav_historial_completo) {
    startActivity(new Intent(this, HistorialCompletoActivity.class));
}
```

Agregar el import:
```java
import com.codram.limitx.HistorialCompletoActivity;
```

### 7. `AndroidManifest.xml` — registrar Activity

```xml
<activity
    android:name=".HistorialCompletoActivity"
    android:exported="false" />
```

---

## Archivos que NO tocar

- `HistorialActivity.java` — no cambiar nada
- `TransaccionesAdapter.java` — ya acepta `null` como listener (solo lectura), no cambiar
- `TransaccionEntity`, `TarjetaEntity`, `AppDatabase`, `SyncQueue` — no tocar
- `ApiClient.java`, `ApiService.java`

---

## Resultado esperado

1. El proyecto compila sin errores
2. En el menú lateral aparece "Historial completo"
3. Al entrar se muestra el mes actual con todas las tarjetas por defecto
4. El spinner permite filtrar por una tarjeta específica
5. Los botones `<` y `>` navegan entre meses correctamente, incluyendo cambio de año
6. Al fondo de la pantalla se muestran los totales de depósitos, extracciones y balance del mes
7. Las listas de depósitos y extracciones se sincronizan al hacer scroll igual que en `HistorialActivity`
