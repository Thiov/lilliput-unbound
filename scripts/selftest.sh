#!/usr/bin/env bash
# Runtime self-test for one target: boots a dedicated server with
# -Dlilliput_unbound.selftest=true twice on the same world - phase "place"
# on a fresh world, then phase "verify" after the restart - and waits for
# the PASS/FAIL line of each.
#   scripts/selftest.sh <mc-version> <loader> [both|place|verify]
# The run's config/lilliput_unbound.json is written every time: the defaults
# (-3..+3), or minLattice from GB_SELFTEST_MIN_LATTICE (e.g. -5 enables the
# P8 page self-test, debug/SelfTestPages) and maxLattice from
# GB_SELFTEST_MAX_LATTICE (4 or 5 enables the 16x/32x part, debug/SelfTestRange).
# GB_SELFTEST_PLACE_TIMEOUT / GB_SELFTEST_VERIFY_TIMEOUT (seconds, default 900 / 600)
# give a heavily loaded machine longer.
# GB_SELFTEST_GULLIVER_JAR=/abs/gulliver.jar puts that Gulliver build on the
# dev runtime (debug/SelfTestGulliver, docs/status/R4-gulliver.md).
# Runs of different targets or checkouts (worktrees) may overlap (scripts/selftest-all.sh runs several at
# once); two runs of one target in the same checkout may not.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"; WHAT="${3:-both}"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/selftest"
mkdir -p "$RUN" "$LOG_DIR"
echo "eula=true" > "$RUN/eula.txt"
{
    echo "online-mode=false"
    echo "spawn-protection=0"
    echo "server-port=$((20000 + RANDOM % 20000))"
    echo "level-seed=gulliver"
    # No vanilla watchdog: on a loaded machine the tick-1 chunk forcing can take over 60 s and the
    # watchdog killed passing runs; a real hang is still caught by run_phase's own timeout.
    echo "max-tick-time=-1"
    # 1.21.1's and 1.20.1's bundles are an experiment: the self-test world turns it on so the bundle laws are tested (D456)
    # and their dedicated servers run command blocks only when told to (the newer versions: a game rule, on)
    case "$MC" in 1.21.1|1.20.1) echo "initial-enabled-packs=vanilla,bundle"; echo "enable-command-block=true" ;; esac
} > "$RUN/server.properties"
mkdir -p "$RUN/config"
printf '{\n  "minLattice": %d,\n  "maxLattice": %d,\n  "splitsPerTick": 4096\n}\n' "${GB_SELFTEST_MIN_LATTICE:--3}" "${GB_SELFTEST_MAX_LATTICE:-3}" > "$RUN/config/lilliput_unbound.json"

status=0
run_phase() { # phase timeout-seconds
    local phase="$1" limit="$2" out="$LOG_DIR/$MC-$LOADER-$1.log"
    local before
    before=" $(pgrep -f java | tr '\n' ' ') "
    ./gradlew -p "$DIR" runServer -Pselftest -PselftestPhase="$phase" ${GB_SELFTEST_GULLIVER_JAR:+"-PgulliverJar=$GB_SELFTEST_GULLIVER_JAR"} --console=plain > "$out" 2>&1 &
    local pid=$! waited=0
    local tag="LILLIPUT UNBOUND SELFTEST SERVER"
    while kill -0 $pid 2>/dev/null; do
        if grep -q "$tag \(PASS\|FAIL\)" "$out"; then sleep 8; break; fi
        sleep 2; waited=$((waited + 2))
        if [ $waited -ge "$limit" ]; then echo "[$MC/$LOADER/$phase] TIMEOUT after ${limit}s"; break; fi
    done
    # A passing phase halts its server, which saves the world; wait for that before stopping anything.
    local settle=0
    while kill -0 $pid 2>/dev/null && [ $settle -lt 60 ]; do sleep 2; settle=$((settle + 2)); done
    # Stop the JVMs this run started for this target of this checkout only (its own game server),
    # never a Gradle daemon and never another target's or worktree's run: they may run in parallel.
    for p in $(pgrep -f java); do
        case "$before" in *" $p "*) continue ;; esac
        cmd=$(ps -o command= -p "$p")
        echo "$cmd" | grep -q "GradleDaemon" && continue
        echo "$cmd" | grep -qF "$ROOT/$DIR/" || continue
        kill "$p" >/dev/null 2>&1
    done
    kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
    local result
    result=$(grep -o "$tag \(PASS\|FAIL.*\)" "$out" | tail -1)
    [ -z "$result" ] && result="$tag NO RESULT (see $out)"
    grep -E "selftest FAIL|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" | head -10
    echo "[$MC/$LOADER] $result"
    case "$result" in *PASS*) ;; *) status=1 ;; esac
}

if [ "$WHAT" = both ] || [ "$WHAT" = place ]; then
    rm -rf "$RUN/world"
    run_phase place "${GB_SELFTEST_PLACE_TIMEOUT:-900}"
fi
if [ "$WHAT" = both ] || [ "$WHAT" = verify ]; then
    if [ -f "$RUN/world/level.dat" ]; then
        run_phase verify "${GB_SELFTEST_VERIFY_TIMEOUT:-600}"
    else
        echo "[$MC/$LOADER] verify skipped: no world from the place phase"; status=1
    fi
fi
exit $status
