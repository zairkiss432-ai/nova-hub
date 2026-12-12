# NOVA HUB

Plataforma multifunción para Android: IA, entretenimiento, herramientas, navegador y personalización,
con backend propio y panel web de administración.

```
nova-hub/
├── android/   App nativa Android (Kotlin + Jetpack Compose, Android 10+)
├── backend/   API Node.js + SQLite + panel de administración (/admin)
├── docs/branding/   Icono 512 px y gráfico de función para la tienda
└── .github/workflows/build-apk.yml   Compila el APK en GitHub Actions
```

## Estado real del proyecto (léelo primero)

| Parte | Estado |
|---|---|
| Backend + panel admin | **Probado**: `npm test` ejecuta 28 pruebas de integración que pasan. |
| App Android | **Código completo, pero sin compilar todavía.** Se escribió en un entorno sin Android SDK ni acceso a Gradle/Maven, así que nunca se ejecutó el compilador. Es muy probable que el primer build muestre algunos errores menores de Kotlin/Compose que hay que corregir (normalmente imports o firmas). |
| APK | **No incluido**: hay que compilarlo (ver abajo). Un APK no se puede fabricar sin el SDK de Android. |
| Pagos reales | **No integrados.** Premium funciona con códigos de canje generados en el panel. Para cobrar dentro de la app hay que añadir Google Play Billing (requiere cuenta de Play Console). |
| Música | Reproduce con la app abierta; no hay servicio en segundo plano ni notificación de reproducción. |
| Notificaciones | Se consultan cada ~15 min (WorkManager) y al abrir la app; no usan Firebase push. |

## 1. Poner en marcha el backend

Requiere Node 22.5+.

```bash
cd backend
npm install
ADMIN_EMAIL=tu@correo.com ADMIN_PASSWORD='una-clave-larga' npm start
```

- Si no defines `ADMIN_PASSWORD`, se genera una al primer arranque y se imprime **una sola vez** en la consola.
- Panel de administración: `http://localhost:8080/admin/`
- Datos: `backend/data/` (SQLite). En producción monta un volumen persistente (`DATA_DIR`).
- Con Docker: `docker build -t nova-hub-backend backend && docker run -p 8080:8080 -v novadata:/data nova-hub-backend`

### Variables de entorno

| Variable | Para qué |
|---|---|
| `ANTHROPIC_API_KEY` | Usa Claude para chat, textos, traducción y resúmenes (`AI_MODEL` opcional, por defecto `claude-haiku-5-5`). |
| `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL` | Alternativa: cualquier proveedor compatible con la API de OpenAI. Sin nada configurado se usa el endpoint gratuito de Pollinations (calidad y disponibilidad variables). |
| `IMAGE_BASE_URL` | Proveedor de imágenes (por defecto Pollinations). |
| `AI_LIMIT_FREE` / `AI_LIMIT_PREMIUM` | Usos de IA por día (20 / 500). |
| `NEWS_FEEDS` | Feeds RSS separados por coma. |
| `JWT_SECRET`, `PORT`, `DATA_DIR`, `DB_FILE` | Configuración básica. |

**Importante en producción:** publica el backend detrás de **HTTPS** (Render, Railway, Fly.io, un VPS con Caddy/Nginx…).

## 2. Compilar el APK

### Opción A — GitHub Actions (no necesitas instalar nada)
1. Sube esta carpeta a un repositorio de GitHub.
2. En *Settings → Secrets and variables → Actions → Variables* crea `NOVA_API_URL` con la URL de tu backend (`https://…`).
3. Pestaña *Actions → Compilar APK de NOVA HUB → Run workflow*.
4. Descarga el artefacto `NOVA-HUB-apk`: contiene `app-debug.apk` y `app-release.apk` (ambos instalables; el release se firma con la clave debug salvo que definas `NOVA_KEYSTORE`, `NOVA_KEYSTORE_PASSWORD`, `NOVA_KEY_ALIAS`, `NOVA_KEY_PASSWORD`).

### Opción B — Android Studio
Abre la carpeta `android/`, deja que sincronice Gradle y pulsa *Run*. Cambia la URL en `android/gradle.properties` (`novaApiUrl`) o desde la propia app (Perfil → Personalización → Servidor).

> Con una URL `http://` solo se permite tráfico en claro para desarrollo. Con `https://` queda bloqueado el tráfico en claro.

Si el build falla, copia el error y se corrige: lo esperable son detalles menores.

## 3. Qué incluye la app

- **IA** (requiere cuenta): chat, asistente personal, generador de textos, traductor, resumidor (PDF/imagen con OCR en el dispositivo, o texto), generador de imágenes (Premium).
- **Entretenimiento**: tres en raya (minimax), memoria, adivina el número, trivia (preguntas desde el servidor), noticias RSS y curiosidades, reproductor de música y de video.
- **Herramientas**: calculadora científica, conversor de unidades, lector PDF, bloc de notas con sincronización, escáner a PDF con OCR (Premium por defecto), cronómetro/temporizador, administrador de archivos.
- **Internet**: navegador integrado con marcadores, accesos rápidos, buscador y búsqueda con IA.
- **Personalización**: 4 temas, colores de acento, fondo propio, 3 iconos de app intercambiables y widget (los últimos tres, Premium por defecto).
- **Cuenta**: registro/login, foto, cambio de contraseña, historial, sincronización en la nube, eliminar cuenta.
- **Premium**: planes y códigos; sin anuncios; límites de IA mayores.

## 4. Panel de administración (`/admin/`)

Estadísticas · Usuarios (buscar, regalar Premium, suspender, ascender, borrar) · Funciones (activar/desactivar y marcar “solo Premium” sin actualizar la app) · Notificaciones y anuncio global · Planes y códigos Premium · Anuncios propios (con impresiones y clics) · Preguntas de trivia.

## Seguridad

Contraseñas con scrypt, tokens firmados HMAC con expiración, límite de intentos de login/registro, cuentas suspendibles, rutas de admin protegidas por rol, sin backups de Android (`allowBackup=false`). El token se guarda en `SharedPreferences` privadas; para endurecerlo, migra a `EncryptedSharedPreferences`/Keystore.
