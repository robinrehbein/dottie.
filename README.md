# Dottie.

**Retro pixel reaction game for Android and Wear OS — drawn entirely in code with Jetpack Compose.**

A dot circles a track; tap while it crosses the green zone, hit the bright center for `PERFECT` streaks, and survive escalating twists. Built with Kotlin Multiplatform and Jetpack Compose — every pixel sprite, world backdrop, UI control, and chiptune sound effect is synthesized in code with zero static image or audio assets.

More about the project: [robinrehbein.de/work/dottie](https://robinrehbein.de/work/dottie)

<table>
  <tr>
    <td align="center"><img src="store/screenshots/en/01-gameplay.png" width="240" alt="Gameplay" /></td>
    <td align="center"><img src="store/screenshots/en/05-daily.png" width="240" alt="Daily Challenge" /></td>
    <td align="center"><img src="store/screenshots/en/07-sammlung.png" width="240" alt="Collection" /></td>
  </tr>
</table>

---

## Gameplay

The dot orbits a circular track on its own. Tap while it is inside the green target zone to score and reverse direction — tap outside the zone or overshoot it and the run ends immediately.

- **Instant start & restart (v2.28+):** Tapping while the dot is already in the green zone on the title screen counts as your first hit and starts the run directly. Early misses on the title screen nudge the dot and show `"NOT YET"` without penalty. During the first five runs, an on-screen pixel hand demos the beat and the zone glows while the dot is inside. After game over, a single tap immediately starts the next run.
- **PERFECT streaks:** Hitting the bright center of the zone awards `+2` points and ramps up a streak bonus (`+3`, `+4`, up to `+5` per hit). A regular hit resets the streak without penalty.
- **Death cause & near-miss feedback:** Every game over captures the exact cause (`TimingGame.lastDeathCause`: `TOO EARLY`, `TOO LATE`, `MISSED`, or `BOOM!`) along with how close the tap was (`TimingGame.lastMissSeconds`, down to millisecond precision).
- **Decoupled difficulty curve:** Speed and target zone width scale strictly with **hit count**, not score — `PERFECT` streaks are pure bonus points and do not double-accelerate the game. Twist unlocks and sky-stage transitions remain score-based rewards.

### Twists

As your score climbs, twists unlock and combine randomly per zone (at most two active simultaneously):

| Twist | Unlock Score | Effect |
|---|---:|---|
| `PULSE` | 5 | The target zone breathes, growing and shrinking |
| `DRIFT` | 10 | The target zone slowly slides along the track |
| `FOG` | 15 | A fog bank precedes the zone; the dot flies invisibly until just before the `PERFECT` core (hitting while hidden scores `BLIND! +1`) |
| `BOMBS` | 20 | A chain of mines sits beside the zone — never tap into it |
| `CHAIN` | 25 | Two consecutive zones appear in the same orbit direction |
| `MIRROR` | 35 | No direction reversal after a hit; the next zone spawns opposite (telegraphed by white arrows) |
| `TEMPO` | 45 | Speeds up (orange arrows) or slows down (blue dashes) approaching the zone, then returns to normal inside |

Curated exclusions prevent unfair combinations: `FOG + BOMBS`, `FOG + TEMPO`, and `CHAIN + MIRROR` never spawn together. Late twists (`MIRROR`, `TEMPO`) keep runs below score 35 — including Daily Challenges — deterministic against `:core` parity vectors.

---

## Daily Challenge, Missions & Retention

- **Daily Challenge:** Seeded by the calendar day (`DailyChallenge` in `:core`) so every player gets the exact same sequence of zones and twists. Tracks daily best and active streak; up to two **Streak Jokers** can bridge missed days (earned by completing all three daily missions or via an optional rewarded ad on Android).
- **Daily Missions (`DailyMissions`):** Three daily objectives scaled across four skill brackets based on your high score (participation, technique such as `PERFECT`/`BLIND!`, and target run score).
- **42 Dot Skins (`SkinPaint` in `:core`):** Rendered on a shared `13×13` pixel grid across Android, Wear OS, and iOS. Includes solid, patterned, animated, reactive (chameleon, combo-charged, ink trail, thermal, medal, time-of-day, seasonal), seasonal-month, mission-unlocked (`10/40/100` missions), and patron skins. Unit tests enforce contrast against the green target zone and frame-key caching for iOS textures.
- **Shareable Score Cards:** Renders a pixel score card PNG entirely in code with score, medal, active skin, world backdrop, and daily streak, then opens the system share sheet.
- **Stats Overlay (`Progress` in `:core`):** Displays lifetime runs, total score, days/months played, best streaks, collection progress, and the closest upcoming unlock with progress bars (also surfaced as a single goal bar on game over).
- **Optional Integrations:** Play Games leaderboards (`res/values/games.xml`), local daily reminder notifications via `WorkManager`, opt-in Firebase Analytics (`res/values/analytics.xml`, disabled unless explicitly consented), and optional AdMob + Play Billing (`res/values/ads.xml`) where ads never grant extra lives or continue a failed run.

---

## Worlds (`ScenePaint`)

Six distinct worlds (`Meadow`, `Desert`, `Ocean`, `Mountain`, `City`, `Space`) change the 7-stage day-to-night sky cycle, clouds, props, background layers, and fog appearance/particles (`FogPaint`) without ever altering track geometry or hitboxes:

| World | Unlock Condition | Fog & Particles |
|---|---|---|
| `MEADOW` | Unlocked from start | White cloud · yellow pollen |
| `DESERT` | 100 runs | Sandstorm · brown dust |
| `OCEAN` | 2,500 total points | Sea mist · white spray |
| `MOUNTAIN` | 1 Daily Challenge played | Grey fog bank · snowflakes |
| `CITY` | High score 100 | Grey smog · dark soot |
| `SPACE` | All other worlds owned | Violet nebula · white stars |

`ScenePaintTest` enforces color separation from the green target zone and bomb mines, minimum contrast steps across all 7 sky stages, and the shared `ScenePaint.groundY` (`0.88`) layout anchor across every renderer.

---

## Sound Sets (`SoundBank` & `ChipSynth`)

Eight synthesized chiptune sound sets (`Classic`, `Bell`, `Anvil`, `Drum`, `Organ`, `Whistle`, `Laser`, `Robot`) describe all eight game events (`start`, `hit`, `perfect`, `chain`, `unlock`, `record`, `death`, `impact`) purely as data (`Tone` + `Noise` in `:core`). Each port feeds the same tables into `ChipSynth` and caches generated WAVs for low-latency `SoundPool` playback.

`SoundSetTest` verifies frequency/duration bounds, minimum harmonic separation (at least a fourth apart per event across sets), and sample-exact parity for `Classic`.

---

## Multiplatform Architecture & Phone–Watch Sync

One shared game engine and UI powers Android, Wear OS, and iOS:

- **`:core` (Kotlin Multiplatform):** Deterministic game physics (`TimingGame`), RNG, skins (`SkinPaint`), worlds (`ScenePaint`), sound tables (`SoundBank`, `ChipSynth`), daily challenges/missions, progress calculations, and sync merge logic. Guarded by golden parity vectors in [`parity/golden-vectors.txt`](parity/golden-vectors.txt) (`./gradlew :core:jvmTest`; update with `-Dparity.update=true`, see [`parity/README.md`](parity/README.md)).
- **`:ui` (Compose Multiplatform):** Complete shared Compose UI, pixel rendering, overlays, collection showcase, and stats view.
- **`:app` (Android):** Phone host integrating Play Billing, AdMob/UMP, Play Games Services, WorkManager reminders, and score-card sharing.
- **`:wear` (Wear OS):** Standalone round-watch app reusing `:core` game rules, twists, `ChipSynth` audio, `WearScenery`, and `DailyChallenge`. Supports touch, hardware multifunction buttons (`KEYCODE_STEM_1..3`), rotating crown/bezel input, and read-only Play Billing patron checks (`WearPatron`).
- **`:sync` (Wearable Data Layer):** Peer-to-peer phone/watch sync using commutative, idempotent `SyncState.mergedWith` — best scores take the max, daily streaks join cross-device days and joker-bridged gaps, seasonal days are united per calendar day, and skin/world/sound choices resolve by latest timestamp.
- **`ios/` (iOS):** Thin 46-line Swift wrapper (`App` lifecycle + entry point) linking `:core` (`DottieCore.xcframework`) and `:ui` (`DottieUi.xcframework`), generated via XcodeGen from `ios/project.yml` (see [`ios/README.md`](ios/README.md)).

Additional architecture details live in [`ARCHITEKTUR.md`](ARCHITEKTUR.md).

---

## Localization

- **English** is the default language (`values/`).
- **German** is provided in `values-de/` and selected automatically on German-locale devices.
- Store listings and generated screenshots for both languages live under `store/`.

---

## Build & CI

Build Android phone and Wear OS debug/release artifacts locally:

```sh
./gradlew assembleDebug assembleRelease bundleRelease
```

### GitHub Actions Workflows

| Workflow | Trigger | Purpose |
|---|---|---|
| `build-apk.yml` | Push to `main` / `claude/**`, PRs | Runs `:core`, `:app`, `:ui` tests and builds Debug/Release APKs & AABs (publishes pre-releases on `main`); starts the minified release apps in phone and watch emulators, which gates the Play upload |
| `build-ios.yml` | Push touching `ios/`, `core/`, `ui/`, `parity/` | Compiles `:core` and `:ui` for iOS on Linux; on macOS builds `xcframework` targets, runs simulator tests, and verifies device/simulator builds |
| `deploy-pages.yml` | Push to `main` touching `docs/` | Deploys the privacy policy (`/datenschutz/`) and `app-ads.txt` to GitHub Pages |
| `revoke-test-purchase.yml` | Manual (`workflow_dispatch`) | Revokes test Play Billing purchases during QA |

---

## Publishing & Privacy

- Store release guide, Play Console setup, and keystore rotation instructions: [`PUBLISHING.md`](PUBLISHING.md)
- Privacy policy (hosted via GitHub Pages from `docs/`): [robinrehbein.github.io/dottie./datenschutz/](https://robinrehbein.github.io/dottie./datenschutz/)
- Note: The checked-in `punkt-release-key.keystore` is a public test keystore used as the local fallback in `build.gradle.kts`; production CI signing uses `PUNKT_KEYSTORE_BASE64` (see [`PUBLISHING.md`](PUBLISHING.md)).

## License

[MIT](LICENSE) © 2026 Robin Rehbein
