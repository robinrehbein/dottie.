# Offene Punkte

Bewusst zurückgestellt, nicht vergessen. Reihenfolge ist keine Priorität —
die steht in der letzten Spalte bzw. priorisiert im
[Launch-Playbook](LAUNCH_PLAYBOOK.md).

## Umgesetzt: Growth- & Launch-Readiness-Stand (v2.37+)

Folgende Bausteine für organisches Wachstum, Konversion und globalen
Store-Launch sind im Code bzw. als Store-Assets vorbereitet (Details &
Bedienung in [PUBLISHING.md](../PUBLISHING.md) und
[LAUNCH_PLAYBOOK.md](LAUNCH_PLAYBOOK.md)):

- **Share-Link & UTM-Tracking (`ShareTextBuilder`):** Score-Card-Share
  enthält einen Play-Store-Link mit UTM-Parametern
  (`utm_source=share`, `utm_medium=scorecard`,
  `utm_content=daily|classic`), optionaler Daily-Serie und
  Near-Miss-Angabe (`marginHundredths`).
- **Google Play In-App-Review (`ReviewGate` / `ReviewManager`):**
  Automatische, geschützte Review-Abfrage ab Lauf 5 bei Rekord ≥ 15
  (`"record"`) oder Daily-Serie ≥ 2 (`"daily_streak"`), mit
  30-Tage-Cooldown und Deckel auf 3 Anfragen pro Installation.
- **Firebase Remote Config (`RemoteAdConfig` / `InterstitialGate`):**
  Dynamische Steuerung von `interstitial_min_deaths` (Default `6`,
  Clamp `2..20`) und `interstitial_min_interval_sec` (Default `180`,
  Clamp `30..600`); ohne `analytics.xml` komplett inaktiv.
- **Welt- & Ton-Set-Tagespässe + Remove-Ads-Hinweis:** Neben dem
  Skin-Tagespass lassen sich auch gesperrte Welten und Ton-Sets per
  Rewarded-Spot für den Kalendertag freischalten (`GameStore`,
  `CollectionOverlay`). `RemoveAdsNudgeGate` blendet nach dem 2., 5. und
  8. gesehenen Interstitial (max. 3× pro Sitzung) einen dezenten
  `remove_ads`-Hinweis im Game-Over ein.
- **Erweiterte Telemetrie & lokaler Early-Funnel-Puffer:**
  `ad_interstitial_shown`, `ad_rewarded_completed`, `iap_offer_shown`,
  `iap_purchased`, `review_requested` sowie `early_funnel_summary` (Läufe
  1–5 werden rein lokal gepuffert und erst nach Opt-In gesendet).
- **Lokalisierung (`en`, `de`, `es`, `pt-BR`, `fr`):** Vollständige
  UI- und App-Übersetzungen in `values-{es,pt,fr}/strings.xml`,
  abgesichert gegen den `bytesized_regular.ttf`-Font durch
  `LocalizationGlyphTest`.
- **Store-Listings & Promo-Video-Pipeline:** ASO-Texte unter
  `store/listings/{en-US,de-DE,es-ES,pt-BR,fr-FR}/`, lokalisierte
  Screenshots unter `store/screenshots/{en,de,es,pt,fr,wear}/`,
  Promo-Video-Generator `store/generate_promo_video.py` und
  operatives Launch-Handbuch `docs/LAUNCH_PLAYBOOK.md`.

## Verbleibende manuelle Konsolen- & Release-Schritte

Alle Code- und Asset-Vorarbeiten sind erledigt. Offen sind nur noch die
manuellen Schritte in den Konsolen und beim Release (vollständige
Checkliste in [LAUNCH_PLAYBOOK.md](LAUNCH_PLAYBOOK.md), Teil A):

