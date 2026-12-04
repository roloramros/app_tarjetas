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
                null, null, null);
        } else {
            // Todas las tarjetas — acumular resultados
            List<TransaccionEntity> todasEntradas = new ArrayList<>();
            List<TransaccionEntity> todasSalidas  = new ArrayList<>();
            
            if (tarjetas.isEmpty()) {
                mostrarResultados(todasEntradas, todasSalidas);
                return;
            }

            final int[] pendientes = {tarjetas.size()};
            for (TarjetaEntity tarjeta : tarjetas) {
                cargarTransaccionesDeTarjeta(tarjeta.id, token, desde, hasta,
                    todasEntradas, todasSalidas, () -> {
                        pendientes[0]--;
                        if (pendientes[0] == 0) {
                            mostrarResultados(todasEntradas, todasSalidas);
                        }
                    });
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
            List<TransaccionEntity> acumSalidas,
            Runnable onComplete) {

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
                        if (onComplete != null) onComplete.run();
                    }
                }
                @Override public void onError(String mensaje) {
                    if (onComplete != null) onComplete.run();
                }
            });
    }

    private void mostrarResultados(List<TransaccionEntity> ents, List<TransaccionEntity> sals) {
        entradas.clear(); entradas.addAll(ents);
        salidas.clear();  salidas.addAll(sals);

        rvEntradas.setAdapter(new TransaccionesAdapter(entradas, tarjetaSeleccionada != null ? tarjetaSeleccionada.moneda : null, null)); // Solo lectura, sin click de edición
        rvSalidas.setAdapter(new TransaccionesAdapter(salidas, tarjetaSeleccionada != null ? tarjetaSeleccionada.moneda : null, null));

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

        tvTotalDepositos.setText("Depósitos: " + com.codram.limitx.utils.MoneyUtils.format(totalEnt, moneda) + (moneda.isEmpty() ? "" : " " + moneda));
        tvTotalExtracciones.setText("Extracciones: " + com.codram.limitx.utils.MoneyUtils.format(totalSal, moneda) + (moneda.isEmpty() ? "" : " " + moneda));

        String signo = balance.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
        tvBalanceMes.setText("Balance: " + signo + com.codram.limitx.utils.MoneyUtils.format(balance, moneda) + (moneda.isEmpty() ? "" : " " + moneda));

        int colorBalance = balance.compareTo(BigDecimal.ZERO) >= 0
            ? android.graphics.Color.parseColor("#2E7D32")
            : android.graphics.Color.parseColor("#B71C1C");
        tvBalanceMes.setTextColor(colorBalance);
    }
}
