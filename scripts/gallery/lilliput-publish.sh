#!/usr/bin/env bash
# Lilliput Unbound's store gallery from the shots of scripts/gallery/lilliput.plan (docs/status/R12-gallery.md, phase 2):
# copies the eight frames to docs/store-assets/lilliput/ and makes the README's smaller copies in its readme/ folder.
#   GB_GALLERY_WORKSHOP=00     frame of the burst 03-workshop_00..03
#   GB_GALLERY_REDSTONE=00     frame of the burst 04-redstone_00..09 (one without dust particles before the lamp)
#   GB_GALLERY_LIQUIDS=00, GB_GALLERY_BUILDER=00     frames of the bursts 07-liquids_00..11 (one without the lava's embers
#                              and smoke) and 08-builder_00..11 (no drop under the table, the wand's block turned well)
#   GB_GALLERY_SHOTS=dir (default versions/26.3/fabric/run/gallery/shots), GB_GALLERY_OUT=dir
set -eu
cd "$(dirname "$0")/../.."
SHOTS="${GB_GALLERY_SHOTS:-versions/26.3/fabric/run/gallery/shots}"
OUT="${GB_GALLERY_OUT:-docs/store-assets/lilliput}"
mkdir -p "$OUT/readme"
# the game's screenshots are RGBA with an opaque alpha: saved as RGB
rgb() { python3 -c 'import sys; from PIL import Image; Image.open(sys.argv[1]).convert("RGB").save(sys.argv[2], optimize=True)' "$1" "$2"; }
rgb "$SHOTS/01-houses.png" "$OUT/01-houses.png"
rgb "$SHOTS/02-village.png" "$OUT/02-village.png"
rgb "$SHOTS/03-workshop_${GB_GALLERY_WORKSHOP:-00}.png" "$OUT/03-workshop.png"
rgb "$SHOTS/04-redstone_${GB_GALLERY_REDSTONE:-00}.png" "$OUT/04-redstone.png"
rgb "$SHOTS/05-boats.png" "$OUT/05-boats.png"
rgb "$SHOTS/06-farm.png" "$OUT/06-farm.png"
rgb "$SHOTS/07-liquids_${GB_GALLERY_LIQUIDS:-00}.png" "$OUT/07-liquids.png"
rgb "$SHOTS/08-builder_${GB_GALLERY_BUILDER:-00}.png" "$OUT/08-builder.png"
for n in 01-houses 03-workshop 04-redstone; do # 960 wide for the README
    python3 -c 'import sys; from PIL import Image; Image.open(sys.argv[1]).resize((960, 540), Image.LANCZOS).save(sys.argv[2], quality=88, optimize=True)' \
        "$OUT/$n.png" "$OUT/readme/$n.jpg"
done
ls -l "$OUT" "$OUT/readme" | awk '{print $5, $9}'
