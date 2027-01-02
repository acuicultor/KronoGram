<p align="center">
  <img src="docs/kronogram_banner.jpg" alt="KronoGram Banner" width="760" />
</p>

<h1 align="center">KronoGram</h1>

<p align="center">
  <strong>Tu cliente de Telegram para Android más privado, personalizable y cómodo</strong>
</p>

<p align="center">
  <strong>🇪🇸 Español</strong> &nbsp;·&nbsp; <a href="README.en.md">🇬🇧 English</a>
</p>

<p align="center">
  <a href="https://github.com/acuicultor/KronoGram/releases/latest">
    <img src="https://img.shields.io/badge/Descargar_%C3%BAltima_versi%C3%B3n_(APK)-GitHub_Releases-00B4D8?style=for-the-badge&logo=android&logoColor=white" alt="Descargar última versión (APK)" height="46" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Plataforma-Android%207.0%2B-00E5FF?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Versi%C3%B3n-1.2.2%20%C2%B7%20TG%2013.5.0-0284C7?style=for-the-badge" alt="Versión 1.2.2 · TG 13.5.0" />
  <a href="https://t.me/KronoGramSupport">
    <img src="https://img.shields.io/badge/Soporte%20Telegram-%40KronoGramSupport-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Grupo de soporte en Telegram" />
  </a>
  <img src="https://img.shields.io/badge/Google%20Play-Pr%C3%B3ximamente-1E293B?style=for-the-badge&logo=google-play&logoColor=00E5FF" alt="Próximamente en Google Play" />
  <img src="https://img.shields.io/badge/Licencia-GPLv2-0F172A?style=for-the-badge" alt="Licencia GPLv2" />
</p>

<p align="center">
  <a href="#capturas-de-pantalla">Capturas</a> ·
  <a href="#características-principales">Características</a> ·
  <a href="#compilación-desde-el-código-fuente">Compilación</a> ·
  <a href="#soporte-y-comunidad">Soporte</a> ·
  <a href="#créditos">Créditos</a> ·
  <a href="#política-de-privacidad-y-licencia">Licencia</a>
</p>

---

**KronoGram** es un cliente de Android basado en el código fuente oficial de **Telegram**. Conserva toda su velocidad y estabilidad, añadiendo **Privacy Shield, Asesor de Batería y Rendimiento, Ghost Mode Pro, Bóveda Oculta 2.0, efectos Liquid Glass, estudio de temas, reglas de automatización local, asistente IA offline (.gguf) y multimodal, transcripción de voz offline, monitor DC en tiempo real y copias cifradas**.

## Capturas de pantalla

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_chat_list_liquid_glass.png" alt="Lista de chats con pestañas de iconos y Liquid Glass" width="195" /><br />
      <sub><strong>Lista de chats &amp; Liquid Glass</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/02_kronogram_settings.png" alt="Ajustes de KronoGram y actualizador integrado" width="195" /><br />
      <sub><strong>Ajustes de KronoGram</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/03_appearance_liquid_glass.png" alt="Selector de motor Liquid Glass y Acento Monet" width="195" /><br />
      <sub><strong>Liquid Glass &amp; Monet</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_ai_assistant_summary.png" alt="Asistente IA resumiendo mensajes sin leer" width="195" /><br />
      <sub><strong>Asistente IA en chat</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/05_theme_studio.png" alt="Estudio de Temas con vista previa en vivo" width="195" /><br />
      <sub><strong>Estudio de Temas</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/06_theme_studio_menu.png" alt="Herramientas avanzadas del Editor de Temas" width="195" /><br />
      <sub><strong>Editor Flotante &amp; .attheme</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/07_privacy_zero_telemetry.png" alt="Cero telemetría y bloqueo de rastreadores" width="195" /><br />
      <sub><strong>Cero Telemetría</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/08_hidden_vault.png" alt="Bóveda Oculta de chats y carpetas" width="195" /><br />
      <sub><strong>Bóveda Oculta</strong></sub>
    </td>
  </tr>
