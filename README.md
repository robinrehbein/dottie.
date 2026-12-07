# DOTTIE.

Bis v2.13 hieß das Spiel „PUNKT." (Paket-ID-Wechsel auf
`de.robinrehbein.pointless`, weil der alte Signing-Key verloren ging),
bis v2.14 dann kurz „POINTLESS.". Seit v2.15 heißt es „Dottie." — die
Paket-ID bleibt dabei unverändert, sie ist im Play-Eintrag registriert
und für Nutzer unsichtbar.

Ein Hyper-Casual-Android-Spiel im Retro-Pixel-Look (Jetpack Compose,
alles im Code gezeichnet — keine Assets). Ein Punkt, ein Daumen, sofort
wieder ein Versuch: kurze Runs, hoher Rage-Faktor, Highscore-Jagd.

## Das Spiel: STOPP

Der Punkt kreist von allein auf einer Bahn. Ein Tap, während er in der
grünen Zone ist, zählt — daneben getippt oder die Zone überfahren ist
sofort das Ende.

**Startregel (ab v2.28):** Schon der erste Tap im Startbildschirm ist ein
Treffer, wenn der Punkt im Grün steht, und startet den Lauf genau dort
(normal oder PERFEKT). Ein Tap daneben kostet nichts: „NOCH NICHT“
erscheint im Ring, Punkt und Hand wackeln kurz, der Punkt kreist weiter.
In den ersten fünf Läufen (Uhr- und Daily-Läufe zählen mit) macht eine
Pixel-Hand in der Ringmitte den Takt vor, und die Zone leuchtet, solange
der Punkt darin ist. Nach dem Aus bleibt der Sofort-Neustart: Ein Tap im
Game-Over startet direkt den nächsten Lauf.

Nach jedem Aus steht am Ring, **warum**: ZU FRÜH, ZU SPÄT, VERPASST oder
BOOM! (Bombe), danach klein im Game-Over unter dem Titel. Die Ursache
hält die Engine im Moment des Taps fest (`TimingGame.lastDeathCause`). Die helle Zonen-Mitte zählt als PERFEKT: +2 Punkte,
und in Serie steigt der Bonus auf +3, +4 bis maximal +5 pro Treffer
(ein normaler Treffer setzt die Serie zurück, ohne Strafe).

Die physische Schwierigkeit (Tempo, Zonenbreite) wächst mit der Anzahl
der Treffer, nicht mit dem Score — perfekte Serien sind reiner Bonus
und beschleunigen das Spiel nicht doppelt. Twist-Freischaltungen und
Himmelsstufen bleiben Score-basiert, sie sind Belohnung.

Mit steigendem Score schalten sich Twists frei, die pro Zone zufällig
gemischt werden (maximal zwei gleichzeitig):

| Twist | Ab Score | Effekt |
|---|---|---|
| PULS | 5 | Die Zone atmet — wird größer und kleiner |
| DRIFT | 10 | Die Zone wandert langsam über die Bahn |
| NEBEL | 15 | Vor der Zone liegt eine Nebelbank, der Punkt fliegt darin unsichtbar weiter |
| BOMBEN | 20 | Eine Kette aus Bomben neben der Zone: nie hineintippen |
| KETTE | 25 | Zwei Zonen nacheinander in gleicher Richtung |
| SPIEGEL | 35 | Nach dem Treffer keine Wende, die nächste Zone liegt gegenüber — weiße Pfeile hinter der Zone kündigen es an |
| TEMPO | 45 | Vor der Zone wird der Punkt schneller (orange Pfeile) oder langsamer (blaue Striche); in der Zone fliegt er normal |

**Späte Twists (ab v2.36):** Ab etwa 40 Treffern ist das Tempo am
Anschlag, ab 50 die Zone am schmalsten — bis v2.35 kam danach nichts
Neues mehr. SPIEGEL und TEMPO greifen genau dort an, wo sich Muskel-
gedächtnis eingeschliffen hat: an der Wende nach dem Treffer und am
Rhythmus. Beide stehen vor dem Treffer auf der Bahn (`TrackMarks` in
`:core`, gezeichnet in `LateTwistMarks.kt`; die Uhr zeigt nur die
Farbe). TEMPO würfelt nur, wenn es gezogen wurde, und SPIEGEL braucht
dieselbe eine Zufallszahl wie jede Zone: **Läufe unter Score 35 — und
damit jede Daily bis dorthin — bleiben Zahl für Zahl gleich**, die
Paritäts-Vektoren belegen es. Neu verboten: NEBEL + TEMPO (Tempowechsel
im Unsichtbaren) und KETTE + SPIEGEL (die Kette läuft ohnehin weiter).

**Nebel (ab v2.28):** Bis v2.27 blinkte der Punkt unter diesem Twist hart weg.
Seit v2.28 hängt die Sichtbarkeit an der Bahn,
nicht mehr an einer Uhr. Die Nebelbank beginnt 0,12 s Laufzeit vor der
Zone und reicht bis ins erste Viertel der Zone (`fogStart()`/`fogEnd()`
in `TimingGame`). Der PERFEKT-Kern liegt nie im Nebel, und der Punkt
taucht kurz vor der hellen Mitte wieder auf. Wer trifft, solange er noch
im Nebel steckt, bekommt **BLIND! +1** (ein normaler Treffer plus ein
Punkt, die Perfekt-Serie bleibt erhalten). Am Telefon gleitet der Vogel
in eine Pixel-Wolke hinein, auf der Uhr steht ein einfaches Nebelband —
in den Farben und mit den Partikeln der gewählten Welt.
Im Code heißt der Twist weiter `Twist.GHOST`: Der Name wird gespeichert
und steht in den Paritäts-Vektoren.

Die Wolke hat in jeder Welt **dieselbe Form** — sie muss den Vogel überall
gleich verdecken —, aber eigene Farben und Partikel (`FogPaint` in
`ScenePaint`, Zeilen `scene.fog.*` im Paritäts-Vertrag):

| Welt | Nebel | Partikel |
|---|---|---|
| WIESE | weiße Wolke | gelbe Pollen |
| WÜSTE | Sandsturm | brauner Staub |
| MEER | Seenebel mit weißer Schaumkrone | weiße Gischt |
| BERG | graue Nebelwand | Schneeflocken (Kreuze) |
| STADT | grauer Smog | dunkler Ruß |
| WELTRAUM | violetter Sternennebel | weiße Sterne |

`ScenePaintTest` sichert ab: Jede Welt hat ihren eigenen Nebel, die
Unterkante ist dunkler als die Oberkante, und die Partikel liegen
mindestens 20 Helligkeitsstufen neben der Nebelfläche.

**Bomben (ab v2.28, vorher FALLE):** Jeder Block der Falle ist eine
Minesweeper-Mine (7×7, schwarze Kugel mit hellem Rand für dunkle Himmel,
`TrapPaint` in `:core`). Ein rotes Lauflicht wandert alle 0,09 s über die
Kette, die Richtung ergibt sich aus der Lage der Falle, nicht aus dem
Zufall. Wer hineintippt, sieht 12 Pixel-Funken und „BOOM!“, beim ersten
Mal zusätzlich „BOMBE = NIE TIPPEN“. Nach dem ersten Bomben-Tod darf die
Bomben-Erklärung im Game-Over vordrängeln. Die Uhr zeigt dieselben Minen
mit demselben Lauflicht.

