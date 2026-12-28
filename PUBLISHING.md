# DOTTIE. — Weg in den Play Store

Fahrplan und Anleitungen für die Veröffentlichung. Stand: v2.37+ (Launch-Readiness).
Priorisierte Go-Live-Checkliste, fertige Launch-Posts, Video-Skripte und KPI-/A/B-Entscheidungsregeln stehen ergänzend in [docs/LAUNCH_PLAYBOOK.md](docs/LAUNCH_PLAYBOOK.md).

## Checkliste

- [x] Keystore rotieren (`PUNKT_KEYSTORE_*` Secrets in GitHub Actions aktiv, alter Test-Keystore entfernt)
- [x] Play-Console-Konto anlegen (25 $ einmalig, [play.google.com/console](https://play.google.com/console))
- [x] Dottie-Service-Konto und GitHub-OIDC-Pool anlegen (Anleitung unten)
- [x] GitHub Pages aktivieren → Datenschutz-URL (Anleitung unten)
- [x] ASO-Store-Texte in 5 Sprachen unter `store/listings/{en-US,de-DE,es-ES,pt-BR,fr-FR}/` vorbereitet
- [ ] Store-Eintrag in der Play Console anlegen (Texte aus `store/listings/`, Icons liegen im Repo)
- [x] Feature-Grafik 1024×500 px je Sprache (`store/feature-graphic.png`, `store/feature-graphic-en.png`, Generator: `store/generate_brand_assets.py`)
- [x] Screenshots 1080×1920: 7 echte Spiel-Motive je in DE und EN (`StoreShots` + `store/compose_store_assets.py`), 6 Motive je in ES/PT/FR sowie 5 Wear-OS-Motive je Sprache unter `store/screenshots/`
      (Skin-Prüfung: `python3 store/check_skin_paint.py`)
- [x] Promo-Video-Pipeline (`store/generate_promo_video.py`) eingerichtet — MP4 für Play Store / Social vor Upload lokal rendern
- [ ] Optional: Play Games Services einrichten → Bestenlisten (Anleitung unten)
- [x] AdMob-IDs eingetragen — **Werbung ist aktiv** (Abschnitt unten)
- [x] In-App-Kauf „remove_ads" in der Play Console anlegen (Abschnitt unten)
- [x] In-App-Kauf „patron_pack" (Gönner-Paket) anlegen und aktivieren (Abschnitt 4c)
- [x] Google Play In-App-Review (`ReviewGate` / `ReviewManager`) integriert
- [ ] Data-Safety-Formular **mit** Werbung (AAID), In-App-Käufen und optionaler Analytics ausfüllen (Abschnitt unten) —
      „keine Daten erhoben" wäre jetzt falsch
- [ ] IARC-Fragebogen (Content-Rating) ausfüllen
- [ ] Firebase-Projekt anlegen (`app/src/main/res/values/analytics.xml` für Analytics + Remote Config) und
      Data-Safety-Formular ergänzen (Abschnitte „Nutzungsstatistik“ und „Firebase Remote Config“)
- [x] `app-release.aab` in den **geschlossenen Test** hochladen (manuell
      oder per CI-Job `play-release`, siehe unten) — interner und
      geschlossener Test laufen bereits
- [ ] Optional: Wear-App mitverteilen — Formfaktor Wear OS aktivieren,
      `wear-release.aab` mit hochladen und auf echter Hardware prüfen (Anleitung unten)
- [ ] 12 Tester einladen, 14 Tage testen lassen (Pflicht bei neuen Privat-Konten)
- [ ] Production-Freigabe beantragen

Die App ist inzwischen **fünfsprachig**: **Englisch** ist die Standardsprache (`en-US`),
**Deutsch** (`de-DE`), **Spanisch** (`es-ES`), **Portugiesisch (Brasilien)** (`pt-BR`)
und **Französisch** (`fr-FR`) stehen automatisch über `values-{de,es,pt,fr}/strings.xml` bereit
(abgesichert durch `LocalizationGlyphTest` gegen den `bytesized_regular.ttf`-Zeichensatz).
Im Play-Listing `en-US` als Standard anlegen und die übrigen vier Sprachen aus
`store/listings/` direkt als Übersetzungen hinterlegen.

## Keystore-Rotation (erledigt)

Die Rotation ist abgeschlossen: Der produktive Upload-Keystore liegt ausschließlich in den vier GitHub-Actions-Secrets (`PUNKT_KEYSTORE_BASE64`, `PUNKT_KEYSTORE_PASSWORD`, `PUNKT_KEY_ALIAS`, `PUNKT_KEY_PASSWORD`), die CI signiert alle `main`-Releases damit automatisch, und der alte Test-Keystore samt Fallback in `app/build.gradle.kts` und `wear/build.gradle.kts` wurde entfernt.

<details>
<summary>Referenz: Befehle, falls der Upload-Key jemals erneut rotiert werden muss</summary>

```bash
# 1. Neuen Keystore erzeugen — Passwort im Passwort-Manager ablegen, NIE committen!
keytool -genkeypair -v \
  -keystore punkt-upload.keystore \
  -alias punkt -keyalg RSA -keysize 2048 -validity 10000

# 2. Als Base64 kopieren (macOS: pbcopy, Linux: xclip/wl-copy)
base64 -w0 punkt-upload.keystore | pbcopy
```

In der Play Console bleibt **Play App Signing** aktiv (Standard): Google verwahrt den eigentlichen App-Signing-Key; ein neuer Upload-Key müsste dort ggf. über *App-Signatur → Zurücksetzen des Upload-Schlüssels* beantragt werden.

</details>

## Datenschutzerklärung (Pflicht fürs Listing)

Liegt als statische Seite unter `docs/index.html`. Der Workflow
`.github/workflows/deploy-pages.yml` veröffentlicht sie bei Änderungen
an `docs/` oder am Workflow auf der Projektseite:

- `https://robinrehbein.github.io/dottie./datenschutz/` → Datenschutz-URL
  im Play-Eintrag
- `https://robinrehbein.github.io/dottie./` → Kopie der Erklärung auf
  der Startseite des Projekts

Die Entwickler-Website im Play-Eintrag ist
`https://robinrehbein.github.io/`. Sie kommt aus dem separaten öffentlichen
Repo `robinrehbein/robinrehbein.github.io` und liefert auch
`https://robinrehbein.github.io/app-ads.txt` für AdMob. Für diese Adressen
ist kein eigener DNS-Eintrag erforderlich. Die zuvor geplante Domain
`dottie.robinrehbein.de` ist nicht eingerichtet.

Bei einer Änderung der AdMob-Verkäufer-ID die Datei `docs/app-ads.txt`
und die Datei `app-ads.txt` im Repo `robinrehbein.github.io` gemeinsam
aktualisieren.

Vorher die Kontakt-E-Mail in `docs/index.html` prüfen/anpassen — sie
wird öffentlich sichtbar.

## Store-Eintrag (Entwurf)

**App-Name** (max. 30 Zeichen):

> DOTTIE. — Timing-Arcade

**Kurzbeschreibung** (max. 80 Zeichen):

> Ein Punkt kreist. Ein Tap in der grünen Zone zählt. Wie weit kommst du?

**Vollständige Beschreibung** (max. 4000 Zeichen):

> **Ein Punkt. Ein Daumen. Kein Erbarmen.**
>
> DOTTIE. ist pures Timing: Ein Punkt kreist auf seiner Bahn — tippe
> genau dann, wenn er die grüne Zone durchquert. Schon der erste Tap im
> Grün zählt. Triffst du, geht es weiter. Verpasst du, ist der Run sofort
> vorbei, und du siehst, warum: zu früh, zu spät, verpasst oder BOOM!
> Keine Wartezeiten: Der nächste Versuch ist einen Tap entfernt.
>
> **PERFEKT gibt's obendrauf**
> Die helle Zonen-Mitte zählt als PERFEKT und startet eine Serie:
> +2, +3, +4 bis +5 Punkte pro Treffer. Die Schwierigkeit wächst mit
> deinen Treffern, nicht mit deinem Score — perfekte Serien sind reiner
> Bonus, kein Risiko.
>
> **Mit dem Score kommen die Twists**
> ▪ PULS — die Zone atmet, wird größer und kleiner
> ▪ DRIFT — die Zone wandert über die Bahn
> ▪ NEBEL — der Punkt fliegt durch eine Wolke, triff ihn blind: +1
> ▪ BOMBEN — eine Kette aus Bomben neben der Zone: bloß nicht hineintippen
> ▪ KETTE — zwei Zonen direkt nacheinander
> Maximal zwei Twists gleichzeitig, fair gemischt.
>
> **Retro, wie es sein soll**
> Pixel-Look, Chiptune-Sounds im NES-Stil — komplett im Code
> synthetisiert. Der Himmel färbt sich mit jeder Stufe Richtung Nacht,
> Medaillen belohnen deine Bestleistung, und wer seinen Rekord knackt,
> wird sofort gefeiert.
>
> **Ehrlich & schlank**
> Keine Datensammelei, kein Konto, kein Internet zum Spielen nötig.
> Werbung finanziert die App: gelegentlich nach einem Spielende, und
> freiwillig, wenn du ein gesperrtes Aussehen einen Tag lang testen
> willst. Sie fasst weder deinen Lauf noch deinen Rekord an — und ein
> einmaliger Kauf entfernt sie dauerhaft.

**Kategorie:** Spiele → Arcade · **Tags:** Casual, Arcade, One-Tap

### Store-Eintrag Englisch (en-US)

**App name** (max. 30 Zeichen):

> DOTTIE. — Timing Arcade

**Short description** (max. 80 Zeichen):

> A dot circles. One tap in the green zone counts. How far can you get?

**Full description** (max. 4000 Zeichen):

> **One dot. One thumb. No mercy.**
>
> DOTTIE. is pure timing: a dot circles its track — tap exactly when it
> crosses the green zone. Your very first tap in the green already
> counts. Hit it and you keep going. Miss it and the run is over on the
> spot, and you see why: too early, too late, missed or BOOM! No
> waiting: the next attempt is one tap away.
>
> **PERFECT pays extra**
> The bright center of the zone counts as PERFECT and starts a streak:
> +2, +3, +4 up to +5 points per hit. Difficulty grows with your hits,
> not your score — perfect streaks are pure bonus, zero risk.
>
> **The twists arrive with your score**
> ▪ PULSE — the zone breathes, growing and shrinking
> ▪ DRIFT — the zone wanders along the track
> ▪ FOG — the dot flies through a cloud, hit it blind: +1
> ▪ BOMBS — a chain of bombs next to the zone: never tap into it
> ▪ CHAIN — two zones back to back
> At most two twists at once, fairly mixed.
>
> **Retro done right**
> Pixel look, NES-style chiptune sounds — synthesized entirely in code.
> The sky shifts towards night with every stage, medals reward your best
> runs, and breaking your record gets celebrated the moment it happens.
>
> **Honest & lean**
> No data collection, no account, no internet needed to play. Ads keep
> the app alive: occasionally after a run ends, and voluntarily when you
> want to try a locked look for a day. They never touch your run or your
> record — and a single purchase removes them for good.

**Assets & Lokalisierte Store-Listings (`store/listings/` & `store/generate_promo_video.py`):**

- **Store-Texte in 5 Sprachen (`store/listings/`):** Fertige, ASO-optimierte und längengeprüfte Store-Texte liegen unter:
  - `store/listings/en-US/` (`title.txt` ≤ 30 Zeichen, `short_description.txt` ≤ 80 Zeichen, `full_description.txt` ≤ 4000 Zeichen)
  - `store/listings/de-DE/`
  - `store/listings/es-ES/`
  - `store/listings/pt-BR/`
  - `store/listings/fr-FR/`
- **Alles kommt aus dem echten Spiel (DE & EN):** `StoreShots`
  (`ui/src/jvmTest/.../screens/StoreShots.kt`) rendert den echten
  `GameScreen` headless, ein Bot spielt ihn bis zum Motiv — in Deutsch
  und Englisch. `store/compose_store_assets.py` legt danach nur die
  Werbe-Zeile darüber und setzt das Bild als Karte auf den Himmel des
  Motivs. Neu erzeugen nach jeder sichtbaren Änderung:

  ```sh
  SHOTS_DIR=$PWD/build/store-shots ./gradlew :ui:jvmTest --tests '*StoreShots*' --rerun
  SHOTS_DIR=$PWD/build/store-shots ./gradlew :wear:testDebugUnitTest --tests '*WearStoreShots*' --rerun
  python3 store/compose_store_assets.py build/store-shots/store
  ```

- Feature-Grafik 1024×500: `store/feature-graphic.png` (DE), `store/feature-graphic-en.png` (EN) sowie lokalisierte Varianten für ES/PT/FR — Logo, Tagline, Ring und Boden aus dem Gameplay-Motiv.
- Screenshots 1080×1920 (9:16): je 7 echte Spiel-Motive in Deutsch und Englisch unter `store/screenshots/de/` und `store/screenshots/en/` (plus 6 lokalisierte Motive in `es/`, `pt/`, `fr/`):

  | Datei | Motiv |
  |---|---|
  | `01-gameplay` | WIESE am Tag, Punkt fliegt auf die Zone zu — „EIN TAP. PERFEKT ODER VORBEI.“ |
  | `02-bomben` | BOMBEN in der nächtlichen WÜSTE |
  | `03-nebel` | NEBEL am BERG: Der Vogel gleitet in die Wolke |
  | `04-knapp` | ZU FRÜH · KNAPP! in der STADT — der Moment, der „noch mal“ auslöst |
  | `05-daily` | Tageslauf am MEER |
  | `06-tempo` | TEMPO-Pfeile im WELTRAUM |
  | `07-sammlung` | Sammlung, Reiter DOTTIE |

  Die Zahlen in den Werbe-Zeilen (Vögel ohne Gönner-Skins, Welten, Klangwelten, Twists) schreibt `StoreShots` aus dem Code nach `counts.json` — sie können nicht veralten.
- Werbe-Zeilen der `StoreShots`-Assets stehen in **Silkscreen Bold** (SIL OFL, `store/fonts/`), nicht in Bytesized: Bytesized rendert M wie N und W wie V („WENN“ liest sich als „VENN“, „NEUER“ als „NEVER“). Im Spiel selbst ändert sich dadurch nichts; das Logo DOTTIE. bleibt Bytesized.
- Die Uhr-Bilder (`store/screenshots/wear/`, 454×454, 5 Motive je Sprache) kommen seit v2.43 ebenfalls aus der echten App: `WearStoreShots` (`wear/src/shots/`) zeichnet den `WearGameScreen` mit Robolectric, `compose_store_assets.py` übernimmt sie unverändert. Der Test wird nur mit `SHOTS_DIR` übersetzt; beim ersten Lauf lädt Robolectric rund 150 MB nach (Spiegel über `-Drobolectric.dependency.repo.url=…`, falls Maven Central drosselt).
- **Promo-Video-Generator (`store/generate_promo_video.py`):**
  Erzeugt ein reproduzierbares vertikales 1080×1920-Promo-Video (30 fps, 17,5 s: Start-Tap → Perfekt-Serie → Bomben/Nebel-Twist → Near-Miss → Skin-Showcase → CTA-Endcard) inklusive synthetisiertem NES-Chiptune-WAV-Soundtrack (nutzt `store/promo_draw.py`). Ist `ffmpeg` lokal installiert, entsteht direkt `store/promo/dottie-promo-{lang}.mp4` (für Google Play Store, TikTok, Instagram Reels & YouTube Shorts); ohne `ffmpeg` werden Keyframes/Storyboard, Preview-GIF, Audio-WAV sowie der exakte `ffmpeg`-Befehl ausgegeben. Generierte Videos bleiben außerhalb von Git (`store/promo/`).

**Was Play verlangt** (von den Generatoren eingehalten): Screenshots
zwischen 320 px und 3840 px Kantenlänge, Seitenverhältnis höchstens 2:1
(hier 9:16), Feature-Grafik exakt 1024×500 — alles PNG (oder JPEG) ohne
Alphakanal, ohne Geräterahmen und ohne Store-Abzeichen. Play zeigt
mindestens 2, höchstens 8 Screenshots je Sprache; die sieben Motive
passen also in einen Eintrag, und ihre Reihenfolge ist die Reihenfolge
im Listing.

## Automatische Play-Releases nach jedem Merge

Der Workflow `.github/workflows/build-apk.yml` testet und baut bei jedem
Push auf `main` signierte Phone- und Wear-AABs. Seine Workflow-Nummer ist
der eindeutige Phone-`versionCode`; Wear verwendet `100000` plus diese
Nummer. Nach erfolgreichem Build veröffentlicht `play-release` das
Phone-AAB in `internal` und `alpha` sowie das Wear-AAB in `wear:internal`.
Vor dem Upload prüft
der Job noch einmal `origin/main` und überspringt überholte Builds.
Beide Tracks erhalten ein vollständiges Release, Alpha durchläuft
anschließend gegebenenfalls Googles Prüfung. Die generischen DE/EN-
Hinweise liegen unter `store/whatsnew/`; für konkrete Änderungen diese
Dateien vor dem Merge aktualisieren.

Der Publish-Job ist bis zur einmaligen Einrichtung deaktiviert:

1. In einem Google-Cloud-Projekt die **Google Play Developer API**
   aktivieren und ein eigenes Service-Konto für Dottie erstellen.
   Eine Verknüpfung des Cloud-Projekts mit dem Play-Konto ist dafür
   nicht mehr erforderlich.
2. In der Play Console unter **Nutzer und Berechtigungen** das
   Service-Konto nur für Dottie. einladen und ihm die Berechtigung
   zur Veröffentlichung in Test-Tracks geben. Für `production` sind
   später zusätzliche Rechte und Produktionszugriff nötig.
3. GitHub Actions über Workload Identity Federation mit dem Service-Konto
   verbinden. Das Projekt `dottie-play-publishing` nutzt den Pool
   `dottie-github-publishing` und Anbieter `github-dottie`; dessen
   Bedingung lässt nur die Dottie-Repository-ID `1088958940`, Eigentümer-ID
   `4692134` und `refs/heads/main` zu. Der Job erhält ein kurzlebiges
   Token; ein GitHub-Secret mit dauerhaftem JSON-Schlüssel ist nicht nötig.
4. GitHub-Actions-Variable `PLAY_PUBLISH_ENABLED` auf `true` setzen.
   Optional `PLAY_TRACKS` auf eine kommagetrennte Liste setzen;
   Standard ist `internal,alpha`. `beta` (offener Test) geht
   ebenso. `production` gehört nicht hinein, sonst ginge jeder Merge sofort
   an alle: Dafür gibt es den Workflow **In Produktion geben**. Er
   übernimmt einen Build aus den Test-Tracks und prüft nur, solange nicht
   `veroeffentlichen` gewählt ist.
5. Einmal auf `main` **Build APK → Run workflow** ausführen und
   Play-Status, AAB-Version sowie Release-Hinweise prüfen. Danach
   erfolgt derselbe Upload bei jedem Merge automatisch.

Schlägt die Anmeldung oder Googles Prüfung fehl, bricht der
Publish-Job sichtbar ab. Der erfolgreiche Build und sein AAB bleiben
als GitHub-Artefakte erhalten. Die Play-API kann fehlenden
Produktionszugriff nicht umgehen.

## Play Games Services: Bestenlisten aktivieren

Der Code für die Bestenlisten (Rekord + Daily) ist ab v2.9 eingebaut,
aber **hart deaktiviert**, solange in `app/src/main/res/values/games.xml`
die Platzhalter stehen — ohne echte IDs wird das SDK nie initialisiert
und die App bleibt komplett offline. So wird es scharf geschaltet:

1. Play Console → **Grow → Play Games Services → Einrichtung** →
   Projekt anlegen (nutzt ein Google-Cloud-Projekt, die Console führt
   durch OAuth-Consent + Anmeldedaten; als Signatur zählt der
   App-Signing-Key aus Play App Signing).
2. Zwei **Bestenlisten** anlegen: „REKORD" und „DAILY" — die IDs
   (Format `CgkI…`) notieren.
3. In `games.xml` eintragen: `games_app_id` (die numerische Projekt-ID
   aus der Games-Einrichtung), `leaderboard_rekord_id`,
   `leaderboard_daily_id`. Committen, bauen, fertig — der
   RANGLISTE-Button erscheint automatisch nach erfolgreichem Sign-in.
4. ⚠️ **Datenschutz**: Mit Play Games meldet sich die App bei Google an —
   die Aussage „keine Datenerhebung" in `docs/index.html` und im
   Data-Safety-Formular muss dann angepasst werden (Google-Play-Games-
   Profil, Scores an Google). Ohne Aktivierung ändert sich nichts.

## Werbung & Käufe aktivieren (AdMob + Play Billing)

Ab v2.17 sind ein **Rewarded-Spot für den Skin-Tagespass**,
gelegentliche **Interstitials** und der Kauf **„Werbung entfernen"**
eingebaut — aber **hart deaktiviert**, solange in
`app/src/main/res/values/ads.xml` die drei IDs leer sind. Ohne echte IDs
wird das Ads-SDK nie initialisiert, es gibt keinen Consent-Dialog, keine
Ad-Requests und keinen BillingClient; die UI sieht aus wie heute (im
Skin-Overlay keine Spot-Zeilen, keine „WERBUNG ENTFERNEN"-Zeile).
Aktivieren ist also eine bewusste Entscheidung in genau zwei Dateien.

Bewusst **nicht** eingebaut: Weiterspielen nach dem Tod. Das Versprechen
des Spiels ist „Perfekt oder vorbei" — Werbung darf weder den Lauf noch
den Rekord anfassen. Der Spot verkauft deshalb nur Kosmetik auf Zeit.

### 1. AdMob-Konto und App anlegen

1. [admob.google.com](https://admob.google.com) → Konto anlegen (kostenlos,
   AdSense-/AdMob-Zahlungsprofil mit Adresse und Steuerdaten hinterlegen).
2. **Apps → App hinzufügen** → Android → „Ja, im Play Store" und DOTTIE.
   auswählen (Paket `de.robinrehbein.pointless`). Ergebnis ist die
   **App-ID** im Format `ca-app-pub-…~…` (Tilde!).
3. **Anzeigenblöcke** anlegen: einen vom Typ **Rewarded** („Skin-Tagespass")
   und einen vom Typ **Interstitial** („Game-Over"). Beide liefern eine
   **Anzeigenblock-ID** im Format `ca-app-pub-…/…` (Schrägstrich!).
4. Frisch angelegte Blöcke liefern erfahrungsgemäß erst nach einigen
   Stunden Anzeigen — bis dahin bleibt es still, das ist kein Fehler.

### 2. IDs eintragen

Alle IDs stehen an genau einer Stelle: `app/src/main/res/values/ads.xml`.
Das AndroidManifest verweist per `@string/admob_app_id` darauf, es gibt
also nichts doppelt zu pflegen.

**Stand:** Die App-ID ist eingetragen
(`ca-app-pub-1786159152036324~8923812059`). Es fehlen noch
`admob_rewarded_id` und `admob_interstitial_id` — bis beide gefüllt
sind, bleibt die App werbefrei, obwohl die App-ID schon steht.

Die App-ID darf nie wieder geleert werden: Das Ads-SDK startet über
einen eigenen ContentProvider und bricht ohne gültige ID beim App-Start
ab. Zum Abschalten reicht es, eine Anzeigenblock-ID zu leeren.

Zum Ausprobieren gibt es Googles Test-IDs (sie stehen als Kommentar in
`ads.xml`): Sie zeigen echte Test-Anzeigen, dürfen aber **nie** in ein
Store-Release — Klicks auf echte Anzeigen im Eigentest ebenso wenig.

### 3. app-ads.txt

Die Datei beweist Anzeigen-Käufern, dass unser Werbeplatz echt ist —
ohne sie fällt ein Teil der Nachfrage weg, weil manche Käufer
ausschließlich auf verifiziertes Inventar bieten.

Die maßgebliche Datei liegt im separaten Repo
`robinrehbein/robinrehbein.github.io` und wird unter
`https://robinrehbein.github.io/app-ads.txt` ausgeliefert. In diesem Repo
liegt eine Kopie unter `docs/app-ads.txt`. Inhalt:

```
google.com, pub-1786159152036324, DIRECT, f08c47fec0942fa0
```

Im Play-Listing ist `https://robinrehbein.github.io/` als Website
eingetragen. Googles Crawler sucht `app-ads.txt` im Wurzelverzeichnis
dieses Hosts; die Kopie unter `/dottie./app-ads.txt` genügt dafür nicht.

Solange die App im Play Store nur intern oder im geschlossenen Test
verteilt wird und AdMob sie dort nicht findet, lässt sie sich in AdMob
noch nicht mit dem Store-Eintrag verknüpfen. Die Datei ist erreichbar;
die Verifikation in AdMob muss anschließend geprüft werden.

Nach dem Eintragen prüft AdMob unter **Apps → app-ads.txt**, ob die
Datei erkannt wurde; das dauert bis zu ein paar Tage.

### 4. In-App-Produkt „remove_ads" anlegen

Play Console → **Monetarisieren → Produkte → In-App-Produkte → Produkt
erstellen**:

| Feld | Wert |
|---|---|
| Produkt-ID | `remove_ads` (genau so, steht im Code) |
| Typ | Einmaliger Kauf, **nicht** verbrauchbar |
| Name | „Werbung entfernen" / „Remove ads" |
| Beschreibung | Entfernt dauerhaft alle Anzeigen. Skins werden weiter durch Spielen freigeschaltet. |
| Preis | **1,99 €** (Play rechnet die anderen Währungen um) |

Danach **aktivieren** — inaktive Produkte liefern im Kaufdialog nichts.

Warum 1,99 € und nicht 0,99 €: Bei den meisten Spielen ist „Werbung
entfernen" ein Genervt-Kauf. Hier stört die Werbung kaum — frühestens ab
dem sechsten Tod, dann drei Minuten Ruhe, in der Daily gar nicht. Wer
trotzdem kauft, tut das eher aus Zuneigung zum Spiel als aus Not, und
für den ist der Unterschied zwischen einem und zwei Euro belanglos. Nach
Mehrwertsteuer und Googles 15 % bleiben 1,42 € statt 0,71 € — also
doppelt so viel, ohne dass nennenswert weniger Leute kaufen. Weiter nach
oben (2,99 €) wäre unangemessen: So aufdringlich ist die Werbung nicht,
und das Store-Versprechen „ehrlich und schlank" soll eins bleiben.

Der Preis steht **nirgends im Code**: Die App zeigt den Wert an, den
Google für das Land der Spielerin ausliefert (`formattedPrice`), samt
Währung und Steuersatz. Eine feste Zeichenkette stünde in der Hälfte der
Welt falsch da. Solange Google kein kaufbares Produkt liefert — Produkt
nicht angelegt, nicht aktiviert, App nicht über Play installiert oder
kein Play-Dienst vorhanden — **erscheint die Kauf-Zeile gar nicht erst**,
statt als toter Knopf dazustehen.
Der Kauf hängt am Google-Konto: Nach einer Neuinstallation stellt die
App ihn beim Start selbst wieder her (`queryPurchases`), ein
„Kauf wiederherstellen"-Knopf ist deshalb nicht nötig. Testen geht
kostenlos über **Einstellungen → Lizenztests** (Lizenz-Tester kaufen
zum Preis 0) — der Kauf funktioniert erst, wenn die App über einen
Play-Track installiert wurde, nicht per `adb install`.

### 4b. Versteckte Diagnose-Zeile beim Gerätetest

Ein **langer Druck auf den Titel „DOTTIE."** im Startbildschirm blendet
den Klartext-Zustand von Werbung und Kauf ein; nochmal drücken blendet
ihn wieder aus. Nötig, weil von außen alle Fehlerbilder identisch
aussehen — nämlich nach gar nichts:

| Anzeige | Bedeutung |
|---|---|
| `WERBUNG: aus — keine IDs` | `ads.xml` ist leer |
| `WERBUNG: keine Einwilligung — SDK nicht gestartet` | In AdMob fehlt eine **veröffentlichte** DSGVO-Mitteilung (Datenschutz & Mitteilungen → Europäische Verordnungen). Häufigster Fall, und der Grund, warum dann auch das Anzeigenprüftool nicht aufs Schütteln reagiert. |
| `WERBUNG: Spot: … (Code 3)` | „No fill" — alles richtig eingebaut, Google hat nur keine Anzeige. Bei frischen Anzeigenblöcken stundenlang normal. |
| `KAUF: keine Play-Verbindung (Code 3)` | App nicht über Play installiert (seitlich installierte APK) |
| `KAUF: Produkt nicht gefunden (Code …)` | Produkt fehlt, ist inaktiv oder wurde gerade erst angelegt — die Abfrage findet es erst nach einigen Stunden |
| `KAUF: kaufbar für 1,99 €` | alles in Ordnung |

Die Zeile nennt außerdem Versionsname und -code, damit beim Test nie
unklar ist, welcher Build gerade läuft. Normale Spieler finden sie nicht:
Niemand drückt lange auf eine Überschrift.

### 4c. In-App-Produkt „patron_pack" anlegen (Gönner-Paket, ab v2.20)

Dasselbe Formular wie bei `remove_ads`, zweites Produkt:

| Feld | Wert |
|---|---|
| Produkt-ID | `patron_pack` (genau so, steht im Code) |
| Typ | Einmaliger Kauf, **nicht** verbrauchbar |
| Name | „Gönner-Paket" / „Patron pack" |
| Beschreibung | Drei exklusive Punkt-Skins (Diamant, Phönix, Onyx) und dauerhaft keine Werbung. Alle anderen Skins bleiben durch Spielen freischaltbar. |
| Preis | **4,99 €** |

Danach **aktivieren** — sonst liefert die Abfrage nichts, und die Zeile
im SKINS-Overlay erscheint gar nicht erst.

**Warum 4,99 €:** Das Paket ist kein Nutzen-Kauf, sondern ein
Zuneigungs-Kauf — man bekommt drei Skins, die niemand erspielen kann,
und nimmt die Werbung gleich mit. Es muss deutlich über `remove_ads`
(1,99 €) liegen, sonst frisst es das kleinere Produkt; und es darf nicht
so weit nach oben, dass es nach Abzocke aussieht. 4,99 € ist die
klassische Unterstützer-Stufe: Nach Steuer und Googles 15 % bleiben rund
3,56 €.

**Der eine unangenehme Fall — bitte bewusst entscheiden:** Wer schon
`remove_ads` gekauft hat und danach das Gönner-Paket kauft, bezahlt die
Werbefreiheit ein zweites Mit. Google kennt für Einmalprodukte keinen
Upgrade-Pfad, das lässt sich im Store nicht lösen. Drei Wege:

1. **So lassen** und in der Beschreibung klar sagen, dass Werbefreiheit
   enthalten ist. Wer sie schon hat, zahlt effektiv 4,99 € für drei
   Skins. Ehrlich, aber ärgerlich für die treuesten Käufer.
2. **Werbefreiheit aus dem Paket nehmen** und es als reines Skin-Paket
   für 3,99 € verkaufen. Sauber trennbar, aber ein „Gönner-Paket", das
   die Werbung stehen lässt, wirkt geizig.
3. **Umgesetzt (v2.22):** Das Paket bleibt wie es ist, aber die Zeile im
   SKINS-Overlay liest für Besitzer von `remove_ads` „GOENNER-PAKET: DREI
   SKINS — 4,99 €" statt nur „GOENNER-PAKET — 4,99 €". Damit sieht diese
   Gruppe, was für sie wirklich neu ist, statt ein zweites Mal für die
   Werbefreiheit zu zahlen, ohne es zu merken. Preis und Produkt bleiben
   unverändert.

**Erledigt (v2.22):** Der Kauf hing früher an der Werbe-Konfiguration —
ohne AdMob-IDs kein BillingClient und damit kein Gönner-Paket. Die
Kopplung ist aufgetrennt: Das Paket ist auch in einem werbefreien Build
verkäuflich. Ohne Play-Dienste oder ohne angelegtes Produkt bleibt die
Zeile unsichtbar, das regelt der BillingClient von selbst.

Getestet wird wie bei `remove_ads` über **Einstellungen → Lizenztests**
(Kaufpreis 0) und eine über einen Play-Track installierte App. Die
versteckte Diagnose-Zeile (Abschnitt 4b) nennt beide Produkte getrennt.

**Andere Geräte, andere Plattformen:** Der Kauf hängt am Google-Konto,
nicht am Gerät. Auf einem Tablet mit demselben Konto stellt ihn dieselbe
App beim Start selbst wieder her; auf der Uhr gilt dasselbe bereits:
`WearPatron` fragt Play Billing selbst und rein lesend ab, ob
`patron_pack` gekauft ist, und spiegelt das Ergebnis lokal — gekauft wird
nur am Telefon. **Nicht** übertragbar ist er auf iOS: Apple und Google
führen getrennte Kassen, ein Kauf im Play Store schaltet in der iOS-App
nichts frei — dort stehen die drei Gönner-Skins sichtbar, aber fest
gesperrt (kein Billing auf iOS). Wer beides will, kauft zweimal — das ist
keine Entscheidung dieses Projekts, sondern die Bauart der beiden Stores.

### 5. Data-Safety und Anzeigen-Label in der Play Console

Die Datenschutzerklärung (`docs/index.html`) und die Store-Texte oben
sind bereits auf aktive Werbung umgeschrieben. Offen bleibt der Teil,
der nur in der Play Console geht:

- **Data-Safety-Formular** (Play Console → App-Inhalte → Datensicherheit):
  „Gerätekennungen oder andere IDs" → **Werbe-ID (AAID)** wird erhoben
  **und geteilt**, Zweck **Werbung/Marketing**. Als Verarbeiter tritt
  Google auf. „Es werden keine Daten erhoben" wäre jetzt falsch.
- **Anzeigen-Label**: unter App-Inhalte → **Anzeigen** „Ja, die App
  enthält Werbung" ankreuzen. Das setzt das „Enthält Anzeigen"-Label im
  Listing.
- **IARC-Fragebogen**: beim Ausfüllen angeben, dass die App Werbung
  enthält und digitale Käufe anbietet — sonst weicht das Rating später
  vom tatsächlichen Inhalt ab.

### Wie sich das Spiel dann verhält

- **Tagespässe (Rewarded — Skin, Welt & Ton-Set):** Im `CollectionOverlay`
  werden gesperrte **Skins**, **Welten** (`scenePass`) und **Ton-Sets**
  (`soundPass`) antippbar, sobald ein Rewarded-Spot geladen ist. Nach dem
  gesehenen Spot ist genau **dieser eine** Eintrag bis Mitternacht
  spielbar und direkt ausgewählt; ein Spot für ein anderes Element
  derselben Kategorie ersetzt den jeweiligen Pass. Der Lauf bleibt
  unberührt — der Tod ist endgültig, Rekorde entstehen weiter nur durch
  Spielen. Auch die dauerhafte Freischaltung bleibt exklusiv an den
  Spielzielen hängen: Ein Tagespass zählt nicht in `ownedScenes` oder
  `earnedCount`, wandert nicht in den Watch-Abgleich (`syncState()`) und
  löst keine Freischalt-Feier aus. Beim Tageswechsel fällt eine nur
  geliehene Auswahl automatisch auf `KLASSIK` bzw. `WIESE` zurück.
  Zusätzlich kann bei drohendem Abriss der Daily-Serie optional ein
  Serien-Joker per Spot verdient werden (`streak_rescue`).
- **Interstitials & Remote Config:** Frühestens ab dem **6. Tod einer
  Sitzung** und mindestens **180 Sekunden** nach dem letzten Spot
  (`InterstitialGate`, per Unit-Test abgesichert) — nur im Klassik-Modus,
  die Daily Challenge bleibt werbefrei. Beide Schwellen sind über
  **Firebase Remote Config** steuerbar (siehe unten).
- **Dezenter Remove-Ads-Hinweis (`RemoveAdsNudgeGate`):** Nach dem **2.**
  gesehenen Interstitial in einer Sitzung (danach nur noch selten, z. B.
  nach dem 5. und 8., max. 3× pro Sitzung) blendet der Game-Over-Screen
  über der unteren Leiste eine unaufdringliche Kauf-Zeile
  (`WERBUNG ENTFERNEN — <Preis>`) ein, solange `remove_ads` nicht
  gekauft wurde und der Sofort-Neustart unberührt bleibt.

## Firebase Remote Config (Interstitial-Steuerung)

`RemoteAdConfig` (`app/src/main/java/de/robinrehbein/punkt/ads/RemoteAdConfig.kt`)
ermöglicht A/B-Tests und Feinjustierung der Interstitial-Frequenz ohne
neues App-Update:

- **Aktivierungsbedingung:** Wie `GameAnalytics` prüft `RemoteAdConfig`
  die drei Ressourcen `google_app_id`, `google_api_key` und `project_id`
  in `app/src/main/res/values/analytics.xml`. Ist eine davon leer, bleibt
  Remote Config komplett inaktiv (`status = "aus (Defaults)"`), ohne
  Firebase-Aufruf und ohne `google-services`-Gradle-Plugin.
- **Parameter in der Firebase Console** (*Engage → Remote Config*):

  | Parameter | Default | Client-Clamp (`InterstitialGate.updateConfig`) | Bedeutung |
  |---|---|---|---|
  | `interstitial_min_deaths` | `6` | `2..20` | Frühester Tod einer Sitzung für ein Interstitial |
  | `interstitial_min_interval_sec` | `180` | `30..600` (30 s – 10 Min) | Mindestabstand zwischen zwei Interstitials in Sekunden |

- Die Klammerschutzgrenzen in `InterstitialGate` verhindern versehentliche
  Fehlkonfigurationen (z. B. `0` Sekunden Abstand). Entscheidungsregeln
  und Abbruch-Kriterien für A/B-Tests stehen in
  [docs/LAUNCH_PLAYBOOK.md](docs/LAUNCH_PLAYBOOK.md) (Teil C).

## Google Play In-App-Review (`ReviewGate` / `ReviewManager`)

Um organisch frühe, zufriedene Bewertungen im Play Store einzusammeln,
kapseln `ReviewGate` und `ReviewManager`
(`app/src/main/java/de/robinrehbein/punkt/review/`) Googles Play Core
In-App-Review API (`com.google.android.play:review-ktx`):

- **Trigger-Bedingung (`ReviewGate`):** Erst ab mindestens **5 Läufen**
  (`runCount >= 5`) **und** entweder einem echten Erfolgserlebnis
  (`newRecord && score >= 15`, Trigger `"record"`) oder einer aktiven
  Daily-Bindung (`dailyStreak >= 2`, Trigger `"daily_streak"`).
- **Harte Schutzgrenzen:** Mindestens **30 Tage Cooldown** zwischen zwei
  Anfragen und maximal **3 Anfragen pro Installation**.
- **Ausfallsicherheit:** Fehler (z. B. fehlende Play-Dienste oder
  Sideload-APKs) werden lautlos abgefangen, das Spiel wird nie blockiert.
  Bei Auslösung wird das Telemetrie-Ereignis `review_requested` geloggt.

## Nutzungsstatistik aktivieren (Firebase Analytics, ab v2.36)

Ohne diesen Schritt misst die App nichts, fragt nicht nach der
Einwilligung und zeigt den Schalter „STATISTIK TEILEN" nicht. Der Code
ist fertig; es fehlt nur ein Firebase-Projekt (dieses schaltet zugleich
Firebase Remote Config frei).

1. [console.firebase.google.com](https://console.firebase.google.com) →
   Projekt anlegen (Google Analytics **aktivieren**, Datenfreigabe-
   Optionen alle **aus**).
2. Android-App hinzufügen, Paketname `de.robinrehbein.pointless`,
   `google-services.json` herunterladen.
3. Vier Werte aus der JSON-Datei in `app/src/main/res/values/analytics.xml`
   eintragen (welcher Wert wohin gehört, steht in der Datei). Die JSON-
   Datei selbst bleibt **außerhalb** des Repos.
4. Im Analytics-Bereich der Firebase-Konsole:
   **Datenaufbewahrung** auf 14 Monate stellen, **Google-Signale aus**,
   **Verknüpfung mit Google Ads** nicht anlegen.
5. **DSGVO-konformer Early-Funnel-Puffer (Läufe 1–5):** Solange noch kein
   Opt-In vorliegt, bleibt Firebase durch `firebase_analytics_collection_enabled = false`
   vollständig abgeschaltet. `GameStore.recordEarlyRun` zählt ausschließlich
   **lokal auf dem Gerät** die ersten fünf Läufe (Laufzahl, bester früher Score,
   häufigste Todesursache). Erst nach ausdrücklichem Opt-In im Dialog nach
   Lauf 5 (oder später in den Einstellungen) wird diese aggregierte Summe
   einmalig als `early_funnel_summary` gesendet (`consumeEarlyFunnelSummary()`);
   bei Ablehnung oder Widerruf verlässt nichts das Gerät.
6. Datenschutzerklärung ist schon ergänzt (`docs/index.html`,
   Abschnitt „Spielstatistik") — vor dem Release trotzdem einmal gegen
   die tatsächliche Konfiguration lesen.
7. **Data-Safety-Formular** ergänzen: „App-Aktivitäten → App-
   Interaktionen" wird erhoben, **nicht geteilt**, Zweck **Analysen**,
   **optional** (Nutzer kann ablehnen), verschlüsselt übertragen. Dazu
   „Gerätekennungen oder andere IDs" für die zufällige App-Instanz-ID,
   Zweck Analysen, sowie „Finanzinformationen → Kaufverlauf“ für `remove_ads`
   und `patron_pack`. Googles eigene Übersicht, was das Firebase-SDK dafür
   angibt: firebase.google.com/docs/android/play-data-disclosure — vor
   dem Absenden damit abgleichen.

Prüfen am Gerät: Nach fünf Läufen erscheint beim nächsten Start die
Frage „HILFST DU DOTTIE?". Die versteckte Diagnose-Zeile (langer Druck
auf den Titel) zeigt `STATISTIK: an / ohne Einwilligung / aus (kein
Projekt)`. In der Firebase-Konsole unter **DebugView** erscheinen die
Ereignisse sofort, wenn das Gerät per
`adb shell setprop debug.firebase.analytics.app de.robinrehbein.pointless`
in den Debug-Modus geschaltet ist.

Was gemessen wird (Ereignisse aus `Telemetry` in `:ui`):

| Ereignis | Wozu |
|---|---|
| automatisch: `first_open`, `session_start`, `user_engagement` | Retention D1/D7/D30 (Firebase → Retention) |
| `run_end` (score, cause, miss_ms, twists, run_no, daily …) | Woran und wann sterben die Leute? Ab welchem Lauf hören sie auf? |
| `early_funnel_summary` (runs, best_score, top_cause) | Aggregierte Läufe 1–5 vor dem Opt-In-Prompt (einmalig bei Zustimmung) |
| `daily_end` (streak, jokers_used) | Wird die Daily gespielt, halten die Serien? |
| `mission_done` (type, target, tier) | Sind die Aufgaben zu leicht oder zu schwer? |
| `joker_earned`, `streak_rescue` | Wirken Joker und Rettungs-Angebot? |
| `reminder`, `reminder_opened` | Holt die Erinnerung Leute zurück? |
| `skin_unlocked`, `open_screen`, `share` | Wird gesammelt, wird geteilt? |
| `ad_interstitial_shown` (deaths) | Wann greift das Interstitial-Gate tatsächlich? |
| `ad_rewarded_completed` (kind: `skin`, `scene`, `sound`, `streak`) | Welche Rewarded-Hooks werden genutzt? |
| `iap_offer_shown` (placement), `iap_purchased` (product_id) | Nudge-Sichtbarkeit und Conversion für `remove_ads` / `patron_pack` |
| `review_requested` (trigger: `record` / `daily_streak`) | Wie oft und wodurch wird der In-App-Review-Flow ausgelöst? |

Erste Fragen an die Zahlen: Retention-Kohorten (Tag 1 und Tag 7),
Verteilung von `run_end.score` für `run_no` 1–10 (wo steigen Neue aus?),
Anteil `cause = trap` ab Score 20, und wie oft `mission_done` je `type`
fällt — daran lassen sich die Aufgaben-Ziele in `DailyMissions`
nachziehen.

## Wear-App im Play Store mitverteilen

Die CI baut neben dem Phone-AAB auch `wear-release.aab` (signiert mit
demselben Upload-Keystore, sobald die Secrets gesetzt sind — davor mit
dem Test-Keystore, der nie in den Store darf). Beide Bundles hängen an
den `apk-build-N`-Releases. Phone- und Wear-App teilen sich die
Paket-ID `de.robinrehbein.pointless` und damit den Store-Eintrag; Play
liefert automatisch das passende Bundle pro Gerätetyp aus.

Einrichtung in der Play Console (einmalig):

1. **Releases → Einrichtung → Erweiterte Einstellungen → Formfaktoren**
   → „Formfaktor hinzufügen" → **Wear OS** aktivieren.
2. Im Test-Release (intern oder geschlossen) zusätzlich zum Phone-AAB
   das `wear-release.aab` hochladen — die Console ordnet es am
   `<uses-feature android.hardware.type.watch>` automatisch Wear zu.
3. Fürs Listing verlangt Play mindestens einen **Wear-Screenshot**
   (rund dargestellt, min. 384×384 px, Format 1:1). Fünf Motive je
   Sprache liegen unter `store/screenshots/wear/` (Spiel, Start, Bomben,
   Game-Over, Nebel; Generator: `WearStoreShots`, siehe oben).
4. Installiert wird auf der Uhr über den **Play Store auf der Uhr**
   (gleiches Google-Konto wie der Tester); die App ist standalone
   (`com.google.android.wearable.standalone`), das Telefon ist egal.

Wear-Releases durchlaufen zusätzlich Googles Wear-OS-Qualitätsprüfung —
für interne Tests ist das egal, für Production muss der Prototyp
vorher auf echter Hardware getestet sein.

## Versionierung für Store-Uploads

Jeder Play-Upload braucht einen höheren `versionCode`
(`app/build.gradle.kts`). Lokal ist die nächste Version `46` / `"2.37"`
(Uhr: `100011` / `"0.2.9-wear"`). Main-Builds aus GitHub Actions
verwenden stattdessen die eindeutige Workflow-Nummer als Phone-`versionCode`
und `2.37.<Workflow-Nummer>` als `versionName`; Wear verwendet
`100000 + Workflow-Nummer`. So bekommt jeder Merge
einen neuen Play-Build. Bei einem späteren Wechsel der Hauptversion
den Präfix `2.37` in `app/build.gradle.kts` anpassen.

### Release-Notes 2.37 (Bomben und PULS)

Deutsch:

> ▪ Bomben behalten in allen Welten eine klare, feste Größe
> ▪ Fallen atmen unter PULS nicht mehr

English:

> ▪ Bombs keep a clear, fixed size in every world
> ▪ Traps no longer pulse during PULSE

### Release-Notes 2.36 (Tagesaufgaben und Serien-Joker)

Deutsch:

> ▪ Drei neue Tagesaufgaben mit Belohnungen und Sammel-Skins
> ▪ Serien-Joker schützen einen verpassten Tag der Daily-Serie
> ▪ Neue Knapp-daneben-Anzeige und optionale Erinnerung an die Daily

English:

> ▪ Three new daily missions with rewards and collectible skins
> ▪ Streak jokers protect a missed day in your daily streak
> ▪ New near-miss feedback and an optional daily reminder

### Release-Notes 2.35 (Bevel-Look)

Deutsch:

> ▪ Menüs, Knöpfe und Schalter im neuen plastischen Pixel-Look
> ▪ Score-Karte mit überarbeiteten Rahmen, Wolken und Weltböden
> ▪ Nebel und Starthand grafisch verfeinert

English:

> ▪ Menus, buttons, and switches have a new dimensional pixel look
> ▪ Score card refreshed with new frames, clouds, and world ground
> ▪ Refined fog and starting hand graphics

### Release-Notes 2.34 (Lebendige Welten)

Deutsch:

> ▪ Welten mit flüssiger Bewegung, fernen Ebenen und Tageslauf belebt
> ▪ Neue Bewohner und überarbeitete Hintergründe
> ▪ Bombentreffer mit Explosion und neuer Game-Over-Animation

English:

> ▪ Worlds come alive with smoother motion, distant layers, and a day cycle
> ▪ New inhabitants and refreshed backgrounds
> ▪ Bomb hits now have an explosion and a new game-over animation

### Release-Notes 2.33 (Neuer Pixel-Look)

Deutsch:

> ▪ Neuer plastischer Pixel-Look für Dottie, Bahn, Minen und Welten
> ▪ Böden, Wolken und Galaxien überarbeitet
> ▪ Neue Animation beim Bombentreffer

English:

> ▪ Fresh dimensional pixel look for Dottie, the track, mines, and worlds
> ▪ Refreshed ground, clouds, and galaxies
> ▪ New animation when hitting a bomb

### Release-Notes 2.32 (Nebel und Bahn)

Deutsch:

> ▪ Nebel passt jetzt zur jeweiligen Welt, vom Sandsturm bis zum Sternennebel
> ▪ Bahn und Zonenblöcke liegen in einem klareren Pixelraster
> ▪ Umrisse von Nebel, Bahn und Minen überarbeitet

English:

> ▪ Fog now matches each world, from sandstorms to star clouds
> ▪ Track and zone blocks use a cleaner pixel grid
> ▪ Refined outlines for fog, track, and mines

### Release-Notes 2.31 (Zonen und Minen)

Deutsch:

> ▪ Grüne Zonen mit Blättern, Blüte und neuer Lichtkante
> ▪ Zonenblöcke wachsen sanft zur Mitte hin
> ▪ Größere Minen sind besser sichtbar; das Trefferfenster bleibt gleich

English:

> ▪ Green zones now feature leaves, a flower, and refined highlights
> ▪ Zone blocks grow smoothly toward the center
> ▪ Larger mines are easier to see; the hit window stays the same

### Release-Notes 2.30 (Ton-Sets, Bedienung)

Deutsch:

> ▪ Fünf neue Ton-Sets: Trommel, Orgel, Pfeife, Laser und Roboter
> ▪ Neue Freischaltungen für Läufe, Serie, Rekord, Spieltage und Gesamtpunkte
> ▪ Eckknöpfe und Sammlungs-Reiter mit überarbeiteter Lichtkante

English:

> ▪ Five new sound sets: Drum, Organ, Whistle, Laser, and Robot
> ▪ New unlocks for runs, daily streak, record, play days, and total points
> ▪ Refined highlights on corner buttons and collection tabs

### Release-Notes 2.29 (Welten, Bomben, Bedienung)

Deutsch:

> ▪ Welten überarbeitet: Sternenhimmel, Gebirge und Inseln
> ▪ Bomben mit mehr Abstand zur Bahn und klarerem Takt
> ▪ Hörprobe-Absturz behoben, Eckknöpfe und Reiter vereinheitlicht

English:

> ▪ Refreshed worlds: starry sky, mountains, and islands
> ▪ Bombs have more room beside the track and a clearer rhythm
> ▪ Fixed a sound preview crash; refined corner buttons and tabs

### Release-Notes 2.28 (Erstkontakt, Nebel, Bomben)

Telefon, Uhr und iOS erscheinen am selben Tag (Plan 8.6 #19), denn die
Startregel gilt überall gleich.

Deutsch:

> Erster Tap im Grün zählt, Daily-Ergebnisse ab heute nicht mit älteren
> vergleichbar.
> ▪ Neu: Todesursache nach jedem Aus (ZU FRÜH, ZU SPÄT, VERPASST, BOOM!)
> ▪ Statt Blinken jetzt NEBEL: Treffer im Nebel geben +1
> ▪ Die Falle ist jetzt eine Kette aus Bomben, der Himmel ohne Lila
> ▪ Welten früher erreichbar, alles Freigeschaltete bleibt
> ▪ SAMMLUNG mit Reitern, Zurück-Geste, feste Game-Over-Leiste

English:

> First tap in the green counts; Daily results from today on are not
> comparable with older ones.
> ▪ New: see why each run ended (TOO EARLY, TOO LATE, MISSED, BOOM!)
> ▪ GHOST becomes FOG: hits inside the fog score +1
> ▪ The trap is now a chain of bombs, the sky has no more purple
> ▪ Worlds unlock earlier, everything you own stays unlocked
> ▪ COLLECTION with tabs, back gesture, fixed game-over bar

Achtung: `versionCode 28` wurde bereits zweimal gebaut — einmal mit
Skins und Himmel-Umlauf (Build 101), einmal zusätzlich mit dem
Tagespass (Build 108). Zwei Zweige hatten dieselbe Nummer vergeben.
Wer ein AAB weitergibt, sollte deshalb immer vom jeweils neuesten
Build ausgehen und den versionCode vorher anheben.

Die Wear-App zählt in einem eigenen Bereich **ab 100001**
(`wear/build.gradle.kts`), damit sich die beiden Zähler nie in die
Quere kommen — Play verlangt eindeutige versionCodes über alle
Artefakte einer Paket-ID hinweg. Auch hier gilt: vor jedem Upload
anheben.

## Öffentliche Rangliste (Firebase Firestore)

Die plattformübergreifende Rangliste (Android, iOS, Wear OS) nutzt das
bereits angelegte Firebase-Projekt `dottie-30c78` über die
Firestore-REST-API v1 und Firebase Anonymous Auth REST — ohne zusätzliche
SDKs. Zur einmaligen Aktivierung in der Firebase Console sind drei Schritte
nötig:

1. **Authentication → Sign-in method → Anonymous** aktivieren.
2. **Firestore Database → Datenbank erstellen** (Native Mode, z. B. Region
   `eur3`). Die Abfrage nutzt nur die automatische Einzel-Feld-Sortierung
   auf `score` (absteigend) — es sind keine zusammengesetzten Indizes
   erforderlich.
3. **Firestore Database → Rules**: Inhalt von `firebase/firestore.rules`
   einfügen und veröffentlichen. **Bei jeder Änderung der Datei erneut**,
   sie wird nicht automatisch ausgerollt. Die Regeln erlauben öffentliches
   Lesen (höchstens 50 Einträge je Abfrage), Schreiben und Löschen nur am
   eigenen Eintrag (`request.auth.uid == uid`), prüfen Felder, Spitzname
   `^[A-Z0-9_-]{3,12}$`, Score `1..9999` und steigende Scores, und nehmen
   eine Daily nur an ihrem Tag an (± 1 wegen Zeitzonen).

**Seit v2.48 nur mit Zustimmung:** Gesendet wird erst nach „Mitmachen" in
der Rangliste, „Austragen" löscht Einträge und Konto. Ungefragt angelegte
Einträge aus v2.44–2.47 löscht die App beim nächsten Start. Das Löschen
klappt erst mit den Regeln ab v2.48; bis dahin versucht es die App bei
jedem Start neu. Die Uhr sendet nicht mehr selbst, ihre Werte gibt das
Telefon weiter.

**Data-Safety-Formular (Play Console → App-Inhalte → Datensicherheit):**
„Personenbezogene Daten → Nutzer-IDs" (Spitzname, zufällige Kennung) und
„App-Aktivitäten → Sonstige Aktionen" (Punkte), beides **erhoben**,
**optional**, Zweck **App-Funktionen**, verschlüsselt übertragen, Löschung
in der App möglich. Weil die Liste öffentlich ist, vor dem Absenden prüfen,
ob Play das als „geteilt" wertet.

**Grenze:** Scores kommen vom Gerät und sind damit fälschbar. Wer das
wirklich verhindern will, braucht Firebase App Check oder eine Cloud
Function, die den Lauf nachrechnet.
