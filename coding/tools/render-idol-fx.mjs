// Render the Forge particle frames with a local checkout of patch-gg/pixelfx.
// Usage: node tools/render-idol-fx.mjs <pixelfx checkout> [preview PNG]
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

if (!process.argv[2]) throw new Error("Provide the path to a PixelFX checkout.");
const upstream = resolve(process.argv[2]);
const fromUpstream = (path) => import(pathToFileURL(join(upstream, path)).href);
const { createFrame, composite, painterFor, hex, ease, clamp, Rng, TAU } = await fromUpstream("src/core/index.js");
const { canvas, upscale } = await fromUpstream("tools/lib/fxlib.mjs");
const { encodePNG } = await fromUpstream("tools/lib/png.mjs");
const root = resolve(dirname(fileURLToPath(import.meta.url)), "..", "src", "main", "resources", "assets", "madoka_magic");
const textureRoot = join(root, "textures", "particle", "idol");
const descriptions = join(root, "particles");
const effects = new Map();

const normalPalette = {
    ink: hex("#1b0e18"), wine: hex("#3a182c"), plum: hex("#6e2749"), roseDeep: hex("#a63a63"),
    rose: hex("#e56593"), blush: hex("#ffa3c2"), gold: hex("#ffd3a8"), cream: hex("#fff2f7"),
};
const witchPalette = {
    ink: hex("#0b0712"), wine: hex("#1a0d29"), plum: hex("#2e1240"), roseDeep: hex("#4a1c68"),
    rose: hex("#7a32a8"), blush: hex("#b36be0"), gold: hex("#d2b0ff"), cream: hex("#f4e6ff"),
};
const halfWitchPalette = {
    ink: hex("#160b26"), wine: hex("#261243"), plum: hex("#3e1d6b"), roseDeep: hex("#5b2b9a"),
    rose: hex("#8a4fd0"), blush: hex("#b98af0"), gold: hex("#e0c4ff"), cream: hex("#f6ecff"),
};

function paint(id, side, count, draw, seamless = false) {
    const frames = Array.from({ length: count }, (_, i) => {
        const frame = createFrame(side, side);
        const painter = painterFor(frame).place(side / 2, side / 2);
        draw(painter, seamless ? i / count : i / (count - 1), i);
        return composite(frame, new Uint8ClampedArray(side * side * 4), null);
    });
    effects.set(id, { side, frames });
}

function star4(p, x, y, radius, color, alpha) {
    p.poly([[x - radius, y], [x - radius * 0.26, y - radius * 0.26], [x, y - radius], [x + radius * 0.26, y - radius * 0.26],
        [x + radius, y], [x + radius * 0.26, y + radius * 0.26], [x, y + radius], [x - radius * 0.26, y + radius * 0.26]],
        color, alpha);
}

function star8(p, x, y, outer, inner, rot, color, alpha) {
    const pts = [];
    for (let i = 0; i < 8; i++) {
        const a = rot + i * TAU / 8;
        pts.push([x + Math.cos(a) * outer, y + Math.sin(a) * outer]);
        const b = a + TAU / 16;
        pts.push([x + Math.cos(b) * inner, y + Math.sin(b) * inner]);
    }
    p.poly(pts, color, alpha);
}

function star(p, x, y, outer, inner, points, rot, color, alpha) {
    const pts = [];
    for (let i = 0; i < points * 2; i++) {
        const radius = i % 2 === 0 ? outer : inner;
        const angle = rot + i * Math.PI / points - Math.PI / 2;
        pts.push([x + Math.cos(angle) * radius, y + Math.sin(angle) * radius]);
    }
    p.poly(pts, color, alpha);
}

function cross(p, x, y, radius, color, alpha) {
    star4(p, x, y, radius, color, alpha);
}

