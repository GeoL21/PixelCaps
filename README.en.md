# PixelCaps

**English** · [Español](README.md)

A **dynamic island** for Android, tailored to the Pixel 9 Pro XL (works on Android 13 and later).
Over the front camera it shows your music, calls, the timer, navigation, screen recording and
system alerts, in the style of the Dynamic Island: a single shape that morphs with 120 Hz springs
(elongated, split in two or a card), with an AMOLED black background.

- **Smooth**: 120 Hz animations with no dropped frames (measured on a Pixel 9 Pro XL).
- **Battery friendly**: everything is event-driven; at rest it draws nothing and the screen can drop to 1 Hz.
  It hides when the screen is off, in games, in full-screen videos and in landscape.
- **Private**: **no internet permission**. Nothing it sees ever leaves your phone.
- **Material You**: the app and the island take their colors from your wallpaper and follow it
  (or from your favorite color, if you pick one). The island is AMOLED black. It keeps working in battery saver.
- **Activities**: music (artwork, equalizer, a draggable bar and a water drop in the artwork's colors when you tap its buttons), calls, timer, Google Maps,
  screen recording, microphone and camera in use. With two at once, the island splits.
- **Brief alerts**: charging, sound mode, Do Not Disturb, headphones (with their battery) and Quick Share.
- **Quick shortcuts**: tap the camera while the island is at rest and it expands with brightness,
  volume and up to 4 buttons of your choice: Wi‑Fi, mobile data, Wallet (NFC for 5 minutes), a flashlight
  with intensity, Bluetooth (hold it to see what's connected and its battery), location and airplane mode.
  Choose and order them in Settings, or turn them off with one switch.
- **Info carousel**: swipe ← → over the camera to glance at your next alarm, next event, battery,
  steps today, mobile data used today, screen time, Bluetooth devices, network and storage. A tap shows
  the details. You choose which ones and in what order (or turn it off); music and calls join on their own while active.
- **Notification mode** (Settings → Notifications):
  - **Stock** (default): every app shows its own notification, as if there were no island.
    Messages and calls from WhatsApp, Telegram and the phone don't go to the island.
  - **All in the island**: messages from WhatsApp, Telegram and any apps you add arrive in the island
    with a counter. **On tap** (default): the island alerts you in compact form with an animation in the
    app's color (Track, Water drop, Lightning, Shine sweep, Logo flash or Wave) and keeps its edge lit; a tap opens the message
    and another tap opens it in the app; touch and hold opens the shortcuts. **Automatic**: the message
    expands by itself. An open message stays until you close it with the X, open the chat or tap outside the
    island; it can also close by itself if you prefer. Incoming calls are shown by Android (they wake the screen); the island shows the
    ongoing call with its timer and a hang-up button. If the app still shows its pop-up (double notification), the island
    takes you to the exact setting to turn it off. If PixelCaps turns off, a notification warns you
    so you don't miss anything.
- **Light and dark mode** for the settings app (light by default; dark is pure black).
- **In your language**: English and Spanish, following the phone (or the language you choose for the app).
- **Customizable**: colors, timing, priority between states, island size (compact, shortcuts, notification and music) with a live preview on the real island.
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
| Accessibility service | Draw the island over the camera without the "display over other apps" permission, know which app is in front (games, music of the open app) and whether the status bar is visible (full screen). **Only when you tap Wi‑Fi, Data, Wallet, Bluetooth, Location or Airplane mode in the island**, it opens the Android panel or Quick Settings and taps that switch for you (if it can't find it, it leaves the screen open for you to tap). Meanwhile it takes a screenshot and places it on top, so you don't see the panel open and close. | It does not read what you type or the content of your apps. In the Android panels it only looks for the name of the switch you asked for. The screenshot lives only in memory for a moment: it is never saved and never leaves the phone. |
| Notification access | Read music (MediaSession), calls, the Clock timer, Maps navigation, screen recording and Quick Share. In "All in the island", also messages from WhatsApp, Telegram and the apps you add. | It does not store notification text, your replies or names, and never sends them anywhere. |
| Notifications (optional) | The "PixelCaps is off" safety notice in "All in the island". | No ads or other notices. |
| Run at startup | Checking at boot whether PixelCaps is active, for the safety notice. | It doesn't keep running in the background. |
| Modify system settings (optional) | The brightness bar and the auto-brightness button of the shortcuts. | It only changes brightness. |
| Nearby devices (optional) | The battery of Bluetooth headphones when they connect. | It does not scan for or connect to devices. |
| Calendar (optional) | The "Next event" carousel item: the next event in the coming 7 days. | It doesn't change your calendar or store events. |
| Physical activity (optional) | The "Steps today" item: reads the phone's step counter when you open the carousel and once at midnight. | It doesn't use GPS or record your routes. |
| Usage access (optional, granted in Settings) | The "Mobile data used today" and "Screen time" items. | It doesn't store your app history; it only adds up today's time when you open the carousel. |
| Location (optional) | Showing your Wi‑Fi **name** in "Connected network" (Android requires it for that). Without it you only see the network type. | It doesn't read or store your location. |
| Vibration, NFC and Wi‑Fi/network state | Soft vibration when you touch the island; knowing whether Wi‑Fi, data and NFC are on to paint the buttons. | They don't use the internet. |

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
- Messages only live in memory while shown: their text, your replies and names are never stored or logged.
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
- **Animation**: `SpringAnimation` on a single hand-drawn shape (edges, height, top edge and a
  bubble that sprouts for the split island), with no per-frame `requestLayout`; contents are laid
  out once and only change their alpha and scale.
- **Shortcuts**: writes to the system (brightness, volume, flashlight) run on a separate thread and
  only the latest value is applied; the system is only listened to while the expanded island is open.
- **120 Hz without wasting battery**: `setRequestedFrameRate(120f)` only while redrawing, plus a
  ~2-frame "warm-up" so the LTPO screen reaches 120 Hz before anything moves.
- **Bars**: Material 3 Expressive wave with a precomputed Path (`PintorBarra`); the same class
  draws the sliders of the settings app.
- **Settings**: one JSON in DataStore (the same format as the backup); the service rereads it only
  when it changes and prepares fonts, styles and colors once.

## License

[GPL-3.0](LICENSE). Third-party components and their licenses: [AVISOS.md](AVISOS.md).