</table>

---

## Características principales

### Privacidad, Shield y Bóveda 2.0
- **Privacy Shield:** Panel de auditoría con puntuación de privacidad en vivo, contadores locales de bloqueo (telemetría, rastreadores URL, anuncios y pushes) y resumen del enrutado SOCKS5/IA.
- **Modo Fantasma Pro:** Actívalo en un toque o por separado (no marcar mensajes/historias como leídos, bloquear lectura en notas de voz/videomensajes, ocultar «escribiendo...» y estado en línea), con **marcado al responder**, **desconexión automática tras enviar**, **lista de excepciones por chat** (lista blanca o negra) y acción manual de *Marcar como leído*.
- **Modo Público y Tile Rápido:** Desactiva previsualizaciones, nombres/avatares en chats y activa protección extra contra miradas curiosas al instante desde los ajustes o desde el **Tile nativo en los Ajustes Rápidos de Android** (protegido contra desactivación con pantalla bloqueada y respetando el bloqueo de ajustes de privacidad).
- **Bóveda Oculta 2.0:** Oculta chats, carpetas y foros tras un gesto discreto (mantén pulsado *KronoGram*) con Biometría, PIN o Contraseña, **PIN señuelo** (abre un entorno vacío), **PIN de pánico** (cierre/borrado de emergencia sincronizado en todas las cuentas activas), **bloqueo dedicado para los Ajustes de Privacidad**, auto-bloqueo, bloqueo de capturas y silencio de notificaciones.
- **Archivo Anti-Borrado persistente, predescarga multimedia y diff de ediciones:** Guarda de forma duradera en SQLite los mensajes eliminados por otros —con soporte reforzado para **fotos en grupos, mensajes con temporizador de autoeliminación y temas de foros (*topics*)** persistentes frente a sincronizaciones— (con **visor dedicado de eliminados**, protección contra capturas cuando la privacidad está activa, bloqueo de apertura directa de instaladores/ejecutables, exportación/limpieza y **autoborrado programable** cada `1 día–3 meses` para entradas completas o solo archivos multimedia; excluyendo siempre Chats Secretos, Bóveda Oculta y chats bloqueados con PIN), incluye **predescarga multimedia configurable** (solo Wi-Fi por defecto o Wi-Fi y datos móviles; selección granular por tipo de chat —privados, grupos/supergrupos, canales y bots—, tipo de multimedia y tamaño máximo de archivo `5–50 MB` u opción de **tamaño ilimitado con Wi-Fi**) con **copia aislada autopodada (250 MB / 1 GB en modo ilimitado Wi-Fi)** y apertura directa desde el propio chat incluso tras vaciar la caché, conserva el **historial visual con diferencias (diff)** de mensajes editados y desancla mensajes localmente de forma persistente aunque otros los vuelvan a fijar.
- **Multimedia sin restricciones, inicio seguro y discreción:** Reabre fotos, vídeos y audios de 1 sola vista sin límite, omite restricciones de capturas/copia/reenvío, inicia sesión cómodamente mediante **código QR o Passkey** (con **guía integrada para gestores compatibles con apps privilegiadas** como Bitwarden o KeePassDX, acceso directo a los ajustes del gestor y **copia en un toque del JSON de app privilegiada**), oculta tu número de teléfono, bloquea chats secretos y exige confirmación antes de llamar.

### Cero Telemetría, Red DC y Mapas Privados
- **Cero Telemetría en un toque:** Bloquea telemetría interna de Telegram, Firebase Analytics, mensajes/vídeos patrocinados, parámetros de rastreo en enlaces (`utm_*`, `fbclid`, `gclid`, etc.) y permite desactivar Google Push (FCM).
- **Monitor de Latencia DC y Conexión:** Consulta el datacenter de tu cuenta, el estado real del socket MTProto, el tipo de transporte/proxy activo y mide la **latencia TCP 443 real hacia los DC 1–5**.
- **Mapas con OpenStreetMap:** Visualiza y comparte ubicaciones con mosaicos de OpenStreetMap, caché local en disco, soporte de proxy SOCKS5 y modo oscuro, sin depender de Google Maps.

