// Render the idol music-player vinyl record sprite with the local PixelFX checkout.
// Usage: node render_record.mjs <pixelfx checkout> <output PNG> [preview PNG]
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { pathToFileURL } from "node:url";

const upstream = resolve(process.argv[2]);
const output = resolve(process.argv[3]);
const previewPath = process.argv[4] ? resolve(process.argv[4]) : null;
const fromUpstream = (path) => import(pathToFileURL(join(upstream, path)).href);
const { createFrame, composite, painterFor, hex, clamp, TAU } = await fromUpstream("src/core/index.js");
const { canvas, upscale } = await fromUpstream("tools/lib/fxlib.mjs");
const { encodePNG } = await fromUpstream("tools/lib/png.mjs");

const SIDE = 28;
const C = {
    ink: hex("#1b0e18"),
    wine: hex("#2a1226"),
    plum: hex("#45203c"),
    plumHi: hex("#5c2a4f"),
    plumLo: hex("#32162c"),
    roseDeep: hex("#a63a63"),
    rose: hex("#e56593"),
    blush: hex("#ffa3c2"),
    gold: hex("#ffd3a8"),
    cream: hex("#fff2f7"),
};

const frame = createFrame(SIDE, SIDE);
const p = painterFor(frame);

const cx = 13.5, cy = 13.5;

for (let y = 0; y < SIDE; y++) {
    for (let x = 0; x < SIDE; x++) {
        const dx = x + 0.5 - cx;
        const dy = y + 0.5 - cy;
        const r = Math.hypot(dx, dy);
        const ang = Math.atan2(dy, dx);
        if (r > 13.45) continue;

        // Outer pink rim: bright top-left, deep bottom-right.
        if (r > 12.25) {
            const lit = (-dx - dy) / (r * 1.414); // +1 at top-left, -1 at bottom-right
            const color = lit > 0.32 ? C.blush : lit > -0.28 ? C.rose : C.roseDeep;
            p.put(x, y, color);
            continue;
        }

        // Vinyl body with clean concentric grooves.
        let color = C.ink;
        if (r > 11.7) {
            color = C.wine;
        } else if (r > 6.2) {
            const grooves = [11.15, 9.95, 8.75, 7.55, 6.55];
            for (let i = 0; i < grooves.length; i++) {
                if (Math.abs(r - grooves[i]) < 0.46) {
                    color = i % 2 === 0 ? C.plum : C.plumLo;
                    break;
                }
            }
            // Diagonal glint across the grooves (top-left bright, bottom-right shadow).
            let da = ang + 2.35;
            while (da > Math.PI) da -= TAU;
            while (da < -Math.PI) da += TAU;
            if (Math.abs(da) < 0.20) {
                color = r > 9.0 ? C.plumHi : C.plum;
            }
            if (Math.abs(da) < 0.07 && r > 7.2 && r < 11.6) {
                color = r > 9.6 ? C.blush : C.plumHi;
            }
            let da2 = ang - 0.79;
            while (da2 > Math.PI) da2 -= TAU;
            while (da2 < -Math.PI) da2 += TAU;
            if (Math.abs(da2) < 0.15 && r > 6.4 && r < 11.4) {
                color = C.plumLo;
            }
        }

        // Center label.
        if (r <= 6.15) {
            if (r > 5.55) color = C.roseDeep;
            else if (r > 5.0) color = C.rose;
            else if (r > 4.5) color = C.roseDeep;
            else color = C.rose;
            // Small gold studs around the label.
            for (let i = 0; i < 4; i++) {
                const a = Math.PI / 4 + i * TAU / 4;
                if (Math.hypot(dx - Math.cos(a) * 3.7, dy - Math.sin(a) * 3.7) < 0.58) color = C.gold;
            }
            // Cream four-point star in the middle.
            const sx = Math.abs(dx), sy = Math.abs(dy);
            const star = Math.max(sx * 0.45 + sy, sy * 0.45 + sx);
            if (star < 2.35) color = C.cream;
            else if (star < 2.95) color = C.blush;
            // Spindle hole.
            if (Math.abs(dx) < 0.62 && Math.abs(dy) < 0.62) color = C.ink;
        }

        p.put(x, y, color);
    }
}

const rgba = composite(frame, new Uint8ClampedArray(SIDE * SIDE * 4), null);
mkdirSync(dirname(output), { recursive: true });
writeFileSync(output, encodePNG(SIDE, SIDE, rgba));

if (previewPath) {
    const scale = 10;
    const tile = SIDE * scale;
    const img = canvas(tile * 3 + 64, tile + 32, [36, 28, 48, 255]);
    img.paste(upscale(rgba, SIDE, SIDE, scale), tile, tile, 16, 16);
    const cream = canvas(tile, tile, [255, 243, 231, 255]);
    img.paste(cream, tile, tile, 32 + tile, 16);
    const rose = canvas(tile, tile, [229, 101, 147, 255]);
    img.paste(rose, tile, tile, 48 + tile * 2, 16);
    img.paste(upscale(rgba, SIDE, SIDE, scale), tile, tile, 32 + tile, 16);
    img.paste(upscale(rgba, SIDE, SIDE, scale), tile, tile, 48 + tile * 2, 16);
    writeFileSync(previewPath, img.png());
}
console.log("wrote", output);
