# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""The module's square About image (art/ue_tile.png), named on the Module element of the buildFile (aboutImage, VASSAL
3.8.3+) and by the legacy About Screen: VASSAL's macOS Dock icon, its own About and the setup wizard's sidebar show it
(Mark, 22 Nov 2026: "the larger single box image makes more sense"). The base game box's title and art, framed on the
About page's navy, with a large "UE" below at the left. The lower right is left plain: VASSAL draws its own
badge there on the Dock tile. No logo of our own. The module's About page keeps its landscape picture (about.png).
    python3 tools/build_ue_tile.py <base box cover> <out.png> [crop]
crop: how much of the cover to show, as its height over its width from the top (default 0.74: the title and the
general's head on the CCA base box). GMT art: the cover and the result are git-ignored."""
import sys, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np

src, out = sys.argv[1], sys.argv[2]
crop = float(sys.argv[3]) if len(sys.argv) > 3 else 0.74
S, OUT = 1024, 512   # drawn at 1024, saved at 512 (the size VASSAL draws the Dock icon at)
NAVY, NAVY2, GOLD, CREAM = (16, 28, 64), (38, 58, 112), (217, 165, 32), (246, 236, 214)

px = np.zeros((S, S, 3), float)
for c in range(3): px[..., c] = np.linspace(NAVY2[c], NAVY[c], S)[:, None]
yy, xx = np.mgrid[0:S, 0:S]
px = np.clip(px + (np.exp(-(((xx - S / 2) / 420.0) ** 2 + ((yy - 330) / 330.0) ** 2)) * 38)[..., None], 0, 255)
bg = Image.fromarray(px.astype(np.uint8)).convert('RGBA')

# the cover, cropped from the top, 840 wide: a margin all round so the Dock's rounded corners never cut the title
im = Image.open(src).convert('RGBA')
cw = 840; ch = round(cw * crop)
art = im.crop((0, 0, im.width, round(im.width * crop))).resize((cw, ch), Image.LANCZOS)
ImageDraw.Draw(art).rectangle((0, 0, cw - 1, ch - 1), outline=(0, 0, 0, 160), width=2)
sh = Image.new('RGBA', art.size, (0, 0, 0, 0)); sh.putalpha(art.split()[3].point(lambda v: int(v * 0.55))); sh = sh.filter(ImageFilter.GaussianBlur(12))
x0, y0 = (S - cw) // 2, 92
bg.alpha_composite(sh, (x0 + 10, y0 + 14)); bg.alpha_composite(art, (x0, y0))

d = ImageDraw.Draw(bg)
def font(size):
    for f in ('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf', '/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf',
              '/System/Library/Fonts/Supplemental/Times New Roman Bold.ttf'):
        if os.path.exists(f): return ImageFont.truetype(f, size)
    return ImageFont.load_default()
y = y0 + ch + 36
d.line((92, y, S - 92, y), fill=GOLD, width=4)
# "UE", as tall as the band allows and clear of the Dock tile's rounded corner (Mark, 22 Nov 2026: words are
# meaningless at Dock size, "a symbolic representation is required or letter on just the one line"; "OK UE then")
f = font(250); bb = d.textbbox((0, 0), 'UE', font=f)
d.text((130 - bb[0], y + (S - 60 - y - (bb[3] - bb[1])) / 2 - bb[1] + 10), 'UE', font=f, fill=GOLD)
bg.convert('RGB').resize((OUT, OUT), Image.LANCZOS).save(out, optimize=True)
print('wrote', out, (OUT, OUT))
