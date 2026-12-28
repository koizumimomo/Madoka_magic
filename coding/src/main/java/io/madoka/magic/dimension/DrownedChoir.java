package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** 沉钟海沟。水面为 y=45，海床为 y=14；不填海，也不在利维坦的游动区竖柱。 */
final class DrownedChoir {
    private static final Block DARK = Blocks.DARK_PRISMARINE, STONE = Blocks.PRISMARINE_BRICKS;
    private static final Block INK = Blocks.BLACK_CONCRETE, VIOLET = Blocks.CRYING_OBSIDIAN;
    private static final Block LIGHT = Blocks.SEA_LANTERN, BRASS = Blocks.WAXED_WEATHERED_COPPER;
    private static final Block WOOD = Blocks.DARK_OAK_PLANKS;

    static void build(Mason m) {
        // 在海床向下凿出一只眼。用水源逐格替换石层，不抽空、不制造向下水流。
        for (int x = -36; x <= 36; x++) for (int z = -36; z <= 36; z++) {
            double r = Math.hypot(x, z);
            if (r > 36) continue;
            double wave = Math.cos(6*Math.atan2(z, x) + r*0.41);
            int depth = Math.max(0, (int)((15-r)*0.62));
            int y = 14-depth;
            for (int h = y+1; h <= 14; h++) m.put(x, h, z, Blocks.WATER);
            Block b = r < 6 ? INK : r < 7 ? LIGHT : r < 10 ? VIOLET : r < 15 ? INK
                    : wave > 0.93 ? LIGHT : wave > 0.72 ? VIOLET : wave < -0.2 ? DARK : Blocks.DEEPSLATE_TILES;
            m.put(x, y, z, b);
            if (r >= 15 && r < 16 && wave > 0) m.put(x, 15, z, Blocks.CALCITE);
        }
        // 逆向下沉的两圈遗址，岸上能看到露出海面的断裂钟楼，水下能从柱间穿出。
        for (int i = 0; i < 16; i++) {
            if (i == 8) continue;
            double angle = Math.PI*i/8;
            int x = (int)Math.round(Math.sin(angle)*35), z = (int)Math.round(Math.cos(angle)*35);
            int h = 27 + (i*11)%17;
            tower(m, x, z, i%4 == 0 ? 57 : h);
            if (i%4 == 0 || i%4 == 2) {
                float yaw = (float)Math.toDegrees(Math.atan2(x, -z));
                m.prop(x, (i%4 == 0 ? 57 : h)+1, z, "abyss_bell", yaw);
            }
        }
        wreck(m);
        // 水面四处可攀的换气台。北台接断栈桥，也是唯一出口，中心水柱保持贯通。
        for (int side : new int[]{-1, 1}) {
            landing(m, side*24, 0);
            landing(m, 0, side*24);
        }
    }

    private static void landing(Mason m, int x, int z) {
        for (int u = -4; u <= 4; u++) for (int v = -4; v <= 4; v++) {
            int edge = Math.abs(u)+Math.abs(v);
            if (edge > 6) continue;
            int h = Math.max(Math.abs(u), Math.abs(v)) == 4 ? 44 : 45;
            m.put(x+u, h, z+v, edge == 0 || edge == 5 ? LIGHT : edge == 3 ? BRASS : DARK);
        }
    }

    private static void tower(Mason m, int x, int z, int top) {
        // 高钟楼留出两格钟摆空隙，侧柱从海床直达横梁；断塔的钟则直接落在柱冠上。
        int crown = top >= 50 ? top-2 : top;
        for (int y = 15; y <= crown; y++) {
            int w = y <= 17 || y >= crown-1 ? 2 : 1;
            Block b = y%7 == 0 ? BRASS : y%7 == 1 ? DARK : STONE;
            m.box(x-w, x+w, y, y, z-w, z+w, b);
            if (y%7 == 2) {
                m.put(x-1, y, z, LIGHT); m.put(x+1, y, z, LIGHT);
                m.put(x, y, z-1, LIGHT); m.put(x, y, z+1, LIGHT);
            }
        }
        if (top < 50) return;
        m.put(x, top+8, z, Blocks.CHAIN);
        for (int side : new int[]{-1, 1}) {
            int dx = z == 0 ? 0 : side*5, dz = z == 0 ? side*5 : 0;
            m.box(x+dx-1, x+dx+1, 15, top+9, z+dz-1, z+dz+1, DARK);
            m.box(x+dx-1, x+dx+1, top+10, top+10, z+dz-1, z+dz+1, LIGHT);
            m.box(Math.min(x,x+dx), Math.max(x,x+dx), top+9, top+10, Math.min(z,z+dz), Math.max(z,z+dz), BRASS);
        }
    }

    private static void wreck(Mason m) {
        for (int z = -79; z <= -27; z++) {
            int w = z < -60 ? 7 : z < -47 ? 5 : 4;
            for (int x = -w; x <= w; x++) {
                int d = Math.abs(x);
                m.put(x, 45, z, d == w ? Blocks.STRIPPED_DARK_OAK_LOG
                        : d == 2 && z%4 == 0 ? LIGHT : d < 2 ? Blocks.SPRUCE_PLANKS : WOOD);
                if (d == w && z < -60) m.box(x, x, 42, 46, z, z, WOOD);
                if (d == w && z%6 == 0) {
                    m.box(x, x, 41, 47, z, z, Blocks.DARK_OAK_LOG);
                    m.put(x, 48, z, LIGHT);
                }
            }
        }
        for (int s : new int[]{-1, 1}) {
            int x = s*6;
            m.box(x, x, 46, 62, -69, -69, Blocks.DARK_OAK_LOG);
            m.box(x-4, x+4, 60, 60, -69, -69, Blocks.STRIPPED_DARK_OAK_LOG);
            for (int i = -3; i <= 3; i++) {
                int n = Math.floorMod(i*5+s, 7);
                m.box(x+i, x+i, 54+n/2, 59, -68, -68, i == 0 ? Blocks.PURPLE_WOOL : Blocks.GRAY_WOOL);
                if (n%2 == 0) m.put(x+i, 53+n/2, -68, Blocks.GRAY_WOOL);
            }
            for (int z : new int[]{-57, -39}) {
                int u = s*(z == -57 ? 14 : 17);
                // 侧塔原本立在整片海床上；现在只有眼状海床，给它们各补一块礁石。
                m.box(u-4, u+4, 13, 14, z-4, z+4, DARK);
                m.box(u-2, u+2, 11, 12, z-2, z+2, Blocks.DEEPSLATE_TILES);
                tower(m, u, z, z == -57 ? 51 : 42);
                m.prop(u, z == -57 ? 52 : 43, z, "abyss_bell", 90*s);
            }
        }
    }
}
