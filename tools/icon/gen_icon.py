"""CookinStash icon: flat fried egg with a subtle crisp. Writes SVGs, previews, Play PNG and Android VectorDrawables."""
import re, sys
from pathlib import Path
OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "out"); OUT.mkdir(exist_ok=True)

EGG = ("M50,30 C58,28 63,33 70,34 C78,35 82,42 80,50 C79,55 82,60 80,66 "
       "C77,75 68,79 60,78 C54,77 50,81 43,79 C35,77 30,71 30,63 "
       "C30,58 27,53 29,47 C31,38 41,32 50,30 Z")
BASIL, CREAM, HONEY, RING, HILITE = "#1E5E46", "#FBEED3", "#F5B83D", "#F3D99F", "#FFF1CF"
CRISP_DEEP, CRISP_GOLD = "#B8712A", "#DDA04F"
ART_SCALE = 0.8
# crisp: ~15% thinner than the first subtle version
CRISP = [(CRISP_DEEP, 1.35, 1.85, 1.038), (CRISP_GOLD, 0.68, 0.94, 1.019)]
YOLK = (55, 54)

# ── geometry helpers: sample the cubic path to get the real bounding box ─────
def cubic_points(d):
    nums = list(map(float, re.findall(r"-?\d+\.?\d*", d)))
    x0, y0 = nums[0], nums[1]; pts = [(x0, y0)]; i = 2
    while i + 5 < len(nums) + 1 and i + 5 <= len(nums) - 1 + 1:
        c = nums[i:i+6]
        if len(c) < 6: break
        for t in [k / 20 for k in range(1, 21)]:
            mt = 1 - t
            pts.append((mt**3*x0 + 3*mt*mt*t*c[0] + 3*mt*t*t*c[2] + t**3*c[4],
                        mt**3*y0 + 3*mt*mt*t*c[1] + 3*mt*t*t*c[3] + t**3*c[5]))
        x0, y0 = c[4], c[5]; i += 6
    return pts
def xform(pts, dx, dy, s, cx=54, cy=55):
    return [((x - cx) * s + cx + dx, (y - cy) * s + cy + dy) for x, y in pts]
egg_pts = cubic_points(EGG)
all_pts = egg_pts + sum((xform(egg_pts, dx, dy, s) for _, dx, dy, s in CRISP), [])
xs, ys = [p[0] for p in all_pts], [p[1] for p in all_pts]
MX, MY = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2   # centre of egg+crisp
# Apple: keep primary content centred -> put the egg+crisp bounding-box centre exactly on 54,54
GROUP = f"translate(54 54) scale({ART_SCALE}) translate({-MX:.3f} {-MY:.3f})"
W, H = (max(xs) - min(xs)) * ART_SCALE, (max(ys) - min(ys)) * ART_SCALE

def art():
    s = "".join(f'<path d="{EGG}" fill="{c}" transform="translate({54+dx} {55+dy}) scale({sc}) translate(-54 -55)"/>'
                for c, dx, dy, sc in CRISP)
    s += f'<path d="{EGG}" fill="{CREAM}"/>'
    s += f'<circle cx="{YOLK[0]}" cy="{YOLK[1]}" r="13" fill="{RING}"/><circle cx="{YOLK[0]}" cy="{YOLK[1]}" r="11" fill="{HONEY}"/>'
    # smooth rounded highlight arc on the yolk
    s += f'<path d="M48.8,53 A6.5,6.5 0 0,1 53,47.6" fill="none" stroke="{HILITE}" stroke-width="2.4" stroke-linecap="round"/>'
    return f'<g transform="{GROUP}">{s}</g>'
FULL = f'<rect width="108" height="108" fill="{BASIL}"/>{art()}'
SQ = "M54 18 C84 18 90 24 90 54 C90 84 84 90 54 90 C24 90 18 84 18 54 C18 24 24 18 54 18 Z"

(OUT / "cookinstash-icon.svg").write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">'
    f'<defs><clipPath id="m"><path d="{SQ}"/></clipPath></defs><g clip-path="url(#m)">{FULL}</g></svg>\n')
(OUT / "cookinstash-adaptive-108.svg").write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 108 108">{FULL}</svg>\n')
# Google Play: 512x512 full square, no rounded corners, no shadow (Play masks it itself)
(OUT / "play-store-512.svg").write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">{FULL}</svg>\n')

# ── preview sheet with safe zone overlay ─────────────────────────────────────
masks = {"squircle": f'<path d="{SQ}"/>', "circle": '<circle cx="54" cy="54" r="36"/>',
         "rounded square": '<rect x="18" y="18" width="72" height="72" rx="16"/>'}
