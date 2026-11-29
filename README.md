# PixelCaps

[English](README.en.md) · **Español**

Una **isla dinámica** para Android, hecha a medida para el Pixel 9 Pro XL (funciona desde Android 13).
Sobre la cámara frontal muestra la música, tus mensajes de Telegram y WhatsApp, las llamadas,
el temporizador y la carga, con animaciones de resorte a 120 Hz y fondo negro AMOLED.

- **Fluida**: animaciones a 120 Hz sin cuadros saltados (medido en un Pixel 9 Pro XL).
- **Ahorra batería**: todo por eventos; en reposo no dibuja nada y la pantalla puede bajar a 1 Hz.
  Se oculta con la pantalla apagada, en ahorro de batería, en juegos, en videos a pantalla completa y en horizontal.
- **Privada**: **no tiene permiso de internet**. Nada de lo que ve sale de tu teléfono.
- **Material You**: la app y la isla toman sus colores de tu fondo de pantalla y cambian con él
  (o de tu color favorito, si lo eliges). La isla siempre es negra AMOLED.
- **Mensajes**: foto del contacto, nombre, hora y mensaje; al tocar la isla, **Responder** y **Marcar como leído**.
- **Modo claro y oscuro** para la app de configuración (claro por defecto; oscuro en negro puro).
- **En tu idioma**: español e inglés, según el idioma del teléfono (o el que elijas para la app).
- **Personalizable**: colores, tiempos, prioridad entre estados, posición y tamaño, con vista previa en vivo.
  Fuente: Google Sans Flex. Íconos: Tabler Icons.

> PixelCaps es un proyecto independiente y **no está afiliado a Google**. "Pixel" y "Google Sans Flex"
> son marcas de Google LLC.

## Instalar

**Por qué puede bloquearse:** Play Protect desconfía de las apps que usan accesibilidad y leen
notificaciones si no vienen de Play Store, aunque PixelCaps **no tiene permiso de internet**.

### Opción recomendada: Obtainium (instala y actualiza solo)

