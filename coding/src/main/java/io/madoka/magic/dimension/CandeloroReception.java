package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import io.madoka.magic.entity.BarrierPropEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 无人赴约。只在入口和周边布置座椅，内场的嵌花与地板齐平。 */
final class CandeloroReception {
    static final String THEME = "candeloro";
    private static final int FLOOR = 3, START = -56;
    private static final Block IVORY = Blocks.SMOOTH_SANDSTONE;
    private static final Block PEARL = Blocks.SMOOTH_QUARTZ;
    private static final Block GOLD = Blocks.GOLD_BLOCK;
    private static final Block SILK = Blocks.YELLOW_CONCRETE;
    private static final Block FOLD = Blocks.YELLOW_TERRACOTTA;
    private static final Block WINE = Blocks.RED_TERRACOTTA;
    private static final Block WOOD = Blocks.DARK_OAK_PLANKS;
    private static final Block DARK = Blocks.BROWN_TERRACOTTA;
    private static final Block LIGHT = Blocks.OCHRE_FROGLIGHT;
    private static final Block MARK = Blocks.CHISELED_QUARTZ_BLOCK;
    private final Mason m;

    private CandeloroReception(Mason m) { this.m = m; }
    static BlockPos center(BlockPos a) { return a.above(FLOOR + 1); }
    static BlockPos entry(BlockPos a) { return center(a).offset(0, 0, START); }
    static boolean built(ServerLevel level, BlockPos a) { return level.getBlockState(entry(a).below()).is(MARK); }

    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - .5, z = player.z - a.getZ() - .5;
        double y = player.y - center(a).getY();
        return x*x + z*z <= 22*22 && y >= -.2 && y < 12 ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        var hall = new CandeloroReception(new Mason(level, a.above(FLOOR)));
        hall.parquet();
        hall.gallery();
        hall.arcades();
        hall.invitation();
        hall.canopy();
        hall.m.put(0, 0, START, MARK);
    }

    private void parquet() {
        for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) {
            int edge = Math.max(Math.abs(x), Math.abs(z));
            double r = Math.hypot(x, z), petal = Math.cos(12 * Math.atan2(z, x));
            Block tile = DARK;
            if (r < 4 + Math.cos(6 * Math.atan2(z, x))) tile = Blocks.TERRACOTTA;
            if (r < 1.6) tile = WINE;
            // 夜色下内圈也需要照明。双圈灯钉藏在花瓣尖端，空出大块深色地面给预警。
            if (Math.abs(r - 8) < .6 && petal > .88 || Math.abs(r - 16) < .6 && petal < -.92) tile = LIGHT;
            if (r >= 21.5 && r < 22.5) tile = GOLD;
            if (r >= 22.5) tile = r < 24 + 1.3 * petal ? IVORY : WOOD;
            if (r > 24.5 && r < 25.6 && petal > .8) tile = LIGHT;
            if (edge >= 26) tile = IVORY;
            if (z < -22 && Math.abs(x) < 5) tile = runner(x, z);
            m.put(x, 0, z, tile);
            if (edge >= 26 && !(z < -25 && Math.abs(x) <= 6)) {
                m.put(x, 1, z, WOOD);
                m.put(x, 2, z, edge == 26 ? GOLD : IVORY);
            }
        }
    }

    private Block runner(int x, int z) {
        int w = Math.abs(x);
        if (w == 4) return z % 5 == 0 ? LIGHT : GOLD;
        if (w == 3) return FOLD;
        return Math.floorMod(z + w, 8) == 0 ? SILK : WINE;
    }

    private void gallery() {
        for (int z = -61; z < -30; z++) for (int x = -9; x <= 9; x++) {
            int w = Math.abs(x);
            m.put(x, 0, z, w <= 4 ? runner(x, z) : IVORY);
            if (w == 9 || z == -61) {
                m.put(x, 1, z, WOOD);
                m.put(x, 2, z, GOLD);
                m.put(x, 3, z, IVORY);
            }
        }
        for (int s : new int[]{-1, 1}) {
            for (int z = -60; z <= -30; z += 10) {
                m.box(8*s, 8*s, 1, 12, z, z, Blocks.QUARTZ_PILLAR);
                for (int y : new int[]{2, 8, 12}) m.put(8*s, y, z, GOLD);
                m.put(7*s, 6, z, LIGHT);
                m.put(7*s, 5, z, GOLD);
                for (int i = 1; i <= 8; i++) {
                    int y = 10 + (int)Math.round(3 * Math.sin(i * Math.PI / 16));
                    m.put(s*(8-i), y, z, SILK);
                    m.put(s*(8-i), y-1, z, GOLD);
                }
            }
            for (int i = 0; i < 3; i++) {
                int z = -55 + 10*i;
                m.prop(s*6, 1, z-2, "reception_chair", s*90);
                m.prop(s*6, 1, z+2, "reception_chair", s*90);
                m.prop(s*6, 1, z, "reception_gift", s*22);
                m.prop(s*5, 5+i, z, "reception_letter", 160+s*28);
            }
            m.prop(s*6, 9, -45, "reception_cup", s*50);
        }
    }

    // 四面镂空拱廊；远角逐渐断裂，矮墙保持连续。
    private void side(int face, int u, int y, int depth, Block b) {
        switch (face) {
            case 0 -> m.put(u, y, depth, b);
            case 1 -> m.put(depth, y, -u, b);
            case 2 -> m.put(-u, y, -depth, b);
            default -> m.put(-depth, y, u, b);
        }
    }

    private void arcades() {
        for (int face = 0; face < 4; face++) {
            for (int u = -30; u <= 30; u++) {
                int d = Math.abs(u), offset = Math.floorMod(u + 6, 12) - 6;
                boolean gate = face == 2 && d <= 6;
                if (!gate) {
                    for (int y = 3; y <= 5; y++) side(face, u, y, 30, y == 5 ? GOLD : WOOD);
                }
                int arch = 18 - offset * offset / 8;
                if (d > 22 && (face == 1 || face == 3) && (d == 26 || d == 27)) continue;
                if (Math.abs(offset) >= 5 && !gate) {
                    for (int y = 6; y <= 20; y++) {
                        Block material = y == 6 || y == 14 || y == 19 ? GOLD : Blocks.QUARTZ_PILLAR;
                        if (d > 22 && y > 9 && (y + u + face) % 4 == 0) material = Blocks.CRACKED_STONE_BRICKS;
                        side(face, u, y, 30, material);
                    }
                    if (offset == -6) {
                        side(face, u, 9, 29, GOLD);
                        side(face, u, 10, 29, LIGHT);
                        side(face, u, 11, 29, Blocks.YELLOW_STAINED_GLASS);
                    }
                }
                side(face, u, arch, 30, LIGHT);
                for (int y = arch+1; y <= 20; y++) side(face, u, y, 30, y == 20 ? GOLD : IVORY);
                int drape = 15 + offset*offset/8;
                side(face, u, drape, 29, GOLD);
                side(face, u, drape+1, 29, SILK);
                if (offset == 0) side(face, u, drape-1, 29, LIGHT);
            }
        }
        for (int s : new int[]{-1, 1}) {
            for (int i = -2; i <= 2; i++) {
                int z = i * 9;
                m.prop(28*s, 3, z, "reception_chair", 90*s);
                m.prop(27*s, 5, z+3, "reception_letter", 78*s);
                m.prop(28*s, 3, z-3, "reception_gift", 35*s);
                if (i != 0) tilted(27*s, 11, z, "reception_chair", s*90, i == -2 ? 180 : i*s*21);
            }
            m.prop(19*s, 3, 27, "reception_pour", s*12);
            m.prop(17*s, 3, -28, "reception_cup", s*60);
            m.prop(10*s, 3, -28, "reception_chair", 0);
        }
    }

    private void tilted(int x, int y, int z, String name, float yaw, float pitch) {
        BlockPos p = m.anchor().offset(x,y,z);
        m.level().getChunkAt(p);
        BarrierPropEntity.spawn(m.level(), p, name, yaw, pitch);
    }

    // 正南整面墙是一封未拆的请柬。蜡封下只有一把朝着来路的高背椅。
    private void invitation() {
        for (int x = -12; x <= 12; x++) {
            int w = Math.abs(x);
            for (int y = 5; y <= 19; y++) {
                boolean seam = y == 11+w/2 || y == 12-w/2;
                Block paper = w == 12 || y == 5 || y == 19 ? GOLD : seam ? FOLD : y > 11+w/2 ? PEARL : IVORY;
                m.put(x, y, 28, paper);
                if (w*w+(y-11)*(y-11) <= 6) m.put(x,y,27,WINE);
            }
        }
        m.put(0, 11, 26, LIGHT);
        m.prop(0, 3, 27, "reception_chair", 180);
        for (int s : new int[]{-1,1}) {
            m.prop(s*3, 3, 27, "reception_gift", s*25);
            for (int i = 1; i <= 11; i++) {
                int half = i == 11 ? 2 : Math.min(4, 1+i/2);
                int y = 21 + i/4;
                for (int dy = -half; dy <= half; dy++) {
                    Block silk = Math.abs(dy) == half ? GOLD : dy == 0 ? FOLD : SILK;
                    m.put(s*i, y+dy, 27, silk);
                }
                int x = s*(2+i/2);
                m.box(x-1, x+1, 21-i, 21-i, 26, 26, SILK);
                m.put(x+s, 21-i, 26, GOLD);
            }
        }
        m.box(-1, 1, 20, 22, 25, 27, GOLD);
        m.put(0, 21, 24, LIGHT);
    }

    private void canopy() {
        // 八条垂下再扬起的金绸汇到吊灯，绸带间能直接看见暮色。
        for (int s : new int[]{-1, 1}) for (int i = 0; i <= 30; i++) {
            int y = 28 - (int)Math.round(8.0*i/30 + 6*Math.sin(Math.PI*i/30));
            for (int w = -1; w <= 1; w++) {
                Block b = w == 0 ? SILK : GOLD;
                m.put(s*i, y, w, b);
                m.put(w, y, s*i, b);
                m.put(s*i, y, i+w, b);
                m.put(s*i, y, -i+w, b);
            }
        }
        m.box(0, 0, 15, 28, 0, 0, Blocks.CHAIN);
        for (int r : new int[]{3, 6}) {
            int y = 12+r;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.abs(Math.hypot(x,z)-r) <= .55) m.put(x, y, z, GOLD);
            }
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                int x = (int)Math.round(r*Math.cos(angle)), z = (int)Math.round(r*Math.sin(angle));
                m.put(x, y+1, z, LIGHT);
                m.put(x, y+2, z, Blocks.YELLOW_STAINED_GLASS);
                m.put(x, y-1, z, Blocks.CHAIN);
                m.put(x, y-2, z, Blocks.END_ROD);
                for (int j = 0; j <= r; j++) {
                    m.put((int)Math.round(j*Math.cos(angle)), y+(r-j)/2, (int)Math.round(j*Math.sin(angle)), GOLD);
                }
            }
        }
        m.box(0,0,12,14,0,0,LIGHT);
        m.put(0,11,0,Blocks.YELLOW_STAINED_GLASS);
    }
}
