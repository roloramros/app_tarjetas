# Design Spec — Licencia offline via JWT claim (`suscripcion_hasta`)

## Contexto y Objetivo
La aplicación LimiTx requiere una forma de verificar la validez de la suscripción del usuario sin depender de una conexión a internet activa. Actualmente, la verificación depende de una llamada al endpoint `/getMe`, lo cual es incompatible con el "Modo 100% offline". El objetivo es incluir la información de la suscripción directamente en el JWT (JSON Web Token) y realizar la validación localmente en el dispositivo Android.

## Arquitectura de Solución

### 1. Backend (FastAPI)
- **Claim de Suscripción**: Se añadirán los campos `suscripcion_activa` (boolean) y `suscripcion_hasta` (ISO 8601 string) al payload del JWT generado durante el login.
- **Duración del Token**: Se ajustará `ACCESS_TOKEN_EXPIRE_MINUTES` a 7 días para permitir el uso offline prolongado sin re-autenticación obligatoria.

### 2. Almacenamiento Local (Android `SessionManager`)
- Se almacenará el timestamp de expiración (`subscription_until`) en `SharedPreferences`.
- Se implementará un método `isSubscriptionValid()` que compare el tiempo actual del sistema con el timestamp guardado.

### 3. Extracción de Datos (Android `LoginActivity`)
- Se implementará un decodificador de JWT manual (Base64url + JSONObject) para extraer los claims sin añadir librerías externas pesadas.
- Tras el login, se persistirán los claims de suscripción inmediatamente.

### 4. Control de Acceso y UI
- **SubscriptionExpiredActivity**: Una nueva actividad bloqueante que se mostrará si la suscripción ha vencido. Solo permitirá al usuario cerrar sesión.
- **Guardia de Inicio**: Tanto `LoginActivity` (al arrancar con token) como `MainActivity` (en `onResume`) verificarán la validez local de la suscripción.

## Detalle de Componentes

### API (Python)
- **utils.py**: Actualizar `ACCESS_TOKEN_EXPIRE_MINUTES`.
- **main.py**: Modificar endpoint `POST /login` para incluir claims.

### Android (Java)
- **SessionManager.java**: Métodos `saveSubscriptionUntil`, `getSubscriptionUntil` e `isSubscriptionValid`.
- **LoginActivity.java**: Método `extraerYGuardarClaimsJwt` y lógica de redirección en `onCreate`.
- **MainActivity.java**: Refactorización de `checkSubscription` para usar `SessionManager.isSubscriptionValid()`.
- **SubscriptionExpiredActivity.java**: UI de bloqueo con fecha de expiración y botón de logout.

## Estrategia de Pruebas y Validación
1. **Validación del JWT**: Decodificar un token generado por el backend (vía Postman o similar) para confirmar la presencia de `suscripcion_hasta`.
2. **Prueba de Expiración**: Forzar manualmente una fecha pasada en `SharedPreferences` y verificar que la app redirige a `SubscriptionExpiredActivity`.
3. **Prueba Offline**: Iniciar la app sin red y confirmar que el acceso se permite (si es vigente) o se bloquea (si venció) sin errores de API.
4. **Validación de UI**: Confirmar que la fecha de expiración se muestra correctamente formateada en la pantalla de bloqueo.
