# Sutran JSON Interceptor (Android APK)

Aplicación Android que abre `https://alertasviales.sutran.gob.pe/` (o cualquier otra URL) dentro de un `WebView` real, intercepta las respuestas JSON que la propia página recibe de su API (`fetch` y `XMLHttpRequest`) y las envía automáticamente a **Telegram** (como archivo `.json`) y/o a un **Webhook**.

## Cómo generar el archivo `.apk`

### Opción 1: Sin instalar nada (GitHub Actions - Recomendado)
1. Sube la carpeta `sutran-json-apk` a un repositorio en GitHub.
2. Ve a la pestaña **Actions** en GitHub y ejecuta el workflow **Build Android APK** (o se ejecutará automáticamente al hacer `push`).
3. Al finalizar (~2 minutos), descarga el archivo `sutran-json-interceptor-apk` desde **Artifacts** e instala `app-debug.apk` en tu celular Android.

### Opción 2: Localmente con Android Studio
1. Abre la carpeta `sutran-json-apk` en **Android Studio**.
2. Espera a que sincronice Gradle.
3. Ve a **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. El APK quedará en `app/build/outputs/apk/debug/app-debug.apk`.

## Cómo usar la app en el celular
1. Al abrirla, cargará automáticamente `https://alertasviales.sutran.gob.pe/`.
2. Toca **Envío** para configurar:
   - **Telegram Bot Token** y **Chat ID** (te enviará cada JSON capturado como archivo `.json` a tu Telegram).
   - **Webhook URL** (opcional, enviará un `POST` con el JSON capturado).
3. Activa **Enviar automáticamente cada JSON capturado** y toca **Guardar configuración**.
4. Cada vez que la página reciba un JSON de su API, aparecerá en el registro inferior y se enviará automáticamente.
