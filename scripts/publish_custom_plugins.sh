#!/bin/sh
# Publishes release-plugins/*.jar to the "custom-plugins" release, where the plugin updater
# (Ctrl+Shift+U in game, Update in the launcher) downloads them into /sdcard/RuneLite/plugins.
# plugins.txt lists every jar, so new plugins reach the app without an APK update.
set -e
cd "$(dirname "$0")/.."
TAG=custom-plugins
DIR=release-plugins
VERSION=$(cat runelite/src/main/assets/components/runelite/version 2>/dev/null || echo unknown)
if ! gh release view "$TAG" >/dev/null 2>&1; then
    gh release create "$TAG" --latest=false --title "Custom plugins (latest)" \
        --notes "Plugin jars for RuneLite Mobile."
fi
INDEX=$(mktemp -d)/plugins.txt
(cd "$DIR" && sha256sum *.jar) > "$INDEX"
gh release upload "$TAG" "$DIR"/*.jar "$INDEX" --clobber
gh release edit "$TAG" --notes "Plugin jars built against official RuneLite $VERSION. Ctrl+Shift+U in game (or Update in the launcher) downloads them into /sdcard/RuneLite/plugins."
echo "Published $(ls "$DIR"/*.jar | wc -l) jar(s) to $TAG ($VERSION)"
