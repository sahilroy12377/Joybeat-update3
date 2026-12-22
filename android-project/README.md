# Joybeat — Native Android Audio Companion (Kotlin + Jetpack Compose + Material 3)

Joybeat is an offline, real-data Android companion app for:
- **Zebronics Zeb-Thunder** (Bluetooth over-ear headphones — `res/drawable/ic_device_zeb_thunder.png`)
- **OnePlus Nord Buds 3r** (Bluetooth TWS earbuds — `res/drawable/ic_device_nord_buds.png`, safe alias fallback when Android masks MAC IDs)
- **Makpower** (Wired 3.5mm earphone — `res/drawable/ic_device_makpower_premium.xml`)
- **Unknown Device Alert** (Multi-ring radar pulse with `"Srikn, this is not your device"`)

## Highlights
- **Jetpack Compose + Material 3** with a single cohesive SansSerif typography scale (`fontFeatureSettings = "tnum"`).
- **Gradle 8.9+ / AGP 8.7.3 / Kotlin 2.0.21** with Compose compiler plugin.
- **Horizontally Scrollable Section Bar** (`Devices`, `Graphs`, `Logs`, `Diagnostics`) synced with smooth `HorizontalPager` and **Auto-Slide toggle** (auto-pauses on touch, drag, log scroll, or pop-up).
- **Hero Featured Product Card**: side-by-side floating 3D-tilted artwork with live status, battery, and real `AudioManager.STREAM_MUSIC` volume badges.
- **Devices Deck**: horizontal swipe cards & vertical layout toggle showing 5 stacked metrics (**Connects**, **Drops**, **Sessions**, **Signal**, **First / 24h**) with **no Test button on Devices**.
- **Graphs & Planner**: offline clock-driven **Sun / Sunrise-Sunset Arc** (strictly null-safe `LocationManager?` with safe fallback coordinates), 24-hour activity chart, and Morning/Afternoon/Evening/Night planner slots.
- **Logs**: spacious editorial cards with **48h auto-delete** and human-readable disconnect reasons (`Range drop`, `Sudden drop`, `Manual disconnect`, `Ended on restart`).
- **Diagnostics**: live status and request flows for Bluetooth (`BLUETOOTH_CONNECT` + `BLUETOOTH_SCAN` `neverForLocation`), Notifications (`POST_NOTIFICATIONS`), and Screen Overlay (`SYSTEM_ALERT_WINDOW`), plus automatic Bluetooth enable prompt on open.
- **Background Pop-Up Reliability**: `START_STICKY` foreground service (`connectedDevice`) with `TYPE_APPLICATION_OVERLAY` pop-ups and high-priority notification fallback when overlay permission is off.
- **Theme Switcher**: persisted **Day**, **Night**, and **Dark** modes.

## Building in Android Studio / GitHub Actions
1. Open `android-project/` in Android Studio Ladybug+ (JDK 17).
2. Ensure Gradle wrapper JAR is generated locally via `gradle wrapper --gradle-version 8.9` (or use `gradle/actions/setup-gradle@v4` in CI).
3. Run:
   ```bash
   ./gradlew assembleDebug
   ```
   APK output: `app/build/outputs/apk/debug/app-debug.apk`.