// 聚光灯：顶部落下的光束与舞台光环，短暂地亮起后收束消失（施放瞬间）。
function spotlightCast(p, t, c) {
    const open = ease.outExpo(clamp(t * 3.0 + 0.05));
    const fade = clamp((1 - t) * 2.7);
    if (fade <= 0) return;
    const topY = -28, baseY = 15;
    const baseW = 4 + 18 * open;
    const topW = 1.2 + 2.2 * open;
    p.poly([[-topW, topY], [topW, topY], [baseW + 3, baseY], [-(baseW + 3), baseY]], c.roseDeep, fade * 0.32);
    p.poly([[-topW, topY], [topW, topY], [baseW, baseY], [-baseW, baseY]], c.gold, fade * 0.42);
    p.poly([[-topW * 0.55, topY], [topW * 0.55, topY], [baseW * 0.5, baseY], [-baseW * 0.5, baseY]], c.cream, fade * 0.5);
    star4(p, 0, topY - 2, 4.4, c.gold, fade);
    p.dot(0, topY - 2, c.cream, fade);
    const ringR = 7 + 11 * open;
    p.ellipse(0, baseY, ringR + 2, (ringR + 2) * 0.32, c.wine, fade * 0.55);
    p.ring(0, baseY, ringR, 2, c.gold, fade * 0.9);
    p.ring(0, baseY, ringR - 3, 1, c.blush, fade * 0.75);
    p.ellipse(0, baseY, ringR * 0.72, ringR * 0.22, c.rose, fade * 0.35);
    star4(p, 0, 2, 9 * open * fade, c.cream, fade);
    star4(p, 0, 2, 5 * open * fade, c.gold, fade);
    for (let i = 0; i < 7; i++) {
        const a = i * TAU / 7 + 0.4;
        const r = 12 + (4 + i % 3) * open + 3 * t;
        const x = Math.cos(a) * r, y = baseY - 4 + Math.sin(a) * r * 0.45 - 8 * t;
        p.dot(x, y, i % 2 ? c.cream : c.gold, fade * clamp(1 - t * 1.2) * 0.9);
    }
    for (let i = 0; i < 5; i++) {
        const x = -baseW * 0.7 + (i * 2.3 * baseW) / 5;
        const y = -22 + ((t * 3 + i * 0.37) % 1) * 32;
        p.dot(x + Math.sin(t * TAU + i) * 2, y, c.gold, fade * 0.8);
    }
}

// 持续的头顶聚光灯光柱：常亮的锥形光束，缓慢呼吸（循环帧）。
function spotlightLoop(p, t, c) {
    const pulse = 0.92 + 0.08 * Math.sin(t * TAU);
    const topY = -31, baseY = 31;
    const topW = 2.2, baseW = 24 * pulse;
    p.poly([[-topW, topY], [topW, topY], [baseW + 3, baseY], [-(baseW + 3), baseY]], c.roseDeep, 0.26);
    p.poly([[-topW, topY], [topW, topY], [baseW, baseY], [-baseW, baseY]], c.gold, 0.34);
    p.poly([[-topW * 0.55, topY], [topW * 0.55, topY], [baseW * 0.5, baseY], [-baseW * 0.5, baseY]], c.cream, 0.40);
    p.line(-4, topY + 5, -baseW * 0.7, baseY - 2, c.blush, 0.38);
    p.line(4, topY + 5, baseW * 0.7, baseY - 2, c.blush, 0.38);
    star4(p, 0, topY + 3, 3.8, c.gold, 0.95);
    p.dot(0, topY + 3, c.cream, 0.95);
    for (let i = 0; i < 10; i++) {
        const f = (t + i * 0.37) % 1;
        const y = topY + 5 + f * (baseY - topY - 8);
        const half = topW + (baseW - topW) * f;
        const x = (i % 2 ? 1 : -1) * half * (0.22 + 0.5 * ((i * 0.618 + 0.2) % 1)) + Math.sin((t + i) * TAU) * 1.4;
        p.dot(x, y, i % 3 === 0 ? c.cream : c.gold, 0.85 * (0.45 + 0.55 * Math.sin(f * Math.PI)));
    }
}

