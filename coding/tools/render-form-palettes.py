"""Generate the classic themes' secondary (witch / half-witch) purple-black effect textures.

Reuses the existing light-tone particle textures and the atonement boss fx tiles so both
palette sets always share identical silhouettes. Run from the coding/ directory:
    python tools/render-form-palettes.py
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PARTICLE = ROOT / "src/main/resources/assets/madoka_magic/textures/particle"
DESCRIPTIONS = ROOT / "src/main/resources/assets/madoka_magic/particles"

TAKE_DARK = {
    (35, 21, 28): (14, 9, 24),
    (169, 86, 32): (58, 28, 92),
    (231, 167, 65): (120, 56, 180),
    (255, 230, 155): (204, 152, 246),
    (255, 249, 207): (244, 232, 255),
    (169, 144, 173): (154, 114, 210),
    (112, 82, 103): (72, 44, 112),
    (222, 133, 93): (158, 89, 236),
    (105, 46, 69): (68, 28, 108),
}

ATONEMENT_DARK = {
    (41, 58, 89): (20, 12, 38),
    (67, 89, 121): (42, 22, 74),
    (88, 123, 153): (76, 38, 126),
    (119, 164, 162): (104, 60, 154),
    (145, 186, 208): (150, 94, 214),
    (209, 233, 231): (222, 186, 252),
    (67, 107, 117): (60, 42, 110),
}


def recolor(image: Image.Image, mapping: dict) -> Image.Image:
    out = Image.new("RGBA", image.size)
    source = image.convert("RGBA")
    target = out.load()
    for y in range(source.height):
        for x in range(source.width):
            r, g, b, a = source.getpixel((x, y))
            if a == 0:
                continue
            mapped = mapping.get((r, g, b))
            if mapped is None:
                # Smooth fallback for any unlisted anti-aliased pixel.
                stops = sorted((sum(k) / 3.0, v) for k, v in mapping.items())
                level = (r + g + b) / 3.0
                low = min(stops, key=lambda item: abs(item[0] - level))[1]
                mapped = low
            target[x, y] = mapped + (a,)
    return out


def particle_json(name: str, textures: list[str]) -> None:
    import json
    (DESCRIPTIONS / f"{name}.json").write_text(
        json.dumps({"textures": textures}, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    # Take: dark recolors of the three honey / dandelion effects.
    take_dst = PARTICLE / "take_dark"
    take_dst.mkdir(parents=True, exist_ok=True)
    for source_name, particle_name in [
        ("honey_mote", "honey_mote_dark"),
        ("dandelion_seed", "dandelion_seed_dark"),
        ("honey_illusion", "honey_illusion_dark"),
    ]:
        source = Image.open(PARTICLE / "take" / f"{source_name}.png").convert("RGBA")
        recolor(source, TAKE_DARK).save(take_dst / f"{source_name}.png")
        particle_json(particle_name, [f"madoka_magic:take_dark/{source_name}"])

    # Atonement: split the boss fx sheet into reusable player-skill sprites, then make
    # the purple-black copies. Tile 3 is the eryngium flower; tile 0 is a crystal shard.
    fx = Image.open(PARTICLE / "atonement_fx.png").convert("RGBA")
    sprites = {"thorn": fx.crop((96, 0, 128, 32)), "blade": fx.crop((0, 0, 32, 32))}
    for folder, recolor_dark in [("atonement", False), ("atonement_dark", True)]:
        dst = PARTICLE / folder
        dst.mkdir(parents=True, exist_ok=True)
        for name, image in sprites.items():
            rendered = recolor(image, ATONEMENT_DARK) if recolor_dark else image
            rendered.save(dst / f"{name}.png")
            suffix = "_dark" if recolor_dark else ""
            particle_json(f"atonement_{name}{suffix}",
                          [f"madoka_magic:{folder}/{name}"])

    print("Wrote take_dark and atonement/atonement_dark particles.")


if __name__ == "__main__":
    main()
