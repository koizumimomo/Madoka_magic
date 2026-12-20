package io.madoka.magic.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** 一张完整舞台贴图按世界坐标拼在方块顶面；所有拼片都是同样高的实心地板。 */
public final class MermaidStageBlock extends Block {
    public static final int HALF_WIDTH = 15;
    private static final IntegerProperty TILE_X = IntegerProperty.create("tile_x", 0, HALF_WIDTH * 2);
    private static final IntegerProperty TILE_Z = IntegerProperty.create("tile_z", 0, HALF_WIDTH * 2);

    public MermaidStageBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TILE_X, HALF_WIDTH).setValue(TILE_Z, HALF_WIDTH));
    }

    public BlockState tileAt(int x, int z) {
        return defaultBlockState().setValue(TILE_X, x + HALF_WIDTH).setValue(TILE_Z, z + HALF_WIDTH);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TILE_X, TILE_Z);
    }
}
