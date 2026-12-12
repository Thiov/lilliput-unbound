#!/usr/bin/env bash
# Gulliver Unbound's store gallery from the shots of `scripts/gallery.sh 26.3 fabric scripts/gallery/gulliver.plan`
# (docs/status/R12-gallery.md): copies the chosen frames as 01-giant.png ... 08-glide.png and composes 06-sizes.png
# (and 08-glide.png as a time-lapse) from frame pairs (composite.py). The breath and the carry picture are chosen frames of a series:
#   GB_GALLERY_BREATH=04   frame of 05-breath_00..09 (04: the gust halfway along the row)
#   GB_GALLERY_CARRY=j     07-carry_a .. _j (j: close enough that the fox on the right shoulder, the cat in the hand and the villager on the left read at gallery size)
#   GB_GALLERY_GLIDE=a:01,...,07   picture 8 as a time-lapse of those moments (composite.py; 00 is hidden behind the
#                                  post's edge), or b:NN for one frame of the glide filmed from below (08-glideb_NN)
#   GB_GALLERY_GLIDE_B=03          that single frame also as 08-glide-b.png (an alternative; empty: none)
#   GB_GALLERY_GLIDE_FRONT=below_03, GB_GALLERY_GLIDE_FRONT_ABOVE=above_05   the glide from in front (08-glidef_*):
#                                  08-glide-front.png (from below, against the sky) and 08-glide-front-above.png
# GB_GALLERY_SHOTS=dir (default versions/26.3/fabric/run/gallery/shots), GB_GALLERY_OUT=dir (default
# minecraft-ports/_curseforge-logos/gulliver-gallery).
set -eu
cd "$(dirname "$0")/../.."
COMMON="$(cd "$(git rev-parse --git-common-dir)" && pwd -P)"
SHOTS="${GB_GALLERY_SHOTS:-versions/26.3/fabric/run/gallery/shots}"
OUT="${GB_GALLERY_OUT:-$(cd "$COMMON/../.." && pwd -P)/_curseforge-logos/gulliver-gallery}"
BREATH="${GB_GALLERY_BREATH:-04}"
CARRY="${GB_GALLERY_CARRY:-j}"
GLIDE="${GB_GALLERY_GLIDE:-a:01,02,03,04,05,06,07}"
GLIDE_B="${GB_GALLERY_GLIDE_B:-03}"
FRONT="${GB_GALLERY_GLIDE_FRONT:-below_03}"
FRONT_ABOVE="${GB_GALLERY_GLIDE_FRONT_ABOVE:-above_05}"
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
case "$GLIDE" in
    b:*) rgb "$SHOTS/08-glideb_${GLIDE#b:}.png" "$OUT/08-glide.png" ;;
    *)  frames=()
        for k in $(echo "${GLIDE#a:}" | tr ',' ' '); do frames+=("$SHOTS/08-glide_${k}_with.png" "$SHOTS/08-glide_${k}_without.png"); done
        python3 scripts/gallery/composite.py "$OUT/08-glide.png" "${frames[@]}" ;;
esac
[ -n "$GLIDE_B" ] && rgb "$SHOTS/08-glideb_$GLIDE_B.png" "$OUT/08-glide-b.png"
[ -n "$FRONT" ] && rgb "$SHOTS/08-glidef_$FRONT.png" "$OUT/08-glide-front.png"
[ -n "$FRONT_ABOVE" ] && rgb "$SHOTS/08-glidef_$FRONT_ABOVE.png" "$OUT/08-glide-front-above.png"
ls -la "$OUT"
