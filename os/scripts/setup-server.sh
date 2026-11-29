#!/usr/bin/env bash
#
# Prepares a fresh Ubuntu 24.04 server to build GoStupidOS. Run once:
#   sudo bash gostupid-os/os/scripts/setup-server.sh
#
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then echo "Run this with sudo."; exit 1; fi
BUILDER="${SUDO_USER:-root}"

echo "== Build tools"
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y \
    bc bison build-essential ccache curl flex g++-multilib gcc-multilib git git-lfs gnupg gperf \
    imagemagick lib32readline-dev lib32z1-dev libdw-dev libelf-dev libncurses-dev libsdl1.2-dev \
    libssl-dev libxml2 libxml2-utils lz4 lzop pngcrush protobuf-compiler python3-protobuf \
    python-is-python3 rsync schedtool squashfs-tools tmux unzip xsltproc zip zlib1g-dev \
    openjdk-17-jdk-headless openssl
git lfs install --system

echo "== repo"
curl -fsSL https://storage.googleapis.com/git-repo-downloads/repo -o /usr/local/bin/repo
chmod a+x /usr/local/bin/repo

# repo needs a name and email for its own bookkeeping; nothing is published with them.
as_builder() { sudo -u "$BUILDER" -H "$@"; }
as_builder git config --global user.name >/dev/null || as_builder git config --global user.name "GoStupid Builder"
as_builder git config --global user.email >/dev/null || as_builder git config --global user.email "builder@localhost"
as_builder git config --global color.ui false

echo "== Android SDK (for building the GoStupid app)"
SDK=/opt/android-sdk
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    mkdir -p "$SDK/cmdline-tools"
    curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o /tmp/cmdline-tools.zip
    unzip -q /tmp/cmdline-tools.zip -d "$SDK/cmdline-tools"
    mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
    rm /tmp/cmdline-tools.zip
fi
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0" "platform-tools" >/dev/null
# Gradle adds missing SDK pieces on its own, so the builder (not just root) must own the folder.
chown -R "$BUILDER" "$SDK"
echo "export ANDROID_HOME=$SDK" > /etc/profile.d/android-sdk.sh

echo "== Swap (insurance against running out of memory)"
if ! swapon --show | grep -q .; then
    fallocate -l 32G /swapfile
    chmod 600 /swapfile
    mkswap /swapfile >/dev/null
    swapon /swapfile
    echo "/swapfile none swap sw 0 0" >> /etc/fstab
fi

echo
echo "Server ready. Next: copy your signing key here, then run os/scripts/build.sh (see os/README.md)."