Kuratierte Ausnahme: NEBEL + BOMBEN erscheinen nie gleichzeitig —
unsichtbarer Punkt plus tödliche Köder-Zone wäre Zufalls-Tod statt
Skill. Alle anderen Kombinationen bleiben erlaubt.

Im Lauf kündigt sich ein frisch freigeschalteter Twist nur mit Fanfare
und Haptik an, ohne Text: Während der Punkt kreist, klebt der Blick am
Ring — das Banner las dort niemand, und für Stammspieler war es in jedem
Lauf dasselbe Rauschen. Erklärt wird stattdessen im Game-Over, in einer
Zeile („NEU IN DIESEM LAUF: BOMBEN — NIE HINEINTIPPEN") und genau einmal
je Twist; wer in einem Lauf zwei neue erlebt, bekommt den zweiten beim
nächsten Tod. Was schon erklärt wurde, merkt sich das Gerät lokal (siehe
`TwistLessons` in `:ui`) — es ist Didaktik, kein Fortschritt, und wird
deshalb nicht mit der Uhr abgeglichen.

Dazu: Himmel färbt sich pro 5er-Stufe Richtung Nacht — und wieder
zurück zum Tag, ein voller Umlauf sind 60 Punkte —, Medaillen ab
10/20/30/40 Punkten, Spott-Texte beim Tod, Haptik-Feedback und die
Spielerklärung unter HILFE in den Einstellungen (das „?“ im Game-Over ist
seit v2.28 weg: Todesursache und Twist-Erklärung sagen dort, was passiert
ist). Wer den eigenen Rekord im Lauf überholt, bekommt
das sofort gefeiert („REKORD GEKNACKT!") — nicht erst beim Tod.

## Retention & Teilen (ab v2.8)

Drei Features zahlen auf tägliches Wiederkommen und organisches
Wachstum ein:

- **Daily Challenge**: Ein Button auf dem Startscreen startet die
  Tages-Challenge — der Kalendertag bestimmt den Zufalls-Seed, alle
  Versuche des Tages (und alle Spieler:innen) bekommen dieselbe Zonen-
  und Twist-Abfolge. Gespeichert werden Tagesbest und die Tages-Serie
  („SERIE: 5 TAGE"); nur der erste Lauf des Tages schreibt die Serie
  fort, eine Lücke reißt sie.
- **Skins**: 42 Punkt-Skins in sechs Familien — einfarbige (Klassik,
  Minze, Lava, Gold, Frost, Schatten, Prisma), gemusterte (Biene, Melone,
  Fliegenpilz, Koi, Galaxie, Karo, Ei, Tiger, Pinguin, Fussball, Donut),
  bewegte (Regenbogen, Aurora, Magma, Neon, Chrom, Welle, Gewitter,
  Konfetti, Disco, Holo) und reagierende (Chamäleon folgt der
  Himmelsstufe, Kombo lädt sich mit der Perfekt-Serie auf, Tinte zieht
  einen Schweif, Thermo glüht mit dem Score, Medaille wechselt mit der
  Medaillenstufe die Legierung, Tageszeit und Jahreszeit folgen der Uhr
  des Geräts). Dazu vier Saison- und drei Gönner-Skins, siehe unten.

  Freigeschaltet wird über Rekord, beste Perfekt-Serie, Daily-Serie —
  und seit v2.20 zusätzlich über **Ausdauer**: Anzahl Läufe, Punkte
  insgesamt, gespielte Tage, verschiedene Monate. Der Grund: Vorher
  hingen 14 von 21 Skins am Rekord, der letzte bei 60 Punkten. Wer bei
  Rekord 25 stehenbleibt, sammelte nie wieder etwas; jetzt fällt der
  erste zusätzliche Skin nach 25 Läufen. Der Regenbogen kommt weiterhin
  zuletzt, wenn alle anderen gesammelt sind. Auswahl seit v2.28 in der
  SAMMLUNG (Reiter VOGEL, nach Familien gegliedert); gesperrte Skins
  zeigen Bedingung und Fortschritt — und lassen sich dort per freiwilligem
  Spot einen Tag lang ausprobieren (siehe Monetarisierung).

  **Saison-Skins** (Kürbis im Oktober, Zuckerstange im Dezember, Herz im
  Februar, Osterei im April) sind nur in ihrem Monat verdienbar, dafür
  danach für immer. Geprüft wird deshalb eine gespeicherte Maske und nie
  der Kalender — sonst wäre der Kürbis im November wieder weg. Verpasst
  ist nicht verloren, das Fenster kommt jedes Jahr wieder.

  **Gönner-Skins** (Diamant, Phönix, Onyx) sind gekauft, nicht verdient.
  Sie lösen keine Freischalt-Feier aus, zählen nicht im Sammlungsstand
  und sind keine Bedingung für den Regenbogen — sonst hinge der Abschluss
  der Sammlung am Konto statt am Spielen. Aus demselben Grund zählen
  Saison-Skins ebenfalls nicht mit: Der Regenbogen soll nicht ein Jahr
  auf einen Kalendermonat warten müssen.

  Farben und Schwellen liegen in `SkinPaint` (`:core`): Ein Skin ist dort
  eine Funktion über das 13x13-Raster des Vogels, kein Tripel aus drei
  Farben mehr — Android, Wear und iOS zeichnen alle dasselbe Raster.
  Zwei Regeln sichert `:core` per Test ab: Kein Skin färbt sich flächig
  wie die grüne Zielzone — mit zwei benannten Ausnahmen im Bestand, denn
  die Schale der Melone trägt exakt GrassDark und Auroras Welle läuft
  durch den Grünbereich, den der Regenbogen ausdrücklich überspringt —
  und reagierende Skins schlüsseln ihren Frame über ihren Auslöser, damit
  der Textur-Cache auf iOS überhaupt greift.
- **Teilen**: Der TEILEN-Button im Game-Over rendert eine Score-Card
  als PNG (komplett im Code, wie alles hier) und öffnet den
  System-Share-Dialog — Score, Medaille, Skin und Daily-Serie inklusive.

Ab v2.9 sind außerdem **Play-Games-Bestenlisten** (Rekord + Daily)
vorbereitet — hart deaktiviert, bis in `res/values/games.xml` echte IDs
aus der Play Console stehen (Anleitung in PUBLISHING.md). Die
Store-Feature-Grafik liegt generiert unter `store/feature-graphic.png`.

Ab v2.11 gibt es zusätzlich eine optionale **tägliche Erinnerung** an
die Daily Challenge (Opt-in in den Einstellungen hinter dem Regler-Knopf,
komplett lokal per WorkManager, ab Android 13 hinter der
Notification-Permission).

Ab v2.17 ist die **Monetarisierung aktiv**: ein freiwilliger
Rewarded-Spot für den **Skin-Tagespass**, seltene Interstitials
(frühestens ab dem 6. Tod einer Sitzung, mit 180-Sekunden-Sperre) und der
einmalige Kauf „Werbung entfernen" über Play Billing. Die AdMob-IDs
stehen in `res/values/ads.xml`; leert man eine der beiden
Anzeigenblock-IDs, fällt alles wieder in den werbefreien Zustand zurück —
kein SDK-Init, keine Requests, kein Consent-Dialog — und die UI sieht
aus wie ohne die Werbe-Abhängigkeit. **Der Kauf hängt seit v2.22 nicht
mehr daran**: Das Gönner-Paket ist auch in einem werbefreien Build
verkäuflich, denn drei Skins haben mit Anzeigen nichts zu tun. Ohne
Play-Dienste oder ohne angelegtes Produkt bleibt die Kauf-Zeile
weiterhin unsichtbar — das regelt der BillingClient von selbst. Vor der ersten Anzeige
fragt Googles UMP nach der Einwilligung; wo das Pflicht ist, führt eine
Zeile in den Einstellungen dauerhaft zurück in dieses Formular.
Datenschutzerklärung: `docs/index.html`, restliche Schritte in
PUBLISHING.md.

**Die Design-Entscheidung dahinter:** Werbung rührt weder den Lauf noch
den Rekord an. Der Tod ist endgültig — „Perfekt oder vorbei" ist das
Versprechen des Spiels, und ein gekauftes Weiterspielen würde genau das
entwerten. Der freiwillige Spot schaltet stattdessen einen gesperrten
Punkt-Skin zum Ausprobieren frei: genau einen, nur für den laufenden
Kalendertag, danach fällt die Auswahl automatisch auf KLASSIK zurück.
Dauerhaft verdient werden Skins weiterhin ausschließlich über Medaillen
und Serien — ein Tagespass zählt nicht als Freischaltung und löst die
„NEUER SKIN FREIGESCHALTET!"-Feier nicht aus.

Der Tagespass ist eine reine Android-Sache: Er hängt am Rewarded-Spot,
und iOS (`ios/`) hat keine Werbung — dort ändert sich nichts.

## Kulissen (ab v2.21)

Die zweite Sammlung neben den Skins: **sechs Kulissen** — Wiese, Wüste,
Meer, Berg, Stadt, Weltraum. Eine Kulisse ist alles, was **nicht** über
Treffer entscheidet: der Himmel in seinen sieben Stufen, die Wolken, die
Requisiten am Boden (Baum, Blume, Strauch, Kaktus, Welle, Insel mit
Palmen, verschneite Tanne, Hochhaus, Fels, Laterne), der Bodenstreifen und
bei zwei Welten eine Hintergrund-Ebene: das Gebirge mit Schneegipfeln am
Berg und im Weltraum ein Sternenhimmel mit funkelnden Sternen, zwei
langsam drehenden Galaxien und gelegentlichen Sternschnuppen — dort gibt
es weder Boden noch Requisiten.

**Warum die Kulisse verkäuflich ist und die Bahn nicht.** Bahn, Zielzone,
Perfekt-Kern und Falle sehen in jeder Kulisse exakt gleich aus. Damit ist
die Kulisse reine Aussicht: Sie kann kein Vorteil sein und — noch
wichtiger — kein Nachteil. Eine gekaufte Bahn wäre beides. „Perfekt oder
vorbei" ist das Versprechen des Spiels; alles, was am Treffer mitredet,
bleibt deshalb außerhalb des Angebots. Die Kulisse ist die größte Fläche
im Bild und trotzdem folgenlos — genau darum ist sie die richtige.

Farben, Requisiten und Schwellen liegen in `ScenePaint` (`:core`), analog
zu `SkinPaint`. Eine Requisite ist dort **Daten, kein Zeichencode**:
Form, Größe (Anteil der Bildhöhe), Windanteil und Farben. `:ui` läuft
dieselbe Liste zyklisch ab und zeichnet sie auf Android wie auf iOS;
ohne diese Trennung müsste jede neue Kulisse mehrfach nachgezeichnet
werden und liefe auseinander. Die Uhr nimmt aus `ScenePaint` Himmel,
Wolken, Boden, Gebirge, Sterne und Nebel — nur für Requisiten hat sie am
schmalen Rand um den Ring keinen Platz.

Zwei Formen gehen noch einen Schritt weiter und stehen **selbst** als
Tabelle in `:core`: `ROCK_PARTS` und `LANTERN_PARTS`. Die Renderer füllen
dort stumpf Rechtecke aus `BlockPart`, statt die Silhouette je Port
nachzubauen — und weil beide Tabellen im Paritäts-Vertrag stehen
(`scene.rock.*`, `scene.lantern.*`), fällt ein davonlaufender Port auf,
bevor jemand das Bild vergleicht.

Im Spiel heißen die Kulissen seit v2.28 **Welten**. Freigeschaltet wird
über je eine eigene Achse. Bis v2.27 lagen die Schwellen so hoch, dass
die erste neue Welt erst nach 500 Läufen fiel, während Skins schon nach
fünf Läufen kamen. Seit v2.28 gilt die **Welten-Leiter**:

| Welt | Bedingung (ab v2.28) | bis v2.27 |
|---|---|---|
| WIESE | von Anfang an | von Anfang an |
| WÜSTE | 100 Läufe | 500 Läufe |
| MEER | 2.500 Punkte insgesamt | 10.000 Punkte insgesamt |
| BERG | 1 Daily gespielt (`bestDailyStreak ≥ 1`) | Daily-Serie 30 Tage |
| STADT | Rekord 100 | Rekord 85 |
| WELTRAUM | alle anderen Welten im Besitz | alle anderen Kulissen |

WÜSTE fällt mit dem Skin TIGER (100 Läufe) und MEER mit BASKETBALL
(2.500 Punkte) zusammen. Das ist gewollt, beides wird gemeinsam gefeiert.

**Bestandsschutz:** STADT wird schwerer (Rekord 100 statt 85). Damit
niemand mit dem Update eine Welt verliert, sind Welten seit v2.28 ein
**Besitz** (`ownedScenes`, gespeichert über die Namen): Offen ist eine
Welt, wenn sie in der Menge steht oder die Regel erfüllt ist; greift die
Regel, kommt sie dauerhaft in die Menge. Beim ersten Start nach dem
Update übernimmt `ScenePaint.legacyUnlocked` einmalig alles, was nach den
alten Schwellen offen war (geschützt durch einen Versionsmerker). Die
Menge wandert im Abgleich mit und wird dort vereinigt, so verliert auch
die Uhr nichts. WELTRAUM und der Rahmen KASKADE fragen die Besitz-Menge.

Drei Regeln nagelt `:core` per Test fest (`ScenePaintTest`):

- **Keine Kulissenfarbe kommt der Zielzone (`#74BF2E`/`#9DE85A`) näher
  als 60 Schritte im RGB-Raum, und jede Mine hebt sich von jedem Himmel
  ab** (Kugel `#1E1A22` oder Rand `#F4E9EC` mindestens 150 Schritte
  entfernt). Sonst verkauft die Kulisse Verwirrung. Seit v2.28 gibt es
  kein Lila mehr im Himmel: Die Stufe bei Score 10 ist in WIESE, STADT
  und WELTRAUM ein tieferes Blau, damit sie nicht mit den Bomben (früher
  die lila Falle) verwechselt wird. Mit **einer benannten Ausnahme**: Die Wiese
  reißt diese Grenze seit jeher selbst — ihr Buschgrün `#71C837` liegt 13
  Schritte neben der Zonenfarbe, ihre Grasnarbe trägt sie exakt. Diese
  Flächen liegen am unteren Bildrand, nie im Ringband (die Bahn endet bei
  72 % Höhe, die Baumkronen beginnen bei 74 %). Der Test bildet den
  Bestand deshalb als Ausnahme ab, statt ihn stillschweigend umzufärben —
  und lässt nur die Wiese sie benutzen.
- **Die sieben Himmelsstufen eines Sets bleiben untereinander
  unterscheidbar** (mindestens 40 Schritte zwischen zwei
  aufeinanderfolgenden). Der Himmel ist Fortschrittsanzeige, kein Dekor:
  Wer eine Stufe erreicht, muss den Wechsel sehen. Die Grenze liegt knapp
  unter dem engsten Schritt des Bestands (Tag → Blau, 41).
- **Die Bodenkante bleibt bei 88 % Höhe.** Sie ist Layout-Anker: Dort
  stehen die Requisiten, dort beginnt der Bodenstreifen, dort setzt die
  Tod-Animation auf. Alle Renderer fragen `ScenePaint.groundY` statt
  selbst mit 0.88 zu rechnen. Der Weltraum zeichnet gar keinen Boden —
  die Linie gilt trotzdem, und der Test prüft, dass der Sturz dort auf
  derselben Höhe endet wie überall sonst.

Die Wiese ist dabei **Pixel für Pixel der Bestand**: Jeder Farbwert und
jede Requisiten-Größe stammt unverändert aus dem Bestand vor v2.21
(damals `TimingGameScreen.kt`). Wer die Umstellung sieht, hat sie falsch gemacht.

Gewählt wird in der **SAMMLUNG** im Reiter WELT (Android, iOS); gesperrte
Welten lassen sich im Schaufenster ansehen und zeigen Bedingung und
Fortschritt. Die Wahl wird wie die Skin-Wahl gespeichert und steht auf der
Score-Card — sonst sähe sie niemand außer der Besitzerin. Auf der Uhr
lässt sich unter den offenen Welten ebenfalls wählen (ohne Schaufenster);
die neuere Wahl gewinnt im Abgleich auf beiden Geräten.

## Ton-Sets (ab v2.23)

Die dritte Sammlung neben Skins und Kulissen: **acht Klangwelten** —
Klassik, Glocke, Amboss, Trommel, Orgel, Pfeife, Laser, Roboter. Ein Ton-Set beschreibt dieselben acht Ereignisse
(Start, Treffer, Perfekt, Kette, Freischaltung, Rekord, Tod, Aufschlag)
noch einmal in einem anderen Charakter:

| Set | Charakter |
|---|---|
| KLASSIK | der Bestand: NES-Blips, mittlere Lage, volle Pulsbreite, kurzes perkussives Abklingen |
| GLOCKE | weich und rund: eine Oktave höher, alles klingt lange nach, **kein Rauschen** — auch der Tod nicht, hier zerbricht nichts, hier geht das Licht aus |
| AMBOSS | hart, tief und sparsam: jeder Ton unter 450 Hz, Pulsbreite höchstens ein Viertel, nichts hallt nach; Treffer und Tod bekommen Rauschen, das aus dem Ton einen Schlag macht |
| TROMMEL | ganz unten, weiche Dreiecke als Kessel und bei **jedem** Ereignis ein kurzer Rauschanteil als Fell |
| ORGEL | tief-mittlere Lage, volle Pulsbreite, kaum Abklingen: Die Töne stehen, statt zu verklingen |
| PFEIFE | jeder Ton gleitet als Dreieck nach oben, nur der Tod lang nach unten |
| LASER | hoch, jeder Ton ein kurzer Gleitton nach unten („Piu“), Rauschen nur beim Tod |
| ROBOTER | ganz oben, Achtel-Pulsbreite, Stakkato aus sehr kurzen, leisen Pieps |

Damit sich acht Sets bei jedem Ereignis um mindestens eine Quarte
unterscheiden, hat jedes eine feste Spur im Tonumfang: Trommel < Amboss <
Orgel < Pfeife < Klassik < Glocke < Laser < Roboter (bei Kette und
Aufschlag leicht verschoben).

**Warum ein Ton-Set verdient werden darf.** Wie die Kulisse entscheidet
es nie über einen Treffer: Die Zone bleibt gleich breit, das
Gnadenfenster gleich lang, und **jedes** Set gibt zu **jedem** Ereignis
eine Rückmeldung. Ein Set, das den Perfekt-Ton weglässt, wäre ein
Nachteil — deshalb besteht `SoundSet` darauf, dass alle acht beschrieben
sind.

Die Klänge liegen in `SoundBank` (`:core`), analog zu `ScenePaint` — als
**Daten, nicht als Synthese-Code**: `Tone` trägt Frequenz (von/nach,
gleich heißt Rechteck, verschieden heißt Gleitton), Dauer, Lautstärke,
Abklingrate und Pulsbreite, `Noise` den Rauschanteil darüber. Alle vier
Ports werfen dieselbe Tabelle in denselben Baukasten aus `ChipSynth`;
ohne diese Trennung müsste jedes neue Set in vier Sprachen nachgebaut
werden und liefe in vieren auseinander.

Freigeschaltet wird über eigene Schwellen auf allen Achsen:

| Set | Bedingung |
|---|---|
| KLASSIK | von Anfang an |
| GLOCKE | Perfekt-Serie 20 |
| AMBOSS | 25.000 Punkte insgesamt |
| TROMMEL | 150 Läufe |
| ORGEL | Daily-Serie 10 Tage |
| PFEIFE | Rekord 90 |
| LASER | an 30 Tagen gespielt |
| ROBOTER | 10.000 Punkte insgesamt |

Alle Schwellen liegen bewusst auf Zahlen, auf denen sonst **nichts**
liegt: Fiele ein Ton-Set zusammen mit einem Skin oder einer Kulisse,
hörte niemand das neue Set — er sähe den neuen Vogel und hielte den Klang
für dessen Beiwerk.

Was `:core` per Test festnagelt (`SoundSetTest`):

- **Jedes Set beschreibt jedes Ereignis** und hält sich an die Grenzen
  des Baukastens (50–2500 Hz, 0,02–0,8 s, Lautstärke bis 0,6).
- **Kein Set klingt bei einem Ereignis wie ein anderes**: Die Grundtöne
  zweier Sets liegen mindestens eine Quarte auseinander. Ein Set ist eine
  Sammlung, keine Nuance — man soll den Unterschied im ersten Treffer
  hören, nicht erst im Vergleich zweier Aufnahmen.
- **KLASSIK ist Ton für Ton der Bestand**, und der gerenderte Klang ist
  Sample für Sample der alte. Wer die Umstellung hört, hat sie falsch
  gemacht.

Gewählt wird in der **SAMMLUNG** im Reiter TON — mit **Hörprobe beim
Antippen**, auch für noch gesperrte Sets (die Fanfare des Sets: sie
zeigt Lage, Länge und Anschlag). Das Menü bleibt dabei offen: Wer eines
hört, will das nächste hören. Die Uhr hat einen eigenen, schlichten
Wähler (nur offene Sets, mit Hörprobe), übernimmt aber genauso die Wahl
des Telefons über den Abgleich und spielt sie dann auch — ein Klang, den
man am Telefon hört und auf der Uhr nicht, wäre schlechter als gar keine
Auswahl.

## Statistik-Seite (ab v2.21)

Seit v2.20 laufen vier Ausdauer-Achsen mit — und sichtbar war davon
**nichts**. Wer bei Rekord 25 hängenblieb, sah eine einzige Zahl auf dem
Startscreen und hatte keine Ahnung, dass der nächste Skin in 30 Läufen
fällt. Die Zähler waren da, die Freischaltungen auch; nur der Weg dorthin
war unsichtbar.

Der STATISTIK-Knopf auf dem Startscreen öffnet deshalb eine Seite im
Stil der übrigen Overlays: erst alle Zähler (Rekord, Läufe, Punkte
insgesamt, Tage, Monate, beste Perfekt-Serie, Daily-Serie, Sammlungsstand
„12/35" für Skins, Kulissen und Ton-Sets), darunter die nächsten zwei bis drei
Freischaltungen mit Fortschrittsbalken. Im Game-Over steht **eine** Zeile
mit dem nächstliegenden Ziel („FUSSBALL 218/300") plus Balken — mehr
nicht: Wer stirbt, will neu starten, und ein Balken bei 72 % ist dafür
das stärkste Argument, das dieses Spiel besitzt.

Gerechnet wird in `Progress` (`:core`, mit Unit-Tests): Zu einem
Zahlenstand liefert es die noch gesperrten Ziele, sortiert nach **Nähe
zum Ziel** — der Anteil entscheidet, nicht der Restweg, denn „5 von 7
Tagen" ist näher dran als „4.800 von 5.000 Punkten". Zwei Regeln stecken
schon in der Auswahl: **Gönner-Skins tauchen nie auf** (die kauft man,
die erreicht man nicht — ein Fortschrittsbalken zu einem Kauf wäre eine
Werbefläche), und **Saison-Skins nur in ihrem Monat**, weil „noch 5 Tage
im Oktober" im März schlicht gelogen wäre. Dass die Schwellen dort ein
zweites Mal stehen, sichert ein Test ab: Jedes Ziel muss bei seinem
Zielwert fallen und einen Schritt davor noch stehen.

Auf der Uhr gibt es die Seite nicht — dort ist der Bildschirm zu klein
für neun Zeilen und drei Balken.

## Startbildschirm: ein Ziel statt vierzehn Elemente (ab v2.23)

Der Startscreen war über die Versionen zugewachsen: Titel, Rekord,
Hinweiszeile, drei Icon-Knöpfe, RANGLISTE, DAILY/SKINS/STATISTIK, eine
Zeile „HEUTE … · SERIE …", der Versuchszähler, die Kauf-Zeile und die
Datenschutz-Zeile — vierzehn Dinge, von denen genau eines zählt: der
nächste Lauf. Seit v2.23 sind es acht:

- **Regler-Knopf oben rechts** (drei Schieber) öffnet die **Einstellungen** — ein Overlay im
  Stil der übrigen (dunkler Scrim, Tap daneben schließt): TON AN/AUS,
  ERINNERUNG AN/AUS, HILFE, darunter klein die Kauf-Zeile „Werbung
  entfernen" und der Datenschutz-Widerruf. Beide Zeilen erscheinen unter
  exakt denselben Bedingungen wie vorher (Preis von Google bzw.
  UMP-Pflicht) — sie sind umgezogen, nicht geändert.
- **Die Daily-Serie hängt als rotes Abzeichen am DAILY-Knopf** statt als
  eigene Zeile: Sie ist eine Eigenschaft der Daily, keine Meldung. Der
  Tagesbestwert bleibt dort, wo er hingehört — im Daily-Game-Over und in
  der Statistik.
- **Die RANGLISTE** (nur bei konfigurierten Play-Games-IDs) steht jetzt
  unten in der Statistik: Wer den eigenen Stand ansieht, ist der Einzige,
  den der Stand der anderen interessiert.
- **VERSUCH #n entfällt** — die Lauf-Zahl steht als Zähler in der
  Statistik.
- Stattdessen trägt **eine** Zeile mit Balken das nächstliegende Ziel,
  dieselbe Rechnung wie im Game-Over: „NAECHSTER SKIN: MEDAILLE —
  199/200 LAEUFE". Die Achse steht mit dabei, denn „MEDAILLE 199/200"
  allein liest sich als 199 von 200 Medaillen. Ist alles freigeschaltet,
  fällt die Zeile ersatzlos weg — der gewollte Endzustand.

Unverändert bleiben Titel, REKORD-Zeile und die drei Knöpfe in Form und
Breite. Der Hinweis blinkt seit v2.28 nicht mehr (siehe unten).

## Erstkontakt und Bedienung (ab v2.28)

Neue Tester fragten „Wo muss ich hintippen?“, fanden das Flackern des
Blink-Twists (ab Score 15) komisch und hielten zwei verschiedene Lilas (Himmel und
Falle) für dasselbe. Plan und Begründung: `docs/plan-feedback-ux.md`.

- **Startbildschirm:** Hinweis „TIPPE, WENN DER PUNKT IM GRÜNEN IST“
  ohne Blinken unter dem Ring, Startregel und Hand wie oben beschrieben,
  Tipp-Echo als wachsender Umriss an jeder Tippstelle. Die Zielzeile
  fehlt während der ersten fünf Läufe.
- **DAILY** ist sandfarben wie die anderen Taster. Der erste Tap zeigt
  einmal eine Karte („TAGESLAUF: HEUTE FÜR ALLE GLEICH …“), danach ist
  DAILY ein Umschalter: scharf geschaltet startet der nächste Tap im Grün
  den Tageslauf, MENÜ schaltet ab.
- **Game-Over:** Inhalt oben, MENÜ und TEILEN in einer festen Leiste am
  unteren Rand. Die ersten 0,8 s ist sie blass und schluckt Taps, damit
  Wut-Taps nicht im Menü landen.
- **Zurück-Geste (Android):** schließt das oberste Overlay, führt aus dem
  Game-Over ins Menü, tut im Lauf nichts und schließt im Startbildschirm
  die App.
- **SAMMLUNG** statt SKINS: vier Reiter VOGEL, WELT, TON und RAHMEN mit
  Zähler, Schaufenster mit Vogel und Welt, Raster mit Fortschrittsbalken,
  NEU-Markierung und rotem Punkt am Taster. Neue Welten meldet ein Banner
  im Startbildschirm.
- **Ein Druck-Stil:** Alle Knöpfe haben einen Pixelschatten, sinken beim
  Drücken ein und geben einen kurzen Haptik-Tick über die Systemeinstellung
  für Berührungs-Feedback. Overlays haben ein X oben rechts, TON und
  ERINNERUNG sind Schalter.
- **Umlaute:** Die deutschen Texte schreiben Ä, Ö und Ü (die Schrift hat
  sie), SS bleibt.

## Wiederkommen: Aufgaben, Joker, knapp daneben, Messung (ab v2.36)

Bis v2.35 waren alle Ziele Summen, die über Wochen wachsen, die
Daily-Serie riss beim ersten verpassten Tag, und ob überhaupt jemand
wiederkam, wusste niemand. Vier Bausteine setzen dort an:

- **Tagesaufgaben** (`DailyMissions` in `:core`): drei Aufgaben am Tag —
  eine fürs Dabeisein (Läufe, Punkte, Tageslauf), eine für Technik
  (PERFEKT, ab Rekord 45 auch BLIND!), eine fürs Können (ein guter Lauf,
  frei oder im Tageslauf). Wie die Daily hängen sie am Kalendertag und
  sind für alle gleich, aufgeteilt in vier Stufen nach Rekord (unter 10,
  unter 25, unter 45, darüber). Die Stufe wird beim ersten Blick des
  Tages festgeschrieben, damit die Aufgaben nicht mittags wechseln. Offen
  sind sie als Zahl am STATISTIK-Taster, im Einzelnen oben auf der
  Statistik-Seite; erledigt werden sie im Game-Over gefeiert. Während der
  Stützräder (erste fünf Läufe) bleiben sie verborgen.
- **Aufgaben-Skins**: STERNCHEN (10 erledigte Aufgaben), ORDEN (40) und
  POKAL (100) in der neuen Familie AUFGABEN. Wie Saison- und Gönner-Skins
  zählen sie **nicht** für den Regenbogen: Der wird nicht gespeichert,
  sondern berechnet, und wäre mit dem Update für alle, die ihn haben,
  wieder zu. Die Zahl erledigter Aufgaben läuft im Abgleich mit (Maximum),
  damit auch die Uhr die drei Skins kennt.
- **Serien-Joker** (`DailyChallenge.nextStreak(…, jokers)`): Ein Joker
  deckt einen verpassten Tag der Daily-Serie, höchstens zwei liegen auf
  Vorrat. Es gibt einen für **alle drei Tagesaufgaben** eines Tages und —
  nur auf Android mit Werbung — einen per freiwilligem Spot, wenn die
  Serie heute sonst reißen würde (Banner „SERIE VON 12 TAGEN RETTEN?").
  Reichen die Joker nicht für die ganze Lücke, reißt die Serie wie bisher
  und die Joker bleiben liegen. Joker sind lokal und nicht im Abgleich;
  eine gerettete Serie übersteht ihn trotzdem, weil der jüngere Tag
  gewinnt.
- **Erinnerung**: Nach dem ersten Tageslauf fragt das Spiel einmal, ob es
  abends erinnern soll (bisher war der Schalter nur in den Einstellungen).
  Auf Android kommt um 21 Uhr eine zweite Erinnerung „SERIE IN GEFAHR",
  wenn eine Serie ab drei Tagen auf dem Spiel steht und die Daily noch
  offen ist (`DailyReminder.decide`).
- **Knapp daneben**: Die Engine misst, um wie viele Sekunden ein
  tödlicher Tap danebenlag (`TimingGame.lastMissSeconds`) — ZU FRÜH gegen
  die Zonenkante, ZU SPÄT gegen das Ende der Spät-Gnade, also gegen das,
  was wirklich gezählt hätte. Bis 0,5 s steht die Zahl unter der Ursache
  („ZU FRÜH · KNAPP! 0,03 S"), bis 50 ms mit „KNAPP!". Im Lauf zählt
  „NOCH 3 BIS REKORD" die letzten Punkte vor dem Rekord herunter (ab
  Rekord 10).
- **Nutzungsstatistik** (`Telemetry` in `:ui`, `GameAnalytics` in
  `:app`): Firebase Analytics, **aus**, bis in
  `res/values/analytics.xml` ein Projekt steht, und dann erst nach einer
  ausdrücklichen Einwilligung im Spiel (Frage nach fünf Läufen, Schalter
  „STATISTIK TEILEN" in den Einstellungen). Keine Werbe-ID, keine
  Werbe-Signale. Einrichtung und Ereignisliste: PUBLISHING.md, Abschnitt
  „Nutzungsstatistik". iOS misst nicht.

Nebenbei: Die Rangliste in der Statistik war seit v2.23 gebaut, aber nie
angeschlossen — der Aufruf reichte `leaderboardAvailable` nicht durch.
Sie erscheint jetzt, sobald Play Games konfiguriert ist.

## Abgleich zwischen Telefon und Uhr (ab v2.19)

Rekord, Lauf-Zahl, beste Perfekt-Serie, Daily-Stand sowie Skin-,
Kulissen- und Ton-Set-Wahl gleichen sich über den **Wearable Data Layer**
ab (Modul `:sync`). Es
gibt dabei bewusst **keine Haupt- und keine Nebenrolle**: Jedes Gerät
legt seinen Stand ab, liest den der Gegenseite und führt beide mit
`SyncState.mergedWith` (`:core`) zusammen. Weil das Zusammenführen
kommutativ und idempotent ist, landen beide Seiten zwangsläufig beim
selben Ergebnis — unabhängig davon, wer zuerst online war oder wie oft
dieselbe Nachricht ankommt. Ohne diese beiden Eigenschaften könnten sich
zwei Geräte endlos gegenseitig neue Stände schicken.

Die Regeln:

- **Bestleistungen**: der höhere Wert gewinnt. Ein Rekord, der einmal
  existiert hat, darf durch den Abgleich nie verschwinden.
- **Skin-, Kulissen- und Ton-Set-Wahl**: die *neuere* gewinnt, nicht die
  „größere" — eine Auswahl ist eine Entscheidung, kein Rekord. Ein nur geliehener
  Tagespass-Skin wird gar nicht erst mitgeteilt: geliehen ist nicht
  verdient, und die Uhr leitet ihre Freischaltungen ohnehin selbst aus
  den Bestleistungen ab.
- **Daily-Serie**: der Sonderfall. Wer gestern auf der Uhr und heute am
  Telefon gespielt hat, hat die Serie fortgesetzt — auch wenn das
  Telefon für sich genommen bei 1 stand, weil es von gestern nichts
  wusste. Bei aufeinanderfolgenden Tagen zählt deshalb `gestern + 1`,
  bei einer echten Lücke reißt die Serie wie gewohnt.
- **Bestwert der Daily-Serie**: eigenes Feld neben der laufenden Serie
  (ab v2.23), Regel wieder „der höhere gewinnt". An ihm hängen PRISMA,
  KOI, AURORA, DISCO und die Kulisse BERG — eine Lücke im Kalender darf
  sie nicht wieder zusperren, und ein auf der Uhr verdienter AURORA soll
  auch am Telefon offen sein. Fehlt das Feld, weil die Gegenseite eine
  ältere App fährt, tritt deren laufende Serie als Untergrenze ein.

Der Abgleich läuft nur, solange eine der beiden Apps offen ist — bewusst
ohne Hintergrunddienst. Beim Öffnen wird geholt, was die Gegenseite
zuletzt abgelegt hat, auch wenn deren App längst geschlossen ist. Ohne
gekoppelte Uhr oder ohne Play-Dienste passiert schlicht nichts; das
Spiel läuft davon unberührt.

## Sprachen (ab v2.11)

Die App ist zweisprachig: **Englisch** ist die Standardsprache,
**Deutsch** liegt in `values-de/` und wird auf deutschen Geräten
automatisch gewählt. Alle UI-Texte kommen aus `strings.xml` — neue
Strings immer in beiden Dateien ergänzen. Store-Texte in beiden
Sprachen sowie generierte Screenshots (je 4 Motive DE/EN unter
`store/screenshots/`) stehen bereit, siehe PUBLISHING.md.

## Sound (ab v2.7)

Chiptune-Soundeffekte im NES-Stil, komplett zur Laufzeit im Code
synthetisiert (Rechteckwellen + Rauschen, `ChipSynth`) — es gibt keine
Audio-Assets im Repo. Die WAVs werden einmalig in den App-Cache
geschrieben und laufen latenzarm über einen `SoundPool`:

- Treffer-Blip klettert innerhalb jeder 5er-Stufe eine Pentatonik hoch —
  jeder Lauf spielt seine eigene kleine Melodie
- PERFEKT ist ein Münz-Sound, der pro Serien-Stufe höher klingt
- Tod = fallender Sweep + Rausch-Burst, Twists/Stufen = Fanfare,
  neuer Rekord = eigener Jingle
- Ton-Schalter in den Einstellungen („TON: AN/AUS"), Einstellung bleibt
  gespeichert

## Ehemaliger zweiter Modus: FLIP (entfernt in v2.6)

Bis v2.5 hatte die App einen zweiten Modus **FLIP** — einen
Gravity-Flip-Runner (Tap kippt die Schwerkraft, orangene Blocksäulen
ausweichen). Wir haben uns entschieden, uns erstmal voll auf STOPP zu
konzentrieren, und FLIP in v2.6 komplett entfernt.

**Falls FLIP zurückkommen soll:** Der letzte funktionierende Stand mit
beiden Modi ist als Tag [`v2.5-mit-flip`](../../tree/v2.5-mit-flip)
archiviert (Commit `defaab2`) — inklusive Modus-Umschalter,
Fairness-Tuning der Blocksäulen (v2.3/v2.4) und Hilfe-Overlay-Texten.
Die letzte APK mit FLIP ist das Release `apk-build-13` (v2.5).
Der gespeicherte FLIP-Highscore wird beim Update nicht gelöscht, nur
nicht mehr angezeigt.

Festgehaltene Design-Ideen für ein FLIP-Comeback („FLIP-Münzen"):

- Münzen als Sammel-Köder auf dem Scheitelpunkt echter Flip-Flugbahnen
  (Spawner kennt die Physik → Erreichbarkeit garantiert)
- Nur Sammeln, kein Schutz — Gier als Kern: riskante Münzen nahe an
  Säulen, „aus Gier gestorben" füttert den Rage-Faktor
- Münzwert +1 auf den normalen Score, keine zweite Währung, kein Shop
- Münzen ab Score 5, etwa jede 3.–4. Säule, Pixel-Explosion + Haptik
  beim Einsammeln, eigene Gier-Spott-Texte beim Tod

## Ehemalige Web-Version (entfernt in v2.23)

Bis v2.22 lag unter `web/` ein vollständiger Browser-Port als Progressive
Web App — eigene Spiellogik, eigener Renderer, eigene Chiptune-Synthese,
offline spielbar. Sie ist entfallen, weil sich die Entwicklung auf die
nativen Apps konzentriert: Android und iOS, jeweils Telefon und Uhr.

Der letzte funktionierende Stand ist der Commit `b4ed73f`. Wer ihn wieder
braucht:

```sh
git checkout b4ed73f -- web/
```

Die [Datenschutzerklärung](https://robinrehbein.github.io/dottie./datenschutz/)
liegt auf der GitHub-Pages-Projektseite. Die
[Entwickler-Website](https://robinrehbein.github.io/) und
[app-ads.txt](https://robinrehbein.github.io/app-ads.txt) liegen auf der
separaten GitHub-Pages-Startseite; diese Adressen sind im Play-Eintrag
hinterlegt beziehungsweise für AdMob erforderlich.

## iOS-App

Unter `ios/` liegt die native iPhone-App: eine Swift-Hülle (zwei Dateien,
46 Zeilen) um zwei geteilte Kotlin-Multiplatform-Module — `:core` für die
Spiellogik, `:ui` für die komplette Compose-Oberfläche, dieselbe, die auch
Android zeichnet. Gebaut über XcodeGen aus `ios/project.yml` — Details und
Verteilweg in [ios/README.md](ios/README.md).

## Vier Ziele, eine Spiellogik, eine Oberfläche

Ausgeliefert wird auf vier Zielen — Android-Telefon, Wear OS, iPhone und
Apple Watch (letztere noch nicht) —, aber Spiellogik und Oberfläche gibt
es jeweils nur einmal. `:core` (Spiellogik) und `:ui` (die komplette
Compose-Oberfläche außer dem Android/iOS-Controller) sind
Kotlin-Multiplatform-Module: `:app` und `:wear` binden die JVM- bzw.
Android-Variante ein, die iOS-App linkt beide als
`DottieCore.xcframework` und `DottieUi.xcframework` (Gerät und beide
Simulator-Architekturen).

Bis v2.23 war die Engine unter `ios/Dottie/Sources/Engine` von Hand nach
Swift portiert — 2 893 Zeilen, abgesichert über Soll-Werte in
`parity/golden-vectors.txt`. Bis v2.24 zeichnete `ios/Dottie/Sources/UI`
dieselbe Oberfläche zusätzlich in SpriteKit, verbunden über eine
Sprachgrenzen-Brücke (`CoreBridge.swift`). Beides ist weg: Die iOS-App
besteht seit v2.24 nur noch aus zwei Swift-Dateien (App-Lifecycle und
Einstiegspunkt, 46 Zeilen), der Rest kommt aus `:core` und `:ui`.

Die Paritäts-Vektoren aus der Handport-Zeit gibt es weiterhin, jetzt als
Rückversicherung für `:core` selbst statt als Soll-Wert für einen zweiten
Port: Sie halten Konstanten, Medaillen-Schwellen, Skin- und
Kulissen-Farben, Ziele, die Zahlenfolge des Zufallsgenerators und zwei
komplette Läufe fest. `./gradlew :core:jvmTest` prüft dagegen,
`-Dparity.update=true` schreibt sie neu — der Diff zeigt dann, was sich
für alle Apps geändert hat. Alles Weitere in
[parity/README.md](parity/README.md).

Details zum Umbau — was vorher doppelt war, wie die Plattform-Grenze
(Persistenz, Sound, Haptik) heute aussieht und was auf iOS bewusst fehlt
(Anzeigen, Käufe, Bestenlisten, Teilen) — stehen in
[ARCHITEKTUR.md](ARCHITEKTUR.md).

## Wear-OS-Prototyp (experimentell)

Im Modul `:wear` liegt ein eigenständiger Prototyp für runde Wear-OS-Uhren:
eine schlanke, alleinstehende Watch-App, die die Spiellogik aus `:core`
wiederverwendet — bewusst abgespeckt bleiben nur Teilen und Notifications.
Feedback kommt über Haptik plus dieselben Chiptune-Sounds wie am Phone
(`ChipSynth` liegt dafür in `:core`, abschaltbar über „TON: AN/AUS" oben
im Ton-Wähler).
Das Game-Feel der Phone-App ist mit an Bord: alle Twists mit denselben
Regeln (sie kommen aus `:core`), PERFEKT! +n, BLIND! +n im Nebel, NOCH
EINE! bei der KETTE, die Todesursache (ZU FRÜH, ZU SPÄT, VERPASST, BOOM!)
samt weißem Rahmen, Blitz, Wackeln und Bomben-Funken, der Goldring bei
jeder Freischaltung, die Mario-Tod-Animation, Medaillen ab 10/20/30/40
Punkten, das live eingeblendete „REKORD GEKNACKT!"-Banner, Spott-Texte
beim Tod und — einmal je Twist — eine kurze Twist-Erklärung im Game-Over.
Alle acht Klänge jedes Ton-Sets spielen auch auf der Uhr.
Auch die Daily Challenge läuft auf der Uhr: gleicher Tages-Seed wie am
Phone (`DailyChallenge` in `:core`), umgeschaltet über die Zeile
„KLASSIK / DAILY" auf dem Start- und Game-Over-Overlay; Tagesbest und
Tages-Serie werden lokal geführt (nur der erste Lauf des Tages schreibt
die Serie fort, eine Lücke reißt sie). Dazu eine kleine Sammlung: Drei
Knöpfe im Startbildschirm öffnen je eine scrollbare Liste der offenen
Punkt-Skins, Welten und Ton-Sets (Drehkrone schiebt den Cursor, Tap auf
eine Zeile wählt, die Ton-Liste trägt oben den Schalter TON: AN/AUS).
Die Welt zeichnet die Uhr mit Himmel, Wolken, Boden, Gebirge bzw. Sternen
und ihrem eigenen Nebel am Rand um den Ring (`WearScenery.kt`). Die
Gönner-Skins schaltet
`WearPatron` frei: Die Uhr fragt Play Billing selbst und rein lesend ab,
ob `patron_pack` gekauft ist — gekauft wird nur am Telefon, die Uhr
spiegelt lediglich das Ergebnis (`patronOwned`). Ohne Play-Dienste (keine
Verbindung, seitlich installiert) bleibt es bei gesperrt, ohne Fehlerbild.
Rekord, Daily-Stand, Skin-, Welt- und Ton-Wahl und die Ausdauer-Zähler
(Läufe, Punktesumme, Tage, Monate, Saison-Fortschritt) werden lokal auf
der Uhr gespeichert, getrennt vom Telefon-Store — die Uhr schaltet also
auch ohne Telefon frei.

Bewusst nicht auf der Uhr: Statistik-Seite, Hilfe, Schaufenster für
Gesperrtes, Score-Card-Rahmen und Teilen, Zielzeile mit Balken,
Start-Hand der ersten Läufe und Requisiten der Welten — dafür ist das
runde Display zu klein, oder es gibt dort nichts zu teilen.

**Tasten.** Getippt wird beim Aufsetzen des Fingers (wie am Telefon) —
und genauso, über denselben Aufruf, per Taste:

- Multifunktionstasten (`KEYCODE_STEM_1..3`, z. B. TicWatch) tippen in
  jeder Phase, im offenen Wähler bestätigen sie.
- Die ZURÜCK-Taste (Galaxy Watch: unten) tippt nur, solange ein Lauf
  läuft; direkt nach dem Tod wird sie kurz geschluckt, danach und im
  Startbildschirm ist sie wieder das normale Zurück. Wischen zum
  Schließen bleibt immer möglich.
- Die Home-Taste (`STEM_PRIMARY`) bleibt beim System. Die orange
  Quick-Taste der Galaxy Watch Ultra liefert Samsung nach heutigem Stand
  nicht an Apps aus — kommt sie als STEM-Taste an, tippt sie automatisch.
- Drehkrone bzw. Lünette: eine Raste = ein Tap (entprellt), im Wähler
  der Cursor.

Zum Ausprobieren ohne Uhr-Tasten: `adb shell input keyevent
KEYCODE_STEM_1`. Ein per adb erzeugtes ZURÜCK gilt bewusst nicht als
Taste (sonst tippten auch Gesten), es bleibt ein Zurück.

Installation zum Testen per WLAN-ADB: Entwicklermodus auf der Uhr
aktivieren, dort WLAN-Debugging einschalten, dann vom Rechner aus
`adb connect UHR-IP:5555` und `adb install wear-debug.apk`.

Alternativ ohne PC: Die CI baut auch ein store-taugliches
`wear-release.aab` (eigener versionCode-Bereich ab 100001), das sich in
der Play Console als zweites Bundle im selben Release verteilen lässt —
die Uhr installiert dann über ihren eigenen Play Store. Anleitung in
[PUBLISHING.md](PUBLISHING.md).

## Build

```
./gradlew assembleDebug assembleRelease bundleRelease
```

CI (GitHub Actions) baut bei jedem Push auf `main` beide APKs sowie das
App Bundle (`.aab`) für den Play Store, führt die Unit-Tests aus und
veröffentlicht alles als Pre-Release (`apk-build-N`-Tags) unter
Releases. Jeder Pull Request läuft als Check (Tests + Debug-Build); die
Debug-APK hängt dort als Workflow-Artefakt am Run, ein Release entsteht
erst nach dem Merge auf `main`.

Welcher Workflow wann läuft:

| Workflow | Läuft bei | Prüft |
|---|---|---|
| `build-apk.yml` | Push auf `main` und `claude/**` | Kotlin-Tests (`:core`, `:app` und `:ui`), Debug-Build; auf `main` zusätzlich Release-Artefakte |
| `build-ios.yml` | Push mit Änderungen an `ios/`, `core/`, `ui/`, `parity/`; sonst manuell | XCFramework aus `:core`, Brücken-Tests im Simulator, Device- und Simulator-Build |
| `deploy-pages.yml` | Push auf `main` mit Änderungen an `docs/` | veröffentlicht die Datenschutzerklärung auf der Projektseite und eine Kopie von `app-ads.txt` |

## Veröffentlichung

Der komplette Fahrplan Richtung Play Store — Play-Console-Schritte,
Datenschutz-URL (GitHub Pages aus `docs/`) und die Store-Texte — steht
in [PUBLISHING.md](PUBLISHING.md) (und die operative Checkliste in
[docs/LAUNCH_PLAYBOOK.md](docs/LAUNCH_PLAYBOOK.md)).

Die CI signiert Release-Builds auf `main` mit dem rotierten Upload-Keystore
aus den GitHub-Actions-Secrets (`PUNKT_KEYSTORE_BASE64` etc.); für lokale
Release-Signaturen wird `PUNKT_KEYSTORE_FILE` gesetzt.
