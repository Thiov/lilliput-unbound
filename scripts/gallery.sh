#!/usr/bin/env bash
# Store-page pictures (docs/status/R12-gallery.md): starts a game client with -Dlilliput_unbound.gallery=<plan>
# (gradle -Pgallery), which opens the singleplayer world "gallery" (normal generation, GB_GALLERY_SEED), runs the plan
# (client/GalleryShots: server commands, a free camera, keys, screenshots) and quits.
#   scripts/gallery.sh <mc-version> <loader> <plan|repl>
# A plan is a text file (scripts/gallery/*.plan); "repl" (or a plan ending in "repl") keeps the game open and runs
# every file that appears in versions/<mc>/<loader>/run/gallery/inbox, answers in run/gallery/out.txt.
# GB_GULLIVER_JAR=/abs/gulliver.jar      Gulliver on the run classpath
# GB_GALLERY_SKIN=/abs/skin.png          the local player's skin (DebugSkin), GB_GALLERY_SKIN_MODEL=classic|slim
# GB_GALLERY_SEED=<seed>                 the world's seed (a new world only)
# GB_GALLERY_WORLD=/abs/world            start in a fresh copy of this saved world instead of a new one (the showcase
#                                        world: build/showcase-world/world from scripts/showcase-world.sh)
# GB_GALLERY_KEEP=1                      keep the world of the last run (default: generated or copied again)
# Pictures: versions/<mc>/<loader>/run/gallery/shots/<name>.png (1920 x 1080: a 960 x 540 window on a Retina screen).
# Opens a game window (one client at a time: scripts/client-lock.sh).
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"; PLAN="$3"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/gallery"
mkdir -p "$RUN" "$LOG_DIR"
[ "$PLAN" = repl ] || PLAN="$(cd "$(dirname "$PLAN")" && pwd -P)/$(basename "$PLAN")"
[ "${GB_GALLERY_KEEP:-}" = 1 ] || rm -rf "$RUN/saves/gallery" "$RUN"/saves/gallery_*
if [ -n "${GB_GALLERY_WORLD:-}" ] && [ ! -d "$RUN/saves/gallery" ]; then
    [ -f "$GB_GALLERY_WORLD/level.dat" ] || { echo "no world in $GB_GALLERY_WORLD"; exit 1; }
    mkdir -p "$RUN/saves"
    cp -R "$GB_GALLERY_WORLD" "$RUN/saves/gallery"
    rm -f "$RUN/saves/gallery/session.lock"
fi
rm -rf "$RUN/gallery"
mkdir -p "$RUN/gallery/inbox" "$RUN/gallery/shots"
# Fixed client options: the pictures must not depend on the machine's last session.
{
    echo "onboardAccessibility:false"
    echo "pauseOnLostFocus:false"
    echo "tutorialStep:none"
    echo "skipMultiplayerWarning:true"
    echo "narrator:0"
    echo "soundCategory_master:0.0"
    echo "renderDistance:${GB_GALLERY_RENDER:-16}"
    echo "simulationDistance:10"
    echo "entityDistanceScaling:2.0"
    echo "chunkSectionFadeInTime:0.0"
    echo "biomeBlendRadius:4"
    echo "fov:0.0"
    echo "bobView:false"
    echo "renderClouds:\"${GB_GALLERY_CLOUDS:-fancy}\""
    echo "inactivityFpsLimit:\"minimized\""
    echo "maxFps:120"
    echo "enableVsync:false"
    echo "fullscreen:false"
    echo "overrideWidth:960"
    echo "overrideHeight:540"
    echo "guiScale:${GB_GALLERY_GUI:-4}"
    echo "menuBackgroundBlurriness:5"
} > "$RUN/options.txt"
mkdir -p "$RUN/config"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096\n}\n' > "$RUN/config/lilliput_unbound.json"

out="$LOG_DIR/$MC-$LOADER.log"
. scripts/client-lock.sh
gb_client_lock || exit 1
before=" $(pgrep -f java | tr '\n' ' ') "
./gradlew -p "$DIR" runClient -Pgallery="$PLAN" ${GB_GALLERY_SEED:+-PgallerySeed="$GB_GALLERY_SEED"} \
    ${GB_GALLERY_SKIN:+-Pskin="$GB_GALLERY_SKIN"} ${GB_GALLERY_SKIN_MODEL:+-PskinModel="$GB_GALLERY_SKIN_MODEL"} \
    ${GB_GULLIVER_JAR:+-PgulliverJar="$GB_GULLIVER_JAR"} --console=plain > "$out" 2>&1 &
pid=$!; waited=0
if [ "$PLAN" = repl ]; then limit="${GB_GALLERY_TIMEOUT:-5400}"; else limit="${GB_GALLERY_TIMEOUT:-2400}"; fi
tag="LILLIPUT UNBOUND GALLERY DONE"
while kill -0 $pid 2>/dev/null; do
    if grep -q "$tag" "$out"; then break; fi
    sleep 2; waited=$((waited + 2))
    if [ $waited -ge "$limit" ]; then echo "[$MC/$LOADER] TIMEOUT after ${limit}s"; break; fi
done
settle=0
while kill -0 $pid 2>/dev/null && [ $settle -lt 40 ]; do sleep 2; settle=$((settle + 2)); done
# Close only the game this run started in this checkout (never a Gradle daemon, never another worktree's JVM).
for p in $(pgrep -f java); do
    case "$before" in *" $p "*) continue ;; esac
    cmd=$(ps -o command= -p "$p")
    echo "$cmd" | grep -q "GradleDaemon" && continue
    echo "$cmd" | grep -qF "$ROOT/versions/" || continue
    kill "$p" >/dev/null 2>&1
done
kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
grep -E "Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" | head -20
[ -f "$RUN/gallery/out.txt" ] && grep -E "FAILED|unknown command|not read|DONE" "$RUN/gallery/out.txt" | head -40
ls "$RUN/gallery/shots" 2>/dev/null | sed 's/^/  /'
if grep -q "$tag" "$out"; then echo "[$MC/$LOADER] $tag"; exit 0; fi
echo "[$MC/$LOADER] LILLIPUT UNBOUND GALLERY NO RESULT (see $out)"; exit 1