### Apariencia y Temas
- **Liquid Glass y Frosted Glass:** Efectos de cristal translúcido o refracción configurables por barra (Ajustes, Búsqueda, Barra inferior y Chats) o desactivables para ahorrar batería.
- **Estudio de Temas y Editor Flotante:** Crea o clona temas `.attheme` con vista previa en vivo, selector HSV/HEX/RGBA, contraste WCAG, deshacer/rehacer y burbuja flotante sobre cualquier pantalla.
- **Temas Monet y Acento dinámico:** Temas *Monet Light*, *Dark* y *AMOLED* con actualización en vivo en Android 12+, más interruptor de **Acento Monet** aplicable sobre cualquier tema.
- **Estilos, emojis y limpieza UI:** Cambia entre **Material You**, **iOS** y **Clásico**, elige entre 6 iconos adaptativos rediseñados a escala completa, instala packs de **emojis intercambiables** (Apple, Sistema, Blobmoji, Twemoji, OpenMoji), ajusta el tamaño de stickers (`50%–100%`), personaliza botones del chat (incluyendo el **botón configurable al escribir**: menú de acciones `⋮` con vista previa de enlaces, traducción saliente rápida, buscar/reemplazar con Regex y adjuntar, solo botón de adjuntar o comportamiento estándar) y accesos rápidos, oculta las pestañas de **Contactos y Noticias** (desde Ajustes o manteniendo pulsada la pestaña en la barra inferior), Historias, los **botones flotantes de cámara de Historias / Nuevo Mensaje** y los **estados emoji y estrellas Premium**, muestra ID/DC en perfiles y disfruta de **16 idiomas**.

### Chats, Automatización, Cámara y Multimedia
- **Carpetas personalizables:** Iconos propios, 5 estilos de indicador, scroll infinito, carpetas locales *Favoritos* y *No leídos*, contadores exactos de chats sin leer sincronizados con carpetas virtuales, Bóveda Oculta y Modo Fantasma, **«Marcar carpeta como leída»** con confirmación configurable y casilla *«No volver a preguntar»*, ocultar pestaña «Todos», ordenar no leídos primero y orden persistente frente a sincronizaciones.
- **Reglas Krono (Automatización Local):** Crea reglas locales por palabras clave o expresiones regulares (o usa plantillas integradas) por alcance (*Todos*, *Grupos*, *Canales*, *Privados*) para **silenciar notificaciones**, **marcar como leído** o **registrar avisos destacados**, omitiendo siempre Chats Secretos, la Bóveda Oculta y chats bloqueados con PIN.
- **Filtros 2.0, exportación y productividad:** **Filtros Regex de contenido 2.0** con plantillas predefinidas y copia/pegado de reglas al portapapeles, **exportador local de chats** (`.html`, `.md`, `.json` y `.txt`, con limpieza automática tras 24 h), **reenvío avanzado en un paso** (sin cita o sin pie de foto), deslizamiento/doble toque configurables, detalles extendidos con fecha estimada de registro, confirmaciones anti-accidentes, anclados ilimitados, **hasta 8 cuentas simultáneas sin Telegram Premium** (configurable en Ajustes de KronoGram), «Borrar para todos» por defecto, hora con segundos e «Ir al primer mensaje».
- **Asesor de Batería y Rendimiento:** Panel guiado en los ajustes de KronoGram que lee localmente la RAM, clase de rendimiento, nivel/estado de batería y temperatura/estado térmico del dispositivo (sin permisos extra) para auditar efectos Glass, reproducción automática multimedia, animaciones y aceleradores de velocidad. Incluye **perfiles en un toque** (*Máxima batería*, *Equilibrado*, *Calidad visual* y *Recomendado para tu dispositivo*), **correcciones individuales en un toque**, **deshacer al instante** y **alertas sutiles opcionales de alto consumo** (incluidas en copias de seguridad y restauración).
- **Velocidad, rendimiento, Audio y Cámara Pro:** Acelerador de **descargas y subidas** sin Premium (*Rápido / Extremo*) con ajuste adaptativo, selector manual de clase de rendimiento, grabación de notas de voz reforzada frente a bloqueos con validación de borradores de audio, editor de fotos con alineación precisa en *Live Photos*, interruptor opcional para evitar copias duplicadas en la galería al enviar o usar la cámara interna, controles **Camera2** (cámara por defecto para videomensajes, **Flash frontal de relleno Pro** cálido o brillante con intensidad ajustable, lente gran angular, estabilización OIS/EIS y calidad de fotos), velocidad rápida en vídeo (`0.5x–2x`), nombres originales de archivo, limpiador de caché y **actualizador integrado** vía GitHub Releases con comprobación automática programable, visor de changelog de la versión actual, notificaciones del sistema, diálogo de progreso rediseñado y verificación SHA-256.

