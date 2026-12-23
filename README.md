# PixelCaps

[English](README.en.md) · **Español**

Una **isla dinámica** para Android, hecha a medida para el Pixel 9 Pro XL (funciona desde Android 13).
Sobre la cámara frontal muestra la música, las llamadas, el temporizador, la navegación, la
grabación de pantalla y los avisos del sistema, al estilo de la Isla Dinámica: una sola forma que
cambia con resortes a 120 Hz (alargada, dividida en dos o tarjeta), con fondo negro AMOLED.

- **Fluida**: animaciones a 120 Hz sin cuadros saltados (medido en un Pixel 9 Pro XL).
- **Ahorra batería**: todo por eventos; en reposo no dibuja nada y la pantalla puede bajar a 1 Hz.
  Se oculta con la pantalla apagada, en juegos, en videos a pantalla completa y en horizontal.
- **Privada**: **no tiene permiso de internet**. Nada de lo que ve sale de tu teléfono.
- **Material You**: la app y la isla toman sus colores de tu fondo de pantalla y cambian con él
  (o de tu color favorito, si lo eliges). La isla es negra AMOLED. Sigue funcionando con el ahorro de batería.
- **Actividades**: música (carátula, ecualizador, barra que se arrastra y una gota de agua con los colores de la carátula al tocar sus botones), llamadas, temporizador,
  Google Maps, grabación de pantalla, micrófono y cámara en uso. Con dos a la vez, la isla se divide.
- **Avisos breves**: carga, modo de sonido, No molestar, auriculares (con su batería) y Quick Share.
- **Accesos rápidos**: toca la cámara con la isla en reposo y se expande con brillo, volumen y
  hasta 4 botones a elegir: Wi‑Fi, datos, Wallet (NFC por 5 minutos), linterna con intensidad,
  Bluetooth (mantén presionado para ver lo conectado y su batería), ubicación y modo avión.
  Se eligen y ordenan en Ajustes. Se pueden apagar con un interruptor.
- **Carrusel de datos**: desliza ← → sobre la cámara para ver de un vistazo la próxima alarma,
  el próximo evento, la batería, los pasos del día, los datos móviles usados hoy, el tiempo de
  pantalla, lo conectado por Bluetooth, la red y el almacenamiento. Un toque muestra el detalle.
  Tú eliges cuáles y en qué orden (o lo apagas del todo); la música y las llamadas entran solas mientras están activas.
- **Modo de notificaciones** (Ajustes → Notificaciones):
  - **Stock** (por defecto): cada app muestra su propia notificación, como si no hubiera isla.
    Los mensajes y las llamadas de WhatsApp, Telegram y el teléfono no van a la isla.
  - **Todo en la isla**: los mensajes de WhatsApp, Telegram y las apps que agregues llegan a la isla
    con un contador. **Al tocar** (por defecto): la isla avisa en compacto con una animación del color
    de la app (Pista, Gota de agua, Relámpagos, Barrido de brillo, Destello del logo u Onda) y queda con el borde encendido;
    un toque abre el mensaje y otro toque lo abre en la app; mantener presionada abre los accesos.
    **Automática**: el mensaje se despliega solo. El mensaje abierto se queda hasta que lo cierres con la X,
    abras el chat o toques fuera de la isla; si prefieres, también puede cerrarse solo. La llamada entrante la muestra Android (enciende la
    pantalla); la isla muestra la llamada en curso con su tiempo y el botón de colgar. Si la app todavía muestra su
    ventana emergente (notificación doble), la isla te lleva al ajuste exacto para quitarla.
    Si PixelCaps se apaga, te avisa con una notificación para que no te pierdas nada.
