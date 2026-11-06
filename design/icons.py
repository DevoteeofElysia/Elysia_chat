# -*- coding: utf-8 -*-
import os
from PIL import Image, ImageDraw

SRC = r"E:\dsh-home\workspaces\work\DevoteeofElysia\design\source"
PROJ = r"E:\dsh-home\workspaces\work\DevoteeofElysia"
RES = os.path.join(PROJ, "app", "src", "main", "res")

av = Image.open(os.path.join(SRC, "14_avatar.jpg")).convert("RGB")
# 收紧到脸部：源图 894x894，脸中心约 (378, 355)
BOX = (138, 118, 618, 598)
crop = av.crop(BOX).resize((512, 512), Image.LANCZOS)
crop.save(os.path.join(RES, "drawable-nodpi", "avatar.webp"), "WEBP", quality=90, method=6)
print("avatar", crop.size)


def circle(im, size, ring=None, ring_width=0):
    im = im.resize((size, size), Image.LANCZOS).convert("RGBA")
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    d.ellipse((0, 0, size - 1, size - 1), fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    if ring:
        d2 = ImageDraw.Draw(out)
        d2.ellipse((0, 0, size - 1, size - 1), outline=ring, width=ring_width)
    return out


creamy = (251, 243, 239, 255)
gold = (201, 162, 107, 255)

fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
face = circle(crop, 300, ring=creamy, ring_width=8)
fg.alpha_composite(face, ((432 - 300) // 2, (432 - 300) // 2))
fg.save(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_foreground.png"))

for name in ["ic_launcher.png", "ic_launcher_round.png"]:
    icon = Image.new("RGBA", (192, 192), creamy)
    face2 = circle(crop, 168, ring=gold, ring_width=4)
    icon.alpha_composite(face2, (12, 12))
    icon.save(os.path.join(RES, "mipmap-xxxhdpi", name))
print("icons done")
