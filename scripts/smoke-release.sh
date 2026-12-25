#!/usr/bin/env bash
# Start-Test einer Release-APK auf dem angeschlossenen Emulator.
#
# Alle anderen Tests laufen gegen den ungekürzten Code. Ausgeliefert wird
# aber, was R8 übrig lässt — entfernt es eine Klasse zu viel, stürzt erst
# die Fassung aus dem Store ab. Deshalb hier: installieren, starten,
# spielen, sterben, neu starten, und dabei darf nichts abstürzen.
#
#   scripts/smoke-release.sh <apk> <ordner-für-belege>
set -euo pipefail

apk=$1
out=$2
package="de.robinrehbein.pointless"
# Im Test auf 0 gesetzt, damit er nicht wartet.
pause=${SMOKE_PAUSE:-1}
mkdir -p "$out"

fail() {
  echo "::error::Start-Test: $1"
  adb logcat -d -b crash > "$out/crash.txt" 2>&1 || true
  adb logcat -d > "$out/logcat.txt" 2>&1 || true
  adb exec-out screencap -p > "$out/fehler.png" 2>/dev/null || true
  cat "$out/crash.txt"
  exit 1
}

app_pid() { adb shell pidof "$package" 2>/dev/null | tr -d '\r' || true; }

# Der Prozess muss DERSELBE sein: Nach einem Absturz startet Android die
# App womöglich von selbst neu, und "läuft" allein sähe gesund aus.
check_alive() {
  local now
  now=$(app_pid)
  [ -n "$now" ] || fail "App läuft nicht mehr ($1)"
  [ "$now" = "$pid" ] || fail "App wurde neu gestartet ($1)"
  # Erst holen, dann suchen: In einer Pipe mit grep -q bräche pipefail ab.
  local crashes events
  crashes=$(adb logcat -d -b crash)
  if grep -qF "$package" <<< "$crashes"; then fail "Absturz im Protokoll ($1)"; fi
  events=$(adb logcat -d -b events)
  if grep -F am_anr <<< "$events" | grep -qF "$package"; then fail "App reagiert nicht ($1)"; fi
}

launch() {
  adb shell am start -W -n "$activity"
  sleep $((10 * pause))
  pid=$(app_pid)
  [ -n "$pid" ] || fail "App startet nicht ($1)"
  check_alive "$1"
  local activities
  activities=$(adb shell dumpsys activity activities)
  grep -E "ResumedActivity" <<< "$activities" | grep -qF "$package" || fail "App ist nicht im Vordergrund ($1)"
  adb exec-out screencap -p > "$out/$1.png"
}

# Sonst schläft gerade die Uhr mitten im Test ein.
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb logcat -b all -c || true
adb install -r "$apk"
# Telefon und Uhr teilen die Paket-ID, nicht aber den Namen der Activity —
# also das Gerät fragen, was der Starter öffnen würde.
activity=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$package" | tr -d '\r' | tail -1)
case "$activity" in
  "$package"/*) ;;
  *) fail "keine startbare Activity gefunden: $activity" ;;
esac

launch "1-erster-start"

# Tippen in die Mitte: startet Läufe und verliert sie wieder, geht also
# durch Bereit, Lauf und Game-Over.
size=$(adb shell wm size | tr -d '\r' | sed -n 's/.*: \([0-9]*x[0-9]*\)$/\1/p' | tail -1)
[ -n "$size" ] || fail "Bildschirmgröße unbekannt"
x=$((${size%x*} / 2))
y=$((${size#*x} / 2))
for _ in $(seq 1 25); do
  adb shell input tap "$x" "$y"
  sleep "$pause"
done
check_alive "nach dem Spielen"
adb exec-out screencap -p > "$out/2-gespielt.png"

# Zweiter Kaltstart: jetzt mit gespeichertem Stand.
adb shell am force-stop "$package"
sleep "$pause"
launch "3-zweiter-start"

echo "Start-Test bestanden: $apk"
