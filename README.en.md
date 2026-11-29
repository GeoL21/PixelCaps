# PixelCaps

**English** · [Español](README.md)

A **dynamic island** for Android, tailored to the Pixel 9 Pro XL (works on Android 13 and later).
Over the front camera it shows your music, Telegram and WhatsApp messages, calls, the timer and
charging, with 120 Hz spring animations and an AMOLED black background.

- **Smooth**: 120 Hz animations with no dropped frames (measured on a Pixel 9 Pro XL).
- **Battery friendly**: everything is event-driven; at rest it draws nothing and the screen can drop to 1 Hz.
  It hides when the screen is off, in battery saver, in games, in full-screen videos and in landscape.
- **Private**: **no internet permission**. Nothing it sees ever leaves your phone.
- **Material You**: the app and the island take their colors from your wallpaper and follow it
  (or from your favorite color, if you pick one). The island is always AMOLED black.
- **Messages**: contact photo, name, time and message; tap the island for **Reply** and **Mark as read**.
- **Light and dark mode** for the settings app (light by default; dark is pure black).
- **In your language**: English and Spanish, following the phone (or the language you choose for the app).
- **Customizable**: colors, timing, priority between states, position and size, with a live preview.
  Font: Google Sans Flex. Icons: Tabler Icons.

> PixelCaps is an independent project and is **not affiliated with Google**. "Pixel" and "Google Sans Flex"
> are trademarks of Google LLC.

## Install

**Why it may be blocked:** Play Protect distrusts apps that use accessibility and read notifications
when they don't come from the Play Store, even though PixelCaps **has no internet permission**.

### Recommended: Obtainium (installs and updates by itself)

1. Install [Obtainium](https://github.com/ImranR98/Obtainium/releases) (a free app that downloads apps from GitHub).
2. In Obtainium tap **Add app**, paste `https://github.com/GeoL21/PixelCaps` and tap **Add**.
3. Tap **Install**. From then on it will let you know about every new version.
4. Open PixelCaps: the **welcome guide** takes you to each permission with one tap.

### Alternative: from the browser

1. Download the latest `PixelCaps-X.Y.apk` from [Releases](https://github.com/GeoL21/PixelCaps/releases).
2. If Play Protect blocks it: open **Play Store → your photo → Play Protect → ⚙️** and briefly turn off
   **Scan apps with Play Protect**.
3. Open the APK and allow **install unknown apps** for your browser or file manager.
4. **Turn "Scan apps with Play Protect" back on.**
5. Open PixelCaps and follow the guide.

**Check that the APK is the original** (optional): the SHA-256 fingerprint of the signing certificate is

```
2D:F7:21:13:12:C7:C1:89:0C:81:41:BE:E0:1F:BE:7C:8B:54:03:D9:EC:7F:B4:65:69:99:59:C2:82:46:60:9F
```

`apksigner verify --print-certs PixelCaps-X.Y.apk` must show that fingerprint.

## Permissions and what they are for

| Permission | What for | What it does NOT do |
|---|---|---|
| Accessibility service | Draw the island over the camera without the "display over other apps" permission, know which app is in front (games) and whether the status bar is visible (full screen). | It does not read screen content: only the type and position of windows. |
| Notification access | Read music (MediaSession), Telegram/WhatsApp messages and those of the apps you choose, calls and the Clock timer. | It does not store message text (only a fingerprint to avoid repeated alerts) and never sends it anywhere. |

**Double notifications**: when a message arrives, Android also shows its own pop-up notification and
the island covers half of it. *PixelCaps → Permissions → Avoid double notifications* has buttons that open
the WhatsApp and Telegram notification settings so you can turn off "Pop on screen".

**"Review app with full device access" warning**: Android shows it for any app that uses the
accessibility service for something other than helping people with disabilities (islands, gestures,
automation). It is not an analysis of PixelCaps. The app does not declare itself an "accessibility tool"
to avoid it, because it is not one. You can close the warning with the ✕.

**"Restricted setting"**: Android blocks these two permissions for apps installed outside a store.
If the switch is grayed out: tap it once, go to *Settings → Apps → PixelCaps → ⋮ →
Allow restricted settings* and try again. If the ⋮ doesn't appear, from a computer:
`adb shell appops set com.geol.pixelcaps ACCESS_RESTRICTED_SETTINGS allow`.

## Privacy

- No internet permission: it is technically impossible for PixelCaps to send data.
- Settings are stored only on your phone and are **not** included in Google's backup or in the
  transfer to another phone. To take them elsewhere: *Backup → Export*.
- No ads, analytics or trackers. See [AUDITORIA.md](AUDITORIA.md) (Spanish).

## Build

Linux, JDK 17 and the Android SDK (platform 37.2):

```sh
source herramientas/env.sh   # adjust the paths to your machine
./gradlew assembleRelease    # signs with ~/.local/share/pixelcaps/firma.properties if it exists
./gradlew assembleDebug      # includes an adb test receiver (debug only)
```

To sign with your own key create `~/.local/share/pixelcaps/firma.properties` with
`archivo=`, `alias=` and `clave=`. Without it, the release build is unsigned.

## Check smoothness

- Developer options → **Show refresh rate**: 120 while moving, 1–10 Hz when still.
- `adb shell dumpsys gfxinfo com.geol.pixelcaps reset`, use the island, then
  `adb shell dumpsys gfxinfo com.geol.pixelcaps framestats`: under `Window: PixelCaps`,
  `Janky frames` should be 0. Measure with the phone unlocked.

## How it's made

- **Windows**: two `TYPE_ACCESSIBILITY_OVERLAY` windows. The drawing window has a fixed size and never
  changes (resizing a window takes ~14 ms); the invisible touch window lives on another thread.
- **Animation**: `SpringAnimation` on a hand-drawn pill and its outline, with no per-frame
  `requestLayout`; contents are laid out once and only change their alpha.
- **120 Hz without wasting battery**: `setRequestedFrameRate(120f)` only while redrawing, plus a
  ~2-frame "warm-up" so the LTPO screen reaches 120 Hz before anything moves.
- **Bars**: Material 3 Expressive wave with a precomputed Path (`PintorBarra`); the same class
  draws the sliders of the settings app.
- **Settings**: one JSON in DataStore (the same format as the backup); the service rereads it only
  when it changes and prepares fonts, styles and colors once.

## License

[GPL-3.0](LICENSE). Third-party components and their licenses: [AVISOS.md](AVISOS.md).
