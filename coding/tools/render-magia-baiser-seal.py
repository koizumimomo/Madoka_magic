"""Drawn contract seal for the maple-syrup easter-egg contract (Magia Baiser / 枫糖), 64x64 RGBA."""
from PIL import Image, ImageDraw

SIZE = 64
SCALE = 8
W = SIZE * SCALE

img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

def ell(cx, cy, rx, ry, fill, outline=None, width=0):
    box = [(cx - rx) * SCALE, (cy - ry) * SCALE, (cx + rx) * SCALE, (cy + ry) * SCALE]
    d.ellipse(box, fill=fill, outline=outline, width=int(round(width * SCALE)))

# Same seal placement as the four real contracts.
ell(34.5, 37.0, 8.0, 8.0, (52, 34, 33, 235))          # shadow
ell(34.2, 36.7, 7.0, 7.0, (146, 82, 34, 255))          # wax body (maple amber)
ell(34.2, 36.7, 5.5, 5.5, None, (255, 214, 146, 255), 0.7)  # rim

# Maple leaf rune centered at the seal.
cx, cy, s = 34.2, 36.7, 0.80
leaf = [(0, -4.6), (1.4, -2.0), (3.6, -2.6), (2.8, -0.2), (4.2, 1.6), (1.4, 1.4), (0.8, 3.4),
        (0, 2.6), (-0.8, 3.4), (-1.4, 1.4), (-4.2, 1.6), (-2.8, -0.2), (-3.6, -2.6), (-1.4, -2.0)]
pts = [((cx + x * s) * SCALE, (cy + y * s) * SCALE) for x, y in leaf]
w = int(round(1.0 * s * SCALE))
d.line(pts + [pts[0]], fill=(38, 20, 18, 235), width=w + int(round(0.9 * SCALE)), joint="curve")
d.line(pts + [pts[0]], fill=(255, 224, 150, 255), width=w, joint="curve")
d.line([(cx * SCALE, (cy + 0.2 * s) * SCALE), (cx * SCALE, (cy + 3.8 * s) * SCALE)],
       fill=(255, 224, 150, 255), width=w)
d.line([(cx * SCALE, (cy - 1.2 * s) * SCALE), (cx * SCALE, (cy + 1.0 * s) * SCALE)],
       fill=(255, 224, 150, 255), width=w)

img.resize((SIZE, SIZE), Image.LANCZOS).save(
    __file__.rsplit("tools", 1)[0] + "src/main/resources/assets/madoka_magic/textures/item/contract_seal/magia_baiser.png")
print("saved contract_seal/magia_baiser.png")
