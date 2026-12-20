package io.madoka.magic.dimension;

import io.madoka.magic.compat.AlexCavesCompat;
import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 永远吃不完的下午茶。所有可战斗区域与旧糖霜平原齐平，头顶不放实体方块。 */
final class AnnegretTeaParty {
    static final String THEME = "annegret";
    private static final int FLOOR = 3;
    private static final int START = -60;
    private static final Block ROSE = Blocks.PINK_CONCRETE;
    private static final Block JAM = Blocks.RED_TERRACOTTA;
    private static final Block BERRY = Blocks.CRIMSON_HYPHAE;
    private static final Block MINT = Blocks.LIGHT_BLUE_TERRACOTTA;
    private static final Block EDGE = Blocks.SMOOTH_QUARTZ;
    private static final Block GOLD = Blocks.GOLD_BLOCK;
    private static final Block LIGHT = Blocks.OCHRE_FROGLIGHT;
    private static final Block PEARL = Blocks.PEARLESCENT_FROGLIGHT;
    private static final Block MARK = Blocks.CHISELED_QUARTZ_BLOCK;
    private final Mason m;
    private final Block cream = AlexCavesCompat.block("block_of_vanilla_frosting").orElse(Blocks.WHITE_CONCRETE);
    private final Block cocoa = AlexCavesCompat.block("block_of_chocolate").orElse(Blocks.BROWN_TERRACOTTA);
    private final Block icing = AlexCavesCompat.block("block_of_frosting").orElse(ROSE);

    private AnnegretTeaParty(Mason mason) { m = mason; }