// 脚下一圈的聚光灯地面光圈：俯视圆环，外圈旋转，循环帧。
function spotlightRing(p, t, c) {
    const pulse = 0.93 + 0.07 * Math.sin(t * TAU);
    const r = 24 * pulse;
    const rot = t * TAU;
    p.ring(0, 0, r, 3, c.gold, 0.92);
    p.ring(0, 0, r - 4, 1, c.blush, 0.78);
    p.ring(0, 0, 13, 2, c.rose, 0.55);
    p.ring(0, 0, 7, 1, c.roseDeep, 0.7);
    p.arc(0, 0, r - 8, 2, rot, rot + 1.35, c.cream, 0.9);
    p.arc(0, 0, r - 8, 2, rot + Math.PI, rot + Math.PI + 1.35, c.cream, 0.9);
    p.arc(0, 0, r - 8, 2, rot + Math.PI * 0.5, rot + Math.PI * 0.5 + 0.55, c.blush, 0.8);
    p.arc(0, 0, r - 8, 2, rot + Math.PI * 1.5, rot + Math.PI * 1.5 + 0.55, c.blush, 0.8);
    p.arc(0, 0, 9, 1.5, -rot * 2, -rot * 2 + 1.9, c.gold, 0.8);
    p.arc(0, 0, 9, 1.5, Math.PI - rot * 2, Math.PI - rot * 2 + 1.9, c.blush, 0.8);
    star4(p, 0, 0, 5 + 1.4 * pulse, c.gold, 0.9);
    p.dot(0, 0, c.cream, 0.95);
    for (let i = 0; i < 8; i++) {
        const a = rot + i * TAU / 8;
        p.dot(Math.cos(a) * (r + 2), Math.sin(a) * (r + 2), i % 2 ? c.cream : c.gold, 0.8);
    }
}

// 目光标记常亮：眼睛保持睁开，外圈弧线持续旋转（循环帧）。
function markLoop(p, t, c) {
    const rot = t * TAU;
    p.ring(0, 0, 21, 1, c.roseDeep, 0.55);
    p.arc(0, 0, 21, 3, rot, rot + 1.35, c.gold, 0.95);
    p.arc(0, 0, 21, 3, rot + Math.PI, rot + Math.PI + 1.35, c.blush, 0.9);
    p.arc(0, 0, 25, 1, -rot * 0.7, -rot * 0.7 + 1.1, c.rose, 0.72);
    p.arc(0, 0, 25, 1, Math.PI - rot * 0.7, Math.PI - rot * 0.7 + 1.1, c.rose, 0.72);
    const ew = 13.5, eh = 8.0;
    p.poly([[-ew, 0], [-ew * 0.55, -eh], [0, -eh * 1.15], [ew * 0.55, -eh], [ew, 0],
        [ew * 0.55, eh], [0, eh * 1.15], [-ew * 0.55, eh]], c.ink, 0.96);
    p.poly([[-ew + 1.5, 0], [-ew * 0.5 + 1, -eh + 1.2], [0, -eh * 1.05 + 1], [ew * 0.5 - 1, -eh + 1.2], [ew - 1.5, 0],
        [ew * 0.5 - 1, eh - 1.2], [0, eh * 1.05 - 1], [-ew * 0.5 + 1, eh - 1.2]], c.roseDeep, 1);
    p.poly([[-ew + 3, 0], [-ew * 0.45 + 2, -eh + 2.6], [0, -eh * 0.9 + 2.2], [ew * 0.45 - 2, -eh + 2.6], [ew - 3, 0],
        [ew * 0.45 - 2, eh - 2.6], [0, eh * 0.9 - 2.2], [-ew * 0.45 + 2, eh - 2.6]], c.rose, 0.9);
    p.circle(0, 0, 5.8, c.gold, 1);
    p.circle(0, 0, 4.1, c.cream, 1);
    star4(p, 0, 0, 5.9, c.ink, 1);
    p.dot(0, 0, c.cream, 0.95);
    for (let i = 0; i < 4; i++) {
        const a = i * TAU / 4 + Math.PI / 4 + rot * 0.25;
        p.line(Math.cos(a) * 16, Math.sin(a) * 12, Math.cos(a) * 22, Math.sin(a) * 16.5, c.gold, 0.85);
    }
    for (const x of [-5, 0, 5]) p.line(x, -eh - 6, x * 1.25, -eh - 10 - (x === 0 ? 2 : 0), c.gold, 0.9);
    p.dot(ew * 0.72, -eh * 0.55, c.cream, 0.7 + 0.3 * Math.sin(rot));
}