- **Modo claro y oscuro** para la app de configuración (claro por defecto; oscuro en negro puro).
- **En tu idioma**: español e inglés, según el idioma del teléfono (o el que elijas para la app).
- **Personalizable**: colores, tiempos, prioridad entre estados, tamaño de la isla (compacta, accesos, notificación y música) con vista previa en vivo en la isla real.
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
| Servicio de accesibilidad | Dibujar la isla sobre la cámara sin el permiso de "mostrar sobre otras apps", saber qué app está al frente (juegos, la música de la app abierta) y si la barra de estado está visible (pantalla completa). **Solo cuando tocas Wi‑Fi, Datos, Wallet, Bluetooth, Ubicación o Modo avión en la isla**, abre el panel o los ajustes rápidos de Android y toca ese interruptor por ti (si no lo encuentra, deja abierta la pantalla para que lo toques tú). Mientras tanto toma una captura de la pantalla y la pone encima, para que no veas el panel abrirse y cerrarse. | No lee lo que escribes ni el contenido de tus apps. En los paneles de Android solo busca el nombre del interruptor que pediste. La captura vive solo en la memoria unos instantes: nunca se guarda ni sale del teléfono. |
| Acceso a notificaciones | Leer la música (MediaSession), las llamadas, el temporizador del Reloj, la navegación de Maps, la grabación de pantalla y Quick Share. En "Todo en la isla", también los mensajes de WhatsApp, Telegram y las apps que agregues. | No guarda el texto de las notificaciones, ni tus respuestas, ni los nombres, y no los envía a ningún lado. |
| Notificaciones (opcional) | El aviso de seguridad "PixelCaps está apagado" en "Todo en la isla". | No muestra publicidad ni otros avisos. |
| Ejecutar al iniciar | Revisar al encender el teléfono si PixelCaps quedó activo, para el aviso de seguridad. | No se queda corriendo en segundo plano. |
| Modificar ajustes del sistema (opcional) | La barra de brillo y el botón de brillo automático de los accesos. | Solo cambia el brillo. |
| Dispositivos cercanos (opcional) | La batería de los auriculares Bluetooth al conectarlos. | No busca ni se conecta a dispositivos. |
| Calendario (opcional) | El dato "Próximo evento" del carrusel: el siguiente evento de los próximos 7 días. | No modifica tu calendario ni guarda los eventos. |
| Actividad física (opcional) | El dato "Pasos del día": lee el contador de pasos del teléfono al abrir el carrusel y una vez a la medianoche. | No usa GPS ni registra tus recorridos. |
| Acceso al uso (opcional, se da en Ajustes) | Los datos "Datos móviles usados hoy" y "Tiempo de pantalla". | No guarda tu historial de apps; solo suma el tiempo de hoy al abrir el carrusel. |
| Ubicación (opcional) | Mostrar el **nombre** de tu Wi‑Fi en "Red conectada" (Android lo exige para eso). Sin él se ve solo el tipo de red. | No consulta ni guarda tu ubicación. |
| Vibración, NFC y estado de Wi‑Fi/red | Vibración suave al tocar la isla; saber si Wi‑Fi, datos y NFC están encendidos para pintar los botones. | No usan internet. |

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
- Los mensajes solo viven en la memoria mientras se muestran: no se guardan ni se registran el texto, las respuestas ni los nombres.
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
- **Animación**: `SpringAnimation` sobre una sola forma dibujada a mano (bordes, alto, borde
  superior y una burbuja que brota para la isla dividida), sin `requestLayout` por cuadro; los
  contenidos se colocan una vez y solo cambian su alfa y escala.
- **Accesos**: las escrituras al sistema (brillo, volumen, linterna) van en un hilo aparte y solo
  se aplica el último valor; el sistema solo se escucha con la isla expandida abierta.
- **120 Hz sin gastar batería**: `setRequestedFrameRate(120f)` solo mientras se redibuja, y un
  "precalentamiento" de ~2 cuadros para que la pantalla LTPO suba a 120 Hz antes de moverse.
- **Barras**: onda Material 3 Expressive con el Path precalculado (`PintorBarra`); la misma clase
  dibuja los deslizadores de la configuración.
- **Ajustes**: un JSON en DataStore (el mismo formato del respaldo); el servicio lo relee solo al
  cambiar y prepara fuentes, estilos y colores una vez.

## Licencia

[GPL-3.0](LICENSE). Componentes de terceros y sus licencias: [AVISOS.md](AVISOS.md).