    static BlockPos entry(BlockPos a) { return a.offset(0, FLOOR + 1, START); }
    static BlockPos center(BlockPos a) { return a.above(FLOOR + 1); }
    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(entry(a).below()).is(MARK);
    }

    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - 0.5, z = player.z - a.getZ() - 0.5;
        double y = player.y - a.getY();
        return x*x + z*z <= 21*21 && y >= FLOOR + 0.8 && y < 32 ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        AnnegretTeaParty party = new AnnegretTeaParty(new Mason(level, a));
        party.layTable();
        party.settings();
        party.palace();
        party.m.put(0, FLOOR, START, MARK);
    }

    // 盘心只做低反差的可可釉，棋格桌布从盘沿外开始。灯嵌在平面内，不铺地毯。
    private void layTable() {
        for (int z = START - 6; z <= 36; z++) {
            for (int x = -36; x <= 36; x++) {
                double r = Math.hypot(x, z);
                int w = Math.abs(x);
                if (r > 36 && (z > -25 || w > 17)) continue;
                double petals = Math.cos(20 * Math.atan2(z, x));
                Block tile;
                if (r < 22) {
                    tile = Blocks.BROWN_TERRACOTTA;
                    if (r < 4.5) tile = Blocks.TERRACOTTA;
                    if (z == -2 && w == 1 || z >= -1 && z <= 2 && w <= Math.min(2, 2 - z)) tile = JAM;
                    if (w % 9 == 0 && Math.abs(z) % 9 == 0) tile = LIGHT;
                } else if (r < 23) tile = GOLD;
                else if (r < 25.5 + 1.1 * petals) tile = cream;
                else if (r < 27) tile = petals > 0.74 ? PEARL : ROSE;
                else if (r < 28) tile = cocoa;
                else if (z < -26 && w <= 5) {
                    tile = w == 5 ? (z % 4 == 0 ? LIGHT : GOLD) : w == 4 ? BERRY : JAM;
                    if (Math.floorMod(z + w, 8) == 0 && w <= 2) tile = icing;
                } else {
                    int check = Math.floorDiv(x + 2, 5) + Math.floorDiv(z + 2, 5);
                    tile = (check & 1) == 0 ? cream : cocoa;
                    if (r >= 34 && z >= -25 || z < -25 && w >= 16 && r > 35) tile = ROSE;
                }
                m.put(x, FLOOR, z, tile);
                // 巧克力围边拦住冲刺；北面给长桌留出通道。
                if (r >= 33 && r < 34.5 && !(z < 0 && w <= 15)) {
                    m.put(x, 4, z, cocoa);
                    m.put(x, 5, z, petals > .86 ? LIGHT : icing);
                }
            }
        }
        for (int s : new int[]{-1, 1}) {
            for (int z = START - 6; z <= -29; z++) {
                m.put(s*16, 4, z, cocoa);
                m.put(s*16, 5, z, z % 5 == 0 ? PEARL : cream);
            }
        }
        m.box(-16, 16, 4, 5, START - 6, START - 6, cocoa);
    }

    private void settings() {
        for (int s : new int[]{-1, 1}) {
            m.prop(s*10, 4, -53, "tea_chalice", s > 0 ? 165 : 15);
            m.prop(s*11, 4, -37, "tea_pawn", s > 0 ? 150 : 210);
            // 茶壶、杯子和茶流是一个无碰撞的模型，绝不会把高度图上的施法落点抬到壶盖。
            m.prop(s*30, 4, 0, "tea_pour", s > 0 ? 108 : -72);
            for (int z : new int[]{-17, 17}) {
                m.prop(s*25, 4, z, "tea_pawn", (float)Math.toDegrees(Math.atan2(s*25, -z)));
                m.prop(s*17, 4, z < 0 ? -25 : 25, "tea_chalice", s*75);
            }
            for (int z : new int[]{-59, -46, -34}) {
                // 两侧奶油烛台，烛芯用灯，不在场内点火。
                candle(s*7, 4, z, 5);
            }
            for (int i = 0; i < 9; i++) {
                int x = s * (6 - Math.max(0, i - 5));
                m.box(x-1, x+1, 4+i, 4+i, -44, -42, (i/2 & 1) == 0 ? cream : JAM);
            }
            m.box(s*3-2, s*3+2, 13, 14, -44, -42, cream);
        }
        m.box(-1, 1, 13, 15, -44, -42, GOLD);
        heart(0, 12, -45);
    }

    private void candle(int x, int y, int z, int height) {
        m.box(x-1, x+1, y, y, z-1, z+1, GOLD);
        for (int h = 1; h <= height; h++) m.put(x, y+h, z, h % 3 == 1 ? ROSE : cream);
        m.put(x, y+height+1, z, LIGHT);
        m.put(x, y+height+2, z, Blocks.YELLOW_STAINED_GLASS);
    }

    private void heart(int x, int y, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            int high = Math.abs(dx) == 1 ? 4 : 3;
            m.box(x+dx, x+dx, y+Math.abs(dx), y+high, z, z, JAM);
        }
        m.put(x-1, y+3, z, PEARL);
    }

    private void palace() {
        // 逐层缩小的蛋糕城堡。薄壳而非实心，夹心与流淌的糖衣按极角连续分段。
        tier(0, 46, 4, 14, 9, cocoa);
        tier(0, 46, 13, 10, 7, icing);
        tier(0, 46, 20, 6, 5, cocoa);
        heart(0, 14, 35);
        for (int s : new int[]{-1, 1}) {
            tower(s*14, 36, 17);
            tower(s*23, 27, 11);
            candle(s*8, 20, 42, 4);
            candle(s*4, 25, 45, 4);
            for (int i = 0; i < 3; i++) {
                int x = s*(1+i*4);
                int z = 46 - (int)Math.round(Math.sqrt(14*14 - x*x)) - 1;
                m.box(x, x, 6, 9, z, z, LIGHT);
                m.box(x-1, x+1, 5, 5, z, z, GOLD);
            }
        }
        candle(0, 25, 46, 7);
    }

    private void tower(int x, int z, int h) {
        tier(x, z, 4, 4, h, MINT);
        for (int i = 0; i < 4; i++) tier(x, z, 4+h+i*2, 5-i, 2, i%2 == 0 ? ROSE : JAM);
        candle(x, h+12, z, 3);
        heart(x, 6, z-5);
    }

    private void tier(int x, int z, int base, int radius, int height, Block cake) {
        int top = base + height - 1;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > radius + .4) continue;
            if (d > radius - 1.1) {
                double phase = Math.atan2(dz, dx) * radius;
                int drip = (int)(1.55 + 1.45*Math.cos(phase));
                for (int y = base; y < top; y++) {
                    Block layer = height <= 2 ? cake : y >= top - drip ? cream : (y-base) % 5 == 2 ? JAM : cake;
                    m.put(x+dx, y, z+dz, layer);
                }
                if (height > 2 && Math.cos(phase) > .92) m.put(x+dx, top, z+dz, PEARL);
                else m.put(x+dx, top, z+dz, height <= 2 ? cake : EDGE);
            } else m.put(x+dx, top, z+dz, height <= 2 ? cake : cream);
        }
    }
}
