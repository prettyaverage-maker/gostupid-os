# GoStupidOS

GoStupidOS is LineageOS for the Nothing Phone (1) with GoStupid built in as the whole phone:

- **No LineageOS apps.** The home screen, Dialer, Messages, Contacts, Camera, Clock, Gallery, Browser, Music and LineageOS's own updater are all left out. GoStupid replaces them.
- **GoStupid is part of the system.** It's built in as a privileged app and signed with the system's own key, so the airplane mode and mobile data switches work.
- **It's signed with your own keys.** Android's public test keys aren't used. The system key is your `gostupid-debug.keystore`, so GoStupid updates install exactly as they do today.
- **It's the default from first boot.** GoStupid is the phone, SMS and home app straight away.
- **It has its own boot screen**, in black and white.

It's built the same way Light builds LightOS: Android underneath, with its own apps on top. The changes live in [`vendor_extra/`](vendor_extra). The build drops that folder into LineageOS's `vendor/extra` hook, so no LineageOS code is forked.

## What it costs

You build on a rented Google Cloud server, download the result, then delete the server.

| | |
|---|---|
| Server | Google Compute Engine **n2-highmem-8**: 8 vCPU, 64 GB RAM, 400 GB disk |
| Price | about US$0.55 an hour, paid from the **US$300 free trial credit** new accounts get |
| Time | about 1 hour to download the source, plus 5–7 hours for the first build |
| Total | about US$5 of credit, so **nothing out of pocket** |

The free trial caps you at 8 CPUs, which is why it's n2-highmem-8. Charges only stop when you **delete** the server.

## 0. Check which LineageOS your phone runs

Run this in PowerShell with the phone plugged in:

```
adb shell getprop ro.lineage.version
```

If it prints `24.0-20261125-NIGHTLY-Spacewar`, your branch is **`lineage-24.0`**. Building the version you already have means the phone's firmware is already right.

## 1. Google Cloud account

