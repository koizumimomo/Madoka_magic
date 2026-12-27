package io.madoka.magic.event;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.config.SilverGirlConfig;
import io.madoka.magic.entity.SilverGirlEntity;
import io.madoka.magic.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 北小艾的自然生成。
 *
 * <p>原版村庄每个生成一只（记在存档里，重进不会重复）；野外按低概率在玩家附近随机出现，
 * 避开村庄，并在附近已有北小艾时不再刷新。</p>
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class SilverGirlSpawnEvents {
    private SilverGirlSpawnEvents() {}

    /** 待处理的村庄区块；ChunkEvent.Load 期间不能操作世界，延后到下一个服务端 tick。 */
    private static final Set<Long> PENDING_VILLAGES = new HashSet<>();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || !SilverGirlConfig.VILLAGE_SPAWN.get()) {
            return;
        }
        ChunkAccess chunk = event.getChunk();
        if (chunk.getAllStarts().isEmpty()) {
            return;
        }
        for (StructureStart start : chunk.getAllStarts().values()) {
            if (isVillage(level, start)) {
                PENDING_VILLAGES.add(chunk.getPos().toLong());
                break;
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return;
        }
        processPendingVillages(overworld);
        int interval = SilverGirlConfig.WILD_SPAWN_INTERVAL.get();
        if (interval <= 0 || server.getTickCount() % interval != 0
                || !overworld.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        double chance = SilverGirlConfig.WILD_SPAWN_CHANCE.get();
        for (ServerPlayer player : overworld.players()) {
            if (player.isAlive() && !player.isSpectator() && overworld.random.nextDouble() < chance) {
                trySpawnWild(overworld, player);
            }
        }
    }

    private static void processPendingVillages(ServerLevel level) {
        if (PENDING_VILLAGES.isEmpty()) {
            return;
        }
        var iterator = PENDING_VILLAGES.iterator();
        while (iterator.hasNext()) {
            long chunkKey = iterator.next();
            iterator.remove();
            if (!SilverGirlConfig.VILLAGE_SPAWN.get()) {
                continue;
            }
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey));
            if (chunk == null) {
                continue;
            }
            for (StructureStart start : chunk.getAllStarts().values()) {
                if (!isVillage(level, start)) {
                    continue;
                }
                long key = start.getChunkPos().toLong();
                SilverGirlVillages data = SilverGirlVillages.get(level);
                if (data.has(key)) {
                    continue;
                }
                BlockPos spot = findVillageSpawn(level, start);
                if (spot == null) {
                    continue;
                }
                if (!level.getEntitiesOfClass(SilverGirlEntity.class, new AABB(spot).inflate(48.0D),
                        SilverGirlEntity::isAlive).isEmpty()) {
                    data.mark(key);
                    continue;
                }
                if (spawn(level, spot, MobSpawnType.STRUCTURE)) {
                    data.mark(key);
                }
            }
        }
    }

    private static boolean isVillage(ServerLevel level, StructureStart start) {
        return start.isValid() && level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE);
    }

    /** 在已加载的村庄范围内找一块可站立的平地（取出现最多的地面高度，尽量靠近村庄中心）。 */
    private static BlockPos findVillageSpawn(ServerLevel level, StructureStart start) {
        BoundingBox box = start.getBoundingBox();
        int centerX = start.getChunkPos().getMiddleBlockX();
        int centerZ = start.getChunkPos().getMiddleBlockZ();
        List<StructurePiece> pieces = start.getPieces();
        if (!pieces.isEmpty()) {
            BlockPos locator = pieces.get(0).getLocatorPosition();
            centerX = locator.getX();
            centerZ = locator.getZ();
        }
        List<BlockPos> spots = new ArrayList<>();
        Map<Integer, Integer> counts = new HashMap<>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                BlockPos spot = groundSpot(level, x, z);
                if (spot != null) {
                    spots.add(spot);
                    counts.merge(spot.getY(), 1, Integer::sum);
                }
            }
        }
        if (spots.isEmpty()) {
            return null;
        }
        int groundY = spots.get(0).getY();
        int best = -1;
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > best || entry.getValue() == best && entry.getKey() < groundY) {
                best = entry.getValue();
                groundY = entry.getKey();
            }
        }
        final int y = groundY;
        final int cx = centerX;
        final int cz = centerZ;
        return spots.stream().filter(spot -> spot.getY() == y)
                .min(Comparator.comparingLong(spot -> {
                    long dx = spot.getX() - cx;
                    long dz = spot.getZ() - cz;
                    return dx * dx + dz * dz;
                })).orElse(null);
    }

    private static BlockPos groundSpot(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState here = level.getBlockState(pos);
        if (!here.isAir() && !here.getCollisionShape(level, pos).isEmpty()) {
            return null;
        }
        if (!level.getBlockState(pos.above()).isAir()) {
            return null;
        }
        return isWalkableGround(level.getBlockState(pos.below())) ? pos : null;
    }

    private static boolean isWalkableGround(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.STONE)
                || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.CUT_SANDSTONE)
                || state.is(Blocks.TERRACOTTA) || state.is(Blocks.PACKED_MUD) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.SNOW);
    }

    private static void trySpawnWild(ServerLevel level, ServerPlayer player) {
        int min = SilverGirlConfig.WILD_MIN_DISTANCE.get();
        int max = Math.max(min, SilverGirlConfig.WILD_MAX_DISTANCE.get());
        double angle = level.random.nextDouble() * Math.PI * 2.0D;
        double distance = min + level.random.nextDouble() * (max - min);
        int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
        int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return;
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState here = level.getBlockState(pos);
        if (!here.isAir() && !here.getCollisionShape(level, pos).isEmpty()) {
            return;
        }
        if (!level.getBlockState(pos.above()).isAir()) {
            return;
        }
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (!below.isSolidRender(level, belowPos) || below.is(BlockTags.LEAVES) || below.is(BlockTags.LOGS)) {
            return;
        }
        if (level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE) != null) {
            return;
        }
        int nearby = level.getEntitiesOfClass(SilverGirlEntity.class,
                new AABB(pos).inflate(SilverGirlConfig.WILD_NEARBY_RADIUS.get()), SilverGirlEntity::isAlive).size();
        if (nearby >= SilverGirlConfig.WILD_NEARBY_MAX.get()) {
            return;
        }
        spawn(level, pos, MobSpawnType.NATURAL);
    }

    private static boolean spawn(ServerLevel level, BlockPos pos, MobSpawnType spawnType) {
        SilverGirlEntity girl = ModEntities.SILVER_GIRL.get().create(level);
        if (girl == null) {
            return false;
        }
        girl.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.random.nextFloat() * 360.0F, 0.0F);
        girl.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), spawnType, null, null);
        return level.addFreshEntity(girl);
    }

    /** 已经生成过北小艾的村庄起始区块，存在主世界存档数据里。 */
    private static final class SilverGirlVillages extends SavedData {
        private final Set<Long> villages = new HashSet<>();

        private static SilverGirlVillages get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage()
                    .computeIfAbsent(SilverGirlVillages::load, SilverGirlVillages::new, "madoka_magic_silver_villages");
        }

        private static SilverGirlVillages load(CompoundTag tag) {
            SilverGirlVillages data = new SilverGirlVillages();
            for (long key : tag.getLongArray("villages")) {
                data.villages.add(key);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("villages", villages.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }

        private boolean has(long key) {
            return villages.contains(key);
        }

        private void mark(long key) {
            if (villages.add(key)) {
                setDirty();
            }
        }
    }
}
