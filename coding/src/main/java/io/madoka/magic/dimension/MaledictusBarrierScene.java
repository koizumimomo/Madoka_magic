package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 咒翼灵骸：废王庭院 → 王旗拱廊 → 倒冠王座厅。装饰不参与战斗。 */
public final class MaledictusBarrierScene {
    public static final String THEME = "maledictus";

    private static final int FLOOR = 3;
    private static final int FEET = FLOOR + 1;
    private static final int COURT_NORTH = -69;
    private static final int ENTRY_Z = -65;
    private static final int GALLERY_NORTH = -46;
    private static final int GATE = -22;
    private static final int BACK = 27;
    private static final int EDGE = 25;
    private static final int AISLE_ROOF = FEET + 20;
    private static final int NAVE_ROOF = FEET + 28;

    private static final Block MARKER = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private static final Block WALL = Blocks.DEEPSLATE_BRICKS;
    private static final Block TRIM = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block TILE = Blocks.DEEPSLATE_TILES;
    private static final Block PALE = Blocks.POLISHED_ANDESITE;
    private static final Block RED = Blocks.RED_TERRACOTTA;
    private static final Block GOLD = Blocks.YELLOW_TERRACOTTA;
    private static final Block LIGHT = Blocks.OCHRE_FROGLIGHT;
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState()
            .setValue(LanternBlock.HANGING, true);

    private MaledictusBarrierScene() {}

