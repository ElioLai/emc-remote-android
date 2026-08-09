# EMC Remote Android

EMC Remote Android is a minimal Android control panel for an EMC chamber LAN service. It controls RE and REHF mast polarization (H/V) and the shared turntable's fixed display positions (0°, 90°, 180°, 270°, and 360°).

Android contains only the user interface and LAN API client. It does not contain instrument drivers, GPIB control, physical-angle conversion, or limit logic. `360°` is a fixed display position, not a command to rotate one full turn.

## Features

- Kotlin + Jetpack Compose single-page large-button interface.
- Always-available red turntable stop action.
- Fixed and manually entered display-angle controls.
- Android Keystore protection for the pairing token.
- UDP discovery with manual private-LAN address fallback.
- QR pairing using `emc-remote://pair` payloads; QR values are parsed as connection data, not commands.
- Demo mode for UI training and installation checks without network or hardware actions.

## Build and install

Requirements: JDK 17, Android SDK with compile SDK 36, and Gradle 9.5+.

```bash
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Windows service contract

The Android client accepts only `http://` URLs pointing to a private/link-local address or `localhost`. The service and firewall must remain on a trusted LAN or hotspot.

| Method | Path | Auth | Body |
| --- | --- | --- | --- |
| GET | `/health` | No | — |
| GET | `/info` | No | — |
| GET | `/auth-check` | Bearer | — |
| GET | `/api/v1/state` | Bearer | — |
| POST | `/api/v1/masts/re/polarization` | Bearer | `{"pol":"H"}` / `{"pol":"V"}` |
| POST | `/api/v1/masts/rehf/polarization` | Bearer | `{"pol":"H"}` / `{"pol":"V"}` |
| POST | `/api/v1/azimuth` | Bearer | `{"display_deg":0..360}` |
| POST | `/api/v1/turntable/stop` | Bearer | empty |

Every response should include `status`, `message`, and `state`. A `409` response indicates that local or automatic control currently owns the equipment. The Windows service remains responsible for physical mapping, soft limits, motion confirmation, readback, timeout handling, and audit logging.

## UDP discovery

The app sends `EMC_REMOTE_DISCOVER_V1` to IPv4 broadcast port `35491`. A compatible service can reply with JSON such as:

```json
{"service":"emc-remote","base_url":"http://192.168.0.25:8765","name":"EMC-Remote"}
```

If the network does not forward UDP broadcast, enter the private address manually.

## Safety boundary

This repository contains the Android UI and API integration layer only. It has not been connected to physical equipment. Before any real-world use, validate stop priority, serialized actuator access, local-control locking, limit handling, position/polarization readback, timeouts, and audit logs with an authorized Windows service and qualified site personnel.

## License

MIT License. See `LICENSE`.
