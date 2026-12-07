# DOTTIE. — Launch- & Growth-Playbook

Operatives Go-Live-, Marketing- und KPI-Handbuch für **DOTTIE.** (`de.robinrehbein.pointless`).
Dieses Dokument ergänzt [PUBLISHING.md](../PUBLISHING.md) (technische Schritt-für-Schritt-Einrichtung) um Priorisierung, Konsolen-Checklisten, fertige Launch-Posts, Video-Skripte und klare Entscheidungsregeln nach dem Launch.

---

## Teil A — Priorisierte Konsolen- & Go-Live-Checkliste

Alle offenen Schritte sind nach Risiko und Release-Blockern priorisiert (`P0` = harter Blocker vor jedem Store-Upload, `P5` = nach Production-Go-Live).

### P0 — Keystore-Rotation (Pflicht vor dem ersten Store-/Production-Upload)

- [ ] **Produktions-Upload-Keystore lokal erzeugen** (nicht ins Git committen!):
  ```bash
  keytool -genkeypair -v \
    -keystore punkt-upload.keystore \
    -alias punkt -keyalg RSA -keysize 2048 -validity 10000
  base64 -w0 punkt-upload.keystore | pbcopy   # macOS; Linux: base64 -w0 ... | xclip
  ```
- [ ] **GitHub Actions Secrets** unter *Settings → Secrets and variables → Actions* hinterlegen:
  - `PUNKT_KEYSTORE_BASE64`
  - `PUNKT_KEYSTORE_PASSWORD`
  - `PUNKT_KEY_ALIAS` (`punkt`)
  - `PUNKT_KEY_PASSWORD`
- [ ] **Test-Keystore entfernen**: Nach dem ersten erfolgreichen CI-Lauf mit Secret-Signatur die Datei `punkt-release-key.keystore` (Passwort `punktapp123`, öffentlich in Git-Historie) aus dem Repo löschen und den Test-Fallback in `app/build.gradle.kts` sowie `wear/build.gradle.kts` entfernen.
- [ ] **Play App Signing** in der Play Console aktiv lassen (Standard): Google verwahrt den App-Signing-Key, unser Keystore ist nur der Upload-Key.
- [ ] **Hinweis für Bestandstester**: Durch die neue Signatur lehnt Android ein In-Place-Update über ältere Test-APKs ab — auf Testgeräten einmal deinstallieren und aus dem Play-Track neu installieren.

### P1 — Firebase-Projekt, Analytics & Firebase Remote Config

Ohne gültige Werte in `app/src/main/res/values/analytics.xml` bleiben sowohl `GameAnalytics` als auch `RemoteAdConfig` hart deaktiviert (Defaults `6` / `180 s`, kein Firebase-SDK-Call). Das `google-services`-Gradle-Plugin wird bewusst **nicht** eingebunden, damit Builds ohne `google-services.json` jederzeit lauffähig bleiben.

