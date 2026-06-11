# Prompt — Ajuste de saldo desde el menú de pulsación larga

## Contexto

En `TarjetasAdapter.java`, el menú de pulsación larga ya tiene las opciones "Añadir Depósito",
"Añadir Extracción", "Mostrar QR", "Editar Tarjeta" y "Eliminar Tarjeta". Hay que agregar
"Ajustar Saldo" como nueva opción.

`recalcularSaldosTarjeta` en el Repository ya funciona correctamente — suma y resta todas
las transacciones para derivar el saldo. Por lo tanto el ajuste se implementa creando una
transacción especial que haga que el saldo resultante sea exactamente el que el usuario indica.

En `TransaccionesAdapter`, las transacciones con descripción ya muestran un `*` al final de
la fecha. Los ajustes de saldo deben mostrar una `ᵃ` (superíndice) en lugar del `*`.

---

## Lógica del ajuste

Dado el saldo actual en Room (`tarjeta.saldoTarjeta`) y el saldo real que escribe el usuario:

```
diferencia = saldoReal - saldoActual
```

- Si `diferencia > 0` → crear transacción de tipo `"entrada"` con monto = diferencia
- Si `diferencia < 0` → crear transacción de tipo `"salida"` con monto = Math.abs(diferencia)
- Si `diferencia == 0` → no hacer nada, avisar "El saldo ya es correcto"

La transacción de ajuste tiene:
- `descripcion = "Ajuste de saldo"` — campo fijo, no editable por el usuario
- `subtipo = "ajuste"` — para identificarla en Room
- `afecta_limite = false` — un ajuste no consume límite mensual
- `fecha` = fecha y hora actual en formato ISO 8601

---

## Cambios a realizar

### 1. `TarjetasAdapter.java` — agregar opción al PopupMenu

**a)** En el bloque donde se construye el `PopupMenu`, agregar la nueva opción antes de "Eliminar Tarjeta":

```java
popup.getMenu().add("Añadir Depósito");
popup.getMenu().add("Añadir Extracción");
popup.getMenu().add("Mostrar QR");
popup.getMenu().add("Editar Tarjeta");
popup.getMenu().add("Ajustar Saldo");      // NUEVA LÍNEA
popup.getMenu().add("Eliminar Tarjeta");
```

**b)** En el `setOnMenuItemClickListener`, agregar el caso para "Ajustar Saldo" antes del bloque `else` final:

```java
else if (item.getTitle().equals("Ajustar Saldo")) {
    mostrarDialogAjusteSaldo(v.getContext(), tarjeta, holder);
    return true;
}
```

**c)** Agregar el método `mostrarDialogAjusteSaldo` en la clase `TarjetasAdapter`:

