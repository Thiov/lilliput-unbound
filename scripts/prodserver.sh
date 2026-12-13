#!/usr/bin/env bash
# The shipped Forge jar on a real Forge server, self-test place phase (Fabric
# has gradle's prodServer): installs the server with Forge's own installer
# into versions/<mc>/forge/run-prod (gitignored), puts the built jar into its
# mods folder, runs it with -Dgulliver_blocks.selftest=true on a fresh world
# and waits for the PASS/FAIL line.
#   scripts/prodserver.sh <mc-version> forge
# Downloads the installer from maven.minecraftforge.net once (checked against
# its .sha1); the installer takes Minecraft and the libraries from Mojang and
# Forge. GB_SELFTEST_PLACE_TIMEOUT (seconds, default 900) as in selftest.sh.
set -u
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="${2:-forge}"
[ "$LOADER" = forge ] || { echo "only Forge (Fabric: ./gradlew -p versions/$MC/fabric prodServer)"; exit 2; }
DIR="versions/$MC/forge"
RUN="$DIR/run-prod"
FORGE="$MC-$(sed -n 's/^forge_version=//p' "$DIR/gradle.properties")"
mkdir -p "$RUN/mods" "$RUN/config" build/selftest
out="$PWD/build/selftest/$MC-forge-prod.log"

./gradlew -p "$DIR" build --console=plain -q > "$out" 2>&1 || { echo "BUILD FAIL"; grep -E 'error:|FAILED' "$out" | head; exit 1; }
jar=$(ls -t "$DIR"/build/libs/*.jar | grep -v -- '-sources' | head -1)
args="libraries/net/minecraftforge/forge/$FORGE/unix_args.txt"
if [ ! -f "$RUN/$args" ]; then
    url="https://maven.minecraftforge.net/net/minecraftforge/forge/$FORGE/forge-$FORGE-installer.jar"
    installer="$RUN/forge-$FORGE-installer.jar"
    curl -fsSL -o "$installer" "$url" && sum=$(curl -fsSL "$url.sha1") || { echo "no installer at $url"; exit 1; }
    [ "$(shasum -a 1 "$installer" | cut -d' ' -f1)" = "${sum%% *}" ] || { echo "installer checksum differs"; exit 1; }
    (cd "$RUN" && "$JAVA_HOME/bin/java" -jar "forge-$FORGE-installer.jar" --installServer . > install.log 2>&1) \
        || { echo "INSTALL FAIL"; tail -5 "$RUN/install.log"; exit 1; }
fi
# The server runs on the Java version the target builds for, as a player's would.
JAVA="$JAVA_HOME/bin/java"
level=$(sed -n 's/^java_version=//p' "$DIR/gradle.properties")
if [ "$level" != 25 ]; then
    JAVA=$(ls -d "$HOME"/.gradle/jdks/*-"$level"-*/jdk*/Contents/Home/bin/java 2>/dev/null | head -1)
    [ -n "$JAVA" ] || { echo "no JDK $level in ~/.gradle/jdks"; exit 1; }
fi
rm -rf "$RUN/world" "$RUN"/mods/*.jar
cp "$jar" "$RUN/mods/"
echo "eula=true" > "$RUN/eula.txt"
{
    echo "online-mode=false"
    echo "spawn-protection=0"
    echo "server-port=$((20000 + RANDOM % 20000))"
    echo "level-seed=gulliver"
    echo "max-tick-time=-1"
    case "$MC" in 1.21.1) echo "initial-enabled-packs=vanilla,bundle"; echo "enable-command-block=true" ;; esac # D456
} > "$RUN/server.properties"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096\n}\n' > "$RUN/config/gulliver_blocks.json"

(cd "$RUN" && exec "$JAVA" -Xmx3G -Dgulliver_blocks.selftest=true -Dgulliver_blocks.selftest.phase=place "@$args" nogui) > "$out" 2>&1 < /dev/null &
pid=$!; waited=0; limit="${GB_SELFTEST_PLACE_TIMEOUT:-900}"
tag="GULLIVER BLOCKS SELFTEST SERVER"
while kill -0 $pid 2>/dev/null; do
    if grep -q "$tag \(PASS\|FAIL\)" "$out"; then sleep 8; break; fi
    sleep 2; waited=$((waited + 2))
    if [ $waited -ge "$limit" ]; then echo "TIMEOUT after ${limit}s"; break; fi
done
settle=0
while kill -0 $pid 2>/dev/null && [ $settle -lt 60 ]; do sleep 2; settle=$((settle + 2)); done
kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
grep -E "selftest FAIL|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" | head -10
result=$(grep -o "$tag \(PASS\|FAIL.*\)" "$out" | tail -1)
echo "[$MC/forge shipped jar $(basename "$jar")] ${result:-$tag NO RESULT (see $out)}, $(grep -c 'selftest ok' "$out") ok"
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
