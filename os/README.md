# GoStupidOS

GoStupidOS is LineageOS for the Nothing Phone (1) with GoStupid built in as the whole phone:

- **No LineageOS apps.** The home screen, Dialer, Messages, Contacts, Camera, Clock, Gallery, Browser, Music and LineageOS's own updater are all left out. GoStupid replaces them.
- **GoStupid is part of the system.** It's a privileged system app, so the airplane mode and mobile data switches work.
- **It's the default from first boot.** GoStupid is the phone, SMS and home app straight away.
- **It has its own boot screen**, in black and white.

It's built the same way Light builds LightOS: Android underneath, with its own apps on top. The changes live in [`vendor_extra/`](vendor_extra). The build drops that folder into LineageOS's `vendor/extra` hook, so no LineageOS code is forked.

## What it costs

You rent a powerful server by the hour, build, download the result, then delete the server.

| | |
|---|---|
| Server | [Hetzner Cloud](https://www.hetzner.com/cloud) **CCX43**: 16 dedicated vCPU, 64 GB RAM, 360 GB disk |
| Price | about US$0.45–0.51 an hour, billed hourly |
| Time | about 1 hour to download the source, plus 3–5 hours for the first build |
| Total | about **US$3–4** (A$5–6) |

Billing only stops when you **delete** the server. A stopped server is still charged.

## 0. Check which LineageOS your phone runs

Run this in PowerShell with the phone plugged in:

```
adb shell getprop ro.lineage.version
```

If it prints `23.2-20261120-NIGHTLY-Spacewar`, your branch is **`lineage-23.2`**. Building the same version you already have means the phone's firmware is already right.

## 1. Make an SSH key (on your PC, once)

```
ssh-keygen -t ed25519
```

Press Enter at every question. Then print the public half and copy it:

```
Get-Content $env:USERPROFILE\.ssh\id_ed25519.pub
```

## 2. Rent the server

1. Sign up at [console.hetzner.com](https://console.hetzner.com). New accounts may be asked for ID.
2. Create a project, then **Add Server**:
   - **Location**: any, e.g. Falkenstein, Nuremberg or Helsinki.
   - **Image**: Ubuntu 24.04.
   - **Type**: Dedicated vCPU → **CCX43**. If it isn't available, try another location.
   - **Networking**: keep Public IPv4.
   - **SSH keys**: Add SSH key, then paste the line from step 1.
   - **Name**: `gostupid-build`.
3. Click **Create & Buy now** and note the server's IP address.

## 3. Set up the server

Connect from PowerShell, using your server's IP:

```
ssh root@SERVER_IP
```

Type `yes` the first time. Then, on the server:

```
git clone https://github.com/prettyaverage-maker/gostupid-os.git
```
```
bash gostupid-os/os/scripts/setup-server.sh
```

This takes about 5 minutes.

## 4. Copy your signing key to the server

The key is kept off GitHub. Open a **second** PowerShell window on your PC and copy it across:

```
scp C:\path\to\gostupid-debug.keystore root@SERVER_IP:/root/gostupid-os/app/signing/
```

Use the path where you saved the key. Using this key means GoStupid keeps the same identity, so app updates still install and your Spotify setup stays valid.

## 5. Build

Back in the server window:

```
tmux new -s build
```
```
bash gostupid-os/os/scripts/build.sh lineage-23.2
```

Use the branch from step 0. The build runs inside `tmux`, so you can close the window and it keeps going:

- To leave it running, press **Ctrl+B**, then **D**.
- To check on it later, run `ssh root@SERVER_IP` and then `tmux attach -t build`.

When it's done, the script prints the files and the command to download them.

## 6. Download, then delete the server

In PowerShell on your PC, inside your GoStupid folder:

```
scp -r root@SERVER_IP:/root/gostupidos-release .
```

Then, in the Hetzner console, open the server and choose **Delete**. That's what stops the charges.

## 7. Install on the phone

This **erases the phone**. The steps are the same as when you installed LineageOS.

1. Reboot to the bootloader:

    ```
    adb reboot bootloader
    ```

2. Flash the three images. Add `-S 16M` after `fastboot` if your USB port drops out, like last time.

    ```
    fastboot flash boot gostupidos-release\boot.img
    ```
    ```
    fastboot flash dtbo gostupidos-release\dtbo.img
    ```
    ```
    fastboot flash vendor_boot gostupidos-release\vendor_boot.img
    ```

3. Reboot into recovery:

    ```
    fastboot reboot recovery
    ```

4. In recovery, choose **Factory reset → Format data / factory reset**, then go back.
5. Choose **Apply update → Apply from ADB**, then run this on your PC, using the real file name:

    ```
    adb sideload gostupidos-release\gostupidos-YYYYMMDD-Spacewar.zip
    ```

   When the phone says **Signature verification failed**, choose **Yes**. It's signed by you, not by LineageOS.
6. Choose **Reboot system now**. You'll see the GoStupid boot screen.

## 8. First boot

1. Go through the short setup screens.
2. GoStupid opens and switches on USB debugging by itself. Plug in the PC and tap **Allow** on the phone when it asks.
3. Make GoStupid the device owner again, which turns on the lockdown:

    ```
    adb shell dpm set-device-owner com.gostupid.launcher/.AdminReceiver
    ```

4. Send the HERE key again, for Maps:

    ```
    adb shell am broadcast -n com.gostupid.launcher/.maps.HereKeyReceiver --es key YOUR_HERE_KEY
    ```

5. Send the Spotify client ID again, for Music:

    ```
    adb shell am broadcast -n com.gostupid.launcher/.music.SpotifyKeyReceiver --es id YOUR_CLIENT_ID
    ```

6. Reinstall the Spotify app (`adb install spotify.apk`), log in, then connect it in Music.

Airplane mode and mobile data now switch from the swipe-down menu and **Settings → Mobile network**.

## Updating

- **The GoStupid app**: same as now, `adb install -r -t gostupid-x.y.z.apk`. It stays a system app.
- **The whole OS** (a newer LineageOS base or a new boot screen): rent a server again and repeat steps 2–7. A full reflash erases the phone, so only do it when there's a reason to.

## If the build fails

Copy the last 50 lines from the server window and send them over. Common fixes:

- **`Missing .../gostupid-debug.keystore`**: step 4 was skipped.
- **Errors during `repo sync`**: the network hiccupped. Run the same build command again; it carries on where it stopped.
- **`No space left on device`**: the server needs a bigger disk. Pick CCX53 next time, or attach a 200 GB volume.
