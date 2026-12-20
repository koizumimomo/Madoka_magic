package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** 埋葬太阳的王墓。沿着骨廊下行九级，南壁的日轮在王座背后，不随镜头转动。 */
final class SunTomb {
    private static final Block STONE = Blocks.CUT_SANDSTONE, PALE = Blocks.SMOOTH_SANDSTONE;
    private static final Block RELIEF = Blocks.CHISELED_SANDSTONE, NIGHT = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block BLUE = Blocks.BLUE_TERRACOTTA, GOLD = Blocks.GOLD_BLOCK;
    private static final Block LAMP = Blocks.OCHRE_FROGLIGHT, RED = Blocks.RED_SANDSTONE;

    static void build(Mason m) {
        passage(m);
        for (int x = -33; x <= 33; x++) for (int z = -30; z <= 34; z++) {
            int r = (int)Math.round(Math.hypot(x, z));
            double a = Math.atan2(z, x);
            boolean ray = Math.abs(Math.sin(8*a)) * r < 1 && r < 19 + 5*Math.cos(8*a);
            Block tile = r <= 4 ? NIGHT : r == 5 || r == 21 ? GOLD : r == 6 || r == 22 ? BLUE
                    : ray ? RED : r == 15 || r == 27 ? RELIEF : (x+z)%7 == 0 ? PALE : STONE;
            if (r == 4 && (x == 0 || z == 0) || r == 15 && Math.min(Math.abs(x), Math.abs(z)) < 2
                    || Math.abs(x)%12 == 6 && Math.abs(z)%12 == 6) tile = LAMP;
            m.put(x, 3, z, tile);
            // 逐层内收的覆斗顶。每阶补齐竖面，斜视也看不到天空。
            int edge = Math.min(33 - Math.abs(x), Math.min(z + 30, 34 - z));
            int roof = 32 + Math.min(10, edge);
            if (edge == 0) {
                for (int y = 4; y < roof; y++) {
                    if (z == -30 && Math.abs(x) <= 6 && y < 14) continue;
                    Block b = y == 7 || y == 26 ? RELIEF : y == 8 || y == 25 ? BLUE
                            : y == 9 || y == 24 ? GOLD : y < 7 ? NIGHT : STONE;
                    if (z == 34 && Math.abs(x) <= 15) b = NIGHT;
                    m.put(x, y, z, b);
                }
            }
            int band = Math.max(Math.abs(x), Math.abs(z-2));
            m.put(x, roof, z, edge == 4 || edge == 9 || band == 12 ? GOLD
                    : edge < 9 ? STONE : (x % 7 == 0 && z % 7 == 0 ? LAMP : NIGHT));
        }
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-24, -12, 0, 12, 24}) {
                int x = 29*side;
                int h = z == -12*side ? 12 : z == 12*side ? 18 : 35;
                column(m, x, z, h);
                if (h < 35) {
                    for (int n = 0; n < 5; n++) {
                        int dx = (31-n)*side;
                        m.box(dx, dx, 4, 8-n, z+2, z+6, n == 0 ? RED : PALE);
                    }
                }
            }
            for (int z : new int[]{-18, -6, 6, 18})
                m.prop(side*31, 4, z, "king_rib", side*90);
            column(m, side*18, 30, 33);
            for (int n = 0; n < 7; n++) {
                int x = side*(8+n);
                m.box(x, x, 12+n, 13+n, 31, 31, GOLD);
                m.box(x, x, 10+n, 11+n, 31, 31, BLUE);
            }
        }
        // 深处是空王座，浮日与石墙相隔两格，底下留出完整的王座轮廓。
        for (int i = 0; i < 4; i++) m.box(i-9, 9-i, 4+i, 4+i, 26+i, 33, i == 3 ? GOLD : NIGHT);
        m.box(-4, 4, 8, 9, 29, 32, BLUE);
        m.box(-4, 4, 10, 13, 32, 32, NIGHT);
        for (int x : new int[]{-4, 4}) m.box(x, x, 10, 13, 29, 32, GOLD);
        m.prop(0, 14, 31, "buried_eclipse", 180);
    }

    private static void column(Mason m, int x, int z, int h) {
        for (int y = 4; y <= h; y++) {
            int w = y <= 5 || y >= h-1 ? 2 : 1;
            Block b = y == 5 || y == h-1 ? GOLD : y == 6 || y == h-2 ? BLUE
                    : y%6 == 1 ? RELIEF : y == 4 ? NIGHT : PALE;
            m.box(x-w, x+w, y, y, z-w, z+w, b);
            if (y%6 == 1) m.put(x, y, z-w, LAMP);
        }
    }

    private static void passage(Mason m) {
        m.box(-9, 9, 12, 24, -79, -79, NIGHT);
        for (int z = -78; z < -30; z++) {
            int floor = 12 - Math.max(0, Math.min(9, (z+63)/2));
            int k = Math.floorMod(z+74, 8);
            for (int x = -9; x <= 9; x++) {
                int d = Math.abs(x);
                m.put(x, floor, z, d == 3 ? GOLD : d < 3 ? BLUE : STONE);
                m.put(x, floor+12, z, k == 0 ? GOLD : NIGHT);
                if (d == 9) for (int y = 1; y < 12; y++) {
                    int eye = Math.abs(4-k)+2*Math.abs(6-y);
                    m.put(x, floor+y, z, eye == 4 ? GOLD : eye < 3 ? BLUE : eye == 3 ? LAMP : RELIEF);
                }
                if (k == 0 && d >= 7) m.box(x, x, floor+1, floor+11, z, z, STONE);
                if (k == 0 && d == 6) {
                    m.put(x, floor+1, z, NIGHT);
                    m.put(x, floor+2, z, LAMP);
                    m.put(x, floor+3, z, Blocks.CAMPFIRE);
                }
                if (k == 0 && d <= 6) m.put(x, floor+11, z, d%3 == 0 ? LAMP : RED);
            }
        }
    }
}
