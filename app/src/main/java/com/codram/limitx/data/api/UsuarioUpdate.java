package com.codram.limitx.data.api;

public class UsuarioUpdate {
    private String nombre;
    private String password;
    private Boolean suscripcion_activa;
    private String suscripcion_hasta;

    public UsuarioUpdate(String nombre, String password, Boolean suscripcion_activa, String suscripcion_hasta) {
        this.nombre = nombre;
        this.password = password;
        this.suscripcion_activa = suscripcion_activa;
        this.suscripcion_hasta = suscripcion_hasta;
    }

    // Getters and Setters
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public Boolean getSuscripcion_activa() { return suscripcion_activa; }
    public void setSuscripcion_activa(Boolean suscripcion_activa) { this.suscripcion_activa = suscripcion_activa; }

    public String getSuscripcion_hasta() { return suscripcion_hasta; }
    public void setSuscripcion_hasta(String suscripcion_hasta) { this.suscripcion_hasta = suscripcion_hasta; }
}
