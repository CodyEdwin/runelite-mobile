# CPU View Distance (RuneLite plugin)

Extends how far RuneLite's **software (CPU / non-GPU) renderer** draws the map. Built for
RuneLite 1.13.x and shipped in `runelite-mobile`'s `custom-plugins` release as
`cpudrawdistance.jar`.

## What it does

- The CPU renderer keeps its map draw distance in the top-level scene's `bb` field, initialised
  from the game's draw-distance preference (default **25 tiles**), and updates it through the
  client's own `eu.pf(scene, distance)` setter which clamps to **25–90** and refreshes the
  renderer's culling bitsets.
- While enabled, the plugin captures the scene's original draw distance and applies the
  configured distance (default **90 tiles**, slider **25–90**). This is the official CPU
  extended-draw-distance path, so the extra visible map renders through the normal software
  renderer — no GPU plugin needed.
- **Map loading:** draw distance alone only shows unloaded void past the normal map-loading
  radius (48 tiles). The plugin raises RuneLite's expanded map loading
  (`Client.setExpandedMapLoading`, 0–5 extra 8-tile chunks) to cover the configured distance
  (50 tiles → 1 chunk, 67 → 3, 73 → 4, 88+ → 5), reloading the scene once when it grows. Both
  the expanded loading and the scene distance are restored to their captured originals when
  disabled or shut down.
- **Sidebar panel:** the *CPU View Distance* tab in RuneLite's sidebar has a large 25–90
  tile slider with live preview while dragging and a 300 ms debounce before committing, a big
  tile readout, −5/+5 step buttons, an on/off button, map-loading status text (`Map loading:
  +5 chunks`), a hotkey hint, a `BLOCKED` warning when another plugin is overriding the draw
  distance, and a `GPU` status when the GPU renderer is active (value saved for software
  mode). It stays in sync with the config panel and F9 toggle, and the tab is shown while the
  plugin is enabled in RuneLite's plugin list.
- **Toggleable:**
  - Config checkbox **Extend CPU draw distance** (default on) — turning it off restores the
    original draw distance for the scene immediately.
  - Sidebar panel button **On - tap to turn off** / **Off - tap to turn on**.
  - Hotkey **F9** by default (configurable under *Toggle hotkey*) — flips the checkbox and
    prints a chat message: `CPU view distance: ON (90 tiles)` / `OFF (restored 25 tiles)`.
  - Disabling the plugin in RuneLite's plugin list / shutting down the client restores the
    original distance automatically.
- **Adjustable distance:** slider 25–90 tiles in the plugin settings; changing it while active
  re-applies immediately and adjusts map loading to match. Values are clamped to 25–90 just
  like the client's own setter.
- **Conflict-safe:** after applying the distance, the plugin confirms on the next tick that
  the value stuck. If another controller (for example the `MapDistance` plugin) overwrites it,
  CPU View Distance backs off, logs a warning and shows one chat message instead of fighting
  over the scene every tick. Disable the other plugin, then toggle CPU View Distance (F9) or
  change a setting to retry. If map loading was already changed by someone else, it is left
  alone.
- RuneLite-managed events are registered manually with plain `Consumer` instances and a
  `KeyListener` (no `@Subscribe` methods), so the mobile app's `DevPluginReloader` can load and
  hot-reload the jar while the game runs. All scene access happens on the client thread.
- Works by reflection against RuneLite 1.13.x's scene class (`eu.bb` + `eu.pf(eu, int)`), so it
  compiles against both the 1.13.9 jars and the merged runtime jar bundled with
  `runelite-mobile`. If a future client changes those hooks, the plugin logs one warning and
  leaves the game untouched instead of failing.

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| Extend CPU draw distance | On | Master toggle; off = normal game draw distance |
| Draw distance (tiles) | 90 | Range 25–90 (official default is 25, max 90) |
| Toggle hotkey | F9 | Toggles the setting above and shows a chat message |

## Build / test

Requires JDK 17 and the merged RuneLite runtime jar bundled with `runelite-mobile`
(`runelite/src/main/assets/components/runelite/runelite.jar`, or pass `RUNELITE_JAR`).

```sh
cd runelite-mobile/plugin-src/cpudrawdistance
./build.sh     # -> build/cpudrawdistance.jar
./test.sh      # build + standalone self-test
```

Self-test groups (9): `@PluginDescriptor`, config group/defaults/range/hotkey, 25–90 clamping,
expanded map-loading chunk math (`0..5` chunks plus `Client.get/setExpandedMapLoading` API),
resolving the scene hooks on the runtime jar (`eu.bb`, static `eu.pf(eu, int)`), a reflective
scene bridge test, a JVM state-machine test (apply → confirm → expand/reload → slider preview
without map changes → commit → disable restore → conflict back-off → shutdown restore), sidebar
icon/chunk-summary checks (Swing panel construction runs when a font backend exists; skipped
gracefully on the font-less build host), and hot-load safety (no `@Subscribe` methods).

> Rendering can't be visually exercised on the headless build host; verification is
> compilation against the real runtime jars, hook resolution on the actual `eu` class, and the
> self-test. Try it in game for the visual check.

## Install / publish

- RuneLite Mobile: `cpudrawdistance.jar` is copied to `/sdcard/RuneLite/plugins/` (hot-loads
  within a couple of seconds) and uploaded to the `custom-plugins` release, so Ctrl+Shift+U /
  *Update* fetches it too.
- Desktop RuneLite 1.13.x: copy the jar to `~/.runelite/sideloaded-plugins/` (developer mode).
- Republish from `runelite-mobile`:

  ```sh
  cp plugin-src/cpudrawdistance/build/cpudrawdistance.jar release-plugins/
  env -u GITHUB_TOKEN scripts/publish_custom_plugins.sh
  ```

## Notes and limits

- Software renderer only (non-GPU). The GPU plugin has its own *Draw distance* setting and
  expanded map loading; CPU View Distance leaves map loading alone while GPU mode is active.
  If GPU mode is active, the sidebar shows a `GPU` pill and notes the value applies in software
  mode; the setting is saved for when the software renderer is used.
- Maximum is 90 tiles because that is the client's own CPU clamp (the top-level scene is
  184×184 = radius 92); RuneLite caps extended map loading at 5 extra chunks (88 tiles loaded).
  Higher CPU draw distances cost more CPU/FPS, especially on phones.
- If another plugin changes the scene's draw distance while CPU View Distance is active, the
  plugin detects the overwrite, backs off, and shows a chat warning. Disable the other plugin
  (for example installed `mapdistance.jar`), then toggle CPU View Distance (F9) to retry.
- Not affiliated with or endorsed by Jagex or the RuneLite project.
