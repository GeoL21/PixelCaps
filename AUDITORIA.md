# Auditoría de PixelCaps 2.0

Revisión del 1 de diciembre de 2026 sobre la APK final firmada (manifiesto, código compilado y
analizador de Android), después del rediseño estilo Isla Dinámica y de los accesos rápidos.

| Área | Resultado | Detalle |
|---|---|---|
| Red | ✅ | Sigue **sin permiso de internet**. |
| Permisos nuevos | ✅ | `WRITE_SETTINGS` (brillo, se concede a mano y es opcional), `BLUETOOTH_CONNECT` (batería de auriculares, opcional), `VIBRATE`, `NFC`, `ACCESS_WIFI_STATE` y `ACCESS_NETWORK_STATE` (solo leer si están encendidos). Ninguno da acceso a datos personales. |
| Accesibilidad | ⚠️ cambió | Además de la lista de ventanas, **cuando tú tocas Wi‑Fi, Datos o Wallet en la isla** (o al apagar el NFC a los 5 minutos), abre el panel de Android y busca el nombre de ese interruptor para tocarlo. Nada se guarda. Está descrito en la pantalla del permiso, en el asistente y en el README. |
| Componentes expuestos | ✅ | Igual que en la 1.0. El receptor nuevo del NFC (`ApagarNfc`) **no** está exportado. |
| Código de pruebas | ✅ | El receptor de pruebas por adb no existe en la versión publicada (verificado en el dex final). |
| Mensajes | ✅ eliminado | La isla ya no lee ni muestra mensajes. |
| Batería | ✅ | Todo por eventos. Con la isla en reposo y la pantalla encendida: ~0,02 s de CPU en 15 s. Brillo, volumen y toques fuera de la isla solo se escuchan con la isla expandida abierta. El temporizador del NFC usa una alarma solo mientras hace falta. |
| Fluidez | ✅ | Deslizar el volumen en la isla expandida: 0 cuadros tarde de 300 (99 % ≤ 5 ms). Desplazar los ajustes: 1 de 686. |
| Analizador (lint) | ✅ | 0 errores. |

---

# Auditoría de PixelCaps 1.0

Revisión de seguridad, privacidad y robustez hecha antes de publicar, pensando en quien instala
la app. Se revisó el código fuente, el manifiesto final de la APK firmada, el código compilado
(dex) y el informe del analizador de Android (lint). Fecha: 29 de noviembre de 2026.

## Resumen

PixelCaps **no tiene permiso de internet**, no expone componentes a otras apps (salvo los
inevitables, protegidos), no guarda el contenido de tus mensajes y no sube nada a la copia de
seguridad. Se encontró y corrigió **un fallo que hacía cerrarse la app en Android 13** y se
endurecieron las importaciones de archivos y la lectura de notificaciones.

## Qué se revisó y resultado

| Área | Resultado | Detalle |
|---|---|---|
| Permisos | ✅ | Ningún permiso peligroso ni de internet. El único permiso del manifiesto (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) lo genera AndroidX para uso interno. |
| Red | ✅ | Sin `INTERNET`: la app no puede abrir conexiones. Las únicas direcciones web del código compilado son textos de error de bibliotecas (nunca se abren). |
| Componentes expuestos | ✅ | Solo la pantalla de inicio (obligatorio) y el receptor de `profileinstaller`, protegido con el permiso `DUMP` (solo el sistema o adb). Los dos servicios exigen los permisos de sistema `BIND_ACCESSIBILITY_SERVICE` y `BIND_NOTIFICATION_LISTENER_SERVICE`. |
| Código de pruebas | ✅ corregido | El receptor de pruebas por adb (que permitía a cualquier app cambiar ajustes) se movió a `src/debug`: **no existe** en la versión publicada. Verificado buscando su acción en el dex final. |
| Copias de seguridad | ✅ corregido | `allowBackup=false` y, para Android 12+, reglas que excluyen todo de la nube y de la transferencia entre teléfonos. |
| Mensajes en memoria | ✅ corregido | Antes se guardaba "remitente|texto" de cada notificación vista para no repetir avisos; ahora solo una huella (hash). El texto no se conserva ni se registra en el log. |
| Notificaciones mal formadas | ✅ corregido | Un error al leer la notificación de otra app ya no puede cerrar los servicios: se ignora. |
| Accesibilidad | ✅ | Solo se usan los eventos de cambio de ventana y la lista de ventanas (tipo y posición) para detectar juegos y pantalla completa. Nunca se leen los nodos de contenido. Descrito en la pantalla del permiso y en el asistente. |
| Acciones en tu nombre | ✅ | Pausar/siguiente, abrir una conversación o colgar solo ocurren cuando **tú tocas** la isla. |
| Importar fuente | ✅ eliminado | Desde la 1.3 la app usa siempre Google Sans Flex (incluida): ya no se importan archivos de fuente. |
| Importar respaldo | ✅ corregido | Límite de 256 KB, valores acotados, nombres de paquete validados y máximo de 50 paletas y 500 apps. La fuente importada no viaja en el respaldo. |
| Compatibilidad | ✅ corregido | `setCanPlayMoveAnimation` (Android 14) se llamaba sin comprobar la versión: **en Android 13 la isla se cerraba**. Ahora se comprueba. |
| Fugas de memoria | ✅ corregido | El objeto que une los servicios retenía el servicio de accesibilidad a través de la fuente de música; ahora usa el contexto de la aplicación. |
| Firma | ✅ | APK firmada con esquema v2; huella publicada en el README para comprobarla. La clave no está en el repositorio. |
| Dependencias | ✅ | Solo AndroidX y Kotlin (Apache 2.0) en versiones actuales; ninguna biblioteca de anuncios, estadísticas o red. |
| Analizador (lint) | ✅ | 0 errores. Quedan 11 avisos menores: sugerencias de estilo de Kotlin y constructores para el editor visual (las vistas se crean desde código), sin efecto para el usuario. |

## Riesgos que quedan (y por qué)

- **El permiso de accesibilidad es poderoso por naturaleza.** Android no permite pedir "solo
  dibujar sobre la cámara". PixelCaps declara qué usa y no lee el contenido, y el código es
  abierto para que cualquiera lo compruebe; aun así, instálala solo desde este repositorio.
- **"Ajuste restringido".** Es una protección de Android para apps fuera de tiendas; el asistente
  explica cómo permitirlo. No es un fallo de la app.
- **Sin pruebas automáticas.** La verificación se hizo a mano en un Pixel 9 Pro XL (Android 17),
  midiendo cuadros con `dumpsys gfxinfo`. Otros modelos pueden necesitar ajustar la posición.
- **Marcas.** "Pixel" y "Google Sans Flex" son marcas de Google; el proyecto lo aclara y no se
  presenta como producto de Google.
