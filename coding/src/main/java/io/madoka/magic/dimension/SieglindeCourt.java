package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 希格琳德：从忏悔回廊望去，钟楼的长针差一格才到午夜；地上的倒影却已经走过午夜。 */
final class SieglindeCourt {
    static final String THEME = "sieglinde";
    private static final int START = -75, FLOOR = 3, RING = 23;
    private static final Block MARK = Blocks.CHISELED_DEEPSLATE;
    private static final Block WALL = Blocks.DEEPSLATE_BRICKS, INK = Blocks.DEEPSLATE_TILES;
    private static final Block FRAME = Blocks.POLISHED_BLACKSTONE_BRICKS, DARK = Blocks.BLACK_CONCRETE;
    private static final Block BRASS = Blocks.CUT_COPPER, PATINA = Blocks.OXIDIZED_CUT_COPPER;
    private static final Block BONE = Blocks.CALCITE, LIGHT = Blocks.SEA_LANTERN;
    private static final Block WINE = Blocks.RED_NETHER_BRICKS, GLOW = Blocks.SHROOMLIGHT;
    private final Mason m;

    private SieglindeCourt(Mason mason) { m = mason; }

    static BlockPos entry(BlockPos a) { return a.offset(0, FLOOR+1, START); }
    static BlockPos center(BlockPos a) { return a.offset(0, FLOOR+1, 0); }
    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(entry(a).below()).is(MARK);
    }

    static BlockPos trigger(BlockPos a, Vec3 p) {
        double x = p.x - a.getX() - .5, z = p.z - a.getZ() - .5, y = p.y - a.getY();
        return y >= FLOOR+.8 && y < 48 && x*x+z*z <= RING*RING ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        SieglindeCourt court = new SieglindeCourt(new Mason(level, a));
        court.dial();
        court.corridor();
        court.belfry();
        court.m.put(0, FLOOR, START, MARK);
    }

    /** 十二枚长刻度、四十八枚短刻度。角度舍入后换回格距，避免斜刻度越往外越粗。 */
    private static Block face(int x, int up, double radius, boolean reflection) {
        double r = Math.hypot(x, up), edge = radius-r;
        double tick = Math.atan2(x, up)*30/Math.PI;
        int nearest = (int)Math.round(tick);
        boolean hour = nearest%5 == 0;
        if (edge < .85) return BRASS;
        if (edge < (hour ? 3.9 : 2.0) && Math.abs(tick-nearest)*r*Math.PI/30 < (hour ? .74 : .43)) {
            return hour ? LIGHT : PATINA;
        }
        if (r < 1.5) return r < .6 ? GLOW : BRASS;
        if (Math.abs(edge-4.7) < .44) return PATINA;
        if (r <= radius-4) {
            // 钟楼指向十一点五十五分，地面长针镜像错位一小时刻度。
            int dx = reflection ? -x : x;
            if (up > 0 && Math.abs(.866*dx + .5*up) < .69) return BONE;
            if (up > 0 && Math.abs(dx) < .55 && r <= radius*.49) return BRASS;
        }
        if (!reflection && r < radius-5 && Math.abs(x - 3 - Math.round(up*.31) - (up/3%2)) < 1) return WINE;
        return reflection ? ((x & 3) == 0 && (up & 3) == 0 ? WALL : INK) : DARK;
    }

    private void dial() {
        // 使魔取半径 6..16 的高度图；整片内庭不悬挂任何实体或方块。
        for (int x=-35; x<=35; x++) for (int z=-35; z<=35; z++) {
            double r = Math.hypot(x,z);
            if (r > 35) continue;
            Block tile = r <= RING ? face(x,z,RING,true) : r < 24 ? WINE
                    : r < 29 ? WALL : r < 30 ? PATINA : INK;
            m.put(x,FLOOR,z,tile);
            if (z < 0 && Math.abs(x) <= 8) continue;
            if (r >= 33.5) {
                int h = 9 + (int)Math.round(2*Math.cos(12*Math.atan2(x,z)));
                m.box(x,x,4,h,z,z,WALL);
                m.put(x,h+1,z,FRAME);
                m.put(x,6,z,PATINA);
            }
        }
        // 北面空出前门，南面留给巨钟。两侧十座空席以冷光泪痕代替观众。
        for (int i=1; i<12; i++) {
            if (i == 6) continue;
            double angle = i*Math.PI/6;
            int x = (int)Math.round(32*Math.sin(angle)), z = (int)Math.round(32*Math.cos(angle));
            int height = 17 + (i%3)*3;
            m.box(x-1,x+1,4,height,z-1,z+1,FRAME);
            m.box(x-1,x+1,height-3,height-3,z-1,z+1,BRASS);
            m.box(x,x,height+1,height+3,z,z,PATINA);
            m.put(x,height+4,z,LIGHT);
            int u = x - (int)Math.round(2*Math.sin(angle));
            int v = z - (int)Math.round(2*Math.cos(angle));
            m.box(u,u,8,height-5,v,v,WINE);
            m.put(u,height-6,v,LIGHT);
            m.put(u,7,v,BRASS);
            m.box(x,x,height+5,height+7,z,z,Blocks.CHAIN);
            m.put(x,height+8,z,BRASS);
        }
    }

    /** 逐段降低的拱顶、逐段熄灭的竖窗；始终保留宽十一格的直通走道。 */
    private void corridor() {
        m.box(-8,8,4,16,START-5,START-5,WALL);
        for (int z=START-5; z<=-32; z++) {
            int step = z-START+5, bay = step/8, k = step%8;
            int top = 17-bay;
            for (int x=-8; x<=8; x++) {
                int d = Math.abs(x);
                m.put(x,FLOOR,z,d == 3 ? BRASS : d < 3 ? WINE : d == 6 ? PATINA : INK);
                int roof = top - Math.max(0,d-3);
                m.put(x,roof,z,k == 0 ? PATINA : FRAME);
                if (k == 0 || k == 7) {
                    m.box(x,x,roof-1,roof+1,z,z,FRAME);
                    if (d == 0) m.put(x,roof-1,z,GLOW);
                }
                if (d == 8) m.box(x,x,4,roof,z,z,WALL);
            }
            for (int s : new int[]{-1,1}) {
                if (k == 0) {
                    m.box(s*7-1,s*7+1,4,top-3,z,z,FRAME);
                    m.put(s*6,6,z,BRASS);
                } else if (k >= 2 && k <= 6) {
                    int rise = Math.min(top-5, 10-Math.abs(k-4));
                    for (int y=5; y<=rise; y++) {
                        boolean seam = k == 2 || k == 6 || y == rise || y == 5;
                        m.put(s*8,y,z,seam ? BRASS : k == 4 && y <= 9-bay ? LIGHT : WINE);
                    }
                    m.put(s*7,4,z,FRAME);
                    if (k == 4) m.put(s*7,5,z,bay < 3 ? GLOW : PATINA);
                }
            }
        }
        // 石门两侧一直接到圆墙，避免从拱廊最后一段侧面绕到场外。
        for (int s : new int[]{-1,1}) {
            m.box(s*8,s*8,4,9,-35,-31,FRAME);
            m.box(s*7-1,s*7+1,4,15,-33,-32,WALL);
            m.box(s*7,s*7,7,13,-31,-31,LIGHT);
        }
    }

    /** 南端塔体。表盘四周是分离的外弧，钟锤被两根链条固定在半空。 */
    private void belfry() {
        for (int x=-20; x<=20; x++) for (int y=4; y<=44; y++) {
            int up = y-24;
            double r = Math.hypot(x,up);
            if (r <= 16) {
                m.put(x,y,36,FRAME);
                m.put(x,y,35,face(x,up,16,false));
            } else if (r <= 17.6) {
                m.box(x,x,y,y,35,37,FRAME);
            } else if (r >= 19 && r < 20.4 && Math.abs(x) > 2 && Math.abs(up) > 1) {
                m.put(x,y,35,(x+up)%7 == 0 ? LIGHT : PATINA);
            }
        }
        for (int s : new int[]{-1,1}) {
            int x=s*15;
            m.box(x-2,x+2,3,39,37,40,WALL);
            m.box(x-1,x+1,40,43,37,39,FRAME);
            m.box(x,x,44,48,38,38,BRASS);
            m.put(x,46,38,GLOW);
            m.box(x,x,9,39,36,36,PATINA);
            m.box(s*2,s*2,8,10,33,33,Blocks.CHAIN);
            m.box(s*2,s*2,11,11,33,35,BRASS);
        }
        m.box(-3,3,7,7,32,34,BRASS);
        m.box(-1,1,5,6,32,34,GLOW);
        m.put(0,4,33,BRASS);
    }
}
