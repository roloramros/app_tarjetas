# Design Spec — Pantalla de licencia con círculo de días y solicitud por WhatsApp

## Contexto y Objetivo
La aplicación LimiTx requiere una pantalla de gestión de licencia unificada. Actualmente existe una versión básica de `SubscriptionExpiredActivity`. El objetivo es rediseñarla para que funcione tanto como visualizador de estado (cuando la licencia es vigente) como pantalla de bloqueo (cuando ha expirado), permitiendo además solicitar la renovación enviando un comprobante de transferencia por WhatsApp.

## Arquitectura de la Pantalla

### 1. Dualidad de Estados
La `SubscriptionExpiredActivity` determinará su comportamiento al arrancar consultando `SessionManager.isSubscriptionValid()`:

- **Modo Vigente**: 
    - Muestra un círculo de progreso con los días restantes.
    - Calcula el color del progreso dinámicamente (Verde > 15, Azul > 10, Naranja > 5, Rojo <= 5).
    - Permite navegación hacia atrás.
- **Modo Vencida**:
    - Oculta el círculo de progreso.
    - Muestra un mensaje de error y un botón de "Cerrar Sesión".
    - Bloquea el botón físico "Atrás".

### 2. Flujo de Renovación (WhatsApp)
- **Diálogo de Solicitud**: Un `MaterialAlertDialog` personalizado que muestra el número de tarjeta para la transferencia.
- **Carga de Captura**: Integración con la galería del sistema para seleccionar el comprobante.
- **Integración con WhatsApp**: 
    - Genera un mensaje predefinido con el nombre del usuario.
    - Adjunta la imagen seleccionada.
    - Provee un fallback a WhatsApp Web si la app no está instalada.

## Cambios en Componentes

### Android (Java)
- **SubscriptionExpiredActivity.java**: Implementación de la lógica de renderizado dual, manejo de permisos de medios (API 33+), y envío de intención a WhatsApp.
- **MainActivity.java**: Manejo del evento de navegación en el menú lateral y redirección en `checkSubscription`.
- **LoginActivity.java**: Redirección inicial tras login si la licencia está vencida.

### Layouts y Recursos (XML)
- **activity_subscription_expired.xml**: Rediseño con `CoordinatorLayout` y `NestedScrollView`.
- **dialog_renovacion_licencia.xml**: Nuevo layout para el diálogo de transferencia.
- **nav_menu.xml**: Inclusión del ítem "Mi Licencia".
- **Drawables**: Creación de `circle_track.xml`, `circle_progress.xml` y `bg_badge_estado.xml`.

## Estrategia de Pruebas y Validación
1. **Validación Visual**: Confirmar que el círculo de progreso muestra los días correctos y cambia de color según la proximidad al vencimiento.
2. **Prueba de Bloqueo**: Verificar que en modo vencido, el usuario no puede regresar a `MainActivity`.
3. **Interacción con WhatsApp**: Validar que el mensaje generado incluye el nombre de usuario correcto y que la imagen se adjunta satisfactoriamente (si la app está instalada).
4. **Permisos**: Probar la solicitud de permisos de galería en diferentes versiones de Android (especialmente Android 13+).

## Archivos Afectados
- `app/src/main/java/com/codram/limitx/SubscriptionExpiredActivity.java`
- `app/src/main/res/layout/activity_subscription_expired.xml`
- `app/src/main/res/layout/dialog_renovacion_licencia.xml`
- `app/src/main/res/menu/nav_menu.xml`
- `app/src/main/java/com/codram/limitx/MainActivity.java`
- `app/src/main/java/com/codram/limitx/LoginActivity.java`
- `app/src/main/AndroidManifest.xml`