def tile(i, shape, x, y, size, guide=False):
    k = size / 72
    g = ('<circle cx="54" cy="54" r="33" fill="none" stroke="#FF4D6D" stroke-width=".5" stroke-dasharray="1.5 1.5"/>'
         '<path d="M54 18 V90 M18 54 H90" stroke="#FF4D6D" stroke-width=".3" stroke-dasharray="1 1.5"/>') if guide else ""
    return (f'<g transform="translate({x},{y}) scale({k}) translate(-18,-18)"><clipPath id="c{i}">{shape}</clipPath>'
            f'<g clip-path="url(#c{i})">{FULL}{g}</g></g>')
out = []
for j, (n, s) in enumerate(masks.items()):
    out.append(tile(j, s, 40 + j * 300, 40, 250))
    out.append(f'<text x="{165+j*300}" y="320" font-family="sans-serif" font-size="19" fill="#555" text-anchor="middle">{n}</text>')
out.append(tile("g", masks["squircle"], 940, 40, 250, guide=True))
out.append('<text x="1065" y="320" font-family="sans-serif" font-size="19" fill="#555" text-anchor="middle">centre + safe zone</text>')
out.append('<text x="40" y="400" font-family="sans-serif" font-size="19" fill="#555">home-screen sizes:</text>')
for j, sz in enumerate([96, 72, 56, 48, 36]):
    out.append(tile(f"s{j}", masks["squircle"], 220 + j * 120, 395 - sz // 2, sz))
(OUT / "preview.svg").write_text('<svg xmlns="http://www.w3.org/2000/svg" width="1240" height="470">'
                                 '<rect width="1240" height="470" fill="#F2EFE8"/>' + "".join(out) + "</svg>")

# ── Android adaptive icon (VectorDrawable) ───────────────────────────────────
def vd(body):
    return ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n    android:viewportWidth="108" android:viewportHeight="108">\n'
            + body + "</vector>\n")
def vgroup(dx, dy, s, inner, ind="        "):   # translate(54+dx,55+dy) scale(s) translate(-54,-55)
    return (f'{ind}<group android:pivotX="54" android:pivotY="55" android:scaleX="{s}" android:scaleY="{s}"'
            f' android:translateX="{dx}" android:translateY="{dy}">\n{ind}    {inner}\n{ind}</group>\n')
def circle(cx, cy, r):
    return f"M{cx-r},{cy} a{r},{r} 0 1,0 {2*r},0 a{r},{r} 0 1,0 {-2*r},0 Z"
outer = (f'    <group android:pivotX="{MX:.3f}" android:pivotY="{MY:.3f}" android:scaleX="{ART_SCALE}" android:scaleY="{ART_SCALE}"'
         f' android:translateX="{54-MX:.3f}" android:translateY="{54-MY:.3f}">\n')
fg = outer + "        <!-- crisp (two flat steps, bottom-right) -->\n"
for c, dx, dy, s in CRISP:
    fg += vgroup(dx, dy, s, f'<path android:pathData="{EGG}" android:fillColor="{c}"/>')
fg += ("        <!-- egg white -->\n"
       f'        <path android:pathData="{EGG}" android:fillColor="{CREAM}"/>\n'
       "        <!-- yolk -->\n"
       f'        <path android:pathData="{circle(*YOLK, 13)}" android:fillColor="{RING}"/>\n'
       f'        <path android:pathData="{circle(*YOLK, 11)}" android:fillColor="{HONEY}"/>\n'
       f'        <path android:pathData="M48.8,53 A6.5,6.5 0 0,1 53,47.6" android:strokeColor="{HILITE}" android:strokeWidth="2.4" android:strokeLineCap="round"/>\n'
       "    </group>\n")
(OUT / "ic_launcher_foreground.xml").write_text(vd(fg))
(OUT / "ic_launcher_background.xml").write_text(vd(f'    <path android:pathData="M0,0h108v108h-108z" android:fillColor="{BASIL}"/>\n'))
# themed icon (Android 13+): egg silhouette with the yolk cut out, so it stays recognisable in one colour
mono = outer + (f'        <path android:fillType="evenOdd" android:fillColor="#FFFFFFFF"\n'
                f'            android:pathData="{EGG} {circle(*YOLK, 11)}"/>\n'
                f'        <path android:pathData="{circle(*YOLK, 8.5)}" android:fillColor="#FFFFFFFF"/>\n    </group>\n')
(OUT / "ic_launcher_monochrome.xml").write_text(vd(mono))
print(f"egg+crisp centre before: ({MX:.2f},{MY:.2f}) -> now (54,54); art size {W:.1f}x{H:.1f} of 108; "
      f"fits 66dp safe circle: {max(((x-MX)**2+(y-MY)**2)**.5 for x,y in all_pts)*ART_SCALE:.1f} <= 33")