- [ ] **Firebase-Projekt anlegen** unter [console.firebase.google.com](https://console.firebase.google.com):
  - Google Analytics aktivieren, sämtliche Google-Datenfreigabe-Optionen deaktivieren.
  - Android-App mit Paket-ID `de.robinrehbein.pointless` hinzufügen und `google-services.json` herunterladen (lokal behalten, **nie** committen).
- [ ] **Vier Werte in `app/src/main/res/values/analytics.xml` eintragen**:
  - `google_app_id` (`client[0].client_info.mobilesdk_app_id`)
  - `google_api_key` (`client[0].api_key[0].current_key`)
  - `project_id` (`project_info.project_id`)
  - `gcm_defaultSenderId` (`project_info.project_number`)
- [ ] **Analytics-Datenschutz in der Firebase Console prüfen**:
  - Datenaufbewahrung auf **14 Monate** setzen.
  - **Google-Signale** aus, **keine Verknüpfung mit Google Ads** (im `AndroidManifest.xml` sind `firebase_analytics_collection_enabled`, `google_analytics_adid_collection_enabled`, `ad_storage`, `ad_user_data` und `ad_personalization` bereits auf `false` gesetzt).
- [ ] **Firebase Remote Config Parameter anlegen** (Console → *Engage → Remote Config*):

  | Parameter-Key | Typ | Default | Client-Clamp (`InterstitialGate.updateConfig`) | Wirkung |
  |---|---|---|---|---|
  | `interstitial_min_deaths` | Number | `6` | `2..20` | Frühester Tod je Sitzung, ab dem ein Interstitial im Klassik-Modus erlaubt ist |
  | `interstitial_min_interval_sec` | Number | `180` | `30..600` (`30_000L..600_000L` ms) | Mindestabstand in Sekunden zwischen zwei Interstitials |

- [ ] **Geräteprüfung vor Release**:
  - DebugView aktivieren: `adb shell setprop debug.firebase.analytics.app de.robinrehbein.pointless`
  - Versteckte Diagnose-Zeile (langer Druck auf „DOTTIE.“ im Startbildschirm) prüfen: zeigt Remote-Config-Status, Gate-Werte sowie Consent-Zustand (`STATISTIK: an / ohne Einwilligung / aus (kein Projekt)`).

### P2 — Play Games Services (`app/src/main/res/values/games.xml`)

- [ ] In der Play Console unter **Grow → Play Games Services → Einrichtung** Projekt für `de.robinrehbein.pointless` verknüpfen (SHA-1 des App-Signing-Keys aus *Play App Signing* verwenden).
- [ ] Zwei Bestenlisten erstellen:
  - `REKORD` (Klassik-Highscore, höher ist besser)
  - `DAILY` (Tages-Highscore, höher ist besser)
- [ ] Numerische `games_app_id` sowie beide Leaderboard-IDs (`CgkI…`) in `app/src/main/res/values/games.xml` als `leaderboard_rekord_id` und `leaderboard_daily_id` eintragen.
- [ ] Test mit Testkonto im internen/geschlossenen Track: Verifizieren, dass der `RANGLISTE`-Button in der Statistik erscheint und Scores hochgeladen werden.

### P3 — Data Safety, Anzeigen-Label & IARC-Rating

Vor dem Einreichen der Release-Version in der Play Console unter **App-Inhalte** vollständig abgleichen:

- [ ] **Anzeigen-Label**: „Ja, die App enthält Werbung“ aktivieren (AdMob-IDs in `app/src/main/res/values/ads.xml` sind produktiv; `app-ads.txt` unter `https://robinrehbein.github.io/app-ads.txt` in AdMob verifizieren).
- [ ] **Data-Safety-Formular (Datensicherheit)**:
  - **Werbung (Google AdMob)**:
    - *Gerätekennungen oder andere IDs* → **Werbe-ID (AAID)**: **erhoben und geteilt**, Zweck: **Werbung oder Marketing** (Verarbeiter: Google; im EWR/UK über Google UMP-Consent vor der ersten Anzeige abgesichert).
  - **Optionale Nutzungsstatistik (Firebase Analytics)**:
    - *App-Aktivitäten → App-Interaktionen* und *Gerätekennungen oder andere IDs* (zufällige App-Instanz-ID): **erhoben, nicht geteilt**, Zweck: **Analysen**, **optional** (Opt-In durch Nutzer), verschlüsselt übertragen.
    - Gegenprüfung mit [firebase.google.com/docs/android/play-data-disclosure](https://firebase.google.com/docs/android/play-data-disclosure) vor dem Absenden.
  - **In-App-Käufe (Google Play Billing)**:
    - *Finanzinformationen → Kaufverlauf* für die beiden Einmalkäufe `remove_ads` (1,99 €) und `patron_pack` (4,99 €), abgewickelt über Google Play.
  - **DSGVO-Erklärung zum rein lokalen Early-Funnel-Puffer (Lauf 1–5)**:
    - Während der ersten fünf Läufe bleibt Firebase Analytics vollständig inaktiv (`firebase_analytics_collection_enabled = false`).
    - `GameStore.recordEarlyRun(score, cause)` speichert ausschließlich **lokal auf dem Gerät** (`KeyValueStore`/`SharedPreferences`) aggregierte Zähler für Läufe 1–5 (Anzahl Läufe, bester früher Score, häufigste Todesursache — keinerlei personenbezogene Daten oder IDs).
    - Erst **nach ausdrücklichem Opt-In** des Nutzers (Dialog „HILFST DU DOTTIE?“ nach Lauf 5 oder über den Schalter *STATISTIK TEILEN* in den Einstellungen) überträgt die App einmalig die aggregierte Zusammenfassung `early_funnel_summary` (`runs`, `best_score`, `top_cause`) via `consumeEarlyFunnelSummary()`.
    - Lehnt die Person ab (oder widerruft sie später über *STATISTIK TEILEN*), verlässt nichts das Gerät und ungesendete Daten sowie die Instanz-ID werden per `resetAnalyticsData()` verworfen.
    - Vor Release auch `docs/index.html` (Datenschutzerklärung unter `https://robinrehbein.github.io/dottie./datenschutz/`) gegen die finale Firebase- und Play-Games-Konfiguration gegenlesen.
- [ ] **IARC-Fragebogen (Altersfreigabe)**:
  - Ausfüllen mit: *Werbung vorhanden*, *Digitale Käufe vorhanden* (`remove_ads`, `patron_pack`), sowie Bestenlisten (falls Play Games aktiv). Keine gewaltverherrlichenden/expliziten Inhalte.

### P4 — Store-Listing (5 Sprachen), Assets & Wear-OS-Formfaktor

- [ ] **Store-Eintrag in allen 5 Sprachen pflegen** (`en-US` Standard, `de-DE`, `es-ES`, `pt-BR`, `fr-FR`):
  - Texte direkt aus `store/listings/{en-US,de-DE,es-ES,pt-BR,fr-FR}/` übernehmen (`title.txt`, `short_description.txt`, `full_description.txt`).
  - Feature-Grafiken (`store/feature-graphic.png`, `store/feature-graphic-en.png` bzw. lokalisierte Varianten) und Screenshots (`store/screenshots/{en,de,es,pt,fr}/`) hochladen.
  - Vertikales Promo-Video mit `python3 store/generate_promo_video.py` rendern und im Listing (sowie optional YouTube-Verknüpfung) hinterlegen.
- [ ] **Wear-OS-Formfaktor aktivieren**:
  - Play Console → *Releases → Einrichtung → Erweiterte Einstellungen → Formfaktoren* → **Wear OS** hinzufügen.
  - `wear-release.aab` (eigener `versionCode`-Bereich `100000 + run_number`, gleiche Paket-ID `de.robinrehbein.pointless`) im Test-Track (`wear:internal` bzw. gemeinsam im Release) hochladen.
  - Mindestens einen runden 1:1-Screenshot (≥ 384×384 px) aus `store/screenshots/wear/` im Wear-Listing hinterlegen.
- [ ] **Wear-OS-Hardware-Qualitätsprüfung (Pflicht vor Production)**:
  - Installation über Watch-Play-Store auf echter runder Uhr testen (Standalone-Betrieb ohne gekoppeltes Phone prüfen).
  - Eingaben verifizieren: Touch, Hardware-Tasten (`KEYCODE_STEM_1..3`), Zurück-Taste, Drehkrone/Lünette.
  - Abgleich (`:sync` Wearable Data Layer) zwischen Phone und Watch + schreibgeschützten `WearPatron`-Status (`patron_pack`) prüfen.
  - Performance & Stabilität checken (Hinweis: in `wear/build.gradle.kts` steht `isMinifyEnabled = false`; falls R8 später aktiviert wird, vorher komplett auf Hardware durchtesten).
  - Prüfpunkte der offiziellen *Wear OS App Quality Guidelines* (Lesbarkeit auf kleinem rundem Display, keine abgeschnittenen Buttons, sauberes Ambient/Back-Verhalten) abhaken.

### P5 — Geschlossener Test (12 Tester / 14 Tage) → Production-Freigabe

- [ ] **Mindestens 12 Opt-In-Tester** über **mindestens 14 ununterbrochene Tage** aktiv im geschlossenen Test (`alpha`) halten (Pflichtvorgabe bei privaten Play-Developer-Konten).
- [ ] Feedback-Checkliste während der 14 Tage:
  - Testen von `remove_ads` und `patron_pack` über Play-Console-Lizenztests.
  - Prüfung von **Android Vitals** (Ziel: Crash-Rate < 0,5 %, ANR-Rate < 0,1 %).
  - Verifizierung von `app-ads.txt` in der AdMob-Konsole + echte Ad-Fill-Prüfung (nach Freischaltung nicht auf eigene Live-Ads klicken!).
  - Google Play In-App-Review (`ReviewGate`: greift ab Lauf 5 bei Rekord ≥ 15 oder Daily-Serie ≥ 2) im Play-Track-Build prüfen.
- [ ] **Production-Freigabe beantragen** in der Play Console (Fragebogen zu Test-Ergebnissen & App-Readiness präzise beantworten).
- [ ] Erst **nach** genehmigtem Production-Zugriff die GitHub-Actions-Repository-Variable `PLAY_TRACKS` auf `internal,alpha,production` (bzw. mit `beta`) erweitern.

### P6 — iOS-Monetarisierungs- & App-Store-Roadmap (nach Android-Go-Live)

Die iOS-App (`ios/`) nutzt bereits 100 % derselben `:core`-Spiellogik und `:ui`-Compose-Oberfläche über eine schlanke Swift-Hülle (46 Zeilen in `AppDelegate.swift` + `GameViewController.swift`). Aktuell fehlen bewusst noch Monetarisierung, Game Center und Distribution:

1. **Apple Developer Program (99 $/Jahr)**
   - Account registrieren; App ID `de.robinrehbein.pointless` (bzw. gewünschte iOS Bundle ID in `ios/project.yml`) und App in **App Store Connect** anlegen.
   - Signierte Builds via Xcode Cloud oder GitHub Actions (`build-ios.yml` + Fastlane Match / Zertifikate & Provisioning Profiles als Secrets) → **TestFlight** für bis zu 10.000 externe Tester aktivieren.
2. **StoreKit 2 für `remove_ads` & `patron_pack`**
   - In App Store Connect die beiden Non-Consumables `remove_ads` (Tier ~1,99 €) und `patron_pack` (Tier ~4,99 €) anlegen.
   - StoreKit-2-Wrapper in Swift/Kotlin-Interop bauen und an `PlatformHooks` (`removeAdsPrice`, `patronPrice`, `onRemoveAds`, `onBuyPatron`, `adsRemoved`, `patronOwned`) sowie an einen „Käufe wiederherstellen“-Aufruf (`Transaction.currentEntitlements` / `AppStore.sync()`) anbinden.
   - Damit werden auch `DIAMANT`, `PHOENIX` und `ONYX` auf iOS regulär kaufbar (solange StoreKit 2 noch nicht integriert ist, entscheiden, ob die drei gesperrten Kacheln wie bisher sichtbar bleiben oder bis dahin ausgeblendet werden).
3. **AdMob iOS SDK + App Tracking Transparency (ATT)**
   - Google Mobile Ads SDK + UMP für iOS integrieren und hinter `PlatformHooks` verdrahten (Rewarded für Skin-/Welt-/Ton-Tagespässe & Serien-Joker, Interstitials über identische `InterstitialGate`-Schwellen bzw. Remote Config).
   - `Info.plist` um `GADApplicationIdentifier`, `SKAdNetworkItems` und `NSUserTrackingUsageDescription` ergänzen; **ATT-Prompt (`ATTrackingManager`)** sauber getimed (z. B. nach den ersten Läufen / gemeinsam vor dem ersten personalisierten Ad-Request, niemals kalt beim ersten Frame).
   - `app-ads.txt` deckt über die identische Entwickler-Website `https://robinrehbein.github.io/` auch iOS-AdMob-Einträge ab (App-Store-URL in App Store Connect hinterlegen).
4. **Game Center Leaderboards**
   - In App Store Connect Game Center aktivieren und die beiden Bestenlisten (`REKORD`, `DAILY`) anlegen.
   - `GKLeaderboard` / `GKGameCenterViewController` über `PlatformHooks.leaderboardAvailable` und `onShowLeaderboard` anbinden.
5. **Apple App Store Feature-Antrag (App Store Connect)**
   - Nach stabilem TestFlight-Beta-Feedback und finalem Build 4–6 Wochen vor geplantem iOS-Launch über *App Store Connect → App Store Promotions / Nominate Your App for Featuring* einreichen.
   - **Pitch-Schwerpunkte für Apple Editorial**:
     - *Handwerk & Architektur*: 100 % prozedurale Pixel-Art & NES-Chiptune-Audio ohne Bild-/Audio-Dateien, geteilte Kotlin/Compose-Multiplatform-Engine.
     - *Haptik & Taktgefühl*: Präzise CoreHaptics-/Audio-Synchronisation, täglicher globaler Seed (`Daily Challenge`) + „Zero-Pay-to-Win“-Versprechen.
     - *Plattform-Ausbau*: Optional geplante Apple-Watch-Begleit-App als Pendant zum bereits existierenden Wear-OS-Port.

---

## Teil B — Copy-Paste Launch-Posts & 5 Short-Form-Video-Skripte

> **Hinweis vor dem Posten:** Platzhalter in `[eckigen Klammern]` (z. B. `[PLAY STORE LINK]`, `[VIDEO/GIF LINK]`) vor dem Absenden durch deine echten URLs ersetzen. Bei Reddit zuerst die Subreddit-Regeln für Self-Promotion (Flair, Screenshot/Video-Format) beachten.

### 1. Launch-Posts (sofort postbar)

#### Show HN (Englisch — technischer Fokus)

**Title:**
> Show HN: DOTTIE. – A zero-asset timing arcade written in Compose Multiplatform (Android, Wear OS, iOS) with procedural pixel art and chiptune synth

**Body (Text / First Comment):**
> Hey HN,
>
> I built **DOTTIE.**, a one-tap timing arcade game where a dot orbits a ring and you have to tap inside the green zone—except there are **no image files and no audio files anywhere in the repository**.
>
> Every frame—49 dot skins, 6 reactive worlds (from meadow to space), fog clouds, bomb chains, scorecards, and even the bitmap icons—is drawn directly in code via Compose Canvas (`:core` + `:ui`), and every sound effect is synthesized at runtime as NES-style square waves, triangle sweeps, and noise bursts (`ChipSynth` + `SoundBank`).
>
> **How the multi-target architecture works:**
> - **`:core` (Kotlin Multiplatform):** Pure game loop, deterministic PRNG, `DailyChallenge` seed, 7 late-game twists (`PULSE`, `DRIFT`, `FOG`, `BOMBS`, `CHAIN`, `MIRROR`, `TEMPO`), skin/scene/sound data tables, and golden-vector parity tests (`parity/golden-vectors.txt`).
> - **`:ui` (Compose Multiplatform):** The entire UI and Canvas renderer shared 1:1 between Android and iOS (Skia).
> - **`:app` & `:wear`:** Thin Android phone host (Play Billing, AdMob with UMP, Play Games, WorkManager) and a standalone **Wear OS** watch app (`:wear` + `:sync` via Wearable Data Layer, supporting rotary crown, bezel, and stem buttons).
> - **`ios/`:** A 46-line Swift shell (`AppDelegate.swift` + `GameViewController.swift`) hosting the compiled `DottieCore.xcframework` and `DottieUi.xcframework`.
>
> **Design constraint I stuck to:**
> Monetization never touches a run. There is no "watch an ad to revive" because the game's core loop depends on death being final ("perfect or over"). Rewarded ads only let you test-drive a locked skin, world, or sound set for the rest of the calendar day (or earn a daily streak joker), and a single IAP removes ads.
>
> **Links:**
> - Google Play: [PLAY STORE LINK]
> - Repo / Architecture notes: [GITHUB REPO LINK]
>
> Happy to answer questions about running Compose Multiplatform across iOS + Android, synthesizing wavetables on Android `SoundPool` / iOS `AVAudioEngine`, or keeping `:core` deterministic across targets!

---

#### `r/AndroidGaming` (Englisch — Spieler- & Fairness-Fokus)

**Title:**
> [Dev] I built DOTTIE. — a zero-asset retro timing arcade with 1-tap gameplay, Daily Challenges, 7 twists, and zero pay-to-revive (plus standalone Wear OS)

**Body:**
> Hey r/AndroidGaming!
>
> I just launched **DOTTIE.**, a minimalist retro pixel timing game built around one rule: **a dot orbits a circle, tap when it's in the green zone.**
>
> Miss by even 0.02 seconds and the run ends immediately—and the game tells you *why* (`TOO EARLY`, `TOO LATE`, `MISSED`, or `BOOM!`) with exact millisecond feedback (`MISSED BY 0.02s`). No menus between runs: one tap on the Game Over screen starts the next attempt instantly.
>
> **What's inside:**
> - **Pure skill, no pay-to-win:** No lives, no energy bars, and **no "watch ad to continue"**. Your high score is earned cleanly.
> - **7 twists that stack up to 2 at a time:** Breathing zones (`PULSE`), moving zones (`DRIFT`), clouds hiding the dot (`FOG`, +1 blind bonus), bomb chains (`BOMBS`), double zones (`CHAIN`), no-turn jumps (`MIRROR`), and speed shifts (`TEMPO`).
> - **Global Daily Challenge:** Same deterministic seed for everyone each day, plus 3 daily missions and streak jokers.
> - **Unlockables by playing:** 49 pixel dot skins, 6 worlds with shifting day-to-night skies, 8 synthesized NES chiptune sound sets, and scorecard frames—mostly unlocked via skill and endurance, with optional rewarded ads only to test-drive a locked skin/world/sound for the day.
> - **Fair monetization:** Occasional interstitials only after your 6th death in a session (never in Daily mode, never early), or a one-time purchase to remove ads forever. Also runs completely offline.
> - **Bonus for smartwatch owners:** Includes a standalone **Wear OS** version that syncs your progress with your phone.
>
> **Play Store:** [PLAY STORE LINK]
>
> Would love to hear your highest score—and honestly, which twist kills your runs the most (for me it's `FOG` + `CHAIN`).

---

#### `r/WearOS` (Englisch — Smartwatch-Fokus)

**Title:**
> [Dev] Built a standalone Wear OS version of my retro timing game DOTTIE. — supports rotary crown/bezel, stem buttons, chiptune audio, and phone sync

**Body:**
> Hey r/WearOS,
>
> Most tiny arcade games skip smartwatches or feel like stretched phone UIs, so I built a dedicated standalone **Wear OS** version for my timing game **DOTTIE.** (`wear-release.aab` bundled directly under the same Play Store listing).
>
> **How it plays on a watch:**
> - **Input built for hardware:** Tap anywhere on the screen, twist the **rotary crown / bezel** (one detent = one tap, debounced), or press **multifunction stem buttons** (`KEYCODE_STEM_1..3`). Even the Back button acts as a tap during an active run so your thumb doesn't block the ring!
> - **Standalone & offline:** No companion phone needed to play. Includes Classic mode, the global Daily Challenge (same seed as phone), all 7 twists, and scrollable pickers for your unlocked skins, worlds, and chiptune sound sets.
> - **Wearable Data Layer sync:** When your watch and phone are connected, high scores, daily streaks, endurance counters, and selected skin/world/sound sync automatically without any account or login.
> - **Chiptune sound & haptics:** Procedural NES-style sound effects play directly on the watch (toggleable right in the sound picker), paired with crisp haptic ticks.
>
> **Play Store (install directly on your watch or via phone listing):** [PLAY STORE LINK]
>
> Let me know which watch model you're testing it on (especially crown/bezel feel and Galaxy Watch / Pixel Watch / TicWatch button mapping)!

---

#### `r/indiegames` (Englisch — Indie-Design & "Zero-Asset"-Story)

**Title:**
> What happens when you make a pixel arcade game with zero image or audio files? Meet DOTTIE.

**Body:**
> *(Empfehlung: Kurz-Video aus `store/generate_promo_video.py` oder Gameplay-GIF direkt als Medien-Post hochladen und diesen Text als Kommentar/Caption nutzen)*
>
> Everything you see and hear in **DOTTIE.** is generated purely in code—no PNG sprites, no `.wav` files, no external asset packs.
>
> It started as the simplest possible prototype: a single pixel dot orbiting a ring. To keep runs intense past score 20, I added 7 rule-bending twists (zones that breathe, drift, hide behind clouds, spawn mines, chain back-to-back, mirror across the ring, or shift speed) plus 6 worlds where the sky cycles from day to night every 5 points.
>
> Even the NES-style chiptune soundtrack is synthesized mathematically from square/triangle waves and noise envelopes—and every hit climbs a pentatonic scale so each run composes its own little melody.
>
> Out now on Google Play (Android + Wear OS, offline-ready): [PLAY STORE LINK]
>
> Curious what you think of the visual clarity when `FOG` and `BOMBS` start showing up!

---

### 2. Fünf Short-Form-Video-Skripte (TikTok / Instagram Reels / YouTube Shorts)

Alle Skripte sind auf **15–25 Sekunden**, Hochformat **9:16 (1080×1920)** und stumme + laute Wiedergabe optimiert. Für die Roh-Frames lässt sich `store/generate_promo_video.py` direkt als Basis oder B-Roll kombinieren.

#### Skript 1 — „0,02 Sekunden zu früh“ (Der Rage- & Near-Miss-Hook, ~16 s)

- **0–2 s Hook:** Großer roter Blitz auf schwarzem/pixeligem Grund: der Punkt schnappt haarscharf vor der grünen Zone weg → harter Freeze-Frame auf **„ZU FRÜH · KNAPP! 0,02 S“**.
- **Visual-Abfolge:**
  - `0–2 s`: Freeze-Frame auf dem 0,02-s-Fehlschlag + langsamer Zoom auf den Punkt direkt vor der grünen Kante.
  - `2–7 s`: Schneller Rewind-Schnitt zurück an den Lauf-Start → „Okay, noch ein Versuch“ → 5 saubere Treffer mit `PERFEKT! +2 / +3 / +4`.
  - `7–12 s`: Schnitt bei Score 22: plötzlich erscheinen Minen (`BOMBEN`) neben der Zone + `NEBEL`-Wolke → schneller Herzschlag-Moment.
  - `12–16 s`: Nächster knapper Tod (`0,01 S`) → Sofort-Neustart in 0,1 s → Endcard mit Logo `DOTTIE.` + Google-Play-Badge.
- **Sound-Cue:** `0–2 s`: Tod-Sweep + Bass-Thud → `2–12 s`: aufsteigende `ChipSynth`-Pentatonik + `PERFEKT`-Münz-Töne → `12–14 s`: `BOOM!`-Rauschburst.
- **On-Screen-Text / Caption:**
  - On-Screen: `0.02 seconds away from a new PB 💀` / `One tap. Zero mercy.`
  - Caption: `Nothing hurts more than missing by 0.02s in DOTTIE. 🟢 Free on Android & Wear OS (zero pay-to-revive). Link in bio! #indiegame #mobilegaming #retrogaming #arcadegame`
- **Store-CTA:** „Kostenlos auf Google Play — Link in der Bio / Beschreibung“

#### Skript 2 — „Ab Score 15 verschwindet der Punkt“ (Der Twist-Eskalations-Hook, ~20 s)

- **0–2 s Hook:** Text-Overlay über ruhiger Wiesen-Szene: `Level 1 looks easy. Wait until score 20.` — erster sauberer Tap.
- **Visual-Abfolge:**
  - `0–4 s`: Score 1–4 in der Wiese (einfacher Ring, entspannt, erster Tap startet sofort).
  - `4–9 s`: Score 10–15 (`DRIFT` + `NEBEL`): Die Wolke schiebt sich vor die Zone, Vogel fliegt unsichtbar hinein → Treffer im Nebel: **`BLIND! +1`**.
  - `9–15 s`: Score 25 (`BOMBEN` + `KETTE`): Rotes Lauflicht wandert über Minesweeper-Minen direkt neben dem Grün → zweiter Tap direkt hinterher (`NOCH EINE!`).
  - `15–20 s`: Score 45 (`TEMPO` + Nachthimmel/Weltraum-Kulisse): Orange Pfeile beschleunigen den Punkt → knappes Aus → Endcard mit Skins.
- **Sound-Cue:** `0–4 s`: lockere klassische Blips → ab `9 s`: Wechsel aufs `LASER`- oder `AMBOSS`-Ton-Set als akustischer Eskalations-Shift + Fanfare bei Twist-Freischaltung.
- **On-Screen-Text / Caption:**
  - On-Screen: `Score 5: Easy` → `Score 15: Invisible dot` → `Score 25: Mines + Double Zone`
  - Caption: `7 twists, max 2 at once, pure timing. How far do you get in DOTTIE.? #mobilegame #androidgaming #pixelart #timinggame`
- **Store-CTA:** „Jetzt auf Google Play testen — komplett offline spielbar“

#### Skript 3 — „0 Bilder, 0 Sound-Dateien — komplettes Spiel in Code“ (Devlog-/Tech-Hook, ~22 s)

- **0–2 s Hook:** Split-Screen: Oben Kotlin-Canvas/Code-Snippet (`SkinPaint.kt` / `ChipSynth.kt`), unten das laufende Spiel → Text: `This entire game has ZERO image or audio files.`
- **Visual-Abfolge:**
  - `0–3 s`: Zoom auf leeres Asset-Verzeichnis vs. volles Pixel-Gameplay.
  - `3–8 s`: Schneller Durchlauf durch `SkinPaint` (13×13 Pixel-Raster) → Morph von `KLASSIK` → `BIENE` → `KOI` → `REGENBOGEN` → `CHAMAELEON`.
  - `8–14 s`: Wechsel durch die 6 Welten (`WIESE`, `WÜSTE`, `MEER`, `BERG`, `STADT`, `WELTRAUM`) mit ihren eigenen Wolken, Requisiten und Sternen.
  - `14–19 s`: Demo von `ChipSynth`: Rechteckwelle + Rauschen wird live zu einem `PERFEKT`-Sound + Bomben-Explosion.
  - `19–22 s`: Android Phone + Wear-OS-Uhr + iPhone nebeneinander mit demselben `:core`/`:ui`-Code → Endcard.
- **Sound-Cue:** Trockener Voiceover (oder klare Captions) über dezentem `ChipSynth`-Takt, bei Sekunde 14–18 isolierte Chiptune-Effekte (`KLASSIK` vs. `GLOCKE` vs. `ROBOTER`).
- **On-Screen-Text / Caption:**
  - On-Screen: `0 PNGs. 0 WAVs. 49 Skins. 6 Worlds. 8 Chiptune Synth Sets.`
  - Caption: `Built DOTTIE. in Kotlin & Compose Multiplatform without a single external sprite or audio file. Out now on Google Play! #gamedev #kotlin #composemultiplatform #indiedev`
- **Store-CTA:** „Play DOTTIE. on Google Play (Phone + Wear OS)“

#### Skript 4 — „Ich spiele ein Arcade-Spiel mit meiner Uhren-Krone“ (Wear-OS-Hardware-Hook, ~18 s)

- **0–2 s Hook:** Nahaufnahme einer echten Smartwatch am Handgelenk im Bus/Café — Daumen dreht an der Krone/Lünette, `DOTTIE.` reagiert sofort: `Playing a chiptune arcade game on my smartwatch crown.`
- **Visual-Abfolge:**
  - `0–3 s`: POV-Shot auf die runde Uhr: 3 Treffer hintereinander über die Drehkrone (oder Seitentaste).
  - `3–8 s`: Wechsel zwischen Skin-Wähler (`REGENBOGEN` / `TIGER`) und Welt-Wähler (`WELTRAUM`) direkt auf der Uhr.
  - `8–13 s`: Bomben-Runde auf der Uhr → hektisches Drehen → `BOOM!` mit Pixel-Funken und Vibration.
  - `13–18 s`: Uhr neben das Phone legen → Score & Daily-Serie erscheinen synchron auf dem großen Screen (`Wearable Data Layer`) → Endcard.
- **Sound-Cue:** Echter Lautsprecher-Ton der Uhr (oder sauber unterlegter `ChipSynth`-Mix + subtiles mechanisches Klicken der Krone).
- **On-Screen-Text / Caption:**
  - On-Screen: `Standalone Wear OS game • Crown + Hardware Buttons • Syncs with Phone`
  - Caption: `No phone needed—just tap, spin the crown, and try not to hit the mines. DOTTIE. is live on Google Play for Android & Wear OS! #wearos #smartwatch #galaxywatch #pixelwatch`
- **Store-CTA:** „Installiere DOTTIE. direkt über den Watch Play Store“

#### Skript 5 — „Heute haben alle denselben Seed“ (Daily-Challenge- & Duell-Hook, ~17 s)

- **0–2 s Hook:** Score-Card wird eingeblendet + Text: `Everyone gets the exact same pattern today. Beat my 34.`
- **Visual-Abfolge:**
  - `0–3 s`: Tap auf den sandfarbenen `DAILY`-Button → rotes Serien-Abzeichen (`SERIE: 7 TAGE`) → Start-Tap ins Grün.
  - `3–10 s`: Rasante 4×-Speed-Montage eines Daily-Runs mit 2x `PERFEKT`-Serie, `NEBEL`-Treffer (`BLIND! +1`) und 3 erledigten Tagesaufgaben.
  - `10–14 s`: Game Over bei 34 → Klick auf `TEILEN` → generierte Pixel-Score-Card im `PRACHT`-Rahmen poppt auf + Share-Text mit `Serie: 7 Tage`.
  - `14–17 s`: Callout: „Kannst du meine 34 heute schlagen?“ → Endcard + Google-Play-Badge.
- **Sound-Cue:** Treibende Hit-Kaskade im 4×-Schnitt → Fanfare bei erledigter Tagesaufgabe → kurzer End-Jingle.
- **On-Screen-Text / Caption:**
  - On-Screen: `Daily Seed #... • 3 Daily Missions • Same twists for everyone`
  - Caption: `Today's DOTTIE. Daily Challenge got me at 34. Same seed for everyone—link in bio to beat my run! #dailychallenge #highscore #arcade #dottie`
- **Store-CTA:** „Schlag meinen Tages-Score — Link in Bio / Store“

---

## Teil C — KPI-Steuerungstabelle & Entscheidungsregeln

### 1. KPI-Steuerungstabelle (Benchmarks & Messquellen)

| KPI | Ziel-Benchmark | Warnschwelle (Handlungsbedarf) | Messquelle |
|---|---|---|---|
| **Store-CVR** (Store-Besucher → Install) | **≥ 25–35 %** | < 20 % | Play Console → *Store-Analyse* (pro Land/Sprache) |
| **Day-1 Retention (D1)** | **≥ 35–45 %** | < 30 % | Firebase Analytics → *Retention* (`first_open`, `session_start`) |
| **Day-7 Retention (D7)** | **≥ 10–15 %** | < 7 % | Firebase Analytics → *Retention* |
| **Playtime D0** (aktive Zeit Tag 0) | **≥ 10–15 Min** | < 5 Min | Firebase `user_engagement` / Sitzungsdauer |
| **Early-Funnel (Lauf 1–5)** | Abbruch vor Lauf 5 **< 25 %**; Median Score ≥ 5 | > 35 % Ausstieg vor Lauf 5 | `early_funnel_summary` (`runs`, `best_score`, `top_cause`) & `run_end` (`run_no <= 5`) |
| **Daily- & Missions-Nutzung** | ≥ 25 % DAU spielen `daily = 1`; alle 3 Missions ~jeden 2. Tag | < 10 % Daily-Anteil oder `mission_done` < 15 % | `daily_end`, `mission_done` (`type`, `tier`, `all_done`) |
| **Share-Rate** | ≥ 2–4 % aktiver Spieler teilen Score-Card | < 0,5 % | `share` + Play Console UTM-Quelle `utm_source=share` |
| **ARPDAU** (AdMob + IAP) | **0,03–0,08 €** (organisch, konservative Ads) | < 0,015 € trotz gesunder D0-Playtime | AdMob (`ad_interstitial_shown`, `ad_rewarded_completed`) + Play Console Umsatz (`iap_purchased`) |
| **Paid CPI** (nur im UA-Test) | **< 0,25–0,40 €** (Mix) bzw. **< LTV × 0,8** | CPI ≥ geschätztem D30/D90-LTV | TikTok / Meta / Google App Campaigns |
| **Crash-free Users** | **≥ 99,5 %** (ANR < 0,1 %) | < 99,0 % (Play Bad Behavior ≥ 1,09 %) | Play Console → *Android Vitals* |

---

### 2. Konkrete Wenn-Dann-Entscheidungsregeln

#### Regel 1 — Firebase Remote Config A/B-Tests (`interstitial_min_deaths` & `interstitial_min_interval_sec`)

Die Start-Konfiguration (`6` Tode / `180` Sekunden, nur im Klassik-Modus) schützt die ersten kritischen Minuten neuer Spieler. **Wann und wie testen:**

- **Voraussetzung (Gate):** Mindestens **1.000 DAU** (oder ≥ 300 neue Installs pro Variante über mindestens 7 Tage) UND organische **D1 ≥ 35 %**. Darunter erst Produkt/Onboarding fixen, nicht an Ad-Frequenz drehen.
- **Test-Design (Remote Config Experiment, 3 gleichverteilte Gruppen):**
  - *Control*: `interstitial_min_deaths = 6`, `interstitial_min_interval_sec = 180`
  - *Variante A (moderat)*: `interstitial_min_deaths = 4`, `interstitial_min_interval_sec = 90`
  - *Variante B (straff)*: `interstitial_min_deaths = 3`, `interstitial_min_interval_sec = 60`
- **Entscheidungsregel & hartes Abbruch-Kriterium:**
  - **SOFORT ABBRECHEN (Rollback auf Control)**, sobald eine Variante die **D1-Retention um > 3 Prozentpunkte** gegenüber Control drückt (z. B. Control 38 % vs. Variante 34,5 %), die **D0-Playtime um > 15 %** einbricht oder die Zahl negativer 1★-Rezensionen mit „zu viel Werbung“ steigt.
  - **Übernehmen**, wenn eine Variante **ARPDAU um ≥ 25 % steigert** (inkl. indirektem Uplift auf `remove_ads` via `RemoveAdsNudgeGate`) bei **≤ 1,5 Prozentpunkten D1-Verlust** und unveränderter D7-Retention.
  - **Zwischen-Tuning:** Führt `3/60s` zum Abbruch, `4/120s` oder `5/120s` nachgelagert testen, bevor man dauerhaft bei `6/180s` bleibt.

#### Regel 2 — Weitere Rewarded-Hooks & optionaler Revive-Test

Aktuell respektiert DOTTIE. strikt die Regel „Perfekt oder vorbei“: Rewarded-Spots (`ad_rewarded_completed`) gewähren ausschließlich kosmetische Tagespässe (`kind = "skin" | "scene" | "sound"`) oder einen Serien-Joker (`kind = "streak"`).

- **Wann bestehende Rewarded-Hooks optimieren (ohne Spielregel-Bruch):**
  - **Wenn** `ad_rewarded_completed / DAU < 0,3` und gleichzeitig `iap_purchased`-Conversion `< 1,5 %` liegt:
    - **Dann** zuerst Sichtbarkeit/Timing der Tagespässe optimieren (z. B. nach einem Tod einen konkreten „Teste heute Welt WELTRAUM per Spot“-Hinweis zeigen, Rahmen-Tagespass ergänzen, oder 2×-Fortschritt auf die aktuelle Tagesaufgabe anbieten).
- **Wann ein optionaler Revive-Test überhaupt in Betracht kommt:**
  - **Nur wenn** die `run_end`-Analyse über ≥ 2 Wochen zeigt, dass ein überproportionaler Teil der Spieler zwischen Score 15 und 30 frustriert abspringt (`D7 < 8 %` trotz gutem Start `D1 ≥ 35 %`) **UND** klassische Kosmetik-/Mission-Anpassungen nicht greifen.
  - **Wenn getestet, dann nur streng isoliert:**
    - Maximal **1× pro Lauf**, erst ab Score ≥ 15, **niemals in der Daily Challenge**, und idealerweise mit eigener Bestenlisten-/Rekord-Kennzeichnung oder als separater Test-Arm via Remote Config.
    - **Abbruch-Kriterium:** Wenn der Core-Wert („Perfekt oder vorbei“, hohe Re-Play-Geschwindigkeit, positive Store-Bewertungen) messbar leidet oder D7 nicht steigt, sofort wieder entfernen.

#### Regel 3 — Wann sich ein 200–500 € Paid-UA-CPI-Test (TikTok / Meta / Google App Campaigns) lohnt

Paid User Acquisition verstärkt funktionierende Retention — schlechte Retention verbrennt Geld mit Ansage.

- **GO-Bedingungen (alle 4 müssen erfüllt sein):**
  1. Organische/Closed-Beta-**D1 ≥ 35 %** und **D7 ≥ 10 %**.
  2. **Store-CVR ≥ 25 %** in den Zielsprachen (`en-US`, `de-DE`, `es-ES`, `pt-BR`, `fr-FR`).
  3. **Crash-free ≥ 99,5 %** und funktionierendes AdMob + Play Billing (`app-ads.txt` verifiziert).
  4. Vorläufiger **LTV > erwarteter CPI** (mindestens **Faktor ≥ 1,2×** als Sicherheitsmarge; bei ARPDAU 0,04–0,06 € und D7 12 % liegt ein realistischer D60-LTV oft um 0,35–0,65 € → Ziel-CPI muss deutlich darunter liegen).
- **NO-GO (Budget sparen, erst fixen):**
  - `D1 < 30 %` → Onboarding (`early_funnel_summary`), erste Twists oder `DailyMissions` anpassen.
  - `Store-CVR < 20 %` → Store-Icons, Screenshots (`store/screenshots/`), Kurzbeschreibung (`store/listings/`) und Promo-Video (`store/generate_promo_video.py`) überarbeiten.
- **Ausführung bei GO (200–500 € Test-Budget):**
  - Split auf 2 Kanäle über 7–10 Tage: z. B. **250 € TikTok/Meta** (3 unterschiedliche Video-Hooks aus Teil B: Skript 1 Near-Miss, Skript 2 Twists, Skript 4 Wear OS) + **250 € Google App Campaigns** (Universal App Campaign auf `de.robinrehbein.pointless` in 2 Geo-Clustern: DACH/EN vs. ES/PT-BR/FR).
  - Entscheidung nach 14 Tagen: Nur skalieren, wenn gemessener **D30-Prognose-LTV > echter CPI** (oder wenn das Ziel ein Publisher-Test ist, siehe Regel 4).

#### Regel 4 — Hyper-Casual-Publisher-Pitch vs. Indie- / iOS- / Wear-OS-Self-Publishing-Weg

- **Wann ein Hyper-Casual-Publisher-Pitch Sinn macht** (z. B. Voodoo, SayGames, Supersonic, Azur Games):
  - **Nur wenn** der 200–500 € CPI-Test überragende Skalierungsmetriken beweist:
    - **Tier-1 CPI (US/EU) ≤ 0,25–0,35 $** auf TikTok/Meta
    - **D1 ≥ 42–45 %**, **D7 ≥ 12–15 %**
    - **D0 Playtime ≥ 15 Min**
  - **Konsequenz bedenken:** Publisher verlangen meist aggressive Ad-Frequenzen, SDK-Integrationen und ggf. Revive-Mechaniken, was dem bisherigen Charakter von DOTTIE. („ehrlich & schlank“) widersprechen kann.
- **Wann der Indie- / iOS- / Wear-OS-Self-Publishing-Weg der bessere Pfad ist (Standard-Empfehlung für DOTTIE.):**
  - Bei **D1 30–42 %** und solidem Nischen-/Enthusiasten-Potenzial, wenn **Store-Qualität, Wear OS und iOS** der eigentliche Burggraben sind.
  - **Wachstumshebel ohne Publisher:**
    1. **Organischer Share-Loop:** `ShareTextBuilder` mit `utm_source=share` (`daily`/`classic`) + Daily-Challenge-Duellen.
    2. **Multi-Plattform-Differenzierung:** Android-Phone + **Wear OS** (im Wear-Store gibt es kaum polierte Arcade-Alternativen) + **iOS** mit StoreKit 2, Game Center & **Apple App Store Feature-Antrag** (siehe Teil A, P6).
    3. **Creator-/Community-Wellen:** Launch-Posts (Show HN, `r/AndroidGaming`, `r/WearOS`, `r/indiegames`) und kontinuierliche Short-Form-Clips aus `store/generate_promo_video.py`.
