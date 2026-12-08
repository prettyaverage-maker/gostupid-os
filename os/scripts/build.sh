#!/usr/bin/env bash
#
# Builds GoStupidOS for the Nothing Phone (1).
#   bash os/scripts/build.sh [lineage-branch]      e.g. lineage-24.0 (the default)
#
# Run it inside tmux so a dropped SSH connection doesn't stop the build:
#   tmux new -s build      (reattach later with: tmux attach -t build)
#
set -euo pipefail

BRANCH="${1:-lineage-24.0}"
OS_DIR="$(cd "$(dirname "$0")/.." && pwd)"
REPO_ROOT="$(cd "$OS_DIR/.." && pwd)"
SRC="${SRC:-$HOME/android/lineage}"
RELEASE="$HOME/gostupidos-release"
KEYS="$HOME/gostupidos-keys"
KEYSTORE="$REPO_ROOT/app/signing/gostupid-debug.keystore"
EXPECTED_SHA1="eead3896f14845cbb628c77c4e600368cdd505d5"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"

step() { echo; echo "== $*"; }

step "1/5 Building the GoStupid app"
# Files uploaded through the browser SSH window land in your home folder; pick them up from there.
mkdir -p "$(dirname "$KEYSTORE")"
[ -f "$KEYSTORE" ] || { [ -f "$HOME/gostupid-debug.keystore" ] && cp "$HOME/gostupid-debug.keystore" "$KEYSTORE"; } || true
if [ ! -f "$KEYS/releasekey.pk8" ] && [ -f "$HOME/KEEP-PRIVATE-gostupidos-keys.tar.gz" ]; then
    mkdir -p "$KEYS" && tar -xzf "$HOME/KEEP-PRIVATE-gostupidos-keys.tar.gz" -C "$KEYS"
fi
if [ ! -f "$KEYSTORE" ]; then
    echo "Missing $KEYSTORE"
    echo "Copy gostupid-debug.keystore from your PC first (see os/README.md)."
    exit 1
fi
# The OS app only: the launcher is a separate product that is never built into the system.
(cd "$REPO_ROOT" && ./gradlew --no-daemon -q assembleOsDebug)
APK="$REPO_ROOT/app/build/outputs/apk/os/debug/app-os-debug.apk"
SIGNER="$("$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs "$APK" | sed -n 's/.*SHA-1 digest: //p' | head -1)"
if [ "$SIGNER" != "$EXPECTED_SHA1" ]; then
    echo "The app is signed with the wrong key ($SIGNER). Use the gostupid-debug.keystore from your PC."
    exit 1
fi

step "2/5 Downloading LineageOS $BRANCH source (about 100 GB, the slow part)"
mkdir -p "$SRC"
cd "$SRC"
if [ ! -d .repo ]; then
    repo init -u https://github.com/LineageOS/android.git -b "$BRANCH" --git-lfs --depth=1 --no-clone-bundle
fi
mkdir -p .repo/local_manifests
sed "s/@BRANCH@/$BRANCH/g" "$OS_DIR/local_manifests/gostupid.xml" > .repo/local_manifests/gostupid.xml
repo sync -c -j"$(nproc)" --force-sync --no-clone-bundle --no-tags --optimized-fetch --prune

step "3/5 Signing keys"
# GoStupidOS signs itself with your own keys, not Android's public test keys.
# The "platform" (system) key is your gostupid-debug.keystore, so GoStupid, signed with it,
# counts as part of the system: that's what airplane mode needs. It also keeps app updates
# and your Spotify fingerprint unchanged. The other keys are made once and reused, so later
# OS builds install as updates without wiping the phone.
if [ ! -f "$KEYS/releasekey.pk8" ]; then
    echo "Making new private keys in $KEYS"
    mkdir -p "$KEYS"
    subject='/C=AU/O=GoStupid/OU=GoStupidOS/CN=GoStupidOS'
    for cert in bluetooth cyngn-app media networkstack nfc releasekey sdk_sandbox shared testcert testkey verity; do
        [ -f "$KEYS/$cert.pk8" ] || printf '\n' | ./development/tools/make_key "$KEYS/$cert" "$subject" >/dev/null 2>&1 || true
        [ -f "$KEYS/$cert.pk8" ] || { echo "Couldn't make the $cert key"; exit 1; }
    done
