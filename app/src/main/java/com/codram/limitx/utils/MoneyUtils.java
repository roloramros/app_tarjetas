package com.codram.limitx.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Lectura y formato de montos de dinero.
 *
 * - parse(): acepta tanto "12.50" como "12,50" (teclados en español) y nunca lanza excepción.
 * - format(): muestra 2 decimales en USD y MLC; en CUP solo muestra decimales si hay centavos.
 */
public final class MoneyUtils {

    private MoneyUtils() {}

    /**
     * Convierte el texto escrito por el usuario en un BigDecimal con 2 decimales.
     * Acepta coma o punto como separador decimal y espacios como separador de miles.
     * Devuelve null si el texto está vacío o no es un número válido.
     */
    public static BigDecimal parse(String input) {
        if (input == null) return null;
        String s = input.trim().replace(" ", "").replace(" ", "");
        if (s.isEmpty()) return null;

        int lastComma = s.lastIndexOf(',');
        int lastDot = s.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            // Ambos presentes: el último es el separador decimal, el otro es de miles
            if (lastComma > lastDot) {
                s = s.replace(".", "").replace(',', '.');
            } else {
                s = s.replace(",", "");
            }
        } else if (lastComma >= 0) {
            s = s.replace(',', '.');
        }

        try {
            return new BigDecimal(s).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Monedas que siempre se muestran con centavos. */
    public static boolean usaCentavos(String moneda) {
        return "USD".equalsIgnoreCase(moneda) || "MLC".equalsIgnoreCase(moneda);
    }

    public static String format(double valor, String moneda) {
        return format(BigDecimal.valueOf(valor), moneda);
    }

    public static String format(BigDecimal valor, String moneda) {
        if (valor == null) valor = BigDecimal.ZERO;
        BigDecimal redondeado = valor.setScale(2, RoundingMode.HALF_UP);

        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        DecimalFormatSymbols symbols = df.getDecimalFormatSymbols();
        symbols.setGroupingSeparator(' ');
        df.setDecimalFormatSymbols(symbols);

        boolean tieneCentavos = redondeado.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0;
        if (!usaCentavos(moneda) && !tieneCentavos) {
            df.setMinimumFractionDigits(0);
            df.setMaximumFractionDigits(0);
        }
        df.setRoundingMode(RoundingMode.HALF_UP);
        return df.format(redondeado);
    }
}
