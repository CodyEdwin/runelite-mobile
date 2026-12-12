# Plugin source snapshots

Continuity copies of plugin sources that were only present in the ephemeral Termux workspace
(`/tmp/opencode`). These are **not** the canonical build projects:

- `hiddenexamine/` — source for `release-plugins/hiddenexamine.jar`. This was the only copy.
- Music player — `runelite-automation` repo, branch `origin/master`, module `musicplayer/`.
- Mobile Menus — `runelite-automation` repo, branch `origin/main`, module `mobilemenus/`.
- Player/Pet Hider, Sailing Camera, UI Scale — `runelite-automation`, `origin/main`.

`hiddenexamine` is compiled against official RuneLite 1.13.9 (`runelite.jar` / client jar) and
shipped through the `custom-plugins` release, because hot-loaded plugins must be registered on
the event bus manually (they cannot use `@Subscribe`).