fi
if [ ! -f "$KEYS/platform.pk8" ]; then
    tmp="$(mktemp -d)"
    keytool -importkeystore -noprompt -srckeystore "$KEYSTORE" -srcstorepass android -srcalias androiddebugkey \
        -destkeystore "$tmp/k.p12" -deststoretype PKCS12 -deststorepass android -destkeypass android >/dev/null 2>&1
    openssl pkcs12 -in "$tmp/k.p12" -passin pass:android -nokeys -clcerts | openssl x509 -out "$KEYS/platform.x509.pem"
    openssl pkcs12 -in "$tmp/k.p12" -passin pass:android -nocerts -nodes | openssl pkcs8 -topk8 -nocrypt -outform DER -out "$KEYS/platform.pk8"
    rm -rf "$tmp"
fi
PLATFORM_SHA1="$(openssl x509 -in "$KEYS/platform.x509.pem" -noout -fingerprint -sha1 | sed 's/.*=//; s/://g' | tr 'A-F' 'a-f')"
if [ "$PLATFORM_SHA1" != "$EXPECTED_SHA1" ]; then
    echo "The platform key doesn't match gostupid-debug.keystore ($PLATFORM_SHA1)."
    exit 1
fi
mkdir -p vendor/lineage-priv/keys
rsync -a --delete "$KEYS/" vendor/lineage-priv/keys/
echo 'PRODUCT_DEFAULT_DEV_CERTIFICATE := vendor/lineage-priv/keys/releasekey' > vendor/lineage-priv/keys/keys.mk
cat > vendor/lineage-priv/keys/BUILD.bazel <<'BAZEL'
filegroup(
    name = "android_certificate_directory",
    srcs = glob([
        "*.pk8",
        "*.pem",
    ]),
    visibility = ["//visibility:public"],
)
BAZEL

step "4/5 Adding GoStupid"
mkdir -p vendor/extra
rsync -a --delete --exclude GoStupid.apk "$OS_DIR/vendor_extra/" vendor/extra/
cp "$APK" vendor/extra/GoStupid.apk

# Don't enforce Factory Reset Protection. On the stock phone FRP guards against a thief resetting
# it and reusing it with the old Google account; on your own self-signed phone it only blocks you
# from setting a PIN (leftover FRP data from the Nothing firmware). Emptying ro.frp.pst switches
# the enforcement off, which is standard for a personal ROM.
FRP_PROP="device/nothing/Spacewar/properties/vendor.prop"
if [ -f "$FRP_PROP" ]; then
    sed -i 's#^ro.frp.pst=.*#ro.frp.pst=#' "$FRP_PROP"
    echo "FRP enforcement disabled (ro.frp.pst emptied)."
fi

step "5/5 Building GoStupidOS (a few hours the first time)"
export TARGET_BOOTANIMATION=vendor/extra/bootanimation/bootanimation.zip
set +eu
source build/envsetup.sh
breakfast Spacewar || exit 1
m bacon -j"$(nproc)" || exit 1
set -eu

OUT="$SRC/out/target/product/Spacewar"
ZIP="$(ls -t "$OUT"/lineage-*-Spacewar.zip | head -1)"
STAMP="$(date +%Y%m%d)"
mkdir -p "$RELEASE"
cp "$ZIP" "$RELEASE/gostupidos-$STAMP-Spacewar.zip"
for img in boot.img dtbo.img vendor_boot.img; do cp "$OUT/$img" "$RELEASE/"; done
(cd "$RELEASE" && sha256sum gostupidos-$STAMP-Spacewar.zip boot.img dtbo.img vendor_boot.img > SHA256SUMS)
# Your keys travel with the build so you can keep them safe on your PC. Without them,
# the next OS build can't update this one and the phone would need wiping.
tar -czf "$RELEASE/KEEP-PRIVATE-gostupidos-keys.tar.gz" -C "$KEYS" .

echo
echo "GoStupidOS is ready in $RELEASE:"
ls -lh "$RELEASE"
echo
echo "Your signing keys are in $RELEASE/KEEP-PRIVATE-gostupidos-keys.tar.gz. Keep it with gostupid-debug.keystore,"
echo "never on GitHub. The next OS build needs them to update the phone without wiping it."
echo
echo "Download each file with the browser SSH window's Download file button, using these paths:"
for f in "$RELEASE"/*; do echo "  $f"; done
