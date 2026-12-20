package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 蛮勇的魔女 · 向陨星冲锋。北侧跑道通向火山口，整座场地与原平原齐平。 */
final class BrunhildeCaldera {
    static final String THEME = "brunhilde";
    private static final int FLOOR = 3, START = -73, RIM = 36, TRIGGER = 26;
    private static final Block MARK = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private static final Block ASH = Blocks.GRAY_TERRACOTTA;
    private static final Block LAVA = Blocks.SHROOMLIGHT;
    private static final Block TUSK = Blocks.BONE_BLOCK;
    private static final Block COAL = Blocks.BLACKSTONE;
    private static final Block BRICK = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block SCARLET = Blocks.RED_NETHER_BRICKS;
    private static final Block RUST = Blocks.RED_TERRACOTTA;
    private static final Block FIRE = Blocks.ORANGE_CONCRETE;
    private static final Block ORE = Blocks.GILDED_BLACKSTONE;
    private final Mason m;

    private BrunhildeCaldera(Mason mason) { m = mason; }
    static BlockPos entry(BlockPos a) { return a.offset(0, FLOOR+1, START); }
    static BlockPos center(BlockPos a) { return a.above(FLOOR+1); }
    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(entry(a).below()).is(MARK);
    }
    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - .5, z = player.z - a.getZ() - .5;
        double y = player.y - a.getY();
        return x*x + z*z <= TRIGGER*TRIGGER && y >= FLOOR+.8 && y < 44 ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        BrunhildeCaldera court = new BrunhildeCaldera(new Mason(level, a));
        court.ring();
        court.procession();
        court.crater();
        court.m.put(0, FLOOR, START, MARK);
    }

    // 内圈为平面。裂隙是嵌地灯和陶瓦，不在跑道放岩浆、火焰、地毯或伤害方块。
    private void ring() {
        for (int x=-44; x<=44; x++) for (int z=-44; z<=44; z++) {
            double r = Math.hypot(x,z);
            if (r > 44 || (z < 0 && Math.abs(x) <= 12 && r >= RIM)) continue;
            double a = Math.atan2(x,z);
            double spoke = Math.cos(16*a);
            Block tile;
            if (r < TRIGGER-.5) {
                tile = ASH;
                if (r < 7) tile = r < 6 ? SCARLET : ORE;
                // 中心是两枚向南汇合的象牙，沿用战旗的 V 形徽记。
                int w = Math.abs(x);
                if (w <= 4 && z >= -4 && Math.abs(z + 2*w - 4) <= 1) tile = TUSK;
                if (w+Math.abs(z+1) <= 1) tile = LAVA;
                if (r > 9 && x%10==0 && z%10==0) tile = LAVA;
            } else if (r <= TRIGGER+.5) tile = spoke > .87 ? LAVA : RUST;
            else if (r < 30) tile = spoke > .72+(r-27)*.09 ? SCARLET : ASH;
            else if (r < 32) tile = spoke > .8 ? TUSK : BRICK;
            else if (r < RIM) {
                double vein = Math.sin(19*a + .6*r + Math.sin(7*a)*2);
                tile = vein > .84 ? LAVA : vein > .48 ? FIRE : COAL;
            } else {
                // 三层看台；分区立柱的亮缝向上贯穿三排座席。
                int tier = (int)((r-RIM)/3);
                int top = FLOOR + 2 + tier*2;
                boolean seam = spoke > .97;
                for (int y=FLOOR+1; y<=top; y++) {
                    Block b = seam ? (y==top ? LAVA : SCARLET) : y==top ? (tier==1 ? RUST : BRICK) : COAL;
                    m.put(x,y,z,b);
                }
                continue;
            }
            m.put(x,FLOOR,z,tile);
        }
        for (int i=-6; i<=6; i++) {
            double a = i*Math.PI/8;
            int x = (int)Math.round(40*Math.sin(a)), z = (int)Math.round(40*Math.cos(a));
            if (i==0) continue;
            float yaw = (float)Math.toDegrees(Math.atan2(x,-z));
            m.prop(x, FLOOR+5, z, Math.abs(i)%3 == 1 ? "caldera_drum" : "caldera_standard", yaw);
        }
    }

    private void procession() {
        for (int z=START-5; z<=-32; z++) {
            for (int x=-12; x<=12; x++) {
                int w = Math.abs(x);
                if (Math.hypot(x,z)<RIM) continue;
                int step = Math.floorMod(z+w,8);
                Block b = w<=4 ? (step==0 ? RUST : SCARLET) : w==5 ? (step==0 ? LAVA : ORE)
                        : w==10 ? FIRE : w==11 ? LAVA : BRICK;
                m.put(x,FLOOR,z,b);
            }
        }
        m.box(-12,12,4,6,START-5,START-5,BRICK);
        m.prop(0,4,-55,"caldera_maw",180);
        for (int s : new int[]{-1,1}) {
            int x=s*12;
            for (int z=START-5; z<=-34; z++) {
                m.box(x,x,4,5,z,z,COAL);
                m.put(x,6,z,z%4==0 ? LAVA : BRICK);
            }
            m.prop(s*8,4,-67,"caldera_standard",s*121);
            m.prop(s*8,4,-43,"caldera_drum",s*132);
            m.prop(s*15,6,-34,"caldera_standard",s*151);
            for (int z : new int[]{-70,-61,-49,-39}) {
                int h = (z==-61 || z==-49) ? 12 : 8;
                m.box(x-1,x+1,4,h,z-1,z+1,Blocks.BASALT);
                m.box(x-1,x+1,h+1,h+1,z-1,z+1,ORE);
                m.box(x,x,h+2,h+3,z,z,LAVA);
                m.put(x,h+4,z,Blocks.ORANGE_STAINED_GLASS);
            }
        }
    }

    // 南侧火山的斜坡用同心薄壳构成；熔沟朝向场心，顶部留出火口。
    private void crater() {
        for (int y=0; y<24; y++) {
            double radius = 22 - y*.64;
            for (int x=-24; x<=24; x++) for (int dz=-24; dz<=24; dz++) {
                double r = Math.hypot(x,dz);
                if (Math.abs(r-radius)>3) continue;
                double a = Math.atan2(x,-dz);
                double edge = radius + 1.2*Math.sin(5*a) + .7*Math.sin(11*a);
                if (r > edge || r < edge-1.65) continue;
                double flow = Math.cos(8*a + .35*Math.sin(y*.47));
                Block b = y==23 || flow>.89 ? LAVA : flow>.63 ? FIRE
                        : flow>.39 || y>=21 ? SCARLET : (y/4)%2==0 ? COAL : Blocks.SMOOTH_BASALT;
                m.put(x,4+y,68+dz,b);
            }
        }
        for (int s : new int[]{-1,1}) {
            for (int i=0; i<7; i++) {
                int x = s*(22+i*4), z = 41-i*3;
                int height = 10 + (i*7)%13;
                m.box(x-1,x+1,4,height,z-1,z+1,Blocks.BASALT);
                m.box(x-1,x+1,height+1,height+1,z-1,z+1,ORE);
                m.box(x,x,5,height,z-2,z-2,LAVA);
                m.box(x,x,height+2,height+4,z,z,TUSK);
            }
        }
    }
}