### Asistente IA, Voz Offline y Traducción 2.0
- **Asistente IA 2.0 (Offline GGUF, LAN y nube BYOK):** Ejecuta **modelos `.gguf` 100 % offline en el dispositivo** (descargables bajo demanda o importados localmente), descubre automáticamente servidores **Ollama / LM Studio / llama.cpp** en red local o conéctate con tu clave API a **Groq**, **Google Gemini**, **OpenRouter**, **Mistral** o cualquier endpoint OpenAI. Incluye **chat de seguimiento multi-turno**, **Resumen IA diario de chats no leídos**, **análisis de imágenes** (describir, OCR + traducción o preguntas libres) y **lectura directa de PDFs y documentos de texto plano**. Claves cifradas localmente y bloqueo estricto en Chats Secretos, Bóveda Oculta y chats bloqueados con PIN.
- **Krono Voice 2.0 (Vosk + Caché):** Convierte notas de voz y videomensajes 100 % offline mediante **Vosk** (8 idiomas), disfruta de **autotranscripción offline de notas cortas (<= 30 s)**, **caché LRU local persistente** para resultados instantáneos y acción en un toque **Transcribir y resumir (IA)**.
- **Traducción 2.0 gratuita:** Traduce chats completos y **mensajes antes de enviar** (con memoria de idioma por chat), **modo dual** (original + traducción), **glosario de términos protegidos** para no traducir marcas o nombres, caché local y proxy SOCKS5 con **Google**, **Yandex**, **Lingva** o **Telegram** (sin redirecciones silenciosas a Google si falla un motor privado).

### Copias de Seguridad v4 y Notificaciones
- **Copia de seguridad v4 y cifrada:** Guarda y restaura ajustes, reglas, glosario, carpetas, temas `.attheme`, notificaciones y (en copias manuales cifradas con contraseña) la Bóveda Oculta en la nube de Telegram (`@KronoGramCloudBot`), en *Mensajes Guardados* o en archivos `.kronogram` locales con **cifrado AES-256-GCM con contraseña** (obligatorio al incluir la Bóveda; las copias automáticas sin cifrar omiten la Bóveda por seguridad). Nunca exporta sesiones, claves API, PIN ni credenciales embebidas en URLs personalizadas de IA, invalida limpiamente las cachés locales (incluidas las de Reglas Krono) al restaurar o restablecer y excluye datos sensibles de Android Auto Backup.
- **Notificaciones fiables y Android Auto:** Servicio anti-cierre para capas OEM agresivas, conexión push MTProto en segundo plano, centro de diagnóstico Push integrado y soporte nativo para **Android Auto**.

---

## Compilación desde el código fuente

