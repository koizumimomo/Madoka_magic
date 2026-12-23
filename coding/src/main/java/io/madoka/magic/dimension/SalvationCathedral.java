package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** 倒悬救济圣堂。北为长廊，南为玫瑰窗；内庭上空留给使魔的高度图和光雨。 */
final class SalvationCathedral {
    private static final int DECK = 38, ENTRY = -61;
    private static final Block STONE = Blocks.DEEPSLATE_TILES, INK = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block WINE = Blocks.RED_NETHER_BRICKS, BONE = Blocks.CALCITE;
    private static final Block LEAD = Blocks.BLACK_CONCRETE, GOLD = Blocks.GOLD_BLOCK;
    private static final Block FIRE = Blocks.SHROOMLIGHT, PEARL = Blocks.SEA_LANTERN;
    private static final Block ROSE = Blocks.RED_STAINED_GLASS, BLUSH = Blocks.PINK_STAINED_GLASS;
    private static final Block MARK = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private final Mason m;

    private SalvationCathedral(Mason mason) { m = mason; }

    static BlockPos entry(BlockPos a) { return a.offset(0, DECK + 1, ENTRY); }
    static BlockPos altar(BlockPos a) { return a.offset(0, DECK + 3, 0); }
    static BlockPos castFloor(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet.below(2)).is(MARK) ? feet.below(2) : feet;
    }
    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(altar(a).below(2)).is(MARK);
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        SalvationCathedral hall = new SalvationCathedral(new Mason(level, a.above(DECK)));
        hall.pavement();
        hall.nave();
        hall.arcade();
        hall.apse();
        hall.m.put(0, 1, 0, MARK);
    }

    private void pavement() {
        for (int x = -40; x <= 40; x++) for (int z = -40; z <= 40; z++) {
            double r = Math.hypot(x, z);
            if (r > 40.5) continue;
            double a = Math.atan2(x, z);
            // 十二瓣暗红蔷薇，花瓣之间每隔半瓣嵌一盏灯。白金色只用作镶边。
            double petal = 20 + 11 * Math.cos(6 * a) * Math.cos(6 * a);
            double spoke = r * Math.abs(Math.sin(6 * a)) / 6;
            double seam = r * Math.abs(Math.cos(6 * a)) / 6;
            Block tile = STONE;
            if (r >= 39) tile = INK;
            else if (r >= 38) tile = BONE;
            else if (r >= 34) tile = WINE;
            else if (r >= 33) tile = INK;
            else if (Math.abs(r - petal) < .56 || Math.abs(r - 9) < .5) tile = BONE;
            else if (r < petal) tile = spoke < .52 || r < 10 ? INK : WINE;
            if ((spoke < .64 && (Math.abs(r - 12) < .65 || Math.abs(r - 28) < .65))
                    || (seam < .72 && (Math.abs(r - 18) < .75 || Math.abs(r - 32) < .8))) tile = FIRE;
            if (r > 39.4) {
                m.box(x, x, -2, -1, z, z, INK);
                if (z >= 0 || Math.abs(x) > 4) m.put(x, 1, z, STONE);
            }
            m.put(x, 0, z, tile);
            if (r > 7.4) continue;
            m.put(x, 1, z, r > 6.7 ? BONE : INK);
            if (r > 6) continue;
            boolean split = Math.abs(Math.sin(4 * a + .15 * r)) < .23;
            Block crown = r <= 2 ? Blocks.CRYING_OBSIDIAN : r < 3 ? FIRE
                    : split ? INK : r >= 5.15 ? GOLD : WINE;
            m.put(x, 2, z, crown);
        }
    }

    private void nave() {
        for (int z = ENTRY - 5; z <= -34; z++) {
            int width = z <= ENTRY + 4 ? 7 : 5;
            for (int x = -width; x <= width; x++) {
                int u = Math.abs(x);
                m.put(x, 0, z, u <= 2 ? WINE : u == 3 ? BONE : INK);
                if (u == width && z < -40) m.put(x, 1, z, STONE);
            }
            if (z > -40 || (z + 64) % 8 != 0) continue;
            for (int s : new int[]{-1, 1}) {
                int x = 5 * s;
                m.box(x, x, -5, 8, z, z, INK);
                m.put(x, -6, z, FIRE);
                m.put(x, 2, z, GOLD);
                m.put(x - s, 3, z, PEARL);
                for (int i = 0; i <= 5; i++) {
                    int h = 8 + (int)Math.round(Math.sqrt(50 * i - i * i) * .55);
                    int prev = i == 0 ? 8 : 8 + (int)Math.round(Math.sqrt(50 * (i-1) - (i-1)*(i-1)) * .55);
                    m.box(x - i*s, x - i*s, prev, h, z, z, BONE);
                    m.put(x - i*s, h + 1, z, INK);
                }
            }
            m.put(0, 14, z, FIRE);
        }
        m.box(-7, 7, 1, 1, ENTRY - 5, ENTRY - 5, INK);
    }

    private void arcade() {
        // 拱脚之间以整格插值，斜方向也保留完整轮廓。南侧三跨让给高窗。
        int bays = 16;
        double step = 2 * Math.PI / bays;
        for (int i = 1; i < bays - 1; i++) {
            double a = (i + .5) * step;
            int x = (int)Math.round(39 * Math.sin(a)), z = (int)Math.round(39 * Math.cos(a));
            int top = i % 2 == 0 ? 21 : 24;
            spire(x, z, top);
            if (i == 1) continue;
            int px = (int)Math.round(39 * Math.sin(a-step)), pz = (int)Math.round(39 * Math.cos(a-step));
            for (int j = 0; j <= 32; j++) {
                double t = j / 32.0, u = Math.abs(t - .5) * 2;
                int bx = px + (int)Math.round(t * (x - px)), bz = pz + (int)Math.round(t * (z - pz));
                int h = 11 + (int)Math.round(10 * Math.sqrt(1 - Math.pow(u, 1.3)));
                m.box(bx, bx, h, h+2, bz, bz, INK);
                m.put(bx, h, bz, BONE);
                if (j == 16) {
                    m.box(bx, bx, h-4, h-1, bz, bz, Blocks.CHAIN);
                    m.put(bx, h-5, bz, FIRE);
                    m.put(bx, h-6, bz, GOLD);
                }
            }
        }
    }

    private void spire(int x, int z, int top) {
        for (int h = -12; h <= top; h++) {
            Block band = h == -8 || h == 3 || h == 11 || h == top-1 ? GOLD : INK;
            m.put(x, h, z, band);
            if (h < -7 || h > top-4) continue;
            Block rib = band == GOLD ? GOLD : h > 3 && h < 11 ? BONE : STONE;
            m.box(x-1, x+1, h, h, z, z, rib);
            m.box(x, x, h, h, z-1, z+1, rib);
        }
        m.put(x, top+1, z, PEARL);
        m.put(x, -13, z, FIRE);
        m.box(x-1, x+1, -11, -11, z, z, GOLD);
        // 悬在外侧的倒塔，从上方露出倒置的十字尖顶。
        int dx = (int)Math.round(x * 1.23), dz = (int)Math.round(z * 1.23);
        m.box(dx-1, dx+1, top+7, top+10, dz-1, dz+1, STONE);
        m.box(dx, dx, top-5, top+6, dz, dz, INK);
        m.box(dx-2, dx+2, top-2, top-2, dz, dz, GOLD);
        m.box(dx, dx, top-2, top-2, dz-2, dz+2, GOLD);
        m.put(dx, top-6, dz, FIRE);
    }

    private void apse() {
        for (int x = -14; x <= 14; x++) {
            int u = Math.abs(x);
            int peak = 20 + (int)Math.round(17 * Math.sqrt(1 - u / 15.0));
            for (int h = 1; h <= peak; h++) {
                double r = Math.hypot(x, h-19);
                double a = Math.atan2(x, h-19);
                Block pane = INK;
                if (r <= 13.4) {
                    double ribs = Math.abs(Math.sin(6*a)) * r / 6;
                    pane = r >= 12.45 ? BONE : r >= 11.7 || Math.abs(r-4.5)<.48 ? GOLD
                            : r < 2 ? PEARL : ribs < .46 ? LEAD
                            : r < 4 || Math.abs(r-9) < .85 ? BLUSH : ROSE;
                    if (pane == BLUSH || pane == ROSE) m.put(x, h, 40, r < 7 ? PEARL : FIRE);
                } else if (h < 8 && u % 4 == 2) pane = FIRE;
                m.put(x, h, 39, pane);
            }
            m.put(x, peak+1, 39, BONE);
            m.box(x, x, -2, 0, 36, 39, STONE);
        }
        for (int s : new int[]{-1, 1}) {
            spire(15*s, 38, 33);
            m.box(15*s-1, 15*s+1, 29, 29, 38, 38, GOLD);
        }
        m.box(0, 0, 31, 42, 39, 39, GOLD);
        m.box(-2, 2, 40, 40, 39, 39, GOLD);
    }
}
