#!/usr/bin/env bash
#
# Builds GoStupidOS for the Nothing Phone (1).
#   bash os/scripts/build.sh [lineage-branch]      e.g. lineage-23.2 (the default)
#
# Run it inside tmux so a dropped SSH connection doesn't stop the build:
#   tmux new -s build      (reattach later with: tmux attach -t build)
#
set -euo pipefail

BRANCH="${1:-lineage-23.2}"
OS_DIR="$(cd "$(dirname "$0")/.." && pwd)"
REPO_ROOT="$(cd "$OS_DIR/.." && pwd)"
SRC="${SRC:-$HOME/android/lineage}"
RELEASE="$HOME/gostupidos-release"
KEYSTORE="$REPO_ROOT/app/signing/gostupid-debug.keystore"
EXPECTED_SHA1="eead3896f14845cbb628c77c4e600368cdd505d5"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"

step() { echo; echo "== $*"; }

step "1/4 Building the GoStupid app"
if [ ! -f "$KEYSTORE" ]; then
    echo "Missing $KEYSTORE"
    echo "Copy gostupid-debug.keystore from your PC first (see os/README.md)."
    exit 1
fi
(cd "$REPO_ROOT" && ./gradlew --no-daemon -q assembleDebug)
APK="$REPO_ROOT/app/build/outputs/apk/debug/app-debug.apk"
SIGNER="$("$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs "$APK" | sed -n 's/.*SHA-1 digest: //p' | head -1)"
if [ "$SIGNER" != "$EXPECTED_SHA1" ]; then
    echo "The app is signed with the wrong key ($SIGNER). Use the gostupid-debug.keystore from your PC."
    exit 1
fi

step "2/4 Downloading LineageOS $BRANCH source (about 100 GB, the slow part)"
mkdir -p "$SRC"
cd "$SRC"
if [ ! -d .repo ]; then
    repo init -u https://github.com/LineageOS/android.git -b "$BRANCH" --git-lfs --depth=1 --no-clone-bundle
fi
mkdir -p .repo/local_manifests
sed "s/@BRANCH@/$BRANCH/g" "$OS_DIR/local_manifests/gostupid.xml" > .repo/local_manifests/gostupid.xml
repo sync -c -j"$(nproc)" --force-sync --no-clone-bundle --no-tags --optimized-fetch --prune

step "3/4 Adding GoStupid"
mkdir -p vendor/extra
rsync -a --delete --exclude GoStupid.apk "$OS_DIR/vendor_extra/" vendor/extra/
cp "$APK" vendor/extra/GoStupid.apk

step "4/4 Building GoStupidOS (a few hours the first time)"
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

echo
echo "GoStupidOS is ready in $RELEASE:"
ls -lh "$RELEASE"
echo
echo "Copy it to your PC (run this in PowerShell on your PC):"
echo "  scp -r root@$(curl -fsS -4 https://ifconfig.me 2>/dev/null || echo YOUR_SERVER_IP):$RELEASE ."
