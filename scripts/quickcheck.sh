#!/usr/bin/env bash
# Builds every target (which also runs the pure-Java tests) and runs the
# static mixin checker on each, and on obfuscated targets (Fabric before 26.1,
# Forge and NeoForge 1.20.1) the check that the shipped jar renamed every
# mixin method and has its refmap entries (default: every target).
# Usage: scripts/quickcheck.sh [<mc>/<loader> ...]
set -u
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
export JAVAP="$JAVA_HOME/bin/javap"
M="$HOME/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft"
jar_for() {
    case "$1" in
        26.*) ls "$M/minecraft-merged-deobf/$1/"*.jar 2>/dev/null | grep -v sources | head -1 ;;
        *)    ls "$M/minecraft-merged/$1-loom.mappings."*/*.jar 2>/dev/null | grep -v sources | head -1 ;;
    esac
}
targets=("$@")
[ ${#targets[@]} -eq 0 ] && targets=(26.3/fabric 26.3/neoforge 26.3/forge 26.2/fabric 26.2/neoforge 26.2/forge 26.1.2/fabric 26.1.2/neoforge 26.1.2/forge 1.21.11/fabric 1.21.11/neoforge 1.21.11/forge 1.21.10/fabric 1.21.10/neoforge 1.21.10/forge 1.21.1/fabric 1.21.1/neoforge 1.21.1/forge 1.20.1/forge 1.20.1/neoforge 1.20.1/fabric)
fail=0
for t in "${targets[@]}"; do
    mc="${t%/*}"
    if ! out=$(./gradlew -p "versions/$t" build --console=plain -q 2>&1); then
        echo "BUILD FAIL $t"; echo "$out" | grep -E 'error:|\.java:[0-9]+|FAILED|Test.*>' | head -40; fail=1; continue
    fi
    jar=$(jar_for "$mc")
    # NeoForge and Forge targets are checked against the loader's own patched Minecraft (its fields and overloads), which moddev
    # leaves next to the build; the plain Minecraft jar otherwise
    case "$t" in */neoforge|*/forge)
        patched=$(ls "versions/$t/build/moddev/artifacts/"*-merged.jar 2>/dev/null | head -1)
        [ -n "$patched" ] && jar="$patched" ;;
    esac
    # Forge 1.21.1+ targets against Forge's own (ForgeGradle 7's mavenizer makes it; Mojang names, as it runs)
    case "$t" in 1.20.1/*) ;; */forge)
        patched=$(ls "versions/$t/.gradle/mavenizer/repo/net/minecraftforge/forge/"*/forge-*.jar 2>/dev/null | grep -v -- '-sources' | head -1)
        [ -n "$patched" ] && jar="$patched" ;;
    esac
    if [ -z "$jar" ]; then echo "SKIP mixin check $t (no mapped jar)"; continue; fi
    if ! res=$(python3 scripts/check_mixins.py "versions/$t/build/preprocessed/java" "$jar" 2>&1); then
        echo "MIXIN FAIL $t"; echo "$res" | tail -30; fail=1; continue
    fi
    # obfuscated Fabric targets ship intermediary names: every mixin method must have been renamed (D418)
    case "$t" in 26.*) ;; */fabric)
        built=$(ls "versions/$t/build/libs/"lilliput_unbound-*.jar 2>/dev/null | grep -v -- '-sources' | head -1)
        if ! res=$(python3 scripts/check_remapped_jar.py "$built" 2>&1); then
            echo "REMAP FAIL $t"; echo "$res" | tail -10; fail=1; continue
        fi ;;
    # Forge and NeoForge 1.20.1 ship SRG names and a refmap
    1.20.1/*)
        built=$(ls "versions/$t/build/libs/"lilliput_unbound-*.jar 2>/dev/null | grep -v -- '-sources' | head -1)
        if ! res=$(python3 scripts/check_srg_jar.py "$built" 2>&1); then
            echo "SRG FAIL $t"; echo "$res" | tail -10; fail=1; continue
        fi ;;
    esac
    echo "OK $t"
done
exit $fail
