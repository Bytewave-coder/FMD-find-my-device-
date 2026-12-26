# FMD — Find My Device (Jetpack Compose Edition)

Modern Kotlin + Jetpack Compose + Gradle Kotlin DSL rewrite of **FMD Android (v0.17.1)** enhanced with a dedicated **Stolen / Lost Mode** anti-theft protection dashboard.

## Features
- **Stolen / Lost Mode (`fmd stolen [on | off <password>]`)**
  - Auto-locks the device via Device Administrator when enabled.
  - Full-screen lock-screen-bypassing alert displaying your **owner contact phone number** with a one-tap **Call Owner** button and recovery message.
  - Maximum-volume alarm siren with continuous **volume lock** enforcement and spoken **Text-to-Speech** alert (*"This phone is stolen. Please return this phone to the owner."*).
  - Password-protected disarm using PBKDF2-hashed recovery password storage (blocks Back navigation while armed).
  - Automatically relaunches the alert screen after a reboot via `BootReceiver` if Stolen Mode was active.
  - Live GPS tracking loop synced directly to your connected **FMD Server v2** site (with automatic GPS enable when `WRITE_SECURE_SETTINGS` is granted via ADB).
- **14 Remote Commands**: `stolen`, `locate`, `ring`, `lock`, `flash`, `camera`, `stats`, `bluetooth`, `bluetoothscan`, `gps`, `nodisturb`, `ringermode`, `delete`, `help`.
- **4 Transport Channels**: SMS, Notification Reply, FMD Server v2 (Retrofit + OkHttp), and In-App command tester.
- **Room Access Control Database**: Trusted phone numbers, PBKDF2-hashed SMS & Notification passwords, 10-minute temporary allowlist, and per-command `FmdPermission` bitmask editor.
- **Encrypted Settings Backup**: Export and import JSON settings via Storage Access Framework with optional AES-256-GCM encryption.
- **Adaptive Material 3 UI**: Preserves FMD's forest-green theme with local `Plus Jakarta Sans` and `JetBrains Mono` typography, edge-to-edge insets, and automatic `NavigationBar` / `NavigationRail` switching.

## Important Android OS Limitations
- **Physical Power-Off Button**: Standard non-rooted Android does not allow third-party apps to disable or intercept the hardware power-off menu. FMD mitigates this by auto-locking immediately and relaunching Stolen Mode on reboot via `BootReceiver`.
- **Silent Background Screenshots**: Android requires explicit user consent (`MediaProjection`) for screen capture; silent background screenshots without consent are prohibited by the OS.
- **Automatic GPS Toggling**: Requires granting `android.permission.WRITE_SECURE_SETTINGS` via ADB:
  ```sh
  adb shell pm grant com.aistudio.fmd.bwxqkm android.permission.WRITE_SECURE_SETTINGS
  ```

## License
Based on FMD Android v0.17.1 (`GPLv3-or-later`).