<details>
<summary><strong>Ver requisitos e instrucciones de compilación (para desarrolladores)</strong></summary>

<br />

Por seguridad, el repositorio no incluye credenciales de Telegram (`API_ID` / `API_HASH`), `google-services.json` ni certificados de firma.

**Requisitos:** JDK 25 (gestionado automáticamente por toolchain, bytecode compatible con Java 21) · Android SDK API 36 (`minSdk 24`, `targetSdk 36`) · Gradle 9.3.1 (`./gradlew`) · AGP 9.1.1.

1. **Credenciales de Telegram (obligatorias para iniciar sesión):**
   Consigue tu `App api_id` y `App api_hash` en [my.telegram.org](https://my.telegram.org) y configúralos en `secrets.properties` (a partir de `secrets.properties.example`) o como variables de entorno:
   ```properties
   TELEGRAM_API_ID=12345678
   TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
   ```
2. **Firebase / FCM (opcional):**
   El proyecto compila sin `app/google-services.json` usando el push MTProto propio. Si quieres FCM, coloca tu `google-services.json` en `app/google-services.json` (consulta `app/google-services.json.example`).
3. **Compilar Debug (genera APKs `arm64-v8a`, `armeabi-v7a` y `universal`):**
   ```bash
   ./gradlew assembleDebug
   ```
   *(Añade `-Pabi=arm64-v8a` para compilar una sola arquitectura rápidamente).*
4. **Compilar Release (APK) o Google Play (AAB):**
   ```bash
   KEYSTORE_PATH="/ruta/keystore.jks" STORE_PASSWORD="..." KEY_ALIAS="..." KEY_PASSWORD="..." ./gradlew assembleRelease
   KEYSTORE_PATH="/ruta/keystore.jks" STORE_PASSWORD="..." KEY_ALIAS="..." KEY_PASSWORD="..." ./gradlew bundlePlay
   ```
   Salidas en `app/build/outputs/apk/` y `app/build/outputs/bundle/play/`.

</details>

---

## Soporte y Comunidad

- **Telegram:** [@KronoGramSupport](https://t.me/KronoGramSupport)
- **Incidencias y sugerencias:** [GitHub Issues](https://github.com/acuicultor/KronoGram/issues)
- **Descargas y lanzamientos:** [GitHub Releases](https://github.com/acuicultor/KronoGram/releases)

## Créditos

- **Cliente base:** [Telegram for Android](https://github.com/DrKLO/Telegram)
- **Forks e inspiración:** [Nekogram](https://github.com/Nekogram/Nekogram), [AyuGram](https://github.com/AyuGram/AyuGram4A), [exteraGram](https://github.com/exteraSquad/exteraGram), [Cherrygram](https://github.com/arsLan4k1390/Cherrygram), [OctoGram](https://github.com/OctoGramApp/OctoGram), [OwlGram](https://github.com/OwlGramDev/OwlGram), [NekoX](https://github.com/NekoX-Dev/NekoX), [Telegram FOSS](https://github.com/Telegram-FOSS-Team/Telegram-FOSS) y [Forkgram](https://github.com/Forkgram/TelegramAndroid).
- **Bibliotecas open-source:** [Vosk](https://alphacephei.com/vosk/), [AndroidX Media3](https://github.com/androidx/media), [OpenStreetMap](https://www.openstreetmap.org/), [Lingva Translate](https://github.com/thedaviddelta/lingva-translate), [JLaTeXMath](https://github.com/opencollab/jlatexmath) y [Markwon](https://github.com/noties/Markwon).

## Política de Privacidad y Licencia

- **Política de Privacidad:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md) · [English](PRIVACY_POLICY.en.md) · [Versión web](https://acuicultor.github.io/KronoGram/privacy-policy.html)
- **Licencia:** Software libre bajo **GNU General Public License v2.0 (GPLv2)** — ver [LICENSE](LICENSE).