    static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, FEET, ENTRY_Z);
    }

    static BlockPos bossPoint(BlockPos anchor) {
        return anchor.offset(0, FEET, 11);
    }

    static BlockPos exitPoint(BlockPos anchor) {
        return anchor.above(FEET);
    }

    public static BlockPos guardPoint(BlockPos anchor, String entityPath) {
        return switch (entityPath) {
            case "draugr" -> anchor.offset(-9, FEET, -57);
            case "aptrgangr" -> anchor.offset(9, FEET, -52);
            case "royal_draugr" -> anchor.offset(-4, FEET, -28);
            case "elite_draugr" -> anchor.offset(4, FEET, -28);
            default -> null;
        };
    }

    static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(playerPoint(anchor).below()).is(MARKER);
    }

    static boolean isInsideArena(BlockPos anchor, Vec3 pos) {
        double x = pos.x - anchor.getX();
        double y = pos.y - anchor.getY();
        double z = pos.z - anchor.getZ();
        return x >= -EDGE + 1 && x < EDGE && z >= GATE + 1 && z < BACK
                && y >= FEET - 0.25D && y < AISLE_ROOF;
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Scene scene = new Scene(level, anchor);
        buildCourt(scene);
        buildGallery(scene);
        buildHall(scene);
        scene.set(0, FLOOR, ENTRY_Z, MARKER);
    }

    private static void buildCourt(Scene s) {
        int edge = 15;
        s.floor(edge, COURT_NORTH, GALLERY_NORTH - 1);
        s.box(-edge, edge, FEET, FEET + 4, COURT_NORTH, COURT_NORTH, WALL);
        s.box(-3, 3, FEET, FEET + 5, COURT_NORTH, COURT_NORTH, TRIM);
        s.box(-4, 4, FEET + 6, FEET + 6, COURT_NORTH, COURT_NORTH, PALE);
        s.carpet(COURT_NORTH + 1, GALLERY_NORTH - 1, 2);
        s.gate(edge, FEET + 8, GALLERY_NORTH - 1, 5, 7);
        for (int side : new int[]{-1, 1}) {
            int x = side * edge;
            s.box(x, x, FEET, FEET + 3, COURT_NORTH + 1, GALLERY_NORTH - 2, WALL);
            for (int z = -66; z <= -51; z += 5) {
                s.box(x, x, FEET + 4, FEET + 6 + Math.floorMod(z, 3), z, z, TRIM);
                s.set(side * 6, FEET, z, TRIM);
                if (z != -56 || side == 1) {
                    s.set(side * 6, FEET + 1, z, Blocks.SOUL_LANTERN);
                }
            }
        }

        // 西侧不挡主路的敞口祭室：王冠宽边在上，三枚尖齿垂向石台。
        s.box(-20, -16, FLOOR, FLOOR, -62, -53, TILE);
        s.box(-20, -20, FEET, FEET + 6, -62, -53, WALL);
        s.box(-19, -16, FEET, FEET + 6, -62, -62, WALL);
        s.box(-19, -16, FEET, FEET + 6, -53, -53, WALL);
        s.box(-20, -15, FEET + 7, FEET + 7, -62, -53, TRIM);
        s.box(-15, -15, FEET, FEET + 2, -60, -55, Blocks.AIR);
        s.box(-19, -18, FEET, FEET, -60, -55, TRIM);
        s.box(-19, -19, FEET + 4, FEET + 4, -60, -56, GOLD);
        for (int z = -60; z <= -56; z += 2) {
            s.set(-19, FEET + 3, z, GOLD);
        }
        s.set(-18, FEET + 1, -58, Blocks.SOUL_LANTERN);
    }

    private static void buildGallery(Scene s) {
        int edge = 9;
        int roof = FEET + 10;
        s.floor(edge, GALLERY_NORTH, GATE - 1);
        s.carpet(GALLERY_NORTH, GATE - 1, 2);
        s.box(-edge, edge, roof, roof, GALLERY_NORTH, GATE - 1, TRIM);
        s.gate(edge, roof - 1, GALLERY_NORTH, 5, 7);
        for (int side : new int[]{-1, 1}) {
            int x = side * edge;
            s.box(x, x, FEET, roof - 1, GALLERY_NORTH + 1, GATE - 1, WALL);
            for (int z : new int[]{-42, -35, -28}) {
                int pillar = side * 7;
                s.box(pillar, pillar, FEET, FEET + 7, z, z, PALE);
                s.box(Math.min(pillar, side * 5), Math.max(pillar, side * 5), FEET + 7, FEET + 7, z, z, PALE);
                s.set(side * 6, FEET + 6, z, WALL);
                s.pennant(side * 6, FEET + 5, z, side * 5, (z + 42) / 7 - 1);
                s.set(side * 3, roof - 2, z, LANTERN);
                s.set(side * 3, roof - 1, z, Blocks.CHAIN);
            }
        }
        // 拱脚收窄、拱顶抬高，地面始终同一高度。
        for (int z : new int[]{-42, -35, -28}) {
            s.box(-5, 5, FEET + 8, FEET + 8, z, z, PALE);
        }
    }

    private static void buildHall(Scene s) {
        s.floor(EDGE, GATE, BACK);
        s.carpet(GATE, 19, 3);
        s.gate(EDGE, NAVE_ROOF - 1, GATE, 6, 8);
        s.box(-EDGE, EDGE, FEET, NAVE_ROOF - 1, BACK, BACK, WALL);
        s.box(-18, 18, NAVE_ROOF, NAVE_ROOF, GATE, BACK, TRIM);
        for (int side : new int[]{-1, 1}) {
            int wall = side * EDGE;
            int ridge = side * 18;
            s.box(wall, wall, FEET, AISLE_ROOF, GATE + 1, BACK - 1, WALL);
            s.box(Math.min(wall, ridge), Math.max(wall, ridge), AISLE_ROOF, AISLE_ROOF, GATE, BACK, TRIM);
            s.box(ridge, ridge, AISLE_ROOF + 1, NAVE_ROOF - 1, GATE + 1, BACK - 1, WALL);
            for (int z : new int[]{-16, -7, 2, 11, 20}) {
                int pillar = side * 21;
                s.box(pillar, pillar, FEET, AISLE_ROOF - 1, z, z, PALE);
                s.box(pillar, pillar, FEET, FEET + 1, z - 1, z + 1, TRIM);
                s.box(Math.min(pillar, ridge), Math.max(pillar, ridge), AISLE_ROOF - 2, AISLE_ROOF - 2, z, z, PALE);
                s.box(ridge, ridge, AISLE_ROOF - 1, NAVE_ROOF - 1, z, z, PALE);
                s.set(side * 19, AISLE_ROOF - 3, z, LIGHT);
                s.pennant(side * 19, AISLE_ROOF - 4, z, side * 18, (z + 16) / 9 % 3 - 1);
                s.set(side * 7, NAVE_ROOF - 2, z, LIGHT);
                s.set(side * 7, NAVE_ROOF - 1, z, TRIM);
            }
        }

        // 两侧灯带与中心徽记都嵌入地面，柱子则退到走位区之外。
        for (int side : new int[]{-1, 1}) {
            s.box(side * 12, side * 12, FLOOR, FLOOR, GATE + 1, 21, PALE);
            for (int z : new int[]{-16, -7, 2, 11, 20}) {
                s.set(side * 12, FLOOR, z, LIGHT);
            }
        }
        s.box(-5, 5, FLOOR, FLOOR, -1, -1, GOLD);
        for (int x : new int[]{-4, 0, 4}) {
            s.box(x, x, FLOOR, FLOOR, 0, 2, GOLD);
        }
        s.set(0, FLOOR, 0, LIGHT);
        buildThrone(s);
    }

    private static void buildThrone(Scene s) {
        // 深处两阶台基，空王座本身靠墙；首领和出口都在台阶外的同高地面。
        s.box(-8, 8, FEET, FEET, 21, BACK - 1, TRIM);
        s.box(-6, 6, FEET + 1, FEET + 1, 23, BACK - 1, PALE);
        s.box(-2, 2, FEET + 2, FEET + 2, 24, 26, RED);
        s.box(-2, 2, FEET + 3, FEET + 8, 26, 26, RED);
        for (int x : new int[]{-3, 3}) {
            s.box(x, x, FEET + 2, FEET + 3, 24, 26, TRIM);
            s.box(x, x, FEET + 4, FEET + 9, 26, 26, PALE);
            s.set(x, FEET + 10, 26, LIGHT);
        }
        s.box(-2, 2, FEET + 9, FEET + 9, 26, 26, PALE);

        // 王座上方的倒冠徽记与侧室呼应。背光嵌在墙里，不悬在战斗空间里。
        s.box(-8, 8, FEET + 11, FEET + 20, BACK, BACK, TRIM);
        s.box(-7, 7, FEET + 18, FEET + 19, BACK, BACK, GOLD);
        for (int x : new int[]{-7, 0, 7}) {
            s.box(x, x, FEET + 15, FEET + 17, BACK, BACK, GOLD);
            s.set(x, FEET + 14, BACK, LIGHT);
        }
        s.box(-4, 4, FEET + 21, FEET + 21, BACK, BACK, LIGHT);
        for (int side : new int[]{-1, 1}) {
            s.box(side * 10, side * 10, FEET + 4, FEET + 19, BACK, BACK, PALE);
            s.box(side * 13, side * 13, FEET + 5, FEET + 17, BACK, BACK, LIGHT);
        }
    }

    private record Scene(ServerLevel level, BlockPos anchor) {
        void set(int x, int y, int z, Block block) {
            set(x, y, z, block.defaultBlockState());
        }

        void set(int x, int y, int z, BlockState state) {
            level.setBlock(anchor.offset(x, y, z), state, Block.UPDATE_CLIENTS);
        }

        void box(int x0, int x1, int y0, int y1, int z0, int z1, Block block) {
            BlockState state = block.defaultBlockState();
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    for (int y = y0; y <= y1; y++) {
                        set(x, y, z, state);
                    }
                }
            }
        }

        void floor(int edge, int z0, int z1) {
            for (int z = z0; z <= z1; z++) {
                for (int x = -edge; x <= edge; x++) {
                    int wear = Math.floorMod((x * 13) ^ (z * 29), 31);
                    set(x, FLOOR, z, wear < 4 ? Blocks.CRACKED_DEEPSLATE_TILES : wear < 8 ? WALL : TILE);
                }
            }
        }

        void carpet(int z0, int z1, int halfWidth) {
            box(-halfWidth + 1, halfWidth - 1, FLOOR, FLOOR, z0, z1, RED);
            for (int x : new int[]{-halfWidth, halfWidth}) {
                for (int z = z0; z <= z1; z++) {
                    set(x, FLOOR, z, Math.floorMod(z, 5) == 0 ? LIGHT : GOLD);
                }
            }
        }

        void gate(int edge, int top, int z, int opening, int clearance) {
            box(-edge, -opening - 1, FEET, FEET + clearance - 1, z, z, WALL);
            box(opening + 1, edge, FEET, FEET + clearance - 1, z, z, WALL);
            box(-edge, edge, FEET + clearance, top, z, z, WALL);
            for (int side : new int[]{-1, 1}) {
                box(side * (opening + 1), side * (opening + 1), FEET, FEET + clearance, z, z, PALE);
                set(side * opening, FEET + clearance - 1, z, PALE);
                set(side * (opening - 1), FEET + clearance, z, LIGHT);
            }
            box(-opening, opening, FEET + clearance + 1, FEET + clearance + 1, z, z, PALE);
        }

        void pennant(int x, int top, int z, int inner, int tearSide) {
            box(Math.min(x, inner), Math.max(x, inner), top + 1, top + 1, z, z, TRIM);
            box(x, x, top - 2, top, z, z, Blocks.RED_WOOL);
            box(inner, inner, top - 2, top, z, z, Blocks.BLACK_WOOL);
            set(inner, top - 1, z, GOLD);
            set(x, top - 3, z, Blocks.RED_WOOL);
            if (tearSide <= 0) {
                set(inner, top - 3, z, Blocks.BLACK_WOOL);
            }
            if (tearSide != 0) {
                set(tearSide < 0 ? inner : x, top - 4, z, Blocks.RED_WOOL);
            }
        }
    }
}
