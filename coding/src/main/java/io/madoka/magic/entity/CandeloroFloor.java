package io.madoka.magic.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** 预警、茶渍和蛋糕落点共享同一次近地搜索，不能把吊灯或顶棚当作地面。 */
public final class CandeloroFloor {
    private static final int[] OFFSETS = {0, -1, -2, -3, -4, -5, 1, 2};

    private CandeloroFloor() {}

    public static BlockPos near(Level level, BlockPos feet) {
        if (!level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet)) return null;
        // 首选脚下，再往下找跳跃前的地面；候选列被台阶占据时才往上找。
        for (int offset : OFFSETS) {
            BlockPos spot = feet.above(offset);
            BlockPos support = spot.below();
            if (level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)
                    && level.getBlockState(spot).getCollisionShape(level, spot).isEmpty()
                    && level.getBlockState(spot.above()).getCollisionShape(level, spot.above()).isEmpty()) {
                return spot;
            }
        }
        return null;
    }
}
