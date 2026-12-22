# Plugin source snapshots

Continuity copies of plugin sources that were only present in the ephemeral Termux workspace
(`/tmp/opencode`). These are **not** the canonical build projects:

- `hiddenexamine/` — source for `release-plugins/hiddenexamine.jar`. This was the only copy.
- Quest Cape Planner — canonical source is in `CodyEdwin/quest-cape-planner` (`runelite-plugin/`),
  built with `runelite-plugin/build.sh` against RuneLite 1.13.9 and shipped as
  `release-plugins/questcapeplanner.jar`; bundles JetBrainsMono Nerd Font (OFL).
- CPU View Distance — source in this repo at `plugin-src/cpudrawdistance/`, shipped as
  `release-plugins/cpudrawdistance.jar`. Extends the software (non-GPU) renderer draw distance
  (25-90 tiles, default 90) with a sidebar tab (slider + -5/+5 + on/off button), config toggle
  + F9 hotkey; reflection hooks into the top-level scene `eu.bb` / `eu.pf(eu,int)` plus
  `Client.setExpandedMapLoading` for map chunks, and backs off (panel `BLOCKED` + chat) if
  another draw-distance plugin overwrites it. No `@Subscribe` methods.
- Music player — `runelite-automation` repo, branch `origin/master`, module `musicplayer/`.
- Mobile Menus — `runelite-automation` repo, branch `origin/main`, module `mobilemenus/`.
- Player/Pet Hider, Sailing Camera, UI Scale — `runelite-automation`, `origin/main`.

`hiddenexamine` is compiled against official RuneLite 1.13.9 (`runelite.jar` / client jar) and
shipped through the `custom-plugins` release, because hot-loaded plugins must be registered on
the event bus manually (they cannot use `@Subscribe`).