| Schritt | Was genau | Priorität |
|---|---|---|
| `versionCode` vor lokalem Release prüfen | Lokal aktuell `46` / `"2.37"` (`app/build.gradle.kts`) und `100011` / `"0.2.9-wear"` (`wear/build.gradle.kts`); CI auf `main` zählt automatisch per `GITHUB_RUN_NUMBER` hoch. | bei lokalem Upload |
| Firebase-Projekt & Remote Config | Projekt anlegen, vier IDs in `app/src/main/res/values/analytics.xml` eintragen (aktiviert Analytics + Remote Config), Parameter `interstitial_min_deaths` (`6`) & `interstitial_min_interval_sec` (`180`) anlegen. | P1 |
| Play Games Services (optional) | `REKORD`- und `DAILY`-Bestenliste in der Play Console anlegen und IDs in `app/src/main/res/values/games.xml` eintragen. | P2 |
| Play Console Listing, Data Safety & IARC | Texte/Assets aus `store/listings/` und `store/screenshots/` in allen 5 Sprachen einpflegen, Promo-Video rendern & hochladen, Data Safety (AdMob AAID, optionale Analytics inkl. Early-Funnel-Puffer, IAPs `remove_ads` / `patron_pack`) + IARC ausfüllen, `app-ads.txt` verifizieren. | P3–P4 |
| Wear-OS-Formfaktor & Hardware-QA | Formfaktor *Wear OS* in der Play Console aktivieren, `wear-release.aab` + `store/screenshots/wear/` hochladen, auf echter Watch-Hardware (Krone/Tasten/`WearPatron`/Sync) vor Production prüfen. | P4 (vor Wear-Production) |
| 12 Tester / 14 Tage → Production | Mindestens 12 Opt-In-Tester 14 Tage im geschlossenen Test (`alpha`), danach Production-Freigabe beantragen und den Workflow „In Produktion geben“ starten. | P5 (Go-Live) |
| iOS-Check & App-Store-Roadmap | Einmal auf echtem iPhone testen (49 Skins, Menüs, Kulissen); für Store-Release Apple Developer Account (99 $/Jahr), StoreKit 2 (`remove_ads`, `patron_pack`), AdMob + ATT, Game Center & Feature-Antrag umsetzen ([LAUNCH_PLAYBOOK.md](LAUNCH_PLAYBOOK.md) Teil A, P6). | nach Android-Go-Live |

## Nach den ersten Nutzungsdaten (ab v2.36)

| Punkt | Was genau |
|---|---|
| Remote-Config- & KPI-Tuning | Nach Aktivierung von `analytics.xml` (P1) greift `RemoteAdConfig`. Sobald `D1 >= 35 %` und `>= 1.000 DAU` stehen, ersten A/B-Test (`interstitial_min_deaths` / `interstitial_min_interval_sec`) nach [LAUNCH_PLAYBOOK.md](LAUNCH_PLAYBOOK.md) Teil C fahren. |
| Aufgaben-Ziele nachziehen | Die Ziele in `DailyMissions` sind Startwerte. Sobald `mission_done` je `type` und `tier` ein paar Wochen läuft, gehören sie an die echte Erfüllungsquote angepasst (Ziel: die meisten Aufgaben fallen in einer Sitzung, alle drei an etwa jedem zweiten Tag). |
| iOS: Aufgaben ja, Messung nein | iOS hat Aufgaben und Joker aus Aufgaben, aber weder Rettungs-Spot (keine Werbung) noch Messung noch die zweite Erinnerung um 21 Uhr (iOS plant im Voraus und kann nicht nachsehen, ob heute gespielt wurde). |
| Uhr: Joker | Joker stehen im Abgleich (verdiente Joker und überbrückte Tage), und auch die Uhr gibt sie aus. Verdient werden sie weiter nur am Telefon, und einen Vorrat zeigt die Uhr nicht. |
| Falsche Uhr: was offen bleibt | Passt der gespeicherte Tag nicht zur Uhr (28 Tage oder mehr voraus), wird der Stand beiseitegelegt statt gelöscht (`ClockState`, Schlüssel `clock_parking`, nur lokal). Springt die Uhr um mindestens 28 Tage bis über ihn hinaus, war er echt und kommt zurück; erreicht ihn der Kalender Tag für Tag, war er falsch und verfällt. Es bleibt: (1) Ein Tag, der weniger als 28 Tage voraus liegt, bindet, bis der Kalender ihn erreicht, sonst ließen sich verpasste Tage nachholen. (2) Wird eine nachgehende Uhr in mehreren Schritten von je unter 28 Tagen berichtigt, gilt die echte Serie als falsch und verfällt. (3) Wer nach einem Lauf in der falschen Zukunft 28 Tage lang die App nicht öffnet und genau am falschen Tag oder dem danach wiederkommt, dem gilt dieser Tag als gespielt. (4) Ein Lauf in einem falschen späteren Saison-Monat ersetzt den laufenden wie ein echter Monatswechsel. (5) Die Tagesaufgaben (`GameStore.missionDayFor`) warten nach einem Lauf in der Zukunft auf diesen Tag: Sie zurückzunehmen hieße, dieselben drei Aufgaben samt Joker durch Hin- und Herstellen mehrfach zu verdienen. (6) Ein Lauf mit nachgehender Uhr geht als gewöhnlicher alter Tag zum anderen Gerät und kann dort eine Lücke an genau diesem Tag füllen. |

## Entscheidungen, die noch offen sind