1. Sign up at [cloud.google.com/free](https://cloud.google.com/free) with a Google account and a card. Google doesn't charge the card unless you upgrade to a paid account.
2. Open the [Compute Engine page](https://console.cloud.google.com/compute/instances). If it asks you to **Enable** the Compute Engine API, do that and wait a minute.

## 2. Create the server

On the Compute Engine page, click **Create instance**:

- **Name**: `gostupid-build`.
- **Region**: `us-central1 (Iowa)`, the cheapest. Leave **Zone** on Any.
- **Machine configuration**: General purpose → **N2** → machine type **n2-highmem-8** (8 vCPU, 64 GB memory).
- **OS and storage** → **Change**:
  - **Operating system**: Ubuntu.
  - **Version**: **Ubuntu 24.04 LTS** (x86/64, not Arm).
  - **Boot disk type**: Balanced persistent disk.
  - **Size**: **400** GB.
  - Click **Select**.
- Leave everything else as it is, then click **Create**.

If Google says you've hit a quota, check the machine type is n2-highmem-8 (8 CPUs).

## 3. Set up the server

On the Compute Engine page, click **SSH** next to `gostupid-build`. A terminal window opens in your browser; click **Authorize** if asked. Then paste these commands one at a time. Right-click pastes into the window.

```
git clone https://github.com/prettyaverage-maker/gostupid-os.git
```
```
sudo bash gostupid-os/os/scripts/setup-server.sh
```

This takes about 5 minutes.

## 4. Upload your keys

In the SSH window, click **Upload file** (at the top, sometimes under the gear menu) and choose your **`gostupid-debug.keystore`**. It becomes GoStupidOS's system key, so GoStupid keeps its identity: app updates still install and your Spotify setup stays valid.

**Rebuilding later?** Also upload **`KEEP-PRIVATE-gostupidos-keys.tar.gz`** from your first build. On the first build the script makes these keys for you.

## 5. Build

In the SSH window:

```
tmux new -s build
```
```
bash gostupid-os/os/scripts/build.sh lineage-24.0
```

Use the branch from step 0. The build runs inside `tmux`, so you can close the browser window and it keeps going. To check on it later, click **SSH** again and run:

```
tmux attach -t build
```

When it's done, it lists the files to download.

## 6. Download, then delete the server

In the SSH window, click **Download file** and paste each path the script printed, one at a time:

- the `gostupidos-…-Spacewar.zip`
- `boot.img`, `dtbo.img` and `vendor_boot.img`
- **`KEEP-PRIVATE-gostupidos-keys.tar.gz`**

Put them all in one folder on your PC called `gostupidos-release`. Keep the keys file with your keystore and never put it on GitHub. Every future OS build needs it to update the phone without wiping it.

Then, on the Compute Engine page, tick `gostupid-build` and click **Delete**. That's what stops the charges.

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

   If the phone says **Signature verification failed**, choose **Yes**. It's signed with your keys, not LineageOS's.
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

**The GoStupid app** is where almost all changes happen: new features, fixes, design. Updating takes seconds, with no server and no wipe:

```
adb install -r -t gostupid-x.y.z.apk
```

It stays a built-in system app with its system rights, because it's signed with the same key as the system.

**The whole OS** only needs rebuilding for a newer LineageOS base (security fixes), a new boot screen, or system-level changes. It costs about US$3 each time:

One kind of app change also needs it: when GoStupid starts using a **new system-level permission**. Android only gives an updated system app those if the copy built into the OS already asked for them (or `os/vendor_extra/permissions/signature-permissions-gostupid.xml` lists them). Direct fingerprint unlock on the lock screen is the first feature like this.

To build from a branch other than `main`, clone that branch in step 3, for example:

```
git clone -b prototype/together https://github.com/prettyaverage-maker/gostupid-os.git
```

1. Create a server again and follow steps 2–6. Upload **both** the keystore and `KEEP-PRIVATE-gostupidos-keys.tar.gz` in step 4.
2. On the phone, reboot to recovery:

    ```
    adb reboot recovery
    ```

3. Choose **Apply update → Apply from ADB**, then sideload the new zip:

    ```
    adb sideload gostupidos-release\gostupidos-YYYYMMDD-Spacewar.zip
    ```

    Skip the factory reset. Your data, device owner setup, keys and Spotify login all stay.

The no-wipe update only works if the new build uses the same keys and the same or a newer LineageOS version. Without the keys file, the phone needs a full wipe.

## The boot screen

The GoStupid boot animation is `os/vendor_extra/bootanimation/bootanimation.zip`, drawn by a script so it can be changed and regenerated:

```
python3 os/scripts/make-bootanimation.py
```

It needs Pillow (`pip install pillow`). A new animation only appears after the OS is rebuilt and flashed.

The **NOTHING** screen that shows first, with the unlocked-bootloader warning, comes from the phone's firmware before any operating system loads. GoStupidOS doesn't change it: there's no supported way to, and writing to that part of the phone risks one that won't start.

## Setting a PIN (factory reset protection)

The Nothing firmware leaves a factory-reset-protection (FRP) record on the phone. On a self-signed build that record blocks you from setting a screen-lock PIN, with "Cannot change credential while factory reset protection is active", and without a PIN you can't enrol a fingerprint either. The build turns FRP enforcement off by emptying `ro.frp.pst`, which is normal for a personal ROM, so after flashing a build from this kit you can set a PIN and fingerprint normally. This only affects your own phone; there is no Google account tied to it.

## If the build fails

Copy the last 50 lines from the server window and send them over. Common fixes:

- **`Missing .../gostupid-debug.keystore`**: step 4 was skipped. Upload the keystore, then run the build command again.
- **Errors during `repo sync`**: the network hiccupped. Run the same build command again; it carries on where it stopped.
- **`No space left on device`**: the disk is too small. In Compute Engine, open the server's disk, click **Edit**, raise the size to 500 GB, then run the build command again.
