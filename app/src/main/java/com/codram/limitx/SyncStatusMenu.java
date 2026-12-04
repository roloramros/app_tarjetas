package com.codram.limitx;

import android.content.Context;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.MenuItem;

import androidx.drawerlayout.widget.DrawerLayout;

import com.codram.limitx.data.SessionManager;
import com.google.android.material.navigation.NavigationView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Muestra bajo "Sincronizar datos" la fecha y hora de la última sincronización exitosa. */
public final class SyncStatusMenu {

    private SyncStatusMenu() {}

    /** Actualiza el texto y lo refresca cada vez que se empieza a abrir el menú lateral. */
    public static void instalar(Context context, DrawerLayout drawerLayout, NavigationView navigationView) {
        actualizar(context, navigationView);
        if (drawerLayout != null) {
            drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
                @Override
                public void onDrawerStateChanged(int newState) {
                    if (newState != DrawerLayout.STATE_IDLE) {
                        actualizar(context, navigationView);
                    }
                }
            });
        }
    }

    public static void actualizar(Context context, NavigationView navigationView) {
        if (navigationView == null) return;
        MenuItem info = navigationView.getMenu().findItem(R.id.nav_sync_info);
        if (info == null) return;

        long ultima = new SessionManager(context).getLastSync();
        String texto;
        if (ultima <= 0) {
            texto = context.getString(R.string.sync_last_never);
        } else {
            String fecha = new SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).format(new Date(ultima));
            texto = context.getString(R.string.sync_last_format, fecha);
        }
        SpannableString pequeno = new SpannableString(texto);
        pequeno.setSpan(new RelativeSizeSpan(0.85f), 0, texto.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        info.setTitle(pequeno);
    }
}