```java
private void mostrarDialogAjusteSaldo(Context context, TarjetaEntity tarjeta, RecyclerView.ViewHolder holder) {
    // Inflar un layout simple con un campo de texto
    android.widget.EditText etSaldoReal = new android.widget.EditText(context);
    etSaldoReal.setInputType(
        android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
    );
    etSaldoReal.setHint("Saldo real en la tarjeta");
    int padding = (int) (16 * context.getResources().getDisplayMetrics().density);
    etSaldoReal.setPadding(padding, padding, padding, padding);

    new MaterialAlertDialogBuilder(context)
        .setTitle("Ajustar saldo — " + tarjeta.nombre)
        .setMessage(String.format(
            java.util.Locale.US,
            "Saldo actual en la app: %.0f %s\n\nEscribe el saldo real que tienes en la tarjeta:",
            tarjeta.saldoTarjeta, tarjeta.moneda))
        .setView(etSaldoReal)
        .setPositiveButton("Ajustar", (dialog, which) -> {
            String input = etSaldoReal.getText().toString().trim();
            if (input.isEmpty()) {
                Toast.makeText(context, "Escribe un monto", Toast.LENGTH_SHORT).show();
                return;
            }

            double saldoReal;
            try {
                saldoReal = Double.parseDouble(input);
            } catch (NumberFormatException e) {
                Toast.makeText(context, "Monto inválido", Toast.LENGTH_SHORT).show();
                return;
            }

            double diferencia = saldoReal - tarjeta.saldoTarjeta;

            if (Math.abs(diferencia) < 0.01) {
                Toast.makeText(context, "El saldo ya es correcto", Toast.LENGTH_SHORT).show();
                return;
            }

            String tipo = diferencia > 0 ? "entrada" : "salida";
            double monto = Math.abs(diferencia);

            // Construir TransaccionRequest
            com.codram.limitx.data.api.TransaccionRequest request =
                new com.codram.limitx.data.api.TransaccionRequest();
            request.setTarjetaId(java.util.UUID.fromString(tarjeta.id));
            request.setTipo(tipo);
            request.setMonto(new java.math.BigDecimal(monto).setScale(2, java.math.RoundingMode.HALF_UP));
            request.setDescripcion("Ajuste de saldo");
            request.setSubtipo("ajuste");
            request.setAfectaLimite(false);
            request.setFecha(java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME));

            String token = new SessionManager(context).getToken();
            LimiTxRepository repo = new LimiTxRepository(context);
            repo.crearTransaccion(request, "Bearer " + token,
                new LimiTxRepository.Callback<com.codram.limitx.data.local.entity.TransaccionEntity>() {
                    @Override
                    public void onSuccess(com.codram.limitx.data.local.entity.TransaccionEntity result) {
                        Toast.makeText(context,
                            String.format(java.util.Locale.US,
                                "Saldo ajustado a %.0f %s", saldoReal, tarjeta.moneda),
                            Toast.LENGTH_SHORT).show();
                        if (transactionListener != null) transactionListener.onTransactionAdded();
                    }

                    @Override
                    public void onError(String mensaje) {
                        Toast.makeText(context, "Error al ajustar saldo", Toast.LENGTH_SHORT).show();
                    }
                });
        })
        .setNegativeButton("Cancelar", null)
        .show();
}
```

---

### 2. `TransaccionesAdapter.java` — marcar ajustes con superíndice `ᵃ`

Localizar en `onBindViewHolder` el bloque que construye `fechaFormateada`:

```java
// ANTES:
fechaFormateada = "(" + dateTime.format(outputFormatter) + ")";
if (t.descripcion != null && !t.descripcion.isEmpty()) {
    fechaFormateada += "*";
}
```

Reemplazar por:

```java
// DESPUÉS:
fechaFormateada = "(" + dateTime.format(outputFormatter) + ")";
if ("ajuste".equals(t.subtipo)) {
    fechaFormateada += "ᵃ";   // superíndice Unicode para ajustes
} else if (t.descripcion != null && !t.descripcion.isEmpty()) {
    fechaFormateada += "*";    // asterisco para transacciones con descripción
}
```

> El carácter `ᵃ` es Unicode U+1D43, se renderiza como superíndice en la mayoría de fuentes Android. No requiere ninguna librería ni `SpannableString`.

---

## Archivos a modificar

- `app/src/main/java/com/codram/limitx/TarjetasAdapter.java` — agregar opción al menú y método `mostrarDialogAjusteSaldo`
- `app/src/main/java/com/codram/limitx/TransaccionesAdapter.java` — marcar ajustes con `ᵃ`

## Archivos que NO tocar

- `LimiTxRepository.java` — `crearTransaccion` y `recalcularSaldosTarjeta` ya funcionan correctamente para este caso
- `TransaccionDao.java`, entidades Room, `AppDatabase` — sin cambios
- Todo lo demás

---

## Resultado esperado

1. El menú de pulsación larga muestra "Ajustar Saldo" entre "Editar Tarjeta" y "Eliminar Tarjeta"
2. Al seleccionarlo aparece un dialog mostrando el saldo actual y un campo para escribir el saldo real
3. La app calcula la diferencia, crea la transacción de ajuste (entrada o salida) y recalcula el saldo automáticamente
4. Si el saldo ya coincide, muestra "El saldo ya es correcto" sin crear transacción
5. En el historial, los ajustes muestran `ᵃ` en lugar de `*` para distinguirlos visualmente
6. Los ajustes no afectan el límite mensual (`afecta_limite = false`)
