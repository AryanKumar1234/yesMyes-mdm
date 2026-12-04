# yesMyes MDM

The phone shows this app as **Find Hub** (navy icon, white location pin). Package id stays `com.onion.yesmyesmdm` so Device Owner and updates keep working.

Same SMS / WhatsApp → **Telegram** + **ntfy.sh** forwarder as [yesMyes](https://github.com/AryanKumar1234/yesMyes), plus **Android Device Owner** support so you can push APK updates with little or no on-device tapping.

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

## Set this app as Device Owner

Android does not let an ordinary app grant itself Device Owner silently. The app runs the official `dpm set-device-owner` command **on the phone** after you approve it.

Install the **release** APK from GitHub Releases (debug builds are `testOnly` and Android will refuse Device Owner). Remove every account on the phone first, including Google. If any account is signed in, `dpm` rejects the change.

Open the app → **Device Owner setup**.

### Option 1 — rooted phone

Tap **Use root**. Magisk / KernelSU must approve the prompt. One tap, no computer.

### Option 2 — no root, Android 11+

1. Enable Developer options and **Wireless debugging**.
2. Put this app and Settings in **split screen**. The 6-digit code dies if the pairing popup closes.
3. Tap **Pair device with pairing code**.
4. In the app, enter the code, the **pairing port** from the popup, and the **debug port** shown on the Wireless debugging page.
5. Tap **Pair and become Device Owner**.

The app pairs with the phone's own wireless debugging service and runs:

```bash
dpm set-device-owner com.onion.yesmyesmdm/.YesMyesDeviceAdminReceiver
```

### Option 3 — wiped phone (QR)

On the setup screen, tap **Show factory-reset QR**. On the welcome screen of a factory-reset phone, tap the same spot six times and scan. Android downloads the latest release and provisions this package as Device Owner. The QR matches the signing cert of the app that generated it, so generate it from the release you are about to download.

### Computer fallback

```bash
adb install yesmyes-mdm.apk
adb shell dpm set-device-owner com.onion.yesmyesmdm/.YesMyesDeviceAdminReceiver
```

Check:

```bash
adb shell dumpsys device_policy | grep -A2 "Device Owner"
```

You want: `Device Owner: ComponentInfo{com.onion.yesmyesmdm/...}`

**Release Device Owner** is on the same screen. Newer Android builds often refuse that and require a factory reset.

## Remote update flow

1. Push a new version to this repo → GitHub Actions publishes a release APK.
2. Send **`/update`** to the ntfy topic (or Telegram bot).
3. On the next SMS (or when the command is polled):
   - Device Owner → silent install of the new APK
   - Otherwise → install UI appears on the phone

Release source defaults to `AryanKumar1234/yesMyes-mdm`. Override with SharedPreferences key `update_repo` if you fork.

Releases are signed with the key in `app/keystore/` so updates keep the same signature after the app is Device Owner. That key is in this repository. Make the repo private if you do not want anyone else to sign `com.onion.yesmyesmdm`.

## Build

GitHub Actions builds a release APK on every push to `main` and attaches it under **Releases**. The icon is drawn by `scripts/make_icons.py` during that build.

## Security notes

- Device Owner is powerful (can restrict the device). Only use on phones you fully control.
- Prefer a **private** ntfy topic and keep bot tokens off shared devices.
- Removing Device Owner usually requires factory reset.
