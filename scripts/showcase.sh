#!/usr/bin/env bash
# The showcase video (docs/status/R9-showcase.md): starts a game client with -Dlilliput_unbound.showcase=true
# (gradle -Pshowcase), which creates the superflat grass world "showcase", builds each scene of
# client/ShowcaseTour, films it with a free camera and pipes the frames into ffmpeg (one MP4 per scene, game time
# at 30 frames a second), then quits. This script then draws a title card per scene (python3 + Pillow; Homebrew's
# ffmpeg has no drawtext), joins cards and scenes into one 1080p MP4 and writes the scene list.
#   scripts/showcase.sh <mc-version> <loader> [stitch]      (stitch: only redo cards and joining from the last run)
# GB_GULLIVER_JAR=/abs/gulliver.jar puts Gulliver on the run classpath (the tour is made for it: sizes are Gulliver's).
# GB_SHOWCASE_ONLY=giant,boat records only those scenes; GB_SHOWCASE_RATE=5 is the server's tick rate while recording.
# GB_SHOWCASE_OUT=/abs/dir is where the video and the scene list go (default: minecraft-ports/_built-jars/lilliput-unbound/showcase).
# Opens a game window (one client at a time: scripts/client-lock.sh); 960 x 540 window = 1920 x 1080 frames on Retina.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
FFMPEG="${GB_FFMPEG:-/opt/homebrew/bin/ffmpeg}"
MC="$1"; LOADER="$2"; MODE="${3:-record}"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
SHOW="$RUN/showcase"
COMMON="$(cd "$(git rev-parse --git-common-dir)" && pwd -P)"
OUT="${GB_SHOWCASE_OUT:-$(cd "$COMMON/../.." && pwd -P)/_built-jars/lilliput-unbound/showcase}"
LOG_DIR="build/showcase"
mkdir -p "$RUN" "$LOG_DIR" "$OUT"

if [ "$MODE" != "stitch" ]; then
    rm -rf "$RUN/saves/showcase" "$SHOW"
    {
        echo "onboardAccessibility:false"
        echo "pauseOnLostFocus:false"
        echo "tutorialStep:none"
        echo "skipMultiplayerWarning:true"
        echo "narrator:0"
        echo "soundCategory_master:0.0"
        echo "renderDistance:12"
        echo "simulationDistance:8"
        echo "entityDistanceScaling:2.0"
        echo "maxFps:260"
        echo "enableVsync:false"
        echo "bobView:false"
        echo "renderClouds:\"true\""
        echo "fullscreen:false"
        echo "overrideWidth:960"
        echo "overrideHeight:540"
        echo "guiScale:2"
    } > "$RUN/options.txt"
    mkdir -p "$RUN/config"
    printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096\n}\n' > "$RUN/config/lilliput_unbound.json"

    out="$LOG_DIR/$MC-$LOADER.log"
    . scripts/client-lock.sh
    gb_client_lock || exit 1
    before=" $(pgrep -f java | tr '\n' ' ') "
    ./gradlew -p "$DIR" runClient -Pshowcase ${GB_SHOWCASE_ONLY:+-PshowcaseOnly="$GB_SHOWCASE_ONLY"} ${GB_SHOWCASE_RATE:+-PshowcaseRate="$GB_SHOWCASE_RATE"} \
        ${GB_GULLIVER_JAR:+-PgulliverJar="$GB_GULLIVER_JAR"} --console=plain > "$out" 2>&1 &
    pid=$!; waited=0; limit="${GB_SHOWCASE_TIMEOUT:-3000}"
    tag="LILLIPUT UNBOUND SHOWCASE"
    while kill -0 $pid 2>/dev/null; do
        if grep -q "$tag \(DONE\|FAIL\)" "$out"; then break; fi
        sleep 3; waited=$((waited + 3))
        if [ $waited -ge "$limit" ]; then echo "[$MC/$LOADER] TIMEOUT after ${limit}s"; break; fi
    done
    settle=0
    while kill -0 $pid 2>/dev/null && [ $settle -lt 60 ]; do sleep 2; settle=$((settle + 2)); done
    # Close only the game this run started in this checkout (never a Gradle daemon, never another worktree's JVM).
    for p in $(pgrep -f java); do
        case "$before" in *" $p "*) continue ;; esac
        cmd=$(ps -o command= -p "$p")
        echo "$cmd" | grep -q "GradleDaemon" && continue
        echo "$cmd" | grep -qF "$ROOT/versions/" || continue
        kill "$p" >/dev/null 2>&1
    done
    kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
    rm -rf "$GB_CLIENT_LOCK"; trap - EXIT  # the game is closed: free the client lock before the long stitching
    grep -E "showcase|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure|Exception" "$out" | head -120
    result=$(grep -o "$tag \(DONE\|FAIL\)" "$out" | tail -1)
    [ -z "$result" ] && result="$tag NO RESULT (see $out)"
    echo "[$MC/$LOADER] $result"
    case "$result" in *DONE*) ;; *) exit 1 ;; esac