| Punkt | Worum es geht |
|---|---|
| Gönner-Skins auf iOS | Aktuell sichtbar, aber gesperrt, mit Hinweis „nur in der App". Alternative: ganz ausblenden, solange es dort kein Billing gibt. Betraf bis v2.22 auch die PWA — die ist mit der Konzentration auf die nativen Apps entfallen. |
| Fallen-Zone: Form | **Entschieden — bleibt wie sie ist.** Hohler Kern, Kreuz und Zacken wurden verworfen: Das Spiel kennt genau ein visuelles Grundelement, den gefüllten Block mit Kontur. Ein hohler Block wäre ein zweites, das sonst nirgends vorkommt. Bekannte Folge: Vor dem lila Himmel (Score 10–14 und 50–54) hebt sich die Falle kaum ab, der FALLE-Twist wirkt dort schwächer. Das ist Textur, keine Unfairness — wer die Falle nicht sieht, tippt auch nicht hinein. Ein Nachziehen des Violetts Richtung Magenta wäre eine Zeile, falls es später doch stören sollte. |
| Bahn: Blöcke drehen | **Entschieden — bleibt achsparallel.** Gemessen, nicht geschätzt: Die gedrehte Variante kostet 1,1× so viele weiche Pixel im Ringband (2.843 → 3.251), und Kantenflimmern gibt es ohnehin nicht, weil der Ring stillsteht — der technische Einwand war also schwächer als zunächst behauptet. Ausschlaggebend war ein anderer: Der gedrehte Ring wäre das einzige gedrehte Element im ganzen Spiel; Vogel, Wolken, Bäume, Boden, Medaillen und alle Overlays stehen im Raster. |
| AURORA und der Grünbereich | AURORA läuft wellenweise durch den Farbbereich der Zielzone, während REGENBOGEN ihn ausdrücklich überspringt. Bleibt vorerst so — sie ist der Preis für 14 Tage Daily-Serie, und eine nachträgliche Umfärbung nimmt jemandem die Farbe seiner verdienten Belohnung. Der Test dokumentiert die Ausnahme; die Änderung wäre eine Zeile. |
| Ziel-Zeilen: wo die Achse steht und wo nicht | **Entschieden — zwei Zeilen, zwei Längen.** Der Startbildschirm zeigt `goalHeadline` mit ausgeschriebener Achse („NAECHSTER SKIN: MEDAILLE — 199/200 LAEUFE", `goalHeadline` in `StatsOverlay.kt`, gezeigt in `ReadyOverlay.kt`): Das Ziel steht dort allein, ohne Überschrift, und muss deshalb selbst sagen, was gezählt wird. Game-Over und Statistik zeigen dagegen weiterhin `goalLabel`, die kurze Fassung ohne Achse („MEDAILLE 199/200", `stringResource(Res.string.goal_progress, …)` in `StatsOverlay.kt`, genutzt sowohl unter der Statistik-Überschrift „NAECHSTE ZIELE" als auch im Game-Over direkt über dem Balken) — bewusst kurz belassen, nicht übersehen: Die lange Fassung passt in beiden Fällen schlechter, weil daneben schon ein Balken steht, der den Fortschritt zeigt, und im Game-Over zusätzlich, weil wer gerade gestorben ist, neu starten will, nicht eine zweite Zeile lesen. |
| Schlagzeilen: Orange vor jedem Himmel | **Entschieden — dunkle Pixelkontur statt anderer Farbe.** „GAME OVER“ und die Banner im Lauf standen vor dem orangen Himmel bei 1,03:1. Eine andere Füllfarbe versänke nur vor einem anderen Himmel; `HeadlineOrange` und `HeadlineOutline` (`Readability.kt`) liegen so weit auseinander, dass vor jeder Farbe eine von beiden 3:1 erreicht (`HeadlineContrastTest`). Das Game-Over dunkelt dazu die ganze Welt ab, aber erst in OVER: Im Sturz bleibt zu sehen, wo man gestorben ist. Die Uhr hat dieselbe Kontur (`WearHeadline`, geprüft in `WearHeadlineTest`); ihr Banner steht im Ring statt quer über den Perlen der Bahn. |
| Game-Over: welche Feierzeilen | **Entschieden — zählen statt aufzählen.** Freischaltungen und Aufgaben teilen sich eine Zeile („8 NEUE SKINS · 2 AUFGABEN“, gemischt „NEU: 1 WELT, 4 SKINS“); nur ein einzelner Fund behält seinen Namen. Eigene Zeilen haben NEUER REKORD bzw. NEUER TAGESREKORD (an der Stelle des Spotts), NEUE MEDAILLE, „ALLE 3 GESCHAFFT!“ samt Joker und der eingesetzte Joker (bei der Daily-Zeile, weil er die Serie erklärt). |
| Twist-Lektion: welche zuerst | **Entschieden — die zum Tod.** Nach einem Bomben-Tod die Bomben, dann ein unerklärter Twist aus der Zone, in der man starb, sonst der erste des Laufs. Telefon, iOS (`TwistLessons`) und Uhr (`WearLessons`) gleich. |
| Ziffern der großen Punktzahlen | **Entschieden — eigene 3×5-Ziffern, nur dort.** In Bytesized (3×4) sieht die 8 wie ein „d“ aus, 68 las sich als „bd“. Score im Lauf, Game-Over-Tafel, geteilte Karte und Uhr nutzen `score_digits.ttf` (`ScoreDigits`, `WearScoreDigits`, gebaut von `store/generate_score_digits.py`). Textzeilen behalten Bytesized: Dort sind die Ziffern gleich hoch wie die Buchstaben, und der Zusammenhang hilft beim Lesen. |

## Gebaut, seit diese Liste zuletzt stimmte

Fünf Punkte sind von „später" nach „drin" gewandert und stehen deshalb
nicht mehr unten: die **Ton-Sets** (KLASSIK / GLOCKE / AMBOSS, wählbar
mit Hörprobe), **Rahmen und Beinamen** der Score-Karte samt eigener
Auswahl, die **Dreieckwelle**, ohne die die GLOCKE nur ein hoch
gestimmter Bestand gewesen wäre, die **Laterne** auf dem vierten
Platz der STADT, und der **entrümpelte Startbildschirm** (#53, Entwurf B):
Regler-Knopf statt sechs einzelner Zeilen, Einstellungen in einem eigenen
Overlay, Rangliste und Versuchszähler in die Statistik verschoben, die
Daily-Serie als Abzeichen am DAILY-Knopf statt als eigene Zeile, und die
vier Zahlenzeilen ersetzt durch eine Ziel-Zeile mit `GoalBar` zum
nächsten Skin — inklusive Achse, siehe „Ziel-Zeilen: wo die Achse steht
und wo nicht" unten.

Zur Laterne zwei Dinge, die beim Bauen anders lagen als gedacht. Erstens
kostet eine neue `PropShape` **zwei** Renderer, nicht drei: Die Uhr
zeichnet nur den Himmel, keine Requisiten. Zweitens löst die Laterne den
Fels nur an dieser einen Stelle ab — er bleibt an neun weiteren, und im
WELTRAUM sind alle vier Requisiten Felsen. Ein `ScenePaintTest` nagelt
beide Zahlen fest.

Damit stehen vier Sammlungen nebeneinander — Skins, Kulissen, Töne,
Rahmen — und in allen vieren gilt dieselbe Regel: Der Bestand ist die
erste Stufe und bleibt unangetastet (WIESE, KLASSIK, SCHLICHT).

## Ideen mit Beschluss „später"

| Punkt | Kurz |
|---|---|
| Schweif als eigene Ebene | Heute hängt der Schweif am Skin (TINTE, PHÖNIX). Als unabhängiger, kombinierbarer Modifikator wird daraus eine zweite Sammlung — 49 Skins × N Schweife, und die Zeichenroutine existiert bereits (`TRAIL_STEPS`, `TRAIL_SPACING`). |
| Beinamen im Paritäts-Vertrag | **Der Grund ist entfallen, der Nutzen bleibt klein.** Der Rahmen steht in `parity/golden-vectors.txt`; der Beiname stand nicht drin, weil die Karte Android-allein war. Seit v2.26 zeichnet EINE geteilte Routine in `:ui` die Karte für beide Plattformen — einen zweiten Port, der driften könnte, gibt es nicht mehr. Was bliebe, wäre reine Golden-Master-Abdeckung der Beinamen-Schwellen (die `CardStyleTest` bereits prüft). Aufnehmen lohnt erst, wenn die Schwellen je Plattform unterschiedlich interpretiert werden könnten — heute nicht der Fall. |
| Rahmen auf der Uhr | Der Rahmen ist die einzige der vier Sammlungen, die nicht mit der Uhr abgeglichen wird — sie hat keine Score-Karte (siehe `GameStore.selectedCardFrame` in `:ui`, vormals `ScoreStore`). Bekäme sie eine, fehlte der Abgleich. |
| Eine dritte Wellenform | `ChipSynth` kann Rechteck und Dreieck. Eine Säge fehlt bewusst: Der Chip, dem das Spiel seinen Klang schuldet, hatte keine. Wer sie hinzufügt, sollte erst sagen können, welches Set sie braucht. |
| Tod-Animationen | Alternativen zum Mario-Hüpfer (Pixel-Explosion, Luft ablassen). Reines Feedback nach dem Lauf, berührt keine Fairness — Dauer und Bodenlinie müssen gleich bleiben, sonst verschiebt sich die Sperre gegen Wut-Taps. |

Beispiele zu den ersten vier stehen im Vorschlags-Artefakt „Perlenkette und Kulisse".
