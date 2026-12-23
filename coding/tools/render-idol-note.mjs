// Render the idol microphone's music-note projectile and burst sheets with a local PixelFX checkout.
// Usage: node tools/render-idol-note.mjs <pixelfx checkout>
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

if (!process.argv[2]) throw new Error("Provide the path to a PixelFX checkout.");
const upstream = resolve(process.argv[2]);
const fromUpstream = (path) => import(pathToFileURL(join(upstream, path)).href);
const { createFrame, composite, painterFor, hex, clamp, TAU } = await fromUpstream("src/core/index.js");
const { canvas } = await fromUpstream("tools/lib/fxlib.mjs");

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..", "src", "main", "resources", "assets", "madoka_magic");
const output = join(root, "textures", "entity");

const light = {
    deep: hex("#b83270"), main: hex("#ff6fae"), light: hex("#ffc2dd"),
    soft: hex("#ffe6f2"), white: hex("#fff9fd"), glow: hex("#ff8fc2"),
};
const dark = {
    deep: hex("#3a238f"), main: hex("#8d5bff"), light: hex("#56a6ff"),
    soft: hex("#c9b8ff"), white: hex("#eef3ff"), glow: hex("#7c6cff"),
};

function star4(p, x, y, radius, color, alpha) {
    p.poly([[x - radius, y], [x - radius * 0.26, y - radius * 0.26], [x, y - radius], [x + radius * 0.26, y - radius * 0.26],
        [x + radius, y], [x + radius * 0.26, y + radius * 0.26], [x, y + radius], [x - radius * 0.26, y + radius * 0.26]],
        color, alpha);
}

function noteHead(p, cx, cy, rx, ry, c, alpha) {
    p.ellipse(cx, cy, rx + 1.2, ry + 1.2, c.deep, alpha);
    p.ellipse(cx, cy, rx, ry, c.main, alpha);
    p.ellipse(cx - rx * 0.25, cy - ry * 0.25, rx * 0.45, ry * 0.35, c.white, alpha * 0.85);
}

// Flying note (32×32 tile, centered coordinates).
function drawNote(p, t, c) {
    const bob = Math.sin(t * TAU) * 0.8;
    const pulse = 0.5 + 0.5 * Math.sin(t * TAU);
    p.ellipse(0, 0, 10.5 + 1.2 * pulse, 10.5 + 1.2 * pulse, c.glow, 0.18 + 0.08 * pulse);
    p.ring(0, 0, 12.5 + 0.6 * pulse, 1, c.deep, 0.18 + 0.12 * (1 - t));
    // 八分音符：符头 + 符干 + 符尾
    const y = bob - 1;
    noteHead(p, -4.5, 4.5 + y, 4.8, 3.5, c, 1);
    p.poly([[-0.5, -8.5 + y], [3.1, -8.5 + y], [3.1, 4.5 + y], [-0.5, 4.5 + y]], c.deep, 1);
    p.poly([[0.1, -7.7 + y], [2.5, -7.7 + y], [2.5, 3.9 + y], [0.1, 3.9 + y]], c.main, 1);
    p.poly([[1.3, -7.4 + y], [2.0, -7.4 + y], [2.0, 3.5 + y], [1.3, 3.5 + y]], c.soft, 0.9);
    p.poly([[-0.5, -9.0 + y], [10.4, -6.0 + y], [9.6, 1.2 + y], [5.1, -1.0 + y], [7.0, -3.3 + y], [2.6, -4.3 + y], [2.6, -7.7 + y]], c.deep, 1);
    p.poly([[1.0, -8.0 + y], [9.1, -5.7 + y], [8.5, -0.6 + y], [5.4, -2.1 + y], [7.1, -4.1 + y], [3.6, -4.9 + y], [3.6, -7.0 + y]], c.light, 1);
    p.poly([[4.5, -7.3 + y], [8.5, -6.0 + y], [8.1, -3.4 + y], [6.7, -4.3 + y], [6.9, -5.5 + y], [4.5, -5.9 + y]], c.white, 0.8);
    // 环绕小星
    for (let i = 0; i < 4; i++) {
        const a = t * TAU + i * TAU / 4 + 0.4;
        const r = 12.5 + (i % 2) * 1.4;
        const alpha = 0.35 + 0.55 * (0.5 + 0.5 * Math.sin(t * TAU * 2 + i * 1.7));
        if (i % 2 === 0) star4(p, Math.cos(a) * r, Math.sin(a) * r, 2.4, i === 0 ? c.white : c.light, alpha);
        else p.dot(Math.cos(a) * r, Math.sin(a) * r, c.white, alpha);
    }
}