// 目光消散：视线断开后眼睛与光环收缩淡出（一次性 12 帧）。
function markFade(p, t, c) {
    const alpha = Math.pow(1 - t, 0.75);
    const open = ease.outExpo(clamp(t * 2.8 + 0.1));
    const r = 14 + t * 7;
    const rot = t * 1.6;
    p.arc(0, 0, r, 2, rot, rot + 1.9, c.gold, alpha * 0.85);
    p.arc(0, 0, r, 2, rot + Math.PI, rot + Math.PI + 1.9, c.blush, alpha * 0.8);
    p.arc(0, 0, r + 4, 1, -rot, -rot + 1.2, c.rose, alpha * 0.65);
    p.arc(0, 0, r + 4, 1, Math.PI - rot, Math.PI - rot + 1.2, c.rose, alpha * 0.65);
    const ew = 12.5 + 2 * open, eh = 7.4 * open;
    p.ring(0, 0, r + 8, 1, c.roseDeep, alpha * 0.4);
    p.poly([[-ew, 0], [-ew * 0.55, -eh], [0, -eh * 1.15], [ew * 0.55, -eh], [ew, 0],
        [ew * 0.55, eh], [0, eh * 1.15], [-ew * 0.55, eh]], c.ink, alpha * 0.95);
    p.poly([[-ew + 1.5, 0], [-ew * 0.5 + 1, -eh + 1.2], [0, -eh * 1.05 + 1], [ew * 0.5 - 1, -eh + 1.2], [ew - 1.5, 0],
        [ew * 0.5 - 1, eh - 1.2], [0, eh * 1.05 - 1], [-ew * 0.5 + 1, eh - 1.2]], c.roseDeep, alpha);
    p.poly([[-ew + 3, 0], [-ew * 0.45 + 2, -eh + 2.6], [0, -eh * 0.9 + 2.2], [ew * 0.45 - 2, -eh + 2.6], [ew - 3, 0],
        [ew * 0.45 - 2, eh - 2.6], [0, eh * 0.9 - 2.2], [-ew * 0.45 + 2, eh - 2.6]], c.rose, alpha * 0.85);
    p.circle(0, 0, 5.2 * open, c.gold, alpha);
    p.circle(0, 0, 3.6 * open, c.cream, alpha);
    star4(p, 0, 0, 5.4 * open, c.ink, alpha);
    p.dot(0, 0, c.cream, alpha * (0.5 + 0.5 * (1 - t)));
    for (let i = 0; i < 4; i++) {
        const a = i * TAU / 4 + Math.PI / 4 + rot * 0.4;
        p.line(Math.cos(a) * (r - 2), Math.sin(a) * (r - 2) * 0.75,
            Math.cos(a) * (r + 4), Math.sin(a) * (r + 4) * 0.75, c.gold, alpha * 0.8);
    }
    for (const x of [-5, 0, 5]) p.line(x, -eh - 6, x * 1.25, -eh - 10 - (x === 0 ? 2 : 0), c.gold, alpha * 0.85);
}

// 喝彩：向上闪起的四芒星与环绕的糖星。
function applause(p, t, c) {
    const fade = clamp(t * 8) * clamp((1 - t) * 2.4);
    const r = 2.5 + 6.5 * ease.outCubic(clamp(t * 1.3));
    const rot = t * 1.2;
    p.ring(0, 0, r + 4, 1, c.rose, fade * 0.6);
    star4(p, 0, 0, r, c.gold, fade);
    star4(p, 0, 0, r * 0.6, c.cream, fade);
    p.dot(0, 0, c.cream, fade);
    for (let i = 0; i < 4; i++) {
        const a = rot + i * TAU / 4 + 0.6;
        const rr = r + 5 + 2 * Math.sin(t * Math.PI);
        p.dot(Math.cos(a) * rr, Math.sin(a) * rr, i % 2 ? c.blush : c.cream, fade * 0.9);
    }
}

// 玫瑰花瓣：翻面飘动的小花瓣。
function petal(p, t, c) {
    const flutter = Math.cos(t * TAU);
    const width = 2.4 + 2.2 * Math.abs(flutter);
    const tilt = Math.sin(t * TAU) * 1.6;
    p.poly([[-width, -2 + tilt], [-width * 0.45, -5 - tilt * 0.4], [width, -2 - tilt], [width * 0.55, 2 + tilt * 0.3], [0, 5]], c.ink, 1);
    p.poly([[-width + 1, -2 + tilt], [-width * 0.35, -4 - tilt * 0.4], [width - 1, -2 - tilt], [0, 3 + tilt * 0.2]], c.rose, 1);
    p.poly([[-width * 0.5, -1.5 + tilt], [-width * 0.2, -3 - tilt * 0.3], [width * 0.45, -1.5 - tilt], [0, 1.2]], c.blush, 1);
    p.line(-width * 0.2, -3, 0, 1, c.cream, 0.85);
    p.dot(width * 0.3, 2.5 - tilt, c.roseDeep, 0.9);
}

