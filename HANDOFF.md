# Handoff — RuneLite Mobile

State as of 2026-12-12. Keep this file updated when the version or delivery flow changes.

## Current build

- **Version:** 0.6.11 (versionCode `30000611`), debug-signed with `runelite/debug.keystore`
  (SHA-256 `d0d0886a0d7e3486e6627f9b8011027fe3c6b0fb09424530b6d7be14f8c2cc33`).
- **APK:** `/sdcard/Download/RuneLite-Mobile-0.6.11-autoupdate.apk`
  (sha256 `736d06fdc25c88bc0cc5dfec6988883f7c9ece14c495cdbdbc348ed5c1be83ca`).
- **Git:** `main` @ `071fded` — tag `v0.6.11-runelite-mobile`, release
  <https://github.com/CodyEdwin/runelite-mobile/releases/tag/v0.6.11-runelite-mobile>.
- **Installed on device:** still 0.6.10 until the user installs the APK. Termux cannot run
  `pm install` (system denies it), so this step is always manual:
  Files → Downloads → tap APK → **Update** (do not uninstall).

## What 0.6.11 fixed

The embedded JRE (`External-17`) is downloaded once and never refreshed, so its `cacerts`
eventually stops trusting Jagex. After the December 2026 update, `jav_config.ws` chained to
**DigiCert Global Root G2**, which that store lacks, so startup died in
`ClientConfigLoader.fetch` with `PKIX path building failed` before the gamepack could update.

The fix is self-healing at every launch:

1. `runelite/.../CaBundle.java` (launcher) ships `assets/components/certs/cacert.pem`
   (current Mozilla bundle) and refreshes it weekly from `curl.se` via Android networking.
2. `runelite_android_shim/.../TrustStore.java` merges the runtime `cacerts` with that bundle
   before RuneLite starts, writes `runelite-truststore.jks` under `user.home`, sets
   `javax.net.ssl.trustStore*` (OkHttp calls `TrustManagerFactory.init(null)`), and installs the
   merged store as the default `SSLContext`.
3. `AndroidRuneLite.main` calls `TrustStore.install()` as its first network-relevant step.
4. `JavaGUILauncherActivity` passes `-Drunelite.android.caBundle=<path>`.

Net effect: future Jagex/RuneLite certificate rotations need no APK rebuild. Official RuneLite
**1.13.9** stays pinned (1.13.10 breaks the old-sidebar stack); RuneLite's own updater already
handles new gamepacks/`jav_config` values.

## Verification status

- Reproduced the exact PKIX failure locally by deleting `digicertglobalrootg2` from the
  extracted JRE; confirmed the merged store validates the new chain.
- The merged JKS was inspected and contains 168 certs (108 runtime + 60 Mozilla-only).
- **Not yet verified on-device.** After installing 0.6.11, `/sdcard/RuneLite/latestlog.txt`
  should contain `TrustStore: loaded <n> runtime + <m> Mozilla CA certificates` and get past
  `Fetching client config` into the game.
- If it still fails, read `/sdcard/RuneLite/latestlog.txt` and `/sdcard/RuneLite/updaterlog.txt`.

## Build / publish

```sh
# Android shim jar (writes runelite/src/main/assets/components/runelite/runelite-android.jar)
PATH=/home/reich/tools/jdk-17.0.21+9/bin:$PATH sh runelite_android_shim/build.sh

# APK (output: runelite/build/outputs/apk/debug/runelite-arm64-v8a-debug.apk)
JAVA_HOME=/home/reich/tools/jdk-17.0.21+9 ./gradlew :runelite:assembleDebug \
  -Pruneliteabis=arm64-v8a -Dorg.gradle.workers.max=1

# Plugin-only release (jars in release-plugins/); GITHUB_TOKEN in the env is invalid
env -u GITHUB_TOKEN scripts/publish_custom_plugins.sh
```

