#!/usr/bin/env python3
"""Übernimmt getestete Builds aus den Test-Tracks in die Produktion.

Läuft im Workflow „In Produktion geben“. Umgebung: ACCESS_TOKEN, PHONE und
WEAR (versionCodes, leer = nicht anfassen), PERCENT, MODUS. Nur
MODUS=veroeffentlichen schreibt; sonst prüft Google die Änderung, und der
Entwurf wird verworfen.
"""

import json
import os
import sys
import urllib.error
import urllib.request

PKG = "de.robinrehbein.pointless"
BASE = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PKG}"

# (Eingabe, Test-Tracks, Produktions-Track)
FORMS = (
    ("PHONE", ("internal", "alpha"), "production"),
    ("WEAR", ("wear:internal",), "wear:production"),
)


def find_release(tracks, version_code):
    """Der Test-Release mit genau diesem versionCode, oder None."""
    for track in tracks:
        for release in track.get("releases", []):
            if version_code in release.get("versionCodes", []):
                return release
    return None


def production_releases(current, source, version_code, percent):
    """Die neue Release-Liste des Produktions-Tracks.

    `current` ist die bisherige Liste. Bei einem gestaffelten Rollout muss
    der voll ausgelieferte Release stehen bleiben: Ihn behalten alle, die
    den neuen noch nicht bekommen.
    """
    if not 1 <= percent <= 100:
        raise ValueError(f"Rollout {percent} % liegt nicht zwischen 1 und 100")
    live = [r for r in current if r.get("versionCodes") and r.get("status") != "draft"]
    newer = [c for r in live for c in r["versionCodes"] if int(c) > int(version_code)]
    if newer:
        raise ValueError(f"In Produktion ist schon ein neuerer Build: {', '.join(newer)}")
    release = {"versionCodes": [version_code], "status": "completed"}
    for key in ("name", "releaseNotes"):
        if source.get(key):
            release[key] = source[key]
    if percent == 100:
        return [release]
    full = [r for r in live if r["status"] == "completed" and version_code not in r["versionCodes"]]
    if not full:
        raise ValueError("Die erste Veröffentlichung geht nur an alle: Rollout 100 angeben")
    release.update(status="inProgress", userFraction=percent / 100)
    return [release, full[0]]


def call(method, path, body=None, raise_http=False):
    data = json.dumps(body).encode() if body is not None else (b"" if method == "POST" else None)
    request = urllib.request.Request(BASE + path, data=data, method=method, headers={
        "Authorization": f"Bearer {os.environ['ACCESS_TOKEN']}",
        "Content-Type": "application/json",
    })
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            raw = response.read()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as error:
        if raise_http:
            raise
        sys.exit(f"HTTP {error.code} bei {method} {path}:\n{error.read().decode(errors='replace')}")


def validate_edit(edit):
    """Prüft den Edit; gibt True zurück, wenn Play manuelle Review-Einreichung verlangt."""
    try:
        call("POST", f"/edits/{edit}:validate", raise_http=True)
        return False
    except urllib.error.HTTPError as error:
        detail = error.read().decode(errors="replace")
        if error.code == 400 and "changesNotSentForReview" in detail:
            print("Hinweis: Validierung verlangt changesNotSentForReview=true — committe ohne Auto-Review.")
            return True
        sys.exit(f"HTTP {error.code} bei POST /edits/{edit}:validate:\n{detail}")


def commit_edit(edit, skip_auto_review=False):
    """Committe den Edit; nach einer Ablehnung weicht Play auf manuelle Prüfung aus."""
    if skip_auto_review:
        result = call("POST", f"/edits/{edit}:commit?changesNotSentForReview=true")
        print("Wichtig: Änderungen jetzt einmalig in der Google Play Console unter „Übersicht über die Veröffentlichung“ zur Prüfung einreichen.")
        return result
    try:
        return call("POST", f"/edits/{edit}:commit", raise_http=True)
    except urllib.error.HTTPError as error:
        detail = error.read().decode(errors="replace")
        if error.code == 400 and "changesNotSentForReview" in detail:
            print("Hinweis: Google Play verlangt changesNotSentForReview=true — wiederhole ohne Auto-Review.")
            result = call("POST", f"/edits/{edit}:commit?changesNotSentForReview=true")
            print("Wichtig: Änderungen jetzt einmalig in der Google Play Console unter „Übersicht über die Veröffentlichung“ zur Prüfung einreichen.")
            return result
        sys.exit(f"HTTP {error.code} bei POST /edits/{edit}:commit:\n{detail}")


def summary(releases):
    return [{k: r.get(k) for k in ("name", "versionCodes", "status", "userFraction")} for r in releases]


def main():
    wanted = {key: os.environ.get(key, "").strip() for key, _, _ in FORMS}
    if not any(wanted.values()):
        sys.exit("Kein versionCode angegeben")
    if any(code and not code.isdigit() for code in wanted.values()):
        sys.exit("versionCodes bestehen nur aus Ziffern")
    percent = int(os.environ["PERCENT"])
    publish = os.environ.get("MODUS") == "veroeffentlichen"

    edit = call("POST", "/edits", {})["id"]
    tracks = {t["track"]: t for t in call("GET", f"/edits/{edit}/tracks").get("tracks", [])}
    for name, track in sorted(tracks.items()):
        print(name, json.dumps(summary(track.get("releases", [])), ensure_ascii=False))

    for key, sources, target in FORMS:
        code = wanted[key]
        if not code:
            continue
        source = find_release([tracks[s] for s in sources if s in tracks], code)
        if source is None:
            sys.exit(f"Build {code} liegt in keinem der Test-Tracks {', '.join(sources)}")
        try:
            releases = production_releases(tracks.get(target, {}).get("releases", []), source, code, percent)
        except ValueError as error:
            sys.exit(f"{target}: {error}")
        call("PUT", f"/edits/{edit}/tracks/{target}", {"track": target, "releases": releases})
        print("NEU", target, json.dumps(summary(releases), ensure_ascii=False))

    skip_auto_review = validate_edit(edit)
    print("Google hat die Änderung geprüft: gültig")
    if publish:
        print("Veröffentlicht, Edit", commit_edit(edit, skip_auto_review=skip_auto_review)["id"])
    else:
        call("DELETE", f"/edits/{edit}")
        print("Nur geprüft, nichts veröffentlicht")


if __name__ == "__main__":
    main()