const petals = Array.from({ length: 18 }, (_, i) => {
    const random = new Rng(120 + i);
    return { angle: random.range(0, TAU), speed: random.range(26, 50), size: random.range(1.6, 3.8),
        spin: random.range(-4, 4), fall: random.range(6, 22), delay: random.range(0, 0.2) };
});

function curtainPanel(p, side, edge, alpha, t, c) {
    const xEdge = side * edge;
    const outer = side * 64;
    const wave = 4 * Math.sin(t * TAU + side);
    p.poly([[outer, -58], [xEdge + side * 6, -58], [xEdge + side * 2 + wave, -30], [xEdge - side * 4, 0],
        [xEdge + side * 3 - wave, 28], [xEdge - side * 2, 58], [outer, 58]], c.wine, alpha * 0.95);
    p.poly([[outer, -50], [xEdge + side * 22, -50], [xEdge + side * 16, -20], [xEdge + side * 24, 8],
        [xEdge + side * 15, 40], [outer, 50]], c.roseDeep, alpha * 0.9);
    p.poly([[outer - side * 6, -46], [xEdge + side * 30, -46], [xEdge + side * 26, -16], [xEdge + side * 32, 12],
        [xEdge + side * 24, 42], [outer - side * 6, 46]], c.rose, alpha * 0.55);
    p.polyline([[xEdge + side * 6, -58], [xEdge + side * 2 + wave, -30], [xEdge - side * 4, 0],
        [xEdge + side * 3 - wave, 28], [xEdge - side * 2, 58]], c.gold, alpha);
    p.polyline([[xEdge + side * 10, -56], [xEdge + side * 6 + wave, -28], [xEdge, 0],
        [xEdge + side * 7 - wave, 26], [xEdge + side * 2, 56]], c.cream, alpha * 0.6);
    for (const [yy, xx] of [[-44, 5], [-22, 3], [0, -4], [22, 2], [44, -2]]) {
        p.dot(xEdge + side * xx, yy, c.cream, alpha * 0.9);
    }
}

function valance(p, alpha, c) {
    p.rect(-64, -64, 128, 14, c.wine, alpha * 0.95);
    for (let i = 0; i < 8; i++) {
        const cx = -56 + i * 16;
        p.poly([[cx - 8, -50], [cx - 4, -43], [cx, -41], [cx + 4, -43], [cx + 8, -50]], c.roseDeep, alpha);
        p.line(cx - 8, -49, cx + 8, -49, c.gold, alpha);
    }
    p.line(-64, -50, 64, -50, c.gold, alpha);
}

// 终章：贴地扩散的放射星芒与圆环，不带矩形幕布边框。
function finale(p, t, c) {
    const fade = clamp((1 - t) * 2.8) * clamp(t * 12);
    if (fade <= 0) return;
    const burst = ease.outExpo(clamp(t * 2.1));
    const ring = ease.outCubic(clamp(t * 1.35));
    const spin = t * 0.55;
    for (let i = 0; i < 16; i++) {
        const a = spin + i * TAU / 16;
        const len = (10 + 46 * burst) * (i % 2 === 0 ? 1.0 : 0.62);
        const width = 0.07 + 0.05 * burst;
        p.poly([[Math.cos(a - width) * 4, Math.sin(a - width) * 4],
            [Math.cos(a) * len, Math.sin(a) * len],
            [Math.cos(a + width) * 4, Math.sin(a + width) * 4]],
            i % 4 === 0 ? c.cream : i % 2 === 0 ? c.gold : c.blush, fade * (i % 2 === 0 ? 0.9 : 0.6));
    }
    p.ring(0, 0, 14 + 38 * ring, 3, c.rose, fade * 0.85);
    p.ring(0, 0, 10 + 34 * ring, 2, c.gold, fade * 0.9);
    p.ring(0, 0, 6 + 21 * ring, 1, c.cream, fade * 0.75);
    p.circle(0, 0, 22 * burst, c.roseDeep, fade * 0.32);
    p.circle(0, 0, 14 * burst, c.rose, fade * 0.36);
    p.circle(0, 0, 7 * burst, c.blush, fade * 0.4);
    star8(p, 0, 0, 33 * burst, 15 * burst, spin * 0.3, c.gold, fade * 0.7);
    star8(p, 0, 0, 25 * burst, 11 * burst, spin * 0.3, c.cream, fade * 0.85);
    star4(p, 0, 0, 19 * burst, c.cream, fade);
    p.dot(0, 0, c.cream, fade);
    for (let i = 0; i < 16; i++) {
        const a = -spin * 0.8 + i * TAU / 16;
        const r = (22 + 30 * burst) * (i % 2 ? 0.86 : 1.0);
        p.dot(Math.cos(a) * r, Math.sin(a) * r, i % 2 ? c.blush : c.cream, fade * 0.85);
    }
    for (let i = 0; i < 8; i++) {
        const a = spin * 0.5 + i * TAU / 8 + 0.2;
        const r = 12 + (36 + (i % 3) * 4) * burst;
        star4(p, Math.cos(a) * r, Math.sin(a) * r, 3.2 * (1 - 0.3 * t), i % 2 ? c.gold : c.blush, fade * 0.85);
    }
}