fi

# ---------------------------------------------------------------- cards and joining
# Recorded scenes collect in build/showcase/scenes: a run with GB_SHOWCASE_ONLY replaces just its scenes there.
STORE="$LOG_DIR/scenes"
mkdir -p "$STORE"
if [ "$MODE" != "stitch" ]; then
    [ -f "$SHOW/scenes.tsv" ] || { echo "no $SHOW/scenes.tsv"; exit 1; }
    cp "$SHOW"/*.mp4 "$STORE"/
    cp "$SHOW"/*.sounds.tsv "$STORE"/ 2>/dev/null
    python3 - "$STORE/scenes.tsv" "$SHOW/scenes.tsv" <<'PY'
import sys, os
store, new = sys.argv[1], sys.argv[2]
head = 'id\tfile\ttitle\tsubtitle\tseconds\tframes\trepeated\n'
rows = [l for l in open(store, encoding='utf-8')][1:] if os.path.exists(store) else []
for l in [l for l in open(new, encoding='utf-8')][1:]:
    i = next((n for n, r in enumerate(rows) if r.split('\t')[0] == l.split('\t')[0]), None)
    if i is None: rows.append(l)
    else: rows[i] = l
open(store, 'w', encoding='utf-8').write(head + ''.join(rows))
PY
fi
SHOW="$STORE"
[ -f "$SHOW/scenes.tsv" ] || { echo "no $SHOW/scenes.tsv"; exit 1; }
WORK="$LOG_DIR/stitch"
rm -rf "$WORK"; mkdir -p "$WORK"
python3 - "$SHOW/scenes.tsv" "$WORK" <<'PY' || exit 1
import sys, os
from PIL import Image, ImageDraw, ImageFont
tsv, work = sys.argv[1], sys.argv[2]
rows = [l.rstrip('\n').split('\t') for l in open(tsv, encoding='utf-8')][1:]
def font(size, bold):
    for path, index in (('/System/Library/Fonts/Avenir Next.ttc', 2 if bold else 0), ('/System/Library/Fonts/Helvetica.ttc', 1 if bold else 0),
                        ('/System/Library/Fonts/Supplemental/Arial.ttf', 0)):
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size, index=index)
            except OSError:
                pass
    return ImageFont.load_default()
W, H = 1920, 1080
def card(name, title, sub, foot, big=False):
    img = Image.new('RGB', (W, H))
    d = ImageDraw.Draw(img)
    for y in range(H):  # a quiet vertical gradient, dark grass green to near black
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(22 + 10 * (1 - t)), int(30 + 22 * (1 - t)), int(24 + 8 * (1 - t))))
    ft, fs, ff = font(112 if big else 84, True), font(46 if big else 40, False), font(30, False)
    def centre(text, f, y, fill):
        w = d.textlength(text, font=f)
        d.text(((W - w) / 2, y), text, font=f, fill=fill)
    centre(title, ft, H / 2 - (130 if big else 100), (245, 245, 240))
    centre(sub, fs, H / 2 + (30 if big else 20), (190, 214, 180))
    d.line([(W / 2 - 160, H / 2 + (5 if big else 0)), (W / 2 + 160, H / 2 + (5 if big else 0))], fill=(120, 160, 110), width=3)
    if foot: centre(foot, ff, H - 110, (140, 150, 140))
    img.save(os.path.join(work, name + '.png'))
foot = 'Lilliput Unbound + Gulliver Unbound  ·  Minecraft 26.3'
card('card_intro', 'Lilliput Unbound', 'Every block, fluid and item at every scale  ·  with Gulliver Unbound', 'Minecraft 26.3  ·  Fabric & NeoForge', True)
for r in rows:
    card('card_' + r[0], r[2], r[3], foot)
card('card_outro', 'Lilliput Unbound', 'Build at every scale. At any size, the world works like Minecraft.', 'Minecraft 26.3  ·  Fabric & NeoForge  ·  companion of Gulliver Unbound', True)
PY

# The soundtrack: every sound the client started while a scene recorded (ShowcaseTour writes <scene>.sounds.tsv), from
# the game's own sound files (the asset index of the run, mod jars for mod sounds), each at its game time, pitch and
# volume, fading linearly with distance from the camera as the game does, panned by its side of the camera.
INDEX="${GB_ASSET_INDEX:-$(ls -t "$HOME"/.gradle/caches/fabric-loom/assets/indexes/"$MC"-*.json 2>/dev/null | head -1)}"
cat > "$WORK/mix.py" <<'PY'
import sys, os, json, math, zipfile, subprocess
tsv, out, dur, index, ffmpeg, work = sys.argv[1], sys.argv[2], float(sys.argv[3]), sys.argv[4], sys.argv[5], sys.argv[6]
jars = [j for j in sys.argv[7:] if j and os.path.exists(j)]
objects = json.load(open(index))['objects'] if index and os.path.exists(index) else {}
objdir = os.path.join(os.path.dirname(os.path.dirname(index)), 'objects') if index else ''
def source(key):
    o = objects.get(key)
    if o: return os.path.join(objdir, o['hash'][:2], o['hash'])
    ns, path = key.split('/', 1)
    for j in jars:
        with zipfile.ZipFile(j) as z:
            name = 'assets/%s/%s' % (ns, path)
            if name in z.namelist():
                dst = os.path.join(work, 'snd_' + key.replace('/', '_'))
                if not os.path.exists(dst): open(dst, 'wb').write(z.read(name))
                return dst
    return None
events, missing = [], set()
for line in open(tsv, encoding='utf-8') if os.path.exists(tsv) else []:
    f = line.rstrip('\n').split('\t')
    if len(f) < 14: continue
    t, key, vol, pitch = float(f[0]), f[1], float(f[2]), float(f[3])
    x, y, z, rng, rel, att = float(f[4]), float(f[5]), float(f[6]), float(f[7]), f[8] == 'true', f[9]
    cx, cy, cz, yaw = float(f[10]), float(f[11]), float(f[12]), math.radians(float(f[13]))
    if t >= dur: continue
    src = source(key)
    if src is None:
        missing.add(key); continue
    gain, pan = min(1.0, vol), 0.0
    if not rel:
        dx, dy, dz = x - cx, y - cy, z - cz
        d = math.sqrt(dx * dx + dy * dy + dz * dz)
        if att.upper() != 'NONE': gain *= max(0.0, 1.0 - d / max(rng, 1e-3))
        if d > 1e-4: pan = (dx * -math.cos(yaw) + dz * -math.sin(yaw)) / d
    if gain < 0.004: continue
    events.append((t, src, gain, max(0.5, min(2.0, pitch)), max(-1.0, min(1.0, pan))))
events = sorted(sorted(events, key=lambda e: -e[2])[:600], key=lambda e: e[0])
if missing: print('  sounds not found: ' + ', '.join(sorted(missing)[:8]) + (' ...' if len(missing) > 8 else ''))
print('  %d sounds' % len(events))
from array import array
RATE = 48000
n = int(dur * RATE) + 1
left, right = array('f', bytes(4 * n)), array('f', bytes(4 * n))
cache = {}
for t, src, gain, pitch, pan in events:
    key = (src, round(pitch, 3))
    if key not in cache:
        # the game's own resampling for pitch: played faster and higher (asetrate), as OpenAL does
        raw = subprocess.run([ffmpeg, '-nostdin', '-loglevel', 'error', '-i', src, '-af',
                              'aformat=sample_fmts=flt:channel_layouts=mono,aresample=%d,asetrate=%d,aresample=%d' % (RATE, round(RATE * pitch), RATE),
                              '-f', 'f32le', '-ac', '1', '-'], capture_output=True, timeout=60, check=True).stdout
        cache[key] = array('f', raw)
    smp = cache[key]
    gl, gr = gain * math.sqrt((1 - pan) / 2), gain * math.sqrt((1 + pan) / 2)
    off = int(t * RATE)
    m = min(len(smp), n - off)
    for k in range(m):
        v = smp[k]
        left[off + k] += v * gl
        right[off + k] += v * gr
mix = array('f', bytes(8 * n))
mix[0::2] = left
mix[1::2] = right
rawf = out + '.f32'
with open(rawf, 'wb') as f: mix.tofile(f)
subprocess.run([ffmpeg, '-nostdin', '-y', '-loglevel', 'error', '-f', 'f32le', '-ar', str(RATE), '-ac', '2', '-i', rawf,
                '-af', 'alimiter=limit=0.9', '-c:a', 'aac', '-b:a', '192k', out], timeout=300, check=True)
os.remove(rawf)
PY
enc=(-c:v libx264 -preset medium -crf 17 -pix_fmt yuv420p -r 30 -c:a aac -b:a 192k -ar 48000 -ac 2)
clip_card() { # name seconds
    local d="$2" o; o=$(python3 -c "print(max(0.0, $2 - 0.4))")
    "$FFMPEG" -nostdin -y -loglevel error -loop 1 -framerate 30 -t "$d" -i "$WORK/$1.png" -f lavfi -t "$d" -i anullsrc=r=48000:cl=stereo \
        -vf "fade=t=in:st=0:d=0.4,fade=t=out:st=$o:d=0.4" "${enc[@]}" -shortest "$WORK/$1.mp4" || exit 1
    echo "file '$1.mp4'" >> "$WORK/list.txt"
}
: > "$WORK/list.txt"
clip_card card_intro 3.5
list="| # | Starts | Scene | What it shows | Seconds |\n|---|---|---|---|---|\n"
start=3.5; n=0
while IFS=$'\t' read -r id file title sub secs frames repeated; do
    [ "$id" = "id" ] && continue
    clip_card "card_$id" 2.2
    start=$(python3 -c "print($start + 2.2)")
    d=$(python3 -c "print($frames / 30.0)")
    o=$(python3 -c "print(max(0.0, $frames / 30.0 - 0.3))")
    echo "  $id: soundtrack"
    python3 "$WORK/mix.py" "$SHOW/$id.sounds.tsv" "$WORK/audio_$id.m4a" "$d" "$INDEX" "$FFMPEG" "$WORK" "${GB_GULLIVER_JAR:-}" || exit 1
    "$FFMPEG" -nostdin -y -loglevel error -i "$SHOW/$file" -i "$WORK/audio_$id.m4a" -map 0:v -map 1:a -t "$d" \
        -vf "fade=t=in:st=0:d=0.3,fade=t=out:st=$o:d=0.3" -af "afade=t=in:st=0:d=0.3,afade=t=out:st=$o:d=0.3" "${enc[@]}" "$WORK/scene_$id.mp4" || exit 1
    echo "file 'scene_$id.mp4'" >> "$WORK/list.txt"
    n=$((n + 1))
    mmss=$(python3 -c "s=$start; print('%d:%04.1f' % (s // 60, s % 60))")
    list="$list| $n | $mmss | $title | $sub | $(python3 -c "print('%.1f' % $d)") |\n"
    start=$(python3 -c "print($start + $d)")
done < "$SHOW/scenes.tsv"
clip_card card_outro 4.0
"$FFMPEG" -nostdin -y -loglevel error -f concat -safe 0 -i "$WORK/list.txt" -af loudnorm=I=-20:TP=-2:LRA=14 "${enc[@]}" -movflags +faststart \
    "$OUT/lilliput-unbound-showcase.mp4" || exit 1
total=$(python3 -c "print('%.1f' % ($start + 4.0))")
{
    echo "# Lilliput Unbound showcase video"
    echo
    echo "\`lilliput-unbound-showcase.mp4\`: 1920 x 1080, 30 fps, the game's own sounds (no music), ${total} s. Recorded by \`scripts/showcase.sh $MC $LOADER\`"
    echo "(client/ShowcaseTour) with Gulliver Unbound $(basename "${GB_GULLIVER_JAR:-none}"), Lilliput Unbound $(git rev-parse --short HEAD)."
    echo "Every scene is the game running for real at game speed (the wheat scene is a time-lapse of the crops' own random ticks);"
    echo "only the camera and the player's keys are scripted. Title cards between the scenes."
    echo
    printf "$list"
} > "$OUT/scenes.md"
cp "$SHOW/scenes.tsv" "$OUT/scenes.tsv"
# 720p preview under 30 MB: the bitrate from the length
kbps=$(python3 -c "print(int(28.0 * 8192 / $total - 110))")
"$FFMPEG" -nostdin -y -loglevel error -i "$OUT/lilliput-unbound-showcase.mp4" -vf scale=1280:720:flags=lanczos -c:v libx264 -preset slow \
    -b:v ${kbps}k -maxrate $((kbps * 3 / 2))k -bufsize $((kbps * 2))k -c:a aac -b:a 96k -movflags +faststart "$OUT/lilliput-unbound-showcase-720p.mp4" || exit 1
echo "[$MC/$LOADER] video: $OUT/lilliput-unbound-showcase.mp4 (${total} s), scene list: $OUT/scenes.md"
