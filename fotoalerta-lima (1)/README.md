# FotoAlerta Lima

Aplicación Android nativa (Kotlin + Jetpack Compose) pensada para conductores de **inDrive** en Lima y Callao. Funciona en paralelo con inDrive sin leer ni modificar la app de viajes: mantiene alertas por voz (con *audio ducking*) y una notificación fija con 3 botones para reportar cámaras y operativos sin salir de inDrive.

## Arquitectura principal

- `ui/OsmMapView.kt`: Mapa nativo en Jetpack Compose que descarga mosaicos de OpenStreetMap (con respaldo ArcGIS World Street Map, sin API key) con caché en memoria/disco, modo Día/Noche, centrado en Lima `(-12.0464, -77.0428)` si no hay GPS, auto amarillo para la posición del conductor y marcadores diferenciados por tipo (cámara fija/móvil, operativo ATU, bache, accidente, control policial, obra/vía cerrada, tráfico pesado y dudosa).
- `ui/AdminCamerasScreen.kt`: Administrador privado del dueño para buscar direcciones en Lima/Callao, fijar coordenadas por GPS o tocando el mapa y publicar alertas en la nube (`/cameras`) para todos los conductores (con respaldo local JSON).
- `ui/AdminMonetizationScreen.kt` + `ui/LicenseGateScreen.kt`: Lanzamiento con $0 de costo fijo sobre Firebase Spark: prueba gratuita de 5 días (`/users/{uid}/account/trial`), cobro por Yape + WhatsApp, aviso por correo a `negociolisto.click@gmail.com` y buzón en tiempo real (`/driverEvents`) cada vez que un conductor ingresa o reporta pago por Yape, activación de licencias (`/licenses`) y aviso de actualización OTA de APK (`/appConfig/public`).
- `service/DrivingAlertService.kt`: Foreground Service de ubicación (`foregroundServiceType="location"`) con `FusedLocationProviderClient` (actualización cada 1 s, alta precisión, 5 m), cálculo de rumbo entre las dos últimas posiciones si el GPS no lo entrega, WakeLock parcial y notificación persistente `"FotoAlerta activa – avisando de cámaras"`.
- `service/ReportActionReceiver.kt`: Receptor de los botones rápidos de la notificación (`Cámara aquí`, `Operativo ATU aquí`, `Bache aquí`). Guarda el reporte sin abrir FotoAlerta y confirma por voz: *"Gracias, reporte enviado a la comunidad."*
- `voice/VoiceAlertManager.kt`: `TextToSpeech` en `es-PE` (con respaldo `es-MX` y `es-ES`), pitido breve (urgente a <= 200 m, accidentes o límite de velocidad) y `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` para no cortar inDrive.
- `alerts/AlertEngine.kt`: Distancia Haversine, cono frontal de ±60°, velocidad > 5 km/h, avisos a 500 m (configurable 300/500/800 m) y 200 m para cámaras, operativos ATU y peligros viales, además de aviso opcional de límite de velocidad.
- `data/CameraRepository.kt` + `data/LocalCameraStore.kt`: Sincronización en tiempo real con Firestore (`snapshots()`) filtrada a Lima y Callao (`lat -12.30..-11.75`, `lng -77.20..-76.80`), cola automática para subir reportes guardados sin señal, caducidad automática según tipo, límite de 10 reportes diarios y 1 voto por punto por usuario.
- `ui/SettingsWorkModeScreen.kt`: Asistente **Modo Trabajo (inDrive)** de 5 pasos, interruptor de peligros viales, selector de límite de velocidad por voz, estado de licencia y pago por Yape/WhatsApp.

## Permisos Android declarados (`AndroidManifest.xml`)

- `ACCESS_FINE_LOCATION`
- `ACCESS_COARSE_LOCATION`
- `ACCESS_BACKGROUND_LOCATION`
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_LOCATION`
- `POST_NOTIFICATIONS`
- `WAKE_LOCK`

## Cámaras de ejemplo (`cameras-seed.json`)

El archivo `app/src/main/assets/cameras-seed.json` incluye **5 puntos de EJEMPLO** claramente marcados como `"EJEMPLO"` dentro de Lima y Callao. Para usar ubicaciones verificadas:
1. Edita `app/src/main/assets/cameras-seed.json` con tus coordenadas reales dentro de `-12.30..-11.75` y `-77.20..-76.80`.
2. O reporta puntos directamente desde la app para guardarlos en Firestore.

## Firebase Firestore y Autenticación

La app está conectada al proyecto Firebase configurado en `app/google-services.json` y `app/src/main/res/values/firebase_applet_config.xml`, con reglas de seguridad en `firestore.rules` y autenticación con Google Sign-In mediante Jetpack Credential Manager.

## Burbuja flotante opcional (`SYSTEM_ALERT_WINDOW`) — Versión futura

Para una versión futura con botón flotante sobre inDrive:
1. Declarar `<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />` en `AndroidManifest.xml`.
2. Solicitar autorización al usuario con `Settings.ACTION_MANAGE_OVERLAY_PERMISSION`.
3. Añadir una vista `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` gestionada desde `DrivingAlertService` para mostrar un botón compacto de reporte rápido.
*(Nota: Google Play aplica revisión estricta a `SYSTEM_ALERT_WINDOW`; los botones de la notificación fija ya permiten reportar sin salir de inDrive sin permisos invasivos).*

## Compilación en Android (Gradle)

```bash
./gradlew :app:assembleDebug
```
