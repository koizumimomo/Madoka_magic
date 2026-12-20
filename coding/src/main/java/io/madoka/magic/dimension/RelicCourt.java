package io.madoka.magic.dimension;

import io.madoka.magic.entity.BarrierPropEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 三座遗址共用入场约定：正南为前进方向，坐标相对于本次遭遇，不用高度图。 */
public enum RelicCourt {
    TOMB("ancient_remnant", 13, -74, 4, 6, 0, 4, 0, Blocks.CHISELED_RED_SANDSTONE),
    ABYSS("the_leviathan", 46, -74, 34, 0, 0, 46, -24, Blocks.CHISELED_POLISHED_BLACKSTONE),
    STORM("scylla", 5, -71, 5, 5, 0, 5, 0, Blocks.CHISELED_QUARTZ_BLOCK);

    private final String theme;
    private final BlockPos entry, boss, exit;
    private final Block marker;

    RelicCourt(String theme, int entryY, int entryZ, int bossY, int bossZ,
               int exitX, int exitY, int exitZ, Block marker) {
        this.theme = theme;
        entry = new BlockPos(0, entryY, entryZ);
        boss = new BlockPos(0, bossY, bossZ);
        exit = new BlockPos(exitX, exitY, exitZ);
        this.marker = marker;
    }

    public static RelicCourt forTheme(String theme) {
        for (RelicCourt court : values()) if (court.theme.equals(theme)) return court;
        return null;
    }

    BlockPos entry(BlockPos anchor) { return anchor.offset(entry); }
    BlockPos exit(BlockPos anchor) { return anchor.offset(exit); }

    boolean built(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(entry(anchor).below()).is(marker);
    }

    void build(ServerLevel level, BlockPos anchor) {
        if (built(level, anchor)) return;
        Mason m = new Mason(level, anchor);
        switch (this) {
            case TOMB -> SunTomb.build(m);
            case ABYSS -> DrownedChoir.build(m);
            case STORM -> TempestSanctum.build(m);
        }
        level.setBlock(entry(anchor).below(), marker.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    BlockPos trigger(BlockPos anchor, Vec3 player) {
        double x = player.x - anchor.getX() - 0.5, z = player.z - anchor.getZ() - 0.5;
        double y = player.y - anchor.getY();
        boolean inside = switch (this) {
            case TOMB -> Math.abs(x) < 29 && z >= -28 && z < 29 && y >= 3.7 && y < 34;
            // 海床中央下凿到 y=5，潜到眼底也应触发这场遭遇。
            case ABYSS -> x*x + z*z <= 26*26 && y >= 6 && y < 74;
            case STORM -> x*x + z*z <= 27*27 && y >= 3.8 && y < 48;
        };
        return inside ? anchor.offset(boss) : null;
    }

    public BlockPos guard(BlockPos a, String name) {
        return switch (this) {
            case TOMB -> switch (name) {
                case "koboleton" -> a.offset(-3, 13, -64);
                case "kobolediator" -> a.offset(2, 4, -36);
                case "wadjet" -> a.offset(-4, 4, -42);
                default -> null;
            };
            case ABYSS -> switch (name) {
                case "deepling" -> a.offset(-3, 46, -62);
                case "deepling_brute" -> a.offset(2, 46, -44);
                case "deepling_angler" -> a.offset(9, 42, -54);
                case "deepling_priest" -> a.offset(-8, 41, -46);
                case "deepling_warlock" -> a.offset(-3, 46, -31);
                case "coralssus" -> a.offset(11, 38, -34);
                default -> null;
            };
            case STORM -> switch (name) {
                case "hippocamtus" -> a.offset(5, 5, -59);
                case "clawdian" -> a.offset(-4, 5, -53);
                case "urchinkin" -> a.offset(-6, 5, -62);
                case "drowned_host" -> a.offset(3, 5, -38);
                case "symbiocto" -> a.offset(-3, 5, -34);
                default -> null;
            };
        };
    }

    /** 所有坐标为局部整格，区间包含端点。建造时不用逐格唤醒水体邻居。 */
    record Mason(ServerLevel level, BlockPos anchor) {
        void put(int x, int y, int z, Block material) {
            level.setBlock(anchor.offset(x, y, z), material.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void box(int x1, int x2, int y1, int y2, int z1, int z2, Block material) {
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) put(x, y, z, material);
        }

        void prop(int x, int y, int z, String name, float yaw) {
            BlockPos pos = anchor.offset(x, y, z);
            level.getChunkAt(pos);
            BarrierPropEntity.spawn(level, pos, name, yaw);
        }
    }
}