Pull requests / pushes to `origin` also need `env -u GITHUB_TOKEN` (the shell env token is stale;
`gh` uses its own hosts.yml login).

Rule of thumb: **plugin-only change → custom-plugins release; APK only for launcher/shim/native
changes.**

## Device layout

- Package: `com.codyedwin.runelitemobile.debug`
- Logs: `/sdcard/RuneLite/latestlog.txt`, `/sdcard/RuneLite/updaterlog.txt`
- Hot-loaded plugins: `/sdcard/RuneLite/plugins` (loaded via `DevPluginReloader`; no `@Subscribe`,
  register with `EventBus.register(Class, Consumer, 0)`)
- `user.home` = app external files dir + `/runelite` (holds `cacert.pem` and
  `runelite-truststore.jks`; not readable from Termux)
- JRE runtime: `/data/user/0/com.codyedwin.runelitemobile.debug/runtimes/External-17`

## Plugin sources (not all in this repo)

- Quest Cape Planner — canonical source lives in `CodyEdwin/quest-cape-planner`,
  `runelite-plugin/` (Java, JDK 17, no @Subscribe). `runelite-plugin/build.sh` compiles the
  shared planner core + plugin against official RuneLite 1.13.9 (`runelite.jar`), bundles
  JetBrainsMono Nerd Font Regular/Bold + OFL.txt and emits `build/questcapeplanner.jar`; copy
  that to `release-plugins/` and publish with `scripts/publish_custom_plugins.sh`.
  No profiles or hiscores lookups: the plugin reads the logged-in character's live levels/XP
  and quest points (manual EventBus consumers for GameStateChanged/StatChanged/PlayerSpawned/
  GameTick), auto-records a baseline per character in
  `~/.runelite/questcape-planner/characters.json`, counts every level gained since that
  baseline toward progress and auto-ticks checklist steps from live levels. The old
  `profiles.json` from the first plugin build is unused.
- CPU View Distance plugin (`cpudrawdistance.jar`) — source in this repo at
  `plugin-src/cpudrawdistance/` (`build.sh` / `test.sh`, JDK 17, reflection-only scene hooks,
  no `@Subscribe`). Adds a **CPU View Distance sidebar tab** (`CpuDrawDistancePanel`): large
  25-90 tile slider with live scene preview and debounced commit, -5/+5 buttons, on/off
  button, chunk/conflict/GPU status, and hotkey hint (tab is shown while the plugin is
  enabled in RuneLite's plugin list). Overrides the software (non-GPU) CPU draw
  distance via the client's own `eu.pf(scene, distance)` setter for the top-level scene
  (`eu.bb`), raises expanded map loading (`Client.setExpandedMapLoading`) to cover the
  distance, range 25-90 tiles (default 90), with an "Extend CPU draw distance" config toggle
  and an F9 hotkey. Confirms the applied value on the next tick and backs off with a chat
  warning + panel `BLOCKED` state if another plugin (e.g. the installed `mapdistance.jar`)
  overwrites it. Restores the captured scene distance and expanded map loading on
  toggle-off/shutdown. Build, copy `build/cpudrawdistance.jar` to `release-plugins/`, and
  publish with `scripts/publish_custom_plugins.sh`.
- `plugin-src/hiddenexamine/` — snapshot of the only copy of the Hidden Examine source.
- Music player — `runelite-automation` repo, `origin/master`, `musicplayer/`.
- Mobile Menus — `runelite-automation`, `origin/main`, `mobilemenus/`.
- Player/Pet Hider, Sailing Camera, UI Scale — `runelite-automation`, `origin/main`.

`/home/reich/runelite-automation` local `main` is **diverged** from `origin/main`
(21 local commits from Dec 8–9, 138 upstream commits since). Nothing was merged; the local
commits were preserved on `origin/backup/local-main-2026-12-12`. Prefer the upstream modules
unless one of those local commits is specifically needed.
