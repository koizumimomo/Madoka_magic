// Render the 华彩乐章 wave cube face textures with a local checkout of patch-gg/pixelfx.
// Usage: node tools/render-idol-wave-cube.mjs <pixelfx checkout> [preview PNG]
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

if (!process.argv[2]) throw new Error("Provide the path to a PixelFX checkout.");
const upstream = resolve(process.argv[2]);
const fromUpstream = (path) => import(pathToFileURL(join(upstream, path)).href);
const { createFrame, composite, painterFor, hex } = await fromUpstream("src/core/index.js");
const { canvas, upscale } = await fromUpstream("tools/lib/fxlib.mjs");
const { encodePNG } = await fromUpstream("tools/lib/png.mjs");

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..", "src", "main", "resources", "assets", "madoka_magic");
const output = join(root, "textures", "entity");

const normal = {
    ink: hex("#1b0e18"), wine: hex("#3a182c"), roseDeep: hex("#a63a63"),
    rose: hex("#e56593"), blush: hex("#ffa3c2"), gold: hex("#ffd3a8"), cream: hex("#fff2f7"),
};
const witch = {
    ink: hex("#0b0712"), wine: hex("#1a0d29"), roseDeep: hex("#4a1c68"),
    rose: hex("#7a32a8"), blush: hex("#b36be0"), gold: hex("#d2b0ff"), cream: hex("#f4e6ff"),
};

function star4(p, x, y, radius, color) {
    p.poly([[x - radius, y], [x - radius * 0.34, y - radius * 0.34], [x, y - radius], [x + radius * 0.34, y - radius * 0.34],
        [x + radius, y], [x + radius * 0.34, y + radius * 0.34], [x, y + radius], [x - radius * 0.34, y + radius * 0.34]], color, 1);
}

function cubeFace(palette) {
    const side = 16;
    const frame = createFrame(side, side);
    const p = painterFor(frame).place(0, 0);
    const bands = [palette.cream, palette.cream, palette.gold, palette.gold, palette.gold,
        palette.gold, palette.blush, palette.blush, palette.blush, palette.blush,
        palette.rose, palette.rose, palette.rose, palette.roseDeep, palette.roseDeep, palette.roseDeep];
    for (let y = 0; y < side; y++) {
        for (let x = 0; x < side; x++) {
            let color = bands[y];
            // 斜向高光与底部暗角，让方块在光照下更有体积感
            if ((x + y) === 7 || (x + y) === 8) color = palette.gold;
            if (x >= 11 && y >= 11 && (x + y) >= 26) color = palette.roseDeep;
            if (x <= 4 && y <= 4 && (y - x) >= 2) color = palette.cream;
            p.px(x, y, color);
        }
    }
    // 外框
    for (let i = 0; i < side; i++) {
        p.px(i, 0, palette.cream);
        p.px(i, side - 1, palette.roseDeep);
        p.px(0, i, palette.cream);
        p.px(side - 1, i, palette.roseDeep);
    }
    // 内框与四角切角
    for (const [x, y] of [[0, 0], [15, 0], [0, 15], [15, 15]]) p.px(x, y, palette.ink);
    for (const [x, y] of [[1, 0], [0, 1], [14, 0], [15, 1], [0, 14], [1, 15], [15, 14], [14, 15]]) p.px(x, y, palette.wine);
    star4(p, 8, 8, 4.6, palette.roseDeep);
    star4(p, 8, 8, 3.2, palette.gold);
    star4(p, 8, 8, 2.1, palette.cream);
    p.px(8, 8, palette.cream);
    return composite(frame, new Uint8ClampedArray(side * side * 4), null);
}

mkdirSync(output, { recursive: true });
const faces = [
    ["idol_wave_cube.png", cubeFace(normal)],
    ["idol_witch_wave_cube.png", cubeFace(witch)],
];
for (const [name, rgba] of faces) writeFileSync(join(output, name), encodePNG(16, 16, rgba));

// 聚光灯光锥使用的纯白贴图：颜色与渐变由渲染时的顶点色控制。
const beam = createFrame(16, 16);
const beamPainter = painterFor(beam).place(0, 0);
for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) beamPainter.px(x, y, 0xffffffff);
writeFileSync(join(output, "idol_beam.png"), encodePNG(16, 16, composite(beam, new Uint8ClampedArray(16 * 16 * 4), null)));

if (process.argv[3]) {
    const preview = resolve(process.argv[3]);
    mkdirSync(dirname(preview), { recursive: true });
    const tile = 192;
    const img = canvas(tile * faces.length, tile, [44, 41, 48, 255]);
    faces.forEach(([, rgba], i) => img.paste(upscale(rgba, 16, 16, tile / 16), tile, tile, i * tile, 0));
    writeFileSync(preview, img.png());
}
console.log("Wrote idol wave cube textures.");