// 偶像星辉：旋转的五芒星与环绕缎带（背后魔法阵）。
function mote(p, t, c) {
    const open = ease.outExpo(clamp(t * 3.0 + 0.05));
    const fade = clamp((1 - t) * 2.5) * clamp(t * 10);
    if (fade <= 0) return;
    const size = 0.35 + 0.65 * open;
    const spin = -0.5 + t * 1.1;
    const a0 = t * TAU * 0.9;
    p.arc(0, 0, 35, 3, a0, a0 + 2.1, c.roseDeep, fade * 0.9);
    p.arc(0, 0, 35, 3, a0 + Math.PI, a0 + Math.PI + 2.1, c.roseDeep, fade * 0.9);
    p.arc(0, 0, 39, 2, -a0 - 1.1, -a0 + 1.0, c.gold, fade * 0.85);
    p.arc(0, 0, 39, 2, -a0 + Math.PI - 1.1, -a0 + Math.PI + 1.0, c.gold, fade * 0.85);
    star(p, 0, 0, 31 * size, 13 * size, 5, spin, c.ink, fade);
    star(p, 0, 0, 27 * size, 11.5 * size, 5, spin, c.wine, fade);
    star(p, 0, 0, 23 * size, 10 * size, 5, spin, c.rose, fade);
    star(p, 0, 0, 17 * size, 7.5 * size, 5, spin, c.gold, fade);
    star(p, 0, 0, 10 * size, 4.2 * size, 5, spin, c.cream, fade);
    star4(p, 0, 0, 16 * size, c.cream, fade * (0.55 + 0.45 * Math.sin(t * Math.PI)));
    for (let i = 0; i < 6; i++) {
        const a = t * TAU + i * TAU / 6;
        const r = 43 + 3 * Math.sin(t * TAU * 2 + i);
        const x = Math.cos(a) * r, y = Math.sin(a) * r * 0.82;
        if (i % 2 === 0) star4(p, x, y, 3.4 * open, i % 3 === 0 ? c.cream : c.gold, fade);
        else p.dot(x, y, c.blush, fade);
    }
    for (let i = 0; i < 5; i++) {
        const a = -t * TAU * 0.7 + i * TAU / 5 + 0.4;
        const r = 22 + 10 * open + 9 * t;
        const x = Math.cos(a) * r, y = Math.sin(a) * r * 0.8;
        p.poly([[x, y - 3.2], [x + 2, y], [x, y + 3.2], [x - 2, y]], i % 2 ? c.rose : c.blush, fade * clamp((1 - t) * 1.8));
    }
}

