# -*- coding: utf-8 -*-
import os
from PIL import Image, ImageDraw, ImageFilter

SRC = r"E:\dsh-home\workspaces\work\DevoteeofElysia\design\source"
PROJ = r"E:\dsh-home\workspaces\work\DevoteeofElysia"
OUT = os.path.join(PROJ, "app", "src", "main", "res", "drawable-nodpi")
PREV = os.path.join(PROJ, "design", "preview")
os.makedirs(OUT, exist_ok=True)
os.makedirs(PREV, exist_ok=True)


def cut_white(path, out_path, max_side=900, pad=14):
    im = Image.open(path).convert("RGBA")
    magic = (255, 0, 255, 255)
    for xy in [(0, 0), (im.width - 1, 0), (0, im.height - 1), (im.width - 1, im.height - 1)]:
        ImageDraw.floodfill(im, xy, magic, thresh=18)
    px = im.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            if px[x, y] == magic:
                px[x, y] = (0, 0, 0, 0)
    a = im.getchannel("A").filter(ImageFilter.MinFilter(3))
    im.putalpha(a)
    bbox = im.getbbox()
    if bbox:
        im = im.crop(bbox)
    nw, nh = im.size
    canvas = Image.new("RGBA", (nw + 2 * pad, nh + 2 * pad), (0, 0, 0, 0))
    canvas.paste(im, (pad, pad), im)
    im = canvas
    if max(im.size) > max_side:
        r = max_side / max(im.size)
        im = im.resize((int(im.width * r), int(im.height * r)), Image.LANCZOS)
    im.save(out_path, "WEBP", quality=90, method=6)
    return im


stickers = [
    ("08_st_praise.jpg", "sticker_praise"),
    ("09_st_kiss.jpg", "sticker_kiss"),
    ("10_st_flower.jpg", "sticker_flower"),
    ("11_st_surprise.jpg", "sticker_surprise"),
    ("12_st_hello.jpg", "sticker_hello"),
    ("13_st_listening.jpg", "sticker_listening"),
]
made = []
for f, name in stickers:
    im = cut_white(os.path.join(SRC, f), os.path.join(OUT, name + ".webp"), 820)
    made.append((name, im))
    print(name, im.size)

# contact sheet on pink to check the cut edges
sheet = Image.new("RGBA", (3 * 300, 2 * 300), (242, 167, 195, 255))
for i, (name, im) in enumerate(made):
    t = im.copy()
    t.thumbnail((280, 280), Image.LANCZOS)
    x = (i % 3) * 300 + (300 - t.width) // 2
    y = (i // 3) * 300 + (300 - t.height) // 2
    sheet.alpha_composite(t, (x, y))
sheet.convert("RGB").save(os.path.join(PREV, "stickers_sheet.jpg"), quality=90)

# splash
for f, name in [("01_splash_street.jpg", "splash_1"), ("02_splash_autumn.jpg", "splash_2")]:
    im = Image.open(os.path.join(SRC, f)).convert("RGB")
    im.save(os.path.join(OUT, name + ".webp"), "WEBP", quality=88, method=6)
    print(name, im.size)

# avatar crop candidates
av = Image.open(os.path.join(SRC, "14_avatar.jpg")).convert("RGB")
print("avatar src", av.size)
cands = {
    "av_a": (140, 110, 700, 670),
    "av_b": (100, 60, 740, 700),
    "av_c": (160, 160, 680, 680),
}
for k, box in cands.items():
    c = av.crop(box).resize((512, 512), Image.LANCZOS)
    c.save(os.path.join(PREV, k + ".jpg"), quality=90)
    print(k, box, c.size)

# Q images -> design/q (original, not in APK)
qdir = os.path.join(PROJ, "design", "q")
os.makedirs(qdir, exist_ok=True)
for f in ["03_q_cry.jpg", "04_q_angry.jpg", "05_q_smile.jpg", "06_q_happy.jpg", "07_q_surprise.jpg"]:
    Image.open(os.path.join(SRC, f)).save(os.path.join(qdir, f), quality=92)
print("done")
