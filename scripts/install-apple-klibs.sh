#!/usr/bin/env bash
# Legt Apples Plattform-Bibliotheken (UIKit, Foundation, posix …) in den
# Kotlin/Native-Compiler unter Linux, damit :ui dort für iOS übersetzt.
#
# Kotlin liefert sie nur mit dem macOS-Paket aus, der Compiler selbst kann
# unter Linux aber sehr wohl für Apple übersetzen — nur nicht linken. Das
# Paket kommt von Maven Central und muss zur Kotlin-Version passen.
#
# Voraussetzung: Gradle hat den Compiler schon geholt, etwa mit
#   ./gradlew :core:compileKotlinIosArm64 -Pkotlin.native.enableKlibsCrossCompilation=true
set -euo pipefail

# Bei einem Kotlin-Update beides anpassen: sha256sum des neuen Pakets.
KOTLIN_VERSION="2.0.21"
SHA256="c823759949725e7070f5dc20d3add822a322bc07a8d98d5449fbdbfc8d88b354"

cd "$(dirname "$0")/.."
project_version=$(sed -n 's/^kotlin = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
if [ "$project_version" != "$KOTLIN_VERSION" ]; then
  echo "Kotlin ist jetzt $project_version, dieses Skript kennt nur $KOTLIN_VERSION: Version und Prüfsumme oben nachziehen." >&2
  exit 1
fi

target="${KONAN_DATA_DIR:-$HOME/.konan}/kotlin-native-prebuilt-linux-x86_64-$KOTLIN_VERSION/klib/platform"
if [ ! -d "$target" ]; then
  echo "Kein Kotlin/Native-Compiler unter $target — erst :core für iOS übersetzen (siehe oben)." >&2
  exit 1
fi
if [ -d "$target/ios_arm64" ] && [ -d "$target/ios_simulator_arm64" ]; then
  echo "Apple-Bibliotheken liegen schon bereit."
  exit 0
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
name="kotlin-native-prebuilt-macos-aarch64-$KOTLIN_VERSION"
path="org/jetbrains/kotlin/kotlin-native-prebuilt/$KOTLIN_VERSION/kotlin-native-prebuilt-$KOTLIN_VERSION-macos-aarch64.tar.gz"

# Maven Central drosselt gelegentlich; Googles Spiegel hält dieselben
# Dateien. Welche Quelle auch antwortet, die Prüfsumme entscheidet.
fetched=false
for base in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2; do
  if curl -fsSL --retry 3 --max-time 300 -o "$work/kn.tgz" "$base/$path"; then
    fetched=true
    break
  fi
done
[ "$fetched" = true ] || { echo "Paket nicht erreichbar: $path" >&2; exit 1; }
echo "$SHA256  $work/kn.tgz" | sha256sum -c -

tar xzf "$work/kn.tgz" -C "$work" \
  "$name/klib/platform/ios_arm64" "$name/klib/platform/ios_simulator_arm64"
cp -r "$work/$name/klib/platform/ios_arm64" "$work/$name/klib/platform/ios_simulator_arm64" "$target/"
echo "Apple-Bibliotheken installiert: $target"
