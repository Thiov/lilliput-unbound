#!/usr/bin/env bash
# Gulliver Unbound's store gallery from the shots of `scripts/gallery.sh 26.3 fabric scripts/gallery/gulliver.plan`
# (docs/status/R12-gallery.md): copies the chosen frames as 01-giant.png ... 07-carry.png and composes 06-sizes.png
# from its frame pairs (composite.py). The breath and the carry picture are chosen frames of a series:
#   GB_GALLERY_BREATH=04   frame of 05-breath_00..09 (04: the gust halfway along the row)
#   GB_GALLERY_CARRY=j     07-carry_a .. _j (j: close enough that the fox on the right shoulder, the cat in the hand and the villager on the left read at gallery size)
# GB_GALLERY_SHOTS=dir (default versions/26.3/fabric/run/gallery/shots), GB_GALLERY_OUT=dir (default
# minecraft-ports/_curseforge-logos/gulliver-gallery).
set -eu
cd "$(dirname "$0")/../.."
COMMON="$(cd "$(git rev-parse --git-common-dir)" && pwd -P)"
SHOTS="${GB_GALLERY_SHOTS:-versions/26.3/fabric/run/gallery/shots}"
OUT="${GB_GALLERY_OUT:-$(cd "$COMMON/../.." && pwd -P)/_curseforge-logos/gulliver-gallery}"
BREATH="${GB_GALLERY_BREATH:-04}"
CARRY="${GB_GALLERY_CARRY:-j}"
mkdir -p "$OUT"
# the game's screenshots are RGBA with an opaque alpha: saved as RGB
rgb() { python3 -c 'import sys; from PIL import Image; Image.open(sys.argv[1]).convert("RGB").save(sys.argv[2], optimize=True)' "$1" "$2"; }
rgb "$SHOTS/01-giant.png" "$OUT/01-giant.png"
rgb "$SHOTS/02-tiny.png" "$OUT/02-tiny.png"
rgb "$SHOTS/03-starter.png" "$OUT/03-starter.png"
rgb "$SHOTS/04-raft.png" "$OUT/04-raft.png"
rgb "$SHOTS/05-breath_$BREATH.png" "$OUT/05-breath.png"
python3 scripts/gallery/composite.py "$OUT/06-sizes.png" \
    "$SHOTS/06-sizes_8_with.png" "$SHOTS/06-sizes_8_without.png" \
    "$SHOTS/06-sizes_2_with.png" "$SHOTS/06-sizes_2_without.png" \
    "$SHOTS/06-sizes_1_with.png" "$SHOTS/06-sizes_1_without.png" \
    "$SHOTS/06-sizes_0_5_with.png" "$SHOTS/06-sizes_0_5_without.png" \
    "$SHOTS/06-sizes_0_125_with.png" "$SHOTS/06-sizes_0_125_without.png"
rgb "$SHOTS/07-carry_$CARRY.png" "$OUT/07-carry.png"
ls -la "$OUT"