// Burst (64×64 tile, centered coordinates).
function drawBurst(p, t, c) {
    const fade = clamp((1 - t) * 1.55);
    const r = 6 + 23 * (1 - Math.pow(1 - t, 2));
    p.ring(0, 0, r, Math.max(1, 4.2 - 3.2 * t), c.main, fade);
    p.ring(0, 0, r * 0.72, Math.max(1, 2.6 - 2.0 * t), c.light, fade * 0.9);
    p.ring(0, 0, r * 0.45, 1, c.white, fade * 0.75);
    if (t < 0.32) {
        p.ellipse(0, 0, 11 * (1 - t * 2.2), 11 * (1 - t * 2.2), c.white, 0.55 * (1 - t / 0.32));
    }
    for (let i = 0; i < 8; i++) {
        const a = i * TAU / 8 + 0.35;
        const d = 7 + 22 * (1 - Math.pow(1 - t, 1.6)) + (i % 3) * 1.3;
        const x = Math.cos(a) * d, y = Math.sin(a) * d;
        const alpha = clamp((1 - t) * 1.8);
        if (i % 2 === 0) {
            noteHead(p, x - 0.8, y + 1.2, 2.2, 1.6, c, alpha);
            p.poly([[x, y - 3.8], [x + 1.5, y - 3.8], [x + 1.5, y + 1.2], [x, y + 1.2]], c.deep, alpha);
            p.poly([[x + 0.4, y - 3.4], [x + 1.1, y - 3.4], [x + 1.1, y + 0.8], [x + 0.4, y + 0.8]], c.light, alpha);
        } else {
            star4(p, x, y, 2.8, i % 4 === 1 ? c.light : c.white, alpha);
        }
    }
    for (let i = 0; i < 10; i++) {
        const a = -i * TAU / 10 + 0.9;
        const d = 5 + 26 * t + (i % 4) * 1.5;
        p.dot(Math.cos(a) * d, Math.sin(a) * d, i % 2 ? c.light : c.white, fade * 0.85);
    }
}

function frames(side, count, draw, palette) {
    return Array.from({ length: count }, (_, i) => {
        const frame = createFrame(side, side);
        const painter = painterFor(frame).place(side / 2, side / 2);
        draw(painter, count === 1 ? 0 : i / (count - 1), i, palette);
        return composite(frame, new Uint8ClampedArray(side * side * 4), null);
    });
}

function sheet(side, list) {
    const img = canvas(side * list.length, side, [0, 0, 0, 0]);
    list.forEach((rgba, i) => img.paste(rgba, side, side, i * side, 0));
    return img.png();
}

const noteCount = 4;
const burstCount = 8;
mkdirSync(output, { recursive: true });
for (const [name, c] of [["light", light], ["dark", dark]]) {
    const noteFrames = frames(32, noteCount, (p, t) => drawNote(p, t, c));
    writeFileSync(join(output, `idol_note_${name}.png`), sheet(32, noteFrames));
    const burstFrames = frames(64, burstCount, (p, t) => drawBurst(p, t, c));
    writeFileSync(join(output, `idol_note_burst_${name}.png`), sheet(64, burstFrames));
}
console.log("Wrote idol_note_light/dark and idol_note_burst_light/dark sheets.");
