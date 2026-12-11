#!/usr/bin/env bash
# One-time setup + build for Hisab.
# Installs Java 17 and the Android SDK (via Homebrew), creates your signing key,
# and builds the installable APK. Safe to run again; finished steps are skipped.
set -euo pipefail
cd "$(dirname "$0")"

step() { printf "\n\033[1m==> %s\033[0m\n" "$1"; }

step "Installing Java 17, Gradle and Android command-line tools (Homebrew)"
brew list openjdk@17 >/dev/null 2>&1 || brew install openjdk@17
brew list gradle >/dev/null 2>&1 || brew install gradle
brew list --cask android-commandlinetools >/dev/null 2>&1 || brew install --cask android-commandlinetools

export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$(brew --prefix)/share/android-commandlinetools"
export PATH="$JAVA_HOME/bin:$PATH"

step "Installing Android SDK packages"
yes | sdkmanager --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
sdkmanager --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
echo "sdk.dir=$ANDROID_HOME" > local.properties

if [ ! -f gradle/wrapper/gradle-wrapper.jar ]; then
  step "Creating the Gradle wrapper"
  tmp="$(mktemp -d)"
  (cd "$tmp" && touch settings.gradle && gradle wrapper --gradle-version 8.11.1 --distribution-type bin -q)
  cp "$tmp/gradlew" "$tmp/gradlew.bat" .
  cp "$tmp/gradle/wrapper/gradle-wrapper.jar" gradle/wrapper/
  chmod +x gradlew
  rm -rf "$tmp"
fi

if [ ! -f keystore.properties ]; then
  step "Creating your personal signing key"
  pass="$(openssl rand -hex 16)"
  keytool -genkeypair -keystore hisab-release.jks -alias hisab \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$pass" -keypass "$pass" \
    -dname "CN=Hisab, O=Personal, C=BD" >/dev/null 2>&1
  cat > keystore.properties <<EOF
storeFile=hisab-release.jks
storePassword=$pass
keyAlias=hisab
keyPassword=$pass
EOF
  echo "Created hisab-release.jks + keystore.properties."
  echo "Keep a copy of BOTH somewhere safe. Without them you can't update the app later."
fi

step "Running tests"
./gradlew --quiet test

step "Building the app"
./gradlew --quiet assembleRelease

apk="app/build/outputs/apk/release/app-release.apk"
cp "$apk" Hisab.apk
step "Done"
echo "APK: $(pwd)/Hisab.apk"
echo
echo "Install on your phone, either:"
echo "  1) USB: enable Developer options > USB debugging, plug in, then run:"
echo "       $ANDROID_HOME/platform-tools/adb install -r Hisab.apk"
echo "  2) Copy Hisab.apk to the phone (Drive, cable, Telegram to yourself) and tap it."
