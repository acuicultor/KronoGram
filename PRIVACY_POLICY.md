# Política de Privacidad de KronoGram

**Última actualización:** 18 de diciembre de 2026  
**Aplicación:** KronoGram (`com.rcuenca.kronogram`)  
**Desarrollador:** Ramón Cuenca (`acuicultor`)  
**Correo de contacto:** [ramoncuenca4@gmail.com](mailto:ramoncuenca4@gmail.com)  
**Código fuente:** [https://github.com/acuicultor/KronoGram](https://github.com/acuicultor/KronoGram)

> 🇬🇧 [Read this Privacy Policy in English](PRIVACY_POLICY.en.md)

---

## 1. Aviso importante y relación con Telegram

**KronoGram** es un cliente de mensajería **independiente y de código abierto** para Android basado en el código fuente oficial de Telegram para Android bajo licencia **GNU GPLv2**.  
KronoGram **no está afiliado, patrocinado ni respaldado por Telegram FZ-LLC**.

KronoGram **no opera servidores propios** para almacenar tus mensajes, contactos, archivos multimedia, claves API ni datos personales. Tampoco vende datos de usuarios ni incluye redes publicitarias propias.

---

## 2. Datos que recopila o procesa KronoGram

### 2.1. Datos procesados por el desarrollador de KronoGram
El desarrollador de KronoGram **no recopila, almacena ni recibe** en servidores propios ninguno de tus datos personales, mensajes, contactos, ubicación ni identificadores publicitarios.

- La analítica de Firebase y la recopilación del ID de publicidad de Google están **desactivadas por configuración** (`firebase_analytics_collection_enabled = false`, `google_analytics_adid_collection_enabled = false`).

### 2.2. Datos almacenados únicamente de forma local en tu dispositivo
Para ofrecer las funciones exclusivas de KronoGram, la aplicación guarda localmente en el almacenamiento privado de Android:

- **Preferencias y automatizaciones locales:** temas `.attheme`, carpetas personalizadas, favoritos, glosario de traducción, filtros de contenido, Reglas Krono y ajustes de privacidad (evaluados al 100 % en el dispositivo).
- **Baúl Oculto 2.0 y bloqueo de privacidad:** la lista de IDs de chats/carpetas ocultos, chats bloqueados y el método de bloqueo elegido. Los códigos principal, **señuelo** y **de pánico** se almacenan únicamente como derivados criptográficos seguros (**PBKDF2-HMAC-SHA256** con sal aleatoria), nunca en texto plano.
- **Claves API del Asistente de IA (si decides configurarlas):** se cifran en reposo mediante **Android Keystore (AES-256-GCM)** antes de guardarse en el dispositivo y se excluyen automáticamente de cualquier copia de seguridad.
- **Archivo Anti-Borrado e Historial de ediciones (opcionales, desactivados por defecto):** se guardan en bases SQLite locales aisladas (`krono_anti_delete.db` con multimedia conservado en `krono_antidelete_media/` y `krono_edit_history.db`) excluyendo automáticamente chats secretos y chats del Baúl Oculto, y pueden vaciarse en cualquier momento.
- **Modelos offline de IA (`.gguf`) y voz (Vosk):** modelos descargados bajo demanda o importados por el usuario en el almacenamiento privado de la app para ejecutarse 100 % sin conexión.

---

## 3. Servicios de terceros con los que se comunica la aplicación

Dependiendo de las funciones que utilices, tu dispositivo puede conectarse directamente con los siguientes servicios externos (cada uno regido por su propia política de privacidad):

### 3.1. Telegram FZ-LLC (servicio esencial de mensajería)
Para iniciar sesión, enviar/recibir mensajes, sincronizar contactos, realizar llamadas VoIP y almacenar archivos en la nube de Telegram, KronoGram se conecta directamente a los servidores oficiales de Telegram mediante el protocolo MTProto.
- Datos tratados: número de teléfono, nombre/perfil, lista de contactos (solo si concedes permiso), mensajes, archivos multimedia y metadatos necesarios para el funcionamiento del servicio de mensajería.
- Política de privacidad de Telegram: [https://telegram.org/privacy](https://telegram.org/privacy)

### 3.2. Asistente de IA (100 % opcional, desactivado por defecto)
KronoGram incluye un asistente opcional para resumir mensajes, redactar o corregir texto. Esta función **no envía ningún dato** a menos que tú la actives explícitamente, configures un proveedor y pulses una acción de IA.
- **IA en dispositivo (100 % offline `.gguf`):** puedes importar tus propios archivos `.gguf` o descargar modelos verificados bajo demanda por HTTPS (`huggingface.co` / `github.com`). La inferencia se realiza íntegramente en tu dispositivo con cero tráfico de red.
- **Servidores locales privados (recomendado para máxima privacidad):** puedes conectar tu propio servidor local (como Ollama o LM Studio en tu red local), sin que los datos salgan de tu red.
- **Proveedores en la nube compatibles (con tu propia clave API):** Groq ([Política](https://groq.com/privacy-policy/)), Google Gemini ([Política](https://policies.google.com/privacy)), OpenRouter ([Política](https://openrouter.ai/privacy)) o Mistral AI ([Política](https://mistral.ai/terms/#privacy-policy)).
- **Protecciones integradas:** los chats secretos y los chats del Baúl Oculto están bloqueados por defecto frente a proveedores remotos de IA, y puedes activar la anonimización de nombres de remitentes antes de enviar cualquier texto.
- **Aviso sobre contenido generado por IA:** las respuestas generadas por modelos de IA son automáticas y pueden contener imprecisiones. El usuario es responsable de revisar cualquier texto antes de enviarlo.

### 3.3. Traducción de mensajes (opcional)
Solo cuando solicitas manualmente traducir un mensaje o chat, el texto seleccionado se envía al motor que hayas elegido en Ajustes (sin redirección automática silenciosa a Google si seleccionas Lingva o Yandex):
- **Telegram** (servicio nativo de Telegram)
- **Google Translate** (`translate.googleapis.com`) — [Política de Google](https://policies.google.com/privacy)
- **Yandex Translate** (`translate.yandex.net`) — [Política de Yandex](https://yandex.com/legal/confidential/)
- **Lingva Translate** (`lingva.ml`, interfaz abierta sin seguimiento)

### 3.4. Mapas y ubicación (OpenStreetMap)
Solo cuando abres un mapa o compartes una ubicación, la app descarga mosaicos cartográficos desde **OpenStreetMap** (`tile.openstreetmap.org`), sujeto a la política de privacidad de la OpenStreetMap Foundation: [https://osmfoundation.org/wiki/Privacy_Policy](https://osmfoundation.org/wiki/Privacy_Policy).

### 3.5. Transcripción de voz offline (Alpha Cephei / Vosk)
El audio de tus notas de voz se procesa **100 % en tu dispositivo** y nunca se sube a servidores de transcripción externos. Únicamente la primera vez que solicitas un idioma, KronoGram descarga el paquete de datos del modelo correspondiente por HTTPS desde `alphacephei.com`.

### 3.6. Notificaciones Push (Google Firebase Cloud Messaging — FCM)
La edición de Google Play puede utilizar **Firebase Cloud Messaging (FCM)** para entregar notificaciones push cifradas en segundo plano de forma eficiente. Puedes desactivar FCM en cualquier momento desde *Ajustes de KronoGram → Privacidad*.
- Política de privacidad de Google/Firebase: [https://firebase.google.com/support/privacy](https://firebase.google.com/support/privacy)

### 3.7. Comprobación de actualizaciones (solo edición de GitHub)
En las compilaciones independientes distribuidas fuera de Google Play, la comprobación opcional de nuevas versiones consulta la API pública de lanzamientos de GitHub (`api.github.com`) sin enviar identificadores de dispositivo. En la edición de Google Play, las actualizaciones se gestionan exclusivamente a través de Google Play Store.

---

## 4. Permisos de Android que puede solicitar la aplicación

KronoGram solicita los permisos de Android únicamente cuando utilizas la función asociada:

| Permiso | Finalidad |
| :--- | :--- |
| **Internet y estado de red** | Conectarse a los servidores de Telegram y a los servicios opcionales que actives. |
| **Notificaciones (`POST_NOTIFICATIONS`)** | Mostrar avisos de mensajes y llamadas entrantes. |
| **Contactos (`READ_CONTACTS`, `WRITE_CONTACTS`)** | Opcional; sincronizar tu agenda con Telegram para encontrar contactos. |
| **Cámara y Micrófono (`CAMERA`, `RECORD_AUDIO`)** | Tomar fotos/vídeos, grabar notas de voz y realizar llamadas o videollamadas. |
| **Ubicación (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`)** | Opcional; compartir tu ubicación puntual o en tiempo real en un chat. |
| **Multimedia y archivos (`READ_MEDIA_*`)** | Seleccionar y enviar fotos, vídeos, audios o documentos en tus chats y guardar archivos recibidos. |
| **Biometría (`USE_BIOMETRIC`)** | Proteger el acceso a la aplicación o al Baúl Oculto mediante huella o reconocimiento facial (el sistema nunca comparte tus datos biométricos con la app). |
| **Bluetooth y Audio (`BLUETOOTH_CONNECT`, `MODIFY_AUDIO_SETTINGS`)** | Gestionar auriculares y manos libres durante llamadas y reproducción de notas de voz. |
| **Teléfono / Llamadas (`READ_PHONE_STATE`, `MANAGE_OWN_CALLS`, `USE_FULL_SCREEN_INTENT`)** | Mostrar pantalla de llamada VoIP entrante y pausar llamadas de Telegram cuando entra una llamada telefónica convencional. |
| **Superposición (`SYSTEM_ALERT_WINDOW`)** | Reproductor flotante (Picture-in-Picture) y Editor Flotante de Temas. |

---

## 5. Seguridad de los datos

KronoGram aplica múltiples capas de seguridad técnica:
- **Cifrado en tránsito y enrutado por proxy:** todas las comunicaciones con Telegram utilizan MTProto cifrado y todas las conexiones a servicios remotos de IA, traducción, mapas, actualizaciones o modelos exigen **HTTPS/TLS** (con bloqueo de redirecciones inseguras y soporte automático de proxy **SOCKS5** cuando está activo en Telegram).
- **Protección en reposo:** claves API de IA cifradas mediante **Android Keystore (AES-256-GCM)** y contraseñas del Baúl derivadas con **PBKDF2-HMAC-SHA256**.
- **Privacidad en pantalla y portapapeles:** protección contra capturas (`FLAG_SECURE`) en el Baúl Oculto y Modo Público, exclusión de chats ocultos en la hoja de compartir y accesos directos de Android, marca de contenido sensible en portapapeles (Android 13+) y limpieza automática de caché temporal al pasar a segundo plano.
- **Exclusión en copias de seguridad y transferencia:** tanto las copias portables `.kronogram` como las reglas de **Android Auto Backup / migración de dispositivo** (`krono_backup_rules.xml`, `krono_data_extraction_rules.xml`) excluyen expresamente hashes/códigos del Baúl, claves API cifradas, archivo Anti-Borrado e historial de ediciones local. Además, puedes configurar un PIN de pánico para vaciado de emergencia.

---

## 6. Retención y eliminación de cuenta y datos

KronoGram no mantiene bases de datos propias de usuarios. Tienes control total sobre tus datos:

1. **Eliminar tu cuenta de Telegram y todos tus datos en la nube de Telegram:**
   - Desde la web oficial de Telegram: [https://my.telegram.org/auth?to=deactivate](https://my.telegram.org/auth?to=deactivate)
   - O dentro de la aplicación en *Ajustes → Privacidad y seguridad → Si estoy fuera (autodestrucción de cuenta)*.
2. **Eliminar tus copias de seguridad de KronoGram en Telegram:**
   - Desde *Ajustes de KronoGram → Copia de seguridad → Eliminar copia en la nube* (o eliminando el archivo en tus *Mensajes Guardados*).
3. **Eliminar todos los datos locales de KronoGram (Baúl, temas, historial de ediciones, claves API, caché):**
   - Desde los ajustes de Android: *Ajustes del sistema → Aplicaciones → KronoGram → Almacenamiento → Borrar datos*, o simplemente desinstalando la aplicación.

---

## 7. Privacidad de menores

KronoGram no está dirigido a menores de 16 años (o la edad mínima legal aplicable en tu país para utilizar servicios de mensajería y Telegram). No recopilamos conscientemente información personal de menores. Si eres padre, madre o tutor y crees que un menor ha proporcionado información personal en la red de Telegram, consulta la [Política de Privacidad de Telegram](https://telegram.org/privacy) o contáctanos.

---

## 8. Cambios en esta Política de Privacidad

Podemos actualizar esta Política de Privacidad para reflejar cambios técnicos, nuevas funciones o requisitos legales y de Google Play. Cualquier modificación se publicará en esta misma página actualizando la fecha de «Última actualización».

---

## 9. Contacto

Si tienes preguntas, dudas sobre privacidad o solicitudes relacionadas con KronoGram, puedes escribirnos a:

- **Desarrollador:** Ramón Cuenca (`acuicultor`)
- **Correo electrónico:** [ramoncuenca4@gmail.com](mailto:ramoncuenca4@gmail.com)
- **Repositorio oficial:** [https://github.com/acuicultor/KronoGram](https://github.com/acuicultor/KronoGram)