1. Instala [Obtainium](https://github.com/ImranR98/Obtainium/releases) (app libre que descarga apps desde GitHub).
2. En Obtainium toca **Agregar app**, pega `https://github.com/GeoL21/PixelCaps` y toca **Agregar**.
3. Toca **Instalar**. Desde entonces te avisará de cada versión nueva.
4. Abre PixelCaps: el **asistente de bienvenida** te lleva a cada permiso con un toque.

### Alternativa: desde el navegador

1. Descarga la última `PixelCaps-X.Y.apk` de [Releases](https://github.com/GeoL21/PixelCaps/releases).
2. Si Play Protect la bloquea: abre **Play Store → tu foto → Play Protect → ⚙️** y apaga un momento
   **Analizar apps con Play Protect**.
3. Abre la APK y permite **instalar apps desconocidas** para tu navegador o el gestor de archivos.
4. **Vuelve a encender** "Analizar apps con Play Protect".
5. Abre PixelCaps y sigue el asistente.

**Comprobar que la APK es la original** (opcional): la huella SHA-256 del certificado de firma es

```
2D:F7:21:13:12:C7:C1:89:0C:81:41:BE:E0:1F:BE:7C:8B:54:03:D9:EC:7F:B4:65:69:99:59:C2:82:46:60:9F
```

`apksigner verify --print-certs PixelCaps-X.Y.apk` debe mostrar esa huella.

## Permisos y para qué se usan

| Permiso | Para qué | Qué NO hace |
|---|---|---|
| Servicio de accesibilidad | Dibujar la isla sobre la cámara sin el permiso de "mostrar sobre otras apps", saber qué app está al frente (juegos) y si la barra de estado está visible (pantalla completa). | No lee el contenido de las pantallas: solo el tipo y la posición de las ventanas. |
| Acceso a notificaciones | Leer la música (MediaSession), los mensajes de Telegram/WhatsApp y de las apps que elijas, las llamadas y el temporizador del Reloj. | No guarda el texto de los mensajes (solo una huella para no repetir avisos) y no los envía a ningún lado. |

**Notificaciones dobles**: al llegar un mensaje, Android también muestra su notificación emergente y
la isla tapa la mitad. En *PixelCaps → Permisos → Evitar notificaciones dobles* hay botones que abren
los ajustes de notificaciones de WhatsApp y Telegram para desactivar "Mostrar en la pantalla".

**Aviso "Revisar app con acceso total a dispositivos"**: Android lo muestra con cualquier app que use
el servicio de accesibilidad sin ser una ayuda para personas con discapacidad (islas, gestos,
automatización). No es un análisis de PixelCaps. La app no se declara "herramienta de accesibilidad"
para evitarlo, porque no lo es. Puedes cerrar el aviso con la ✕.

**"Ajuste restringido"**: Android bloquea estos dos permisos en apps instaladas fuera de una tienda.
Si el interruptor sale en gris: tócalo una vez, ve a *Ajustes → Apps → PixelCaps → ⋮ →
Permitir ajustes restringidos* y vuelve a intentarlo. Si no aparece el ⋮, desde una PC:
`adb shell appops set com.geol.pixelcaps ACCESS_RESTRICTED_SETTINGS allow`.

## Privacidad

- Sin permiso de internet: es técnicamente imposible que PixelCaps envíe datos.
- La configuración se guarda solo en tu teléfono y **no** se incluye en la copia de seguridad de
  Google ni en la transferencia a otro teléfono. Para llevarla a otro lado: *Respaldo → Exportar*.
- No hay anuncios, estadísticas ni rastreadores. Ver [AUDITORIA.md](AUDITORIA.md).

## Compilar

Linux, JDK 17 y el SDK de Android (plataforma 37.2):

```sh
source herramientas/env.sh   # ajusta las rutas a tu equipo
./gradlew assembleRelease    # firma con ~/.local/share/pixelcaps/firma.properties si existe
./gradlew assembleDebug      # incluye un receptor de pruebas por adb (solo depuración)
```

Para firmar con tu propia clave crea `~/.local/share/pixelcaps/firma.properties` con
`archivo=`, `alias=` y `clave=`. Sin él, la versión optimizada sale sin firmar.

## Verificar la fluidez

- Opciones de desarrollador → **Mostrar frecuencia de actualización**: 120 al moverse, 1–10 Hz quieta.
- `adb shell dumpsys gfxinfo com.geol.pixelcaps reset`, usa la isla, y luego
  `adb shell dumpsys gfxinfo com.geol.pixelcaps framestats`: en `Window: PixelCaps`,
  `Janky frames` debe ser 0. Mide con el teléfono desbloqueado.

## Cómo está hecha

- **Ventanas**: dos `TYPE_ACCESSIBILITY_OVERLAY`. La de dibujo tiene tamaño fijo y nunca cambia
  (cambiar el tamaño de una ventana tarda ~14 ms); la de toque, invisible, vive en otro hilo.
- **Animación**: `SpringAnimation` sobre una píldora dibujada a mano y su contorno, sin
  `requestLayout` por cuadro; los contenidos se colocan una vez y solo cambian su alfa.
- **120 Hz sin gastar batería**: `setRequestedFrameRate(120f)` solo mientras se redibuja, y un
  "precalentamiento" de ~2 cuadros para que la pantalla LTPO suba a 120 Hz antes de moverse.
- **Barras**: onda Material 3 Expressive con el Path precalculado (`PintorBarra`); la misma clase
  dibuja los deslizadores de la configuración.
- **Ajustes**: un JSON en DataStore (el mismo formato del respaldo); el servicio lo relee solo al
  cambiar y prepara fuentes, estilos y colores una vez.

## Licencia

[GPL-3.0](LICENSE). Componentes de terceros y sus licencias: [AVISOS.md](AVISOS.md).
