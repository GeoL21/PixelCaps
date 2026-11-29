# Isla

Isla dinámica personal para el Pixel 9 Pro XL (Android 17). Vistas nativas, animaciones con
resortes a 120 Hz, fondo negro AMOLED y todo configurable. Solo para uso propio: se instala con adb.

## Compilar (Linux)

```sh
source herramientas/env.sh          # JDK 17, SDK y caché de Gradle en /mnt/datos
./gradlew assembleRelease           # versión optimizada y firmada (~5,4 MB)
./gradlew assembleDebug             # versión de depuración (misma firma)
```

La clave de firma vive **fuera del repositorio**: `~/.local/share/isla/` (`isla.p12`,
`clave.txt`, `firma.properties`). Sin ella, la versión optimizada sale sin firmar.
Haz una copia de seguridad de esa carpeta: sin la clave no se puede actualizar Isla sin desinstalarla.

## Instalar

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
# Aplicar el perfil de arranque ya (si no, Android lo hace solo en segundo plano):
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE com.geol.isla/androidx.profileinstaller.ProfileInstallReceiver
adb shell cmd package compile -m speed-profile -f com.geol.isla
```

## Permisos (una sola vez)

1. **Ajustes restringidos** (por instalar con adb): intenta activar el servicio de
   accesibilidad (paso 2); cuando salga el aviso de "Ajuste restringido", ve a
   Ajustes → Apps → Isla → **⋮** → **Permitir ajustes restringidos**.
   Si el ⋮ no aparece, desde la PC:
   `adb shell appops set com.geol.isla ACCESS_RESTRICTED_SETTINGS allow`
2. **Accesibilidad**: Ajustes → Accesibilidad → Apps descargadas → Isla → activar.
3. **Acceso a notificaciones**: Ajustes → Notificaciones → Lectura, respuesta y control
   de notificaciones → Isla → activar.

La app Isla → **Permisos** tiene botones directos a cada pantalla y marca ✓ lo que ya está activo.

## Verificar la fluidez

- **En el teléfono**: Opciones de desarrollador → **Mostrar frecuencia de actualización**.
  Debe marcar 120 mientras la isla se mueve y bajar (1–10 Hz) cuando está quieta.
- **Cuadros saltados** (meta: 0 en las transiciones):
  ```sh
  adb shell dumpsys gfxinfo com.geol.isla reset
  # … usar la isla (tocar la píldora, pausar, cambiar de canción) …
  adb shell dumpsys gfxinfo com.geol.isla framestats
  ```
  Mira la sección `Window: Isla`: `Janky frames` debe ser 0. Mide con el teléfono
  **desbloqueado** (la pantalla de bloqueo agrega saltos que no son de la isla).

## Pruebas (solo versión de depuración)

```sh
adb shell am broadcast -a com.geol.isla.PRUEBA --es estado musica|telegram|whatsapp|otras|carga|llamada|tiempo|fin_llamada|fin_tiempo|fin_musica|nada
adb shell am broadcast -a com.geol.isla.PRUEBA --es velocidad suave|normal|rapido
adb shell "am broadcast -a com.geol.isla.PRUEBA --es ajustes '{\"colores\":{\"acento\":\"#FF8AB4F8\"}}'"
adb shell am broadcast -a com.geol.isla.PRUEBA --ez restaurar true
```

## Cómo está hecha (resumen)

- **Ventanas**: dos `TYPE_ACCESSIBILITY_OVERLAY` (sin permiso de superposición): la de dibujo
  tiene tamaño fijo y nunca cambia (cambiar el tamaño de una ventana tarda ~14 ms); la de
  toque, invisible y del tamaño de la isla, vive en otro hilo.
- **Animación**: la forma se anima con `SpringAnimation` dibujando una píldora propia y su
  contorno; sin `requestLayout` por cuadro. Los contenidos se colocan una vez y solo cambian
  su alfa (capa por hardware solo durante el fundido).
- **120 Hz sin gastar batería**: `setRequestedFrameRate(120f)` solo mientras se redibuja; en
  reposo no hay voto y la pantalla LTPO baja sola. Antes de mover nada se espera a que la
  pantalla suba a 120 Hz (tarda ~2 cuadros).
- **Batería**: todo por eventos; se suspende con la pantalla apagada, en ahorro de batería,
  en juegos, en pantalla completa y en horizontal.
- **Barras**: onda Material 3 Expressive dibujada a mano (`PintorBarra`), con el Path
  precalculado; la misma clase dibuja los deslizadores de la configuración.
- **Ajustes**: un JSON en DataStore (el mismo formato del respaldo); el servicio lo relee solo
  al cambiar y prepara fuentes, estilos y colores una vez.

Fuentes incluidas (licencia SIL OFL, ver `app/src/main/assets/fuentes/licencias/`):
Roboto Flex, Inter, Manrope y Outfit.
