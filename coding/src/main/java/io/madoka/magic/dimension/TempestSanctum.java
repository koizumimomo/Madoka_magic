package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** 风暴海神殿。水面比圆庭低一格，北接长堤，东、南、西三面设入水阶岸。 */
final class TempestSanctum {
    private static final Block WHITE = Blocks.QUARTZ_BRICKS, MARBLE = Blocks.SMOOTH_QUARTZ;
    private static final Block SEA = Blocks.DARK_PRISMARINE, GREEN = Blocks.PRISMARINE_BRICKS;
    private static final Block BRONZE = Blocks.WAXED_CUT_COPPER, LIGHT = Blocks.SEA_LANTERN;

    static void build(Mason m) {
        restoreShallows(m);
        // 港口长堤，两列水渠。两对守门石兽斜对来路，玩家从双翼之间穿过。
        for (int z = -76; z <= -27; z++) {
            int w = z < -48 ? 15 : 10;
            for (int x = -w; x <= w; x++) {
                int d = Math.abs(x);
                if (d == 7 || d == 8) {
                    m.put(x, 3, z, z%5 == 0 ? LIGHT : GREEN);
                    m.put(x, 4, z, Blocks.WATER);
                } else {
                    m.put(x, 4, z, d == 6 || d == 9 ? BRONZE : d == w ? SEA
                            : d == 2 && z%5 == 0 ? LIGHT : d <= 2 ? GREEN : WHITE);
                }
            }
        }
        for (int s : new int[]{-1, 1}) {
            for (int z : new int[]{-63, -51}) statue(m, s*12, z, s*123);
            m.put(7*s, 4, -77, BRONZE);
            m.put(8*s, 4, -77, BRONZE);
        }
        for (int z : new int[]{-45, -33}) {
            for (int side : new int[]{-1, 1}) column(m, 10*side, z, 18);
            m.box(-11, 11, 19, 19, z-1, z+1, SEA);
            m.box(-12, 12, 20, 20, z-2, z+2, WHITE);
            for (int i = 0; i <= 5; i++) {
                int u = 11-2*i;
                m.box(-u, u, 21+i, 21+i, z-1, z+1, GREEN);
                m.put(-u, 21+i, z-2, BRONZE);
                m.put(u, 21+i, z-2, BRONZE);
            }
            m.box(0, 0, 22, 24, z-2, z-2, LIGHT);
        }
        for (int x = -35; x <= 35; x++) for (int z = -35; z <= 35; z++) {
            int r = (int)Math.round(Math.hypot(x, z));
            if (r > 35) continue;
            int d = Math.min(Math.abs(x), Math.abs(z));
            if (r >= 33 && d < 4 && z > -30) {
                m.put(x, 3, z, LIGHT);
                continue;
            }
            double a = Math.atan2(z,x);
            double petal = Math.abs(Math.cos(4*a));
            double curl = Math.cos(12*a-r*0.36);
            Block b = r == 4 || r == 22 || r == 29 ? BRONZE : r == 5 || r == 23 || r == 30 ? SEA
                    : r < 4 ? GREEN : r < 22 && r < 8+12*petal ? (r < 5+11*petal ? SEA : GREEN)
                    : r >= 24 && r <= 28 && curl > 0.15 ? GREEN : r%3 == 0 ? WHITE : MARBLE;
            if (r == 0 || r == 6 && petal > 0.9 || r == 21 && petal > 0.96 || r == 31 && curl > 0.84) b = LIGHT;
            m.put(x, 4, z, b);
        }
        // 破碎的半环柱廊与高低错落的引雷针，中央净空直通天空。
        for (int i = 0; i < 20; i++) {
            if (i == 10 || i == 0 || i == 5 || i == 15) continue;
            double a = i*Math.PI/10;
            int x = (int)Math.round(32*Math.sin(a)), z = (int)Math.round(32*Math.cos(a));
            if (i == 2 || i == 18 || i == 8 || i == 12) {
                statue(m, x, z, Math.round((float)Math.toDegrees(Math.atan2(x,-z))));
                continue;
            }
            int top = i == 6 || i == 13 ? 11 : i%2 == 1 ? 22 : 17;
            column(m, x, z, top);
            if (top > 18) {
                m.box(x, x, top+1, top+5, z, z, BRONZE);
                m.put(x, top+6, z, Blocks.LIGHTNING_ROD);
            }
        }
        // 外海圣龛：三叉形的铜质天线，镂空圆环框住主轴。
        for (int x = -15; x <= 15; x++) for (int y = 5; y <= 35; y++) {
            double r = Math.hypot(x, y-20);
            if (r >= 12.5 && r < 15.5) m.box(x, x, y, y, 42, 43, r < 13.5 ? BRONZE : WHITE);
        }
        m.box(-12, 12, 2, 5, 40, 45, SEA);
        for (int x : new int[]{-7, 0, 7}) {
            int tip = x == 0 ? 32 : 28;
            m.box(x-1, x+1, x == 0 ? 6 : 15, tip, 41, 42, BRONZE);
            m.box(x, x, tip-7, tip, 40, 40, LIGHT);
            m.put(x, tip+1, 41, Blocks.LIGHTNING_ROD);
        }
        m.box(-8, 8, 14, 16, 41, 42, BRONZE);
    }

    /** 旧区块仍可能是整片海晶石。只在新场地周围替换旧版原始地层，不重铺旧遭遇。 */
    private static void restoreShallows(Mason m) {
        for (int z = -84; z <= 52; z++) {
            int width = z < -48 ? 26 : 48;
            for (int x = -width; x <= width; x++) {
                var surface = m.anchor().offset(x, 3, z);
                if (m.level().getBlockState(surface).is(SEA)
                        && m.level().getBlockState(surface.below()).is(Blocks.PRISMARINE)
                        && m.level().getBlockState(surface.above()).isAir()) {
                    m.put(x, 2, z, Blocks.WATER);
                    m.put(x, 3, z, Blocks.WATER);
                }
            }
        }
    }

    private static void statue(Mason m, int x, int z, int yaw) {
        m.box(x-3, x+3, 3, 5, z-3, z+3, SEA);
        m.box(x-2, x+2, 6, 7, z-2, z+2, WHITE);
        m.box(x-3, x+3, 8, 8, z-3, z+3, BRONZE);
        for (int s : new int[]{-1,1}) for (int t : new int[]{-1,1}) m.put(x+2*s, 7, z+2*t, LIGHT);
        m.prop(x, 9, z, "tide_sentinel", yaw);
    }

    private static void column(Mason m, int x, int z, int top) {
        for (int y = 3; y <= top; y++) {
            int w = y <= 6 || y >= top-1 ? 2 : 1;
            m.box(x-w, x+w, y, y, z-w, z+w, y == 6 || y == top-1 ? BRONZE
                    : y < 6 || y == top ? SEA : Blocks.QUARTZ_PILLAR);
            if (y == 7 || y == top-2) for (int s : new int[]{-1, 1}) {
                m.put(x+s, y, z, LIGHT); m.put(x, y, z+s, LIGHT);
            }
        }
    }
}
