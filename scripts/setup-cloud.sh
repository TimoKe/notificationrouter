#!/bin/bash
# Installs the Android SDK in a Claude cloud session. Takes about 20 seconds.
set -euo pipefail
SDK=/opt/android-sdk
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  repo=https://dl.google.com/android/repository
  zip=$(curl -sSf $repo/repository2-3.xml | grep -oE 'commandlinetools-linux-[0-9]+_latest.zip' | sort -t- -k3 -V | tail -1)
  tmp=$(mktemp -d)
  curl -sSf -o "$tmp/tools.zip" "$repo/$zip"
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$SDK/cmdline-tools"
  mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -rf "$tmp"
fi
"$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "platforms;android-37.2" "build-tools;36.0.0" "platform-tools" > /dev/null

# Maven Central rate-limits this environment, so use Google's official mirror of it.
mkdir -p ~/.gradle/init.d
cat > ~/.gradle/init.d/central-mirror.gradle.kts <<'EOF'
val mirror = "https://maven-central.storage-download.googleapis.com/maven2/"
fun RepositoryHandler.useMirror() = withType<MavenArtifactRepository>().configureEach {
    if (url.host == "repo.maven.apache.org" || url.host == "repo1.maven.org") setUrl(mirror)
}
beforeSettings { pluginManagement.repositories.useMirror(); dependencyResolutionManagement.repositories.useMirror() }
allprojects { repositories.useMirror(); buildscript.repositories.useMirror() }
EOF
