#!/bin/sh
# Refresh what the APK bundles from the official RuneLite release, and the plugin jars.
#   scripts/update_runelite.sh [path/to/runelite-automation]
# 1. components/runelite/runelite.jar: the official release's artifacts (static.runelite.net
#    bootstrap.json, platform jars skipped) merged into one jar; only used when the official
#    download is unavailable. The Android shim is compiled against it.
# 2. release-plugins/: plugin jars built from runelite-automation against that release
#    (publish them with scripts/publish_custom_plugins.sh).
set -e
HERE="$(cd "$(dirname "$0")/.." && pwd)"
RLA="$(cd "${1:-$HERE/../runelite-automation}" && pwd)"
PLUGINS="rsbuddy xplogger fullscreen currenthit mouseeffects mobilehd fpsmode musicplayer shiftdrop blowpipe crabgame groundpickup mobilemenus uiscale sailingcam"
OUT="$HERE/runelite/src/main/assets/components/runelite"
WORK="$(mktemp -d)"
python3 - "$WORK" <<'PY'
import json, sys, urllib.request, os
work = sys.argv[1]
d = json.load(urllib.request.urlopen("https://static.runelite.net/bootstrap.json"))
os.makedirs(work + "/jars")
for a in d["artifacts"]:
    if a.get("platform"):
        continue
    urllib.request.urlretrieve(a["path"], work + "/jars/" + a["name"])
open(work + "/version", "w").write(d["version"] if "version" in d else [a["name"][7:-4] for a in d["artifacts"] if a["name"].startswith("client-")][0])
PY
VERSION="$(cat "$WORK/version")"
mkdir "$WORK/merged"
for j in "$WORK"/jars/*.jar; do (cd "$WORK/merged" && unzip -qo "$j"); done
rm -rf "$WORK/merged/META-INF/"*.SF "$WORK/merged/META-INF/"*.RSA "$WORK/merged/META-INF/"*.DSA "$WORK/merged/META-INF/MANIFEST.MF"
(cd "$WORK/merged" && jar cf "$OUT/runelite.jar" .)
printf '%s' "$VERSION" > "$OUT/version"
rm -rf "$WORK"

TASKS=""
for p in $PLUGINS; do TASKS="$TASKS :$p:jar"; done
(cd "$RLA" && ./gradlew $TASKS -x test -x checkstyleMain)
for p in $PLUGINS; do cp "$RLA/$p/build/libs/$p.jar" "$HERE/release-plugins/$p.jar"; done

sh "$HERE/runelite_android_shim/build.sh"
echo "Bundled official RuneLite $VERSION; plugins copied into release-plugins/"