// 常驻星辉：背后魔法阵用的缓慢旋转循环，不淡出。
function moteLoop(p, t, c) {
    const spin = t * TAU * 0.4;
    const pulse = 0.92 + 0.08 * Math.sin(t * TAU);
    const a0 = t * TAU;
    p.arc(0, 0, 35, 3, a0, a0 + 2.1, c.roseDeep, 0.92);
    p.arc(0, 0, 35, 3, a0 + Math.PI, a0 + Math.PI + 2.1, c.roseDeep, 0.92);
    p.arc(0, 0, 39, 2, -a0 - 1.1, -a0 + 1.0, c.gold, 0.9);
    p.arc(0, 0, 39, 2, -a0 + Math.PI - 1.1, -a0 + Math.PI + 1.0, c.gold, 0.9);
    p.ring(0, 0, 31, 1, c.rose, 0.55);
    star(p, 0, 0, 28 * pulse, 12 * pulse, 5, spin, c.ink, 1);
    star(p, 0, 0, 24 * pulse, 10 * pulse, 5, spin, c.wine, 1);
    star(p, 0, 0, 21 * pulse, 9 * pulse, 5, spin, c.rose, 1);
    star(p, 0, 0, 15 * pulse, 6.6 * pulse, 5, spin, c.gold, 1);
    star(p, 0, 0, 9 * pulse, 3.8 * pulse, 5, spin, c.cream, 1);
    star4(p, 0, 0, 13 * pulse, c.cream, 0.7 + 0.3 * Math.sin(t * TAU));
    for (let i = 0; i < 6; i++) {
        const a = -t * TAU + i * TAU / 6;
        const r = 43 + 3 * Math.sin(t * TAU * 2 + i);
        const x = Math.cos(a) * r, y = Math.sin(a) * r * 0.82;
        if (i % 2 === 0) star4(p, x, y, 3.4, i % 3 === 0 ? c.cream : c.gold, 0.9);
        else p.dot(x, y, c.blush, 0.9);
    }
}

function registerSet(prefix, c) {
    paint(prefix + "spotlight", 64, 16, (p, t) => spotlightCast(p, t, c));
    paint(prefix + "spotlight_loop", 64, 16, (p, t) => spotlightLoop(p, t, c), true);
    paint(prefix + "spotlight_ring", 64, 16, (p, t) => spotlightRing(p, t, c), true);
    paint(prefix + "mark", 64, 16, (p, t) => markLoop(p, t, c), true);
    paint(prefix + "mark_fade", 64, 12, (p, t) => markFade(p, t, c));
    paint(prefix + "applause", 32, 8, (p, t) => applause(p, t, c));
    paint(prefix + "petal", 16, 8, (p, t) => petal(p, t, c));
    paint(prefix + "finale", 128, 18, (p, t) => finale(p, t, c));
    paint(prefix + "mote", 128, 16, (p, t) => mote(p, t, c));
    paint(prefix + "mote_loop", 128, 32, (p, t) => moteLoop(p, t, c), true);
}

registerSet("idol_", normalPalette);
registerSet("idol_witch_", witchPalette);
registerSet("idol_half_", halfWitchPalette);

mkdirSync(descriptions, { recursive: true });
for (const [id, { side, frames }] of effects) {
    const dir = join(textureRoot, id);
    mkdirSync(dir, { recursive: true });
    const textures = frames.map((rgba, i) => {
        const name = String(i).padStart(2, "0");
        writeFileSync(join(dir, `${name}.png`), encodePNG(side, side, rgba));
        return `madoka_magic:idol/${id}/${name}`;
    });
    writeFileSync(join(descriptions, `${id}.json`), JSON.stringify({ textures }, null, 2) + "\n");
}

if (process.argv[3]) {
    const preview = resolve(process.argv[3]);
    mkdirSync(dirname(preview), { recursive: true });
    const tile = 96, columns = 5, rowHeight = tile + 16;
    const img = canvas(columns * tile, effects.size * rowHeight, [44, 41, 48, 255]);
    let row = 0;
    for (const [id, { side, frames }] of effects) {
        img.rect(0, row * rowHeight, img.w, 16, [23, 21, 28, 255]);
        img.text(id.replaceAll("_", " ").toUpperCase(), 5, row * rowHeight + 4, 1, [255, 219, 157]);
        for (let i = 0; i < columns; i++) {
            const frame = frames[Math.floor(i * (frames.length - 1) / (columns - 0.75))];
            const scale = tile / side;
            img.paste(upscale(frame, side, side, scale), tile, tile, i * tile, row * rowHeight + 16);
        }
        row++;
    }
    writeFileSync(preview, img.png());
}
console.log(`Wrote ${effects.size} effects and ${[...effects.values()].reduce((n, fx) => n + fx.frames.length, 0)} frames.`);
