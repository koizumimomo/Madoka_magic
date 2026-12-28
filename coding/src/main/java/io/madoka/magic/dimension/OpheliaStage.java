package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 武旦的露天戏台。北侧花道入场，南侧是月下折梅的绣幕。 */
final class OpheliaStage {
    private static final int FLOOR = 3, START = -48, RIM = 25;
    private static final Block INK = Blocks.BLACK_CONCRETE;
    private static final Block TILE = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block WOOD = Blocks.DARK_OAK_PLANKS;
    private static final Block BOARD = Blocks.SPRUCE_PLANKS;
    private static final Block POST = Blocks.RED_TERRACOTTA;
    private static final Block RED = Blocks.RED_CONCRETE;
    private static final Block VELVET = Blocks.RED_NETHER_BRICKS;
    private static final Block GOLD = Blocks.GOLD_BLOCK;
    private static final Block BRASS = Blocks.YELLOW_TERRACOTTA;
    private static final Block PAPER = Blocks.SMOOTH_SANDSTONE;
    private static final Block LAMP = Blocks.OCHRE_FROGLIGHT;
    private static final Block MARK = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private final Mason m;

    private OpheliaStage(Mason m) { this.m = m; }

    static BlockPos center(BlockPos a) { return a.above(FLOOR + 1); }
    static BlockPos entry(BlockPos a) { return center(a).north(-START); }
    static boolean built(ServerLevel level, BlockPos a) { return level.getBlockState(entry(a).below()).is(MARK); }

    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - .5, z = player.z - a.getZ() - .5;
        double y = player.y - center(a).getY();
        return Math.abs(x) < RIM && z >= -18.5 && z < RIM && y >= -.25 && y < 14 ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) return;
        var stage = new OpheliaStage(new Mason(level, a.above(FLOOR)));
        stage.boards();
        stage.flowerPath();
        stage.backdrop();
        for (int s : new int[]{-1, 1}) {
            stage.gallery(s);
            stage.drum(s * 20, RIM);
            stage.drum(s * 15, -RIM);
        }
        stage.frame(-RIM, 14);
        stage.frame(RIM, 22);
        stage.m.put(0, 0, START, MARK);
    }

    // 内场只做齐平的嵌花。不能铺地毯或台阶，否则冲锋的贴地检查会提前截断左右分身。
    private void boards() {
        for (int x = -RIM; x <= RIM; x++) for (int z = -RIM; z <= RIM; z++) {
            int w = Math.abs(x), d = Math.abs(z), edge = Math.max(w, d);
            double r = Math.hypot(x, z);
            Block tile = w % 6 == 3 ? WOOD : BOARD;
            if (r < 6 + 1.6 * Math.cos(5 * Math.atan2(x, z))) tile = POST;
            if (r < 2) tile = BRASS;
            if (r >= 8 && r < 9) tile = WOOD;
            if (r >= 17.5 && r < 18.5) tile = BRASS;
            if (edge >= 21) tile = WOOD;
            if (edge == 23) tile = ModBlocks.BARRIER_FLOORS.get("ophelia").block().get();
            if (edge == 24) tile = BRASS;
            if (z < -18 && w <= 5) tile = runner(w, z);
            if (w % 10 == 5 && d % 10 == 5 || w == 0 && d == 0) tile = LAMP;
            m.put(x, 0, z, tile);
        }
        for (int x = -RIM; x <= RIM; x++) {
            if (Math.abs(x) > 6) m.box(x, x, 1, 3, -RIM, -RIM, WOOD);
            m.box(x, x, 1, 3, RIM, RIM, WOOD);
        }
    }

    private Block runner(int w, int z) {
        if (w == 5) return z % 4 == 0 ? LAMP : GOLD;
        if (w >= 3) return WOOD;
        return w == 2 ? VELVET : POST;
    }

    private void flowerPath() {
        for (int z = START - 4; z < -RIM; z++) {
            for (int x = -6; x <= 6; x++) m.put(x, 0, z, runner(Math.abs(x), z));
            for (int s : new int[]{-1, 1}) {
                int x = s * 6;
                m.box(x, x, 1, 2, z, z, WOOD);
                m.put(x, 3, z, POST);
                if ((z + RIM) % 6 != 0) continue;
                m.box(x, x, 3, 8, z, z, POST);
                m.box(x - 1, x + 1, 8, 8, z, z, TILE);
                lantern(s * 5, 7, z);
            }
        }
        m.box(-6, 6, 1, 3, START - 4, START - 4, WOOD);
    }

    private void lantern(int x, int top, int z) {
        m.put(x, top, z, GOLD);
        m.put(x, top - 1, z, RED);
        m.put(x, top - 2, z, LAMP);
        m.put(x, top - 3, z, RED);
        m.put(x, top - 4, z, BRASS);
    }

    // 两层空看楼，挑檐和灯笼只探出台边一格。
    private void gallery(int side) {
        int x = side * RIM;
        for (int z = -RIM; z <= RIM; z++) {
            m.box(x, x, 1, 3, z, z, WOOD);
            m.box(x + 3 * side, x + 3 * side, 1, 15, z, z, INK);
            for (int y : new int[]{3, 10}) {
                for (int i = -1; i <= 3; i++) m.put(x + side * i, y, z, i < 0 ? TILE : WOOD);
                m.put(x, y + 1, z, z % 2 == 0 ? POST : VELVET);
                m.put(x, y + 2, z, BRASS);
                if (z % 10 == 0) lantern(x, y + 6, z);
            }
            if (Math.floorMod(z, 10) == 5) {
                m.box(x, x, 1, 17, z, z, POST);
                for (int y : new int[]{3, 9, 16}) m.put(x, y, z, GOLD);
            }
            for (int i = -1; i <= 3; i++) m.put(x + side * i, 17 - Math.abs(i - 1), z, TILE);
        }
    }

    // 绣幕分两层：金月与墨枝在后，掀起的朱红帷幕压在前面。
    private void backdrop() {
        for (int x = -RIM; x <= RIM; x++) for (int y = 1; y <= 22; y++) {
            double r = Math.hypot(x, y - 12);
            Block fabric = r < 8 ? PAPER : r < 9 ? GOLD : INK;
            if (r < 8 && x % 5 == 0 && (y - 12) % 5 == 0) fabric = LAMP;
            m.put(x, y, RIM + 2, fabric);
            int w = Math.abs(x);
            int fold = 16 - Math.abs(y - 8) / 2;
            if (w < fold) continue;
            Block silk = switch (w % 4) { case 0 -> VELVET; case 1 -> POST; default -> RED; };
            m.put(x, y, RIM + 1, w == fold || y == 8 ? GOLD : silk);
        }
        for (int i = 0; i <= 15; i++) {
            int y = 5 + i / 2 + (i > 10 ? 1 : 0);
            m.put(i - 13, y, RIM, TILE);
            if (i < 9) m.put(i - 13, y - 1, RIM, TILE);
        }
        for (int i = 0; i <= 6; i++) m.put(-8 + i / 2, 8 + i, RIM, TILE);
        for (int i = 0; i <= 5; i++) m.put(-3 + i, 10 - i / 3, RIM, TILE);
        blossom(-5, 15);
        blossom(3, 14);
        blossom(3, 9);
    }

    private void blossom(int x, int y) {
        m.put(x, y, RIM, LAMP);
        for (int s : new int[]{-1, 1}) {
            m.put(x + s, y, RIM, RED);
            m.put(x, y + s, RIM, RED);
        }
    }

    private void frame(int z, int height) {
        for (int x = -28; x <= 28; x++) {
            int w = Math.abs(x);
            int lift = Math.max(0, w - 21);
            int y = height + lift * lift / 11;
            for (int i = -2; i <= 2; i++) m.put(x, y + 2 - Math.abs(i), z + i, TILE);
            m.put(x, y - 1, z - 2, BRASS);
            if (w > RIM) continue;
            m.put(x, height, z, POST);
            int hem = height - 3 + Math.abs(w % 12 - 6) / 3;
            m.box(x, x, hem, height - 1, z - 1, z - 1, w % 3 == 0 ? VELVET : RED);
            m.put(x, hem - 1, z - 1, GOLD);
            if (w == (z < 0 ? 7 : 15) || w == 23) {
                m.box(x, x, 1, height - 1, z, z, POST);
                for (int h : new int[]{1, 3, height - 2}) m.put(x, h, z, GOLD);
            }
            if (w == 9 || w == 21) lantern(x, hem - 2, z - 1);
        }
    }

    // 立鼓朝向内场，鼓面包金边，底座留在台口之外。
    private void drum(int x, int z) {
        int face = z > 0 ? z - 1 : z + 1;
        for (int u = -3; u <= 3; u++) for (int v = -3; v <= 3; v++) {
            int d = u * u + v * v;
            if (d > 11) continue;
            m.put(x + u, 5 + v, z, RED);
            m.put(x + u, 5 + v, face, d >= 8 ? GOLD : d == 0 ? RED : PAPER);
        }
        m.box(x - 2, x + 2, 1, 1, face, face, TILE);
    }
}
