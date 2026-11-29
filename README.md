# yesMyes MDM

Same SMS / WhatsApp → **Telegram** + **ntfy.sh** forwarder as [yesMyes](https://github.com/AryanKumar1234/yesMyes), plus **Android Device Owner** support so you can push APK updates with little or no on-device tapping.

Package id: `com.onion.yesmyesmdm` (can sit next to the non-MDM app).

## Why Device Owner?

On a normal phone, Android always asks the user to confirm an APK install.  
If this app is set as **Device Owner**, it can use `PackageInstaller` to install updates **silently**.

| Role | `/update` behavior |
|------|--------------------|
| **Device Owner** | Downloads APK from GitHub Releases and installs silently |
| Not Device Owner | Downloads APK and opens the system install screen (one confirm) |

## Commands (ntfy topic or Telegram bot)

Same as yesMyes, plus `/update`:

| Command | Effect |
|---------|--------|
| `/start` / `/stop` / `/start all` / … | Enable / disable forwarding |
| `/view` | Each online device replies with status |
| **`/update`** | Check latest GitHub release and install APK |

Commands are applied when the next SMS is processed (lightweight, no always-on service).

## One-time Device Owner setup

Device Owner can only be set when the phone is in a clean state (typically **no Google accounts**, often right after factory reset).

### Option A — ADB (dev / test phones)

1. Factory-reset the phone (or use a spare with no accounts).
2. Enable Developer options + USB debugging.
3. Install this APK once:
   ```bash
   adb install yesmyes-mdm.apk
   ```
4. Claim Device Owner:
   ```bash
   adb shell dpm set-device-owner com.onion.yesmyesmdm/.YesMyesDeviceAdminReceiver
   ```
5. You should see success (no error). Reboot optional.
6. Open the app → Help ×6 → configure ntfy / Telegram as usual.

### Option B — QR / Android Enterprise provisioning

Use standard Android Enterprise **device-owner** provisioning with this package as the admin app (advanced; needs your own DPC flow or a third-party MDM that can install this APK).

### Check status

In `adb shell`:

```bash
adb shell dumpsys device_policy | grep -A2 "Device Owner"
```

You want something like: `Device Owner: ComponentInfo{com.onion.yesmyesmdm/...}`

## Remote update flow

1. Push a new version to this repo → GitHub Actions publishes a release APK.
2. Send **`/update`** to the ntfy topic (or Telegram bot).
3. On the next SMS (or when the command is polled):
   - Device Owner → silent install of the new APK  
   - Otherwise → install UI appears on the phone  

Release source defaults to `AryanKumar1234/yesMyes-mdm`. Override with SharedPreferences key `update_repo` if you fork.

## Build

GitHub Actions builds a debug APK on every push to `main` and attaches it under **Releases**.

## Security notes

- Device Owner is powerful (can restrict the device). Only use on phones you fully control.
- Prefer a **private** ntfy topic and keep bot tokens off shared devices.
- Removing Device Owner usually requires factory reset.
