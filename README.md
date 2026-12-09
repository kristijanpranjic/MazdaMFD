# Mazda MFD (Mazda 6 GG 2007 -> R34-style red linear gauges)

Kotlin + Jetpack Compose app. Reads the car through a Bluetooth ELM327 OBD-II adapter
(standard mode 01 PIDs over the car's CAN bus) and draws 7 white-framed rows with red bars,
laid out like the Nissan R34 GT-R multi-function display.

## Build
1. Open this folder in Android Studio (Koala or newer). Let Gradle sync (it creates the wrapper).
2. Run on a phone (Android 7.0+). The phone is forced to landscape.

## Use
- App starts in DEMO mode (animated values) so you can see the look without the car.
- Classic Bluetooth ELM327: pair it in Android Bluetooth settings (PIN 1234 or 0000), then tap CONNECT and pick it (listed as BT).
- Bluetooth LE adapters (Vgate vLinker / iCar Pro BT4.0): do NOT pair in Android settings. Ignition on, tap CONNECT, tap "Scan for BLE adapter", pick it (listed as BLE). DISCONNECT stops; DEMO restarts the demo; the last button toggles C/F.

## Rows and the PIDs behind them
| Row | PID | Note |
|---|---|---|
| BOOST | 01 0B minus 01 33 | MAP minus barometric. A non-turbo GG reads 0 or vacuum (negative), bar starts at -1.0 |
| RPM | 01 0C | |
| LOAD | 01 04 | |
| OIL-TEMP | 01 5C | Optional PID, many Mazda ECUs don't answer: row shows --- |
| W-TEMP | 01 05 | Coolant |
| THROTTLE | 01 11 | |
| INT-TEMP | 01 0F | |

The R34 rows OIL-PRESS, INJECTOR and EXH-TEMP need aftermarket sensors the GG doesn't have
or doesn't publish on the OBD port, so they are replaced with RPM, LOAD and THROTTLE.
Edit `Gauges.all` in `Obd.kt` to add or change rows (any standard PID works).

Not compiled in my environment (no Android SDK here), so expect to fix small things on first sync.

## Build the APK on GitHub (no Android Studio)
1. Create a new GitHub repository and upload everything in this folder (keep the `.github` folder).
2. Open the Actions tab, pick "Build APK", then Run workflow (it also runs on every push).
3. When it finishes, open the run and download the `MazdaMFD-debug-apk` artifact. Unzip it to get `app-debug.apk`.
4. Put your `supermolot.ttf` in `app/src/main/assets/fonts/` before uploading if you want the font.

## BLE notes
BleTransport (Transport.kt) auto-detects the serial characteristics (FFF0: FFF1/FFF2, 18F0: 2AF0/2AF1, FFE0: FFE1). On Android 11 and older, location permission and the phone's Location switch must be on for scanning.
