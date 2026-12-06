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
  <img src="https://img.shields.io/badge/Versi%C3%B3n-1.0.1%20%C2%B7%20TG%2013.2.2-0284C7?style=for-the-badge" alt="Versión 1.0.1 · TG 13.2.2" />
  <a href="https://t.me/KronoGramSupport">
    <img src="https://img.shields.io/badge/Soporte%20Telegram-%40KronoGramSupport-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Grupo de soporte en Telegram" />
  </a>
  <img src="https://img.shields.io/badge/Google%20Play-Pr%C3%B3ximamente-1E293B?style=for-the-badge&logo=google-play&logoColor=00E5FF" alt="Próximamente en Google Play" />
  <img src="https://img.shields.io/badge/Licencia-GPLv2-0F172A?style=for-the-badge" alt="Licencia GPLv2" />
</p>

---

## ¿Qué es KronoGram?

**KronoGram** es un cliente de mensajería para Android basado en el código fuente oficial de **Telegram**. Mantiene toda la velocidad, estabilidad y compatibilidad de Telegram, pero añade un conjunto completo de herramientas enfocadas en **privacidad avanzada, bóveda oculta, motor visual Liquid Glass, editor de temas integrado, asistente de IA con tu propia clave API, transcripción de voz offline, copias de seguridad portables en la nube y productividad diaria**.

---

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

## Tabla de contenidos

- [Capturas de pantalla](#capturas-de-pantalla)
- [Privacidad, Modo Fantasma y Bóveda Oculta](#privacidad-modo-fantasma-y-bóveda-oculta)
- [Cero Telemetría, Sin Anuncios y Mapas Privados](#cero-telemetría-sin-anuncios-y-mapas-privados)
- [Diseño, Apariencia y Personalización](#diseño-apariencia-y-personalización)
- [Chats, Carpetas, Gestos y Almacenamiento](#chats-carpetas-gestos-y-almacenamiento)
- [Asistente IA, Transcripción de Voz Offline y Traducción Gratuita](#asistente-ia-transcripción-de-voz-offline-y-traducción-gratuita)
- [Copia de Seguridad en la Nube y Local](#copia-de-seguridad-en-la-nube-y-local)
- [Notificaciones Fiables y Diagnóstico Push](#notificaciones-fiables-y-diagnóstico-push)
- [Compilación desde el código fuente](#compilación-desde-el-código-fuente)
- [Soporte y Comunidad](#soporte-y-comunidad)
- [Créditos y Agradecimientos](#créditos-y-agradecimientos)
- [Licencia](#licencia)

---

## Características principales

### Privacidad, Modo Fantasma y Bóveda Oculta

- **Modo Fantasma completo:** Actívalo con un solo toque (guardando y restaurando tus preferencias individuales al desactivarlo) o configura cada opción por separado:
  - **No marcar mensajes como leídos** (con control local de lectura, sin enviar confirmación de apertura en multimedia efímera y con opción manual **«Marcar como leído»** en el menú `⋮` del chat sin desactivar el Modo Fantasma global).
  - **No marcar historias como vistas.**
  - **Ocultar el estado «escribiendo...».**
  - **Ocultar el estado «en línea».**
- **Bóveda de Chats y Carpetas Ocultas:**
  - Oculta chats individuales (manteniendo pulsado o con selección múltiple) y carpetas completas (manteniendo pulsada su pestaña).
  - **Acceso rápido y discreto:** Mantén pulsado el título **«KronoGram»** en la barra superior de chats o accede desde *Ajustes de KronoGram*.
  - **Protección multicapa, endurecimiento criptográfico y reautenticación estricta:** Elige entre **Biometría** (huella/rostro), **PIN numérico** (4–8 dígitos), **Contraseña personalizada** o **Biometría + PIN/Contraseña**, almacenados mediante **PBKDF2-HMAC-SHA256 (100 000 iteraciones con sal aleatoria y migración automática desde formatos anteriores)**, con **bloqueo progresivo anti-fuerza bruta** tras intentos fallidos, política **fail-closed** si la biometría deja de estar disponible sin respaldo y reautenticación obligatoria al abrir la bóveda o cambiar su configuración de bloqueo.
  - **Soporte completo para foros (grupos/canales con temas), monoforos y comunidades:** Al abrir un foro desde la bóveda se muestra directamente la lista de temas/carpetas con sus contadores de mensajes sin leer (o sus pestañas de temas si están activadas), además de soporte nativo para canales con mensajes directos, comunidades, Mensajes Guardados y la opción rápida **«Ver como temas»** en el menú de pulsación larga.
  - **Bloqueo de capturas (`FLAG_SECURE`) y auto-bloqueo integral:** Impide automáticamente capturas de pantalla, oculta el contenido en aplicaciones recientes y exige reautenticación al volver de segundo plano en la bóveda, en chats ocultos, en **vistas de temas de foros ocultos**, en **comunidades ocultas** y en **hojas del Asistente IA con contenido sensible**, limpiando además el portapapeles/caché sensible al bloquearse.
  - **Control total y endurecimiento Android 15/16:** Opción para silenciar notificaciones y previsualizaciones de chats/carpetas ocultos, ocultar los chats pertenecientes a carpetas ocultas en todas partes (incluyendo «Todos» y la búsqueda), bloquear automáticamente la bóveda al salir de la aplicación, servicios internos aislados (`exported="false"`) y compatibilidad nativa con páginas de memoria de 16 KB en `arm64-v8a`.
- **Anti-borrado de mensajes:** Conserva localmente en tu dispositivo los mensajes eliminados por otras personas mostrándolos con un indicador de eliminado, con opción para excluir canales (activada por defecto).
- **Historial de ediciones local:** Guarda automáticamente las versiones anteriores de los mensajes editados en una base de datos local aislada para consultarlos desde el menú contextual del mensaje *(desactivado por defecto)*.
- **Multimedia de 1 sola vista sin límite:** Vuelve a abrir fotos, vídeos, notas de voz y videomensajes efímeros tantas veces como necesites, con una opción dedicada para permitir capturas de pantalla y guardarlos en la galería.
- **Omitir restricciones en chats y canales:** Permite realizar capturas de pantalla, grabación de pantalla, copiar texto, guardar archivos y reenviar contenido en canales, chats, historias y chats secretos con protección contra reenvío.
- **Discreción en pantalla y controles adicionales:**
  - Oculta tu número de teléfono en Ajustes, Cajón lateral y Perfil.
  - Oculta nombres y avatares en la lista principal de chats cuando estés acompañado.
  - Bloquea la creación y aceptación de chats secretos.
  - **Confirmar antes de llamar:** Solicita confirmación previa antes de iniciar llamadas de voz o vídeo 1 a 1 para evitar toques accidentales *(desactivado por defecto)*.

---

### Cero Telemetría, Sin Anuncios y Mapas Privados

- **Acción rápida *Cero Telemetría* (*Activar todo / Desactivar todo*)** y controles 100% independientes para cada protección:
  - **Bloquear telemetría interna de Telegram:** Detiene envíos de `appLog`, estadísticas de dispositivo y *install referrer*.
  - **Desactivar Firebase Analytics:** Deshabilita en tiempo de ejecución la analítica y la recopilación del ID de publicidad.
  - **Bloquear anuncios y métricas patrocinadas:** Oculta mensajes y vídeos patrocinados en canales y evita registrar métricas de impresiones o clics.
  - **Limpiar rastreadores en enlaces:** Elimina automáticamente parámetros de seguimiento (`utm_*`, `fbclid`, `gclid`, `igshid`, `si`, etc.) antes de abrir cualquier URL.
  - **Desactivar Google Push (FCM):** Permite prescindir del servicio Push de Google y usar el servicio propio en segundo plano.
- **Mapas privados con OpenStreetMap:** Proveedor nativo de mapas integrado mediante mosaicos de OpenStreetMap (`tile.openstreetmap.org`) con soporte de modo oscuro, marcadores y ubicación sin depender de claves de Google Maps.

---

### Diseño, Apariencia y Personalización

- **Motor Visual Liquid Glass y Frosted Glass (`GlassEngine`):**
  - **Tres modos seleccionables:** **Liquid Glass** (refracción y brillo especular en tiempo real en Android 13+, con modo especular optimizado en versiones anteriores), **Frosted Glass** (desenfoque esmerilado translúcido) o **Desactivado** para máximo ahorro de batería.
  - **Control independiente por componente:** Activa o desactiva el efecto cristal por separado en la **Barra de Ajustes**, **Barras de búsqueda**, **Barra inferior** y **Barras de chat**, sincronizado automáticamente con el modo de ahorro de energía (`LiteMode`) de Telegram.
- **Editor de Temas de KronoGram (Estudio de Temas + Editor Flotante en vivo):**
  - Integrado directamente en *Ajustes de KronoGram → Apariencia → Editor de temas*, con **clonado seguro** de temas de fábrica para evitar dañar los temas integrados.
  - **Más de 860 claves de color con descripciones naturales en 16 variantes locales** (mostradas en 2 líneas sin recortes, badge `#HEX` y opción para mostrar u ocultar los nombres técnicos de clave).
  - **Estudio a pantalla completa:** Tarjeta de vista previa en vivo, filtros por categoría (*Todo*, *Modificadas*, *Barra superior*, *Lista de chats*, *Burbujas*, *Ventanas*, *Diálogos*, etc.) y búsqueda instantánea.
  - **Selector de color avanzado:** Rueda HSV, deslizadores de brillo y opacidad, entrada directa **HEX y RGBA**, botones rápidos de **Copiar / Pegar HEX**, **indicador de contraste WCAG** en tiempo real, paleta de **colores del tema** y **colores recientes**, con barra fija de confirmación (*Cancelar / Aplicar*).
  - **Herramientas avanzadas de edición:** **Deshacer / Rehacer** (hasta 50 pasos individuales o en lote), **Generador de acento armónico**, interruptor directo de **Acento Monet automático**, **Buscar y reemplazar color** (exacto o por similitud), selector de fondo de pantalla y gestión completa de archivos `.attheme` (**importar, exportar, duplicar, renombrar, restablecer y eliminar**).
  - **Editor Flotante en vivo:** Burbuja minimizable para ajustar y previsualizar colores directamente sobre cualquier pantalla real de la aplicación.
- **Temas Monet (Material You) con actualización en vivo y Acento Monet dinámico:**
  - Elige entre *Monet Light*, *Monet Dark* y *Monet AMOLED* (negro puro ideal para pantallas OLED). En Android 12+ detectan automáticamente los cambios de fondo o acento del sistema y refrescan la paleta en caliente **sin tener que cerrar KronoGram desde aplicaciones recientes**, con paleta armónica azul pizarra en versiones anteriores y armonización de colores en avatares.
  - **Acento Monet dinámico para cualquier tema:** Activa el interruptor en *Ajustes de KronoGram → Apariencia* (o en el menú del *Estudio de Temas*) para aplicar y actualizar automáticamente el acento Material You del sistema sobre **cualquier tema integrado o creado/importado por el usuario**, de forma no destructiva (sin sobrescribir tu archivo `.attheme`).
- **Tres estilos visuales de interfaz:** Cambia al instante el aspecto general de la aplicación entre:
  - **Material You (Material 3 / Monet):** Tarjetas modernas con bordes redondeados e interruptores Material 3.
  - **Estilo iOS:** Cabeceras centradas, píldoras e interruptores inspirados en Cupertino.
  - **Estilo Clásico:** Lista plana, limpia y sin bordes.
- **Acceso directo a «Explorar temas»:** Pulsar sobre *Temas* en *Ajustes de KronoGram → Apariencia* abre directamente la galería *Explorar temas* para elegir o crear temas al instante.
- **Ocultar la pestaña «Contactos» en la barra inferior:** Desactiva la pestaña de Contactos desde *Ajustes de KronoGram → Apariencia* o manteniendo pulsada directamente la pestaña en la barra inferior para una navegación más limpia.
- **Ocultar Historias y mostrar ID / Datacenter (DC):** Oculta la barra de historias en la lista de chats y muestra el ID numérico y centro de datos (DC) en perfiles de usuarios, grupos y canales con copia al portapapeles con un toque *(desactivados por defecto)*.
- **Animación suave de pantalla de inicio:** Activa o desactiva la transición fluida de apertura desde Apariencia.
- **Quitar efecto marquee en títulos:** Detiene el desplazamiento horizontal continuo en títulos largos de cabeceras y visor multimedia.
- **Iconos adaptativos de KronoGram:** Selecciona entre varios iconos de aplicación exclusivos (*Predeterminado*, *Vintage*, *Aqua*, *Premium*, *Turbo* y *Nox*), compatibles con iconos adaptativos y temáticos monocromáticos de Android.
- **Interfaz multilingüe completa (16 variantes locales):** Ajustes de KronoGram, Bóveda Oculta, Copia de Seguridad, Servicio Persistente, Editor de Temas, diálogos secundarios y avisos toast traducidos al 100% de forma nativa a **Español, Inglés, Ruso, Chino (Simplificado y Tradicional), Italiano, Francés, Portugués (y Portugués de Brasil), Alemán, Árabe, Ucraniano, Turco, Coreano, Japonés y Neerlandés**.

---

### Chats, Carpetas, Gestos y Almacenamiento

- **Pestañas de carpetas totalmente personalizables:**
  - **Contenido:** *Solo texto*, *Icono y texto* o *Solo icono* (con selector de iconos personalizados por carpeta).
  - **Cinco estilos de indicador:** *Predeterminado*, *Redondeado*, *Píldora*, *Subrayado inferior (VKUI)* o *Solo texto (sin indicador)*.
  - Contorno sutil en la pestaña activa, opción para ocultar los contadores de no leídos y opción para mostrar el nombre de la carpeta actual en la barra superior.
  - **Scroll infinito entre carpetas:** Desliza en bucle entre la primera y la última carpeta en lugar de saltar a Contactos (o desactiva el deslizamiento horizontal entre carpetas si lo prefieres).
  - **Carpeta local «Favoritos» (⭐)** y opción para ocultar la pestaña «Todos» cuando tengas carpetas personalizadas.
  - **Ordenar chats no leídos primero:** Muestra automáticamente los chats con mensajes pendientes al principio de la lista (*Desactivado*, *Todos los no leídos* o *Solo no silenciados*), con alcance configurable (*Solo carpetas personalizadas* o *«Todos» y carpetas*).
  - **Orden personalizado persistente de carpetas y diagnóstico opcional:** Conserva tu reordenación manual frente a sincronizaciones con los servidores de Telegram e incluye herramientas opcionales de diagnóstico de carpetas (envío manual de registros a Mensajes Guardados e interruptor de envío automático desactivado por defecto).
  - Añade o quita chats de cualquier carpeta rápidamente manteniendo pulsado un chat en la lista.
- **Gestos y mejoras en conversaciones:**
  - **Gesto personalizable al deslizar mensajes:** *Responder*, *Editar (si es propio) / Responder*, *Guardar en Mensajes guardados*, *Traducir*, *Reenviar*, *Copiar texto* o *Desactivado*.
  - **Acción personalizable de doble toque en mensajes:** Elige entre *Reacción rápida* (predeterminado, con **selector de emoji personalizado**), *Responder*, *Copiar texto*, *Reenviar*, *Guardar en Mensajes guardados*, *Traducir*, *Editar (si es propio)* o *Desactivado*.
  - **Confirmaciones anti-accidentes al enviar:** Activa opcionalmente diálogos de confirmación antes de enviar stickers/GIFs o notas de voz y videomensajes *(desactivados por defecto)*.
  - **Editar mensaje propio con gesto:** Desliza a la izquierda sobre un mensaje enviado por ti para editarlo al instante.
  - **«Borrar para todos» por defecto** al eliminar mensajes.
  - **Hora exacta con segundos** en las burbujas de mensajes.
  - **Chats anclados ilimitados** (almacenados localmente).
  - **Detalles técnicos, copiar foto e ir al primer mensaje:** Consulta los metadatos técnicos de cualquier mensaje (ID, diálogo, fecha exacta, DC y archivo), copia fotos directamente al portapapeles desde el menú del mensaje y salta al inicio de cualquier conversación con **«Ir al primer mensaje»** desde el menú `⋮`.
  - **Botón rápido «Ir al mensaje» en búsquedas** para saltar directamente desde archivos, enlaces y audios.
  - **Menú contextual en búsqueda y multimedia compartida:** Mantén pulsado un elemento para acceder rápidamente a *Ir al mensaje*, *Seleccionar* o *Reenviar*.
  - **Desactivar el salto automático al siguiente canal o tema** al hacer scroll hasta el final.
  - **Filtro de palabras bajo Spoiler:** Oculta automáticamente bajo el formato de spoiler de Telegram cualquier lista de palabras que definas (ideal para evitar adelantos de series, películas o deportes).
- **Archivos, descargas y reproductor multimedia:**
  - **Acelerador de descargas sin Premium (Desactivado / Rápido / Extremo):** Desbloquea bloques más grandes (512 KB), hasta 8 conexiones paralelas y mayor concurrencia de descargas sin requerir suscripción a Telegram Premium (disponible en *Chats y carpetas → Almacenamiento y archivos*).
  - **Reproductor de vídeo mejorado:** Botón rápido de velocidad (`1x`, toque para abrir el selector y pulsación larga para alternar `1x ↔ 2x`), acceso directo a *Velocidad* en el menú `⋮`, presets compactos (`0.5x / 1x / 1.5x / 2x`) visibles también en vídeos HLS multi-calidad y gesto unificado de mantener pulsado para ajustar velocidad en cualquier vídeo (incluyendo vídeos de más de 3 minutos, Vista Rápida, bots inline y vídeos locales).
  - **Controles prácticos de audio y vídeo:** Opciones independientes para desactivar la reproducción automática de la siguiente nota de voz/videomensaje, desactivar el sensor de proximidad al reproducir audios y pausar automáticamente los vídeos al pasar a segundo plano (respetando Picture-in-Picture) *(todos desactivados por defecto)*.
  - **Guardar archivos con su nombre original:** Evita prefijos numéricos al descargar documentos.
  - **Eliminar del caché por mensaje o álbum:** Borra del almacenamiento local el archivo multimedia de un mensaje o álbum concreto directamente desde su menú contextual o el visor multimedia, viendo el espacio liberado al instante.
  - **Limpiador rápido de caché:** Muestra el tamaño actual y limpia la caché temporal con un toque (sin tocar tus chats ni la carpeta de Descargas), más acceso directo al administrador avanzado de almacenamiento.
- **Actualizador integrado vía GitHub Releases:** Comprueba nuevas versiones manualmente desde *Ajustes de KronoGram* (con notas de cambios, progreso cancelable, **verificación criptográfica SHA-256** del APK descargado cuando está disponible en la release, detección de descargas incompletas y selección automática de arquitectura: `arm64-v8a`, `armeabi-v7a` o `universal`) u opcionalmente de forma automática cada 24 h *(desactivado por defecto y respetando siempre el modo Cero Telemetría)*.
- **Integración con la búsqueda de Ajustes:** Todos los ajustes de KronoGram aparecen directamente en el buscador global de Ajustes de Telegram.

---

### Asistente IA, Transcripción de Voz Offline y Traducción Gratuita

- **Asistente IA integrado (gratuito con tu propia clave API, sin Telegram Premium):**
  - **Proveedores compatibles vía API OpenAI y modelos actualizados:** **Groq**, **Google Gemini** (con **Gemini 3.5 Flash-Lite** como modelo por defecto), **OpenRouter (`:free`)**, **Mistral AI** y **endpoint personalizado compatible con la API de OpenAI** (con HTTPS obligatorio para servidores remotos).
  - **Descubrimiento automático de modelos y prueba de conexión:** Obtén los modelos disponibles directamente desde `/models` (con filtrado inteligente de modelos no conversacionales y catálogo depurado de modelos activos recomendados), introduce un ID manual o comprueba la conexión y latencia con un toque.
  - **Integrado directamente en tus chats con streaming en vivo y formato Markdown:**
    - **Panel de resultados fluido con renderizado Markdown** (encabezados, listas, negritas, cursivas y código en línea) y scroll anidado nativo que evita cierres accidentales al desplazarse.
    - **Botón dedicado de IA en la barra superior del chat** (y accesos en el menú del perfil del chat) para **resumir la conversación**, **redactar o mejorar mensajes** o abrir los ajustes de IA.
    - **Acciones en mensajes individuales y selección múltiple:** Resume, explica, corrige, traduce o redacta respuestas desde el menú contextual con resultados en tiempo real.
  - **Personalización y privacidad por diseño:** Configura el idioma de respuesta, el límite de mensajes por resumen (`20 / 50 / 100` o **Todos los sin leer sin límite**, con descarga paginada del historial pendiente, confirmación rápida a partir de 500 mensajes y **resumen automático por bloques** para conversaciones extensas), el estilo/temperatura (*Preciso*, *Equilibrado*, *Creativo*) y un **gestor de prompts personalizados**. Incluye **bloqueo automático en chats secretos y en la Bóveda Oculta**, **`FLAG_SECURE`** en hojas con contenido sensible, **anonimización opcional de nombres de remitentes** y **cifrado local de claves API mediante Android Keystore (AES-256-GCM)** con migración automática.
- **Transcripción gratuita de notas de voz y videomensajes (sin Premium ni API keys):**
  - Impulsada por **Vosk** y **Media3 FFmpeg/AudioDecoder**, funcionando de forma 100% offline en el dispositivo en cualquier versión de Android, con validación de seguridad anti-*Zip-Slip* al extraer los modelos.
  - **Dos modos:** *Automático (Telegram gratis → Local offline)* o *Siempre local offline (sin servidores)*.
  - **Gestor de modelos offline integrado (~31–48 MB por idioma):** Descarga o limpia modelos ligeros para **8 idiomas** (*Español*, *Inglés (EE. UU.)*, *Portugués*, *Francés*, *Alemán*, *Italiano*, *Ruso* y *Catalán*), además de detección automática según el idioma de la app o del dispositivo.
- **Traducción gratuita de mensajes y chats completos:**
  - Activa la traducción de conversaciones y canales completos sin suscripción a Telegram Premium.
  - **4 motores de traducción seleccionables:** **Google Translate**, **Yandex Translate**, **Lingva Translate** y el traductor oficial de **Telegram**.

---

### Copia de Seguridad en la Nube y Local

- **Copia en la nube de Telegram (`@KronoGramCloudBot`):** Almacena tu configuración en el `CloudStorage` oficial de Telegram mediante MTProto (con compresión GZIP + Base64 fragmentado), sin servidores de terceros ni tokens en el código.
- **Cuatro modos de sincronización:** *Automático (al realizar cambios, con espera inteligente de 20 s y reintento sin conexión)*, *Diario*, *Semanal* y *Manual*.
- **Selección granular (al guardar y al restaurar):** Elige exactamente qué incluir:
  - **Ajustes de KronoGram:** Incluye iconos y orden personalizado de carpetas, ordenación de no leídos primero, motor Liquid/Frosted Glass y controles por barra, **Acento Monet dinámico**, animación de inicio, preferencias del Editor de Temas (colores recientes y claves técnicas), configuración y prompts personalizados del Asistente IA (sin claves API) y ajustes multi-cuenta.
  - **Ajustes principales de Telegram** (incluyendo soporte multi-cuenta).
  - **Tema, apariencia y temas personalizados `.attheme`:** Respalda tanto la configuración de temas día/noche como las paletas de color de tus temas locales `.attheme` creados o editados con el Editor de Temas, con remapeo automático de rutas al restaurar en otro dispositivo o tras reinstalar.
  - **Notificaciones de Telegram.**
  - **Lista de la Bóveda Oculta** *(desmarcada por defecto por privacidad)*.
- **Validación previa SHA-256, protección contra *path traversal* y rollback atómico:** Verifica la integridad criptográfica **SHA-256** de la copia y valida las rutas/nombres de los archivos `.attheme` antes de aplicar cambios, revirtiendo automáticamente tanto preferencias como temas si ocurre cualquier error de escritura.
- **Mensajes Guardados y archivos locales (`.kronogram`):** Envía tu copia directamente a *Mensajes Guardados* —toca cualquier archivo `.kronogram` dentro de un chat para restaurarlo al momento— o expórtalo e impórtalo desde el almacenamiento del dispositivo mediante el selector de archivos de Android (SAF).
- **Privacidad y seguridad por diseño:** Nunca exporta sesiones iniciadas, códigos de bloqueo, tokens, claves API del Asistente IA, coordenadas dependientes de pantalla ni el PIN/contraseña de la Bóveda Oculta.
- **Restablecimiento seguro:** Restaura únicamente los valores por defecto de KronoGram (incluyendo el Editor de Temas y modo Glass) con opción para conservar intacta tu Bóveda Oculta.

---

### Notificaciones Fiables y Diagnóstico Push

- **Servicio persistente en primer plano (anti-cierre OEM):** Notificación silenciosa de baja prioridad diseñada para capas con ahorro agresivo de batería (Xiaomi/HyperOS, Samsung, Huawei, Oppo…) para evitar retrasos o cierres en segundo plano.
- **Conexión TCP MTProto en segundo plano:** Mantiene la recepción de mensajes activa cuando Google Push (FCM) falla o está desactivado.
- **Centro de diagnóstico Push integrado:** Comprueba en un solo panel Google Play Services, estado de FCM, token FCM y registro (con detalles técnicos y copia rápida), permiso de notificaciones, estado de optimización de batería (con accesos directos a los ajustes del sistema), estado del servicio anti-cierre y último push recibido; además permite **forzar el re-registro del token FCM** y enviar una **notificación local de prueba** con un toque.
- **Soporte para Android Auto:** Lee y responde mensajes desde la pantalla del coche mediante notificaciones `MessagingStyle` y la app nativa de Android Auto (`CarAppService`), reproduce notas de voz y explora la música de tus chats respetando el bloqueo por código y la Bóveda Oculta.

---

## Compilación desde el código fuente

Por seguridad, este repositorio **no incluye** credenciales reales de la API de Telegram (`API_ID` / `API_HASH`), archivos `google-services.json` ni certificados de firma (`.jks` / `.keystore`). Todos esos archivos están excluidos en `.gitignore` y el proyecto incluye plantillas `.example` para que puedas compilar con tus propias claves.

### Requisitos
- **JDK:** Java 21
- **Android SDK:** API Level 36 (`compileSdk 36`, `targetSdk 36`, `minSdk 24`, `buildTools 36.0.0`)
- **Gradle:** 9.3.1 (incluido mediante `./gradlew`) · Android Gradle Plugin `9.1.1`
- **ID de aplicación:** `com.rcuenca.kronogram` *(si publicas o compilas tu propio fork con Firebase, puedes usar tu propio `applicationId` en `app/build.gradle`)*

### 1. Configurar credenciales de la API de Telegram (`API_ID` y `API_HASH`) *(obligatorio para iniciar sesión)*

Cada compilación de un cliente de Telegram necesita sus propias credenciales de desarrollador:

1. Entra en [my.telegram.org](https://my.telegram.org) e inicia sesión con tu cuenta.
2. Ve a **API development tools**, crea una aplicación y anota tu **`App api_id`** (entero) y **`App api_hash`** (cadena hexadecimal).
3. Proporciona tus credenciales mediante **una** de estas dos opciones:
   - **Opción A — Archivo local `secrets.properties` (recomendado en desarrollo local):**
     Copia la plantilla incluida en la raíz del repositorio:
     ```bash
     cp secrets.properties.example secrets.properties
     ```
     Edita `secrets.properties` *(ignorado por Git)* y rellena tus valores:
     ```properties
     TELEGRAM_API_ID=12345678
     TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
     ```
   - **Opción B — Variables de entorno (ideal para CI/CD / GitHub Actions):**
     Define `TELEGRAM_API_ID` y `TELEGRAM_API_HASH` en el entorno antes de invocar Gradle. Las variables de entorno tienen prioridad sobre `secrets.properties`.

*(Si compilas sin configurar estas claves, Gradle emitirá una advertencia y usará valores vacíos; la compilación se completará para inspeccionar la interfaz, pero Telegram rechazará el inicio de sesión hasta que introduzcas tus propias credenciales).*

### 2. Configurar Firebase / `google-services.json` *(opcional para compilar, recomendado para Push FCM)*

El plugin `com.google.gms.google-services` en `app/build.gradle` se aplica **de forma condicional**:

- **Sin `app/google-services.json`:** El proyecto **compila y funciona sin errores**, utilizando la conexión push MTProto propia en segundo plano (*Ajustes de KronoGram → Notificaciones*).
- **Con notificaciones push vía Firebase (FCM):**
  1. Crea un proyecto en [Firebase Console](https://console.firebase.google.com/) y añade una app Android con el nombre de paquete `com.rcuenca.kronogram` *(o tu `applicationId` personalizado)* y la huella SHA-1 de tu certificado.
  2. Descarga el archivo `google-services.json` y guárdalo en `app/google-services.json` *(puedes consultar la estructura esperada en `app/google-services.json.example`)*.
  3. **Recomendación de seguridad:** En *Google Cloud Console → APIs & Services → Credentials*, restringe la API Key de Android de tu proyecto Firebase únicamente a tu nombre de paquete y a las huellas SHA-1 de tus certificados de Debug y Release.

### 3. Versión de desarrollo (Debug)
Genera automáticamente los **3 APKs** listos para instalar firmados con el certificado de depuración (`arm64-v8a`, `armeabi-v7a` y `universal` con ambas arquitecturas conjuntas, excluyendo `x86`/`x86_64`/`mips`):

```bash
./gradlew assembleDebug
```

*(Opcional: para compilar una sola arquitectura rápidamente en desarrollo local, añade `-Pabi=arm64-v8a`, `-Pabi=armeabi-v7a` o `-Pabi=universal`).*

Los archivos generados se guardarán en `app/build/outputs/apk/debug/` con el formato:
- `KronoGram-<versiónKrono>-TG-<versiónTG>-arm64-v8a.apk`
- `KronoGram-<versiónKrono>-TG-<versiónTG>-armeabi-v7a.apk`
- `KronoGram-<versiónKrono>-TG-<versiónTG>-universal.apk` *(contiene únicamente `arm64-v8a` + `armeabi-v7a`)*

### 4. Versión de producción (Release APK y AAB)
Genera los 3 APKs de producción (`arm64-v8a`, `armeabi-v7a` y `universal` de 2 arquitecturas) firmados con tu propio certificado (`.jks` o `.keystore`) mediante variables de entorno:

```bash
KEYSTORE_PATH="/ruta/absoluta/a/tu-keystore.jks" \
STORE_PASSWORD="tu_store_password" \
KEY_ALIAS="tu_key_alias" \
KEY_PASSWORD="tu_key_password" \
./gradlew assembleRelease
```

Para generar un Android App Bundle (`.aab`) compatible con **Google Play Store** (usa el `buildType` **`play`**, que retira `REQUEST_INSTALL_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, el auto-actualizador de APKs desde GitHub y las opciones incompatibles con Play, con `arm64-v8a` + `armeabi-v7a` y librerías `.so` alineadas para 16 KB):

```bash
KEYSTORE_PATH="/ruta/absoluta/a/tu-keystore.jks" \
STORE_PASSWORD="tu_store_password" \
KEY_ALIAS="tu_key_alias" \
KEY_PASSWORD="tu_key_password" \
./gradlew bundlePlay
```

Los artefactos generados se ubican en:
- **APK (GitHub / directo):** `app/build/outputs/apk/release/`
- **AAB (Google Play Store):** `app/build/outputs/bundle/play/`

*(Si omites `KEY_ALIAS`, se utilizará `"upload"` por defecto cuando `KEYSTORE_PATH` esté definido. Si ejecutas `assembleRelease` sin definir `KEYSTORE_PATH`, se utilizará el `debug.keystore` incluido como respaldo. En flujos de CI/CD como GitHub Actions, guarda `TELEGRAM_API_ID`, `TELEGRAM_API_HASH`, tu `google-services.json` codificado en Base64 y los datos del keystore en Repository Secrets).*

---

## Soporte y Comunidad

¿Tienes dudas, sugerencias o quieres informar de algún fallo? Únete a nuestra comunidad oficial o abre una incidencia en GitHub:

- **Grupo oficial de soporte en Telegram:** [@KronoGramSupport](https://t.me/KronoGramSupport)
- **Incidencias y sugerencias en GitHub:** [GitHub Issues](https://github.com/acuicultor/KronoGram/issues)
- **Descargas y lanzamientos:** [GitHub Releases](https://github.com/acuicultor/KronoGram/releases)

---

## Créditos y Agradecimientos

**KronoGram** no existiría sin el trabajo de la comunidad de software libre alrededor de Telegram para Android. Agradecemos especialmente a los siguientes proyectos, forks y bibliotecas por su código base, arquitectura o inspiración en funciones y diseño:

### Cliente base
- **[Telegram for Android](https://github.com/DrKLO/Telegram)** — Cliente oficial de código abierto sobre el que se construye KronoGram.

### Forks de Telegram (código, arquitectura e inspiración)
- **[Nekogram](https://github.com/Nekogram/Nekogram)** — Base de estructura modular del proyecto (Gradle, Media3 y renderizado LaTeX), además de inspiración para traductores alternativos y mejoras de privacidad y usabilidad.
- **[AyuGram](https://github.com/AyuGram/AyuGram4A)** — Referencia e inspiración clave para el Modo Fantasma, el sistema anti-borrado de mensajes, la visualización ilimitada de multimedia de 1 sola vista y la omisión de restricciones de contenido.
- **[exteraGram](https://github.com/exteraSquad/exteraGram)** — Inspiración para los temas dinámicos Monet (Material You), estilos de pestañas de carpetas (redondeado, píldora, subrayado VKUI, iconos) y detalles de interfaz moderna.
- **[Cherrygram](https://github.com/arsLan4k1390/Cherrygram)** — Inspiración para gestos en mensajes, personalización de carpetas y mejoras prácticas de búsqueda y multimedia.
- **[OctoGram](https://github.com/OctoGramApp/OctoGram)** — Inspiración en estilos visuales, organización de ajustes y conceptos de copia de seguridad y exportación de configuración.
- **[OwlGram](https://github.com/OwlGramDev/OwlGram)** — Inspiración en temas Monet y personalización estética de la interfaz y pestañas.
- **[NekoX](https://github.com/NekoX-Dev/NekoX)** — Inspiración para controles avanzados de privacidad, bloqueo de telemetría y opciones para usuarios exigentes.
- **[Telegram FOSS](https://github.com/Telegram-FOSS-Team/Telegram-FOSS)** — Inspiración en prácticas orientadas a la privacidad, modo sin dependencia obligatoria de FCM y uso de OpenStreetMap en lugar de Google Maps.
- **[Forkgram](https://github.com/Forkgram/TelegramAndroid)** — Inspiración para mejoras cotidianas limpias y útiles en chats y archivos.

### Bibliotecas y servicios de código abierto
- **[Vosk (Alpha Cephei)](https://alphacephei.com/vosk/)** — Motor de reconocimiento de voz offline en el dispositivo que hace posible la transcripción gratuita sin servidores.
- **[AndroidX Media3](https://github.com/androidx/media)** — Decodificación de audio y reproducción multimedia.
- **[OpenStreetMap](https://www.openstreetmap.org/)** — Cartografía abierta y gratuita utilizada por el proveedor de mapas integrado en KronoGram.
- **[Lingva Translate](https://github.com/thedaviddelta/lingva-translate)** — Interfaz abierta de traducción respetuosa con la privacidad.
- **[JLaTeXMath](https://github.com/opencollab/jlatexmath) & [Markwon](https://github.com/noties/Markwon)** — Soporte para renderizado de fórmulas matemáticas y texto enriquecido.

---

## Política de Privacidad

Consulta nuestra Política de Privacidad completa en [PRIVACY_POLICY.md](PRIVACY_POLICY.md) ([English](PRIVACY_POLICY.en.md)) o en su versión web (`docs/privacy-policy.html` / [GitHub Pages](https://acuicultor.github.io/KronoGram/privacy-policy.html)).

---

## Licencia

**KronoGram** es software libre publicado bajo la licencia **GNU General Public License v2.0 (GPLv2)**, en conformidad con el código fuente oficial de Telegram para Android. Consulta el archivo [LICENSE](LICENSE) para más información.
