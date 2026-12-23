package io.madoka.magic.entity;

import io.madoka.magic.config.MadokaConfig;
import io.madoka.magic.data.MadokaSavedData;
import io.madoka.magic.dimension.GluttonyBarrierScene;
import io.madoka.magic.faction.WitchFamiliars;
import io.madoka.magic.spell.ThornTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 变形魔女的模仿召唤：轮流复现其他五位魔女的招式。 */
final class GluttonyMimicCombat {
    private enum Mimic { TEA_CUTLERY, ARROW_RAIN, PROCESSION, CLONES, WHEELS }

    private static final Mimic[] MIMICS = Mimic.values();
    private static final int ARROW_WAVE_INTERVAL = 4;
    private static final int ARROW_FALL_HEIGHT = 11;
    private static final int PROCESSION_ROWS = 3;
    private static final double PROCESSION_SPEED = 0.66D;
    private static final double DASH_HALF_WIDTH = 1.25D;
    private static final double DASH_STEP = 0.5D;
    private static final int[] WHEEL_BEATS = {0b10101, 0b01010, 0b11001};
    private static final int SPLIT_RECOVERY = 20;
    private static final int SKIP_COOLDOWN = 10;

    private final GluttonyWitchEntity witch;
    private WitchCast cast;
    private long readyAt;
    private int turn;
    private int sub;
    private final Set<UUID> hit = new HashSet<>();

    GluttonyMimicCombat(GluttonyWitchEntity witch) {
        this.witch = witch;
    }

    boolean tick(ServerLevel level, ServerPlayer target) {
        long now = level.getGameTime();
        if (cast == null) {
            if (target == null || !witch.canFight(target) || !witch.onGround()
                    || ThornTracker.isBound(witch) || !arenaAllows(level, target)) {
                return false;
            }
            if (readyAt == 0) {
                readyAt = now + MadokaConfig.GLUTTONY_MIMIC_FIRST_DELAY.get();
                return false;
            }
            if (now < readyAt) {
                return false;
            }
            hit.clear();
            sub = 0;
            start(level, target, MIMICS[turn], now);
            if (cast == null) {
                return true;
            }
            witch.setDeltaMovement(0, witch.getDeltaMovement().y, 0);
            return true;
        }
        if (target == null || !arenaAllows(level, target) || ThornTracker.isBound(witch)) {
            interrupt(now, mimicInterval() / 2);
            return false;
        }
        witch.setDeltaMovement(0, witch.getDeltaMovement().y, 0);
        tickCast(level, target, now, MIMICS[turn]);
        return true;
    }

    void tickBound(ServerLevel level) {
        if (cast != null) {
            interrupt(level.getGameTime(), mimicInterval() / 2);
        }
    }

    boolean interruptWindup(ServerLevel level) {
        long now = level.getGameTime();
        if (cast == null || now >= cast.strike()) {
            return false;
        }
        interrupt(now, mimicInterval());
        return true;
    }

    void cancelOnSplit(ServerLevel level) {
        updateCast(null);
        hit.clear();
        sub = 0;
        readyAt = level.getGameTime() + 120L + SPLIT_RECOVERY;
    }

    void ambient(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 30L != 0L && now % 100L != 20L) {
            return;
        }
        BlockPos anchor = arenaAnchor(level);
        if (anchor == null || !GluttonyBarrierScene.isBuilt(level, anchor)) {
            return;
        }
        if (now % 30L == 0L) {
            BlockPos c = GluttonyBarrierScene.center(anchor);
            double angle = witch.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 4.0D + witch.getRandom().nextDouble() * 2.0D;
            double x = c.getX() + 0.5D + Math.cos(angle) * radius;
            double z = c.getZ() + 0.5D + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.BUBBLE, x, c.getY() + 0.2D, z, 3, 0.25D, 0.1D, 0.25D, 0.01D);
            level.sendParticles(ParticleTypes.ITEM_SLIME, x, c.getY() + 0.25D, z, 2, 0.2D, 0.05D, 0.2D, 0.02D);
        }
        if (now % 100L == 20L) {
            level.playSound(null, witch.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 0.4F, 0.55F);
        }
    }

    void save(CompoundTag tag) {
        tag.putLong("ReadyAt", readyAt);
        tag.putInt("Turn", turn);
        tag.putInt("Sub", sub);
        if (cast != null) {
            tag.put("Cast", cast.toTag());
        }
        var list = new ListTag();
        for (UUID id : hit) {
            list.add(NbtUtils.createUUID(id));
        }
        tag.put("Hits", list);
    }

    void load(CompoundTag tag) {
        readyAt = tag.getLong("ReadyAt");
        turn = Math.floorMod(tag.getInt("Turn"), MIMICS.length);
        sub = tag.getInt("Sub");
        cast = tag.contains("Cast", Tag.TAG_COMPOUND) ? WitchCast.fromTag(tag.getCompound("Cast")) : null;
        if (cast == null) {
            sub = 0;
        }
        hit.clear();
        for (Tag value : tag.getList("Hits", Tag.TAG_INT_ARRAY)) {
            hit.add(NbtUtils.loadUUID(value));
        }
        witch.setMimicCast(cast);
    }

    BlockPos arenaAnchor(ServerLevel level) {
        var tag = witch.getPersistentData();
        if (!tag.hasUUID(WitchFamiliars.ENCOUNTER_TAG)) {
            return null;
        }
        var encounter = MadokaSavedData.get(level).getEncounter(tag.getUUID(WitchFamiliars.ENCOUNTER_TAG));
        if (encounter == null || encounter.defeated() || !WitchTypes.GLUTTONY.equals(encounter.theme())) {
            return null;
        }
        return encounter.arena();
    }

    private int mimicInterval() {
        int base = MadokaConfig.GLUTTONY_MIMIC_INTERVAL.get();
        return witch.splitUsed() ? Math.max(10, (int) Math.round(base * 0.75D)) : base;
    }

    private boolean arenaAllows(ServerLevel level, ServerPlayer target) {
        BlockPos anchor = arenaAnchor(level);
        if (anchor != null && GluttonyBarrierScene.isBuilt(level, anchor)) {
            return GluttonyBarrierScene.inside(anchor, witch.position())
                    && GluttonyBarrierScene.inside(anchor, target.position());
        }
        return target.distanceToSqr(witch) <= 400.0D;
    }

    private BlockPos arenaCenter(ServerLevel level) {
        BlockPos anchor = arenaAnchor(level);
        return anchor != null && GluttonyBarrierScene.isBuilt(level, anchor)
                ? GluttonyBarrierScene.center(anchor) : witch.blockPosition();
    }

    private void updateCast(WitchCast next) {
        cast = next;
        witch.setMimicCast(next);
    }

    private void interrupt(long now, int cooldown) {
        updateCast(null);
        hit.clear();
        sub = 0;
        readyAt = now + cooldown;
    }

    private void finish(long now) {
        turn = (turn + 1) % MIMICS.length;
        updateCast(null);
        hit.clear();
        sub = 0;
        readyAt = now + mimicInterval();
    }

    private void skip(long now) {
        turn = (turn + 1) % MIMICS.length;
        updateCast(null);
        hit.clear();
        sub = 0;
        readyAt = now + SKIP_COOLDOWN;
    }

    private void start(ServerLevel level, ServerPlayer target, Mimic mimic, long now) {
        switch (mimic) {
            case TEA_CUTLERY -> startTea(level, target, now);
            case ARROW_RAIN -> startArrows(level, now);
            case PROCESSION -> startProcession(level, now);
            case CLONES -> startClones(level, target, now);
            case WHEELS -> startWheels(level, now);
        }
    }

    private void tickCast(ServerLevel level, ServerPlayer target, long now, Mimic mimic) {
        switch (mimic) {
            case TEA_CUTLERY -> tickTeaCutlery(level, target, now);
            case ARROW_RAIN -> tickArrows(level, now);
            case PROCESSION -> tickProcession(level, now);
            case CLONES -> tickClones(level, now);
            case WHEELS -> tickWheels(level, now);
        }
    }

    // ------------------------------------------------------------ 招待：茶渍与刀叉

    private void startTea(ServerLevel level, ServerPlayer target, long now) {
        BlockPos anchor = arenaAnchor(level);
        int direction = yawTo(witch.position(), target.position(), witch.getYRot());
        List<BlockPos> marks = new ArrayList<>(3);
        addTeaMarker(level, anchor, marks, target.position());
        for (int angle : new int[]{-105, 105}) {
            Vec3 point = target.position().add(Vec3.directionFromRotation(0, direction + angle).scale(4.25D));
            addTeaMarker(level, anchor, marks, point);
        }
        if (marks.isEmpty()) {
            skip(now);
            return;
        }
        long strike = now + MadokaConfig.CANDELORO_WARNING.get();
        updateCast(new WitchCast(WitchCast.Kind.CANDELORO_TEA, witch.blockPosition(),
                MadokaConfig.CANDELORO_CAST_RANGE.get(), MadokaConfig.CANDELORO_TEA_RADIUS.get(),
                now, strike, strike + MadokaConfig.CANDELORO_TEA_DURATION.get(), marks, direction, -1));
        sub = 0;
        witch.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.1F, 1.3F);
    }

    private void addTeaMarker(ServerLevel level, BlockPos anchor, List<BlockPos> marks, Vec3 point) {
        BlockPos floor = floorAt(level, anchor, point.x, point.z, point.y);
        if (floor != null && !marks.contains(floor)) {
            marks.add(floor);
        }
    }

    private void tickTeaCutlery(ServerLevel level, ServerPlayer target, long now) {
        if (sub == 0) {
            if (now >= cast.end()) {
                startCutlery(level, target, now);
            } else if (now >= cast.strike()
                    && (now - cast.strike()) % MadokaConfig.CANDELORO_TEA_INTERVAL.get() == 0) {
                for (ServerPlayer player : level.getPlayers(witch::canFight)) {
                    if (cast.markers().stream().anyMatch(mark ->
                            TeaStain.contains(mark, cast.markerRadius(), player.position()))) {
                        WitchCombat.hurtWithoutKnockback(player, witch.damageSources().indirectMagic(witch, witch),
                                MadokaConfig.CANDELORO_TEA_DAMAGE.get().floatValue());
                    }
                }
            }
            return;
        }
        if (now >= cast.end()) {
            finish(now);
            return;
        }
        if (now < cast.strike()) {
            return;
        }
        long elapsed = now - cast.strike();
        if (elapsed == 0) {
            for (int lane = 0; lane < WitchCast.CANDELORO_FORKS; lane++) {
                CandeloroCutleryEntity.fire(level, witch, cast, lane, false);
            }
            witch.playSound(SoundEvents.CHAIN_BREAK, 1.2F, 1.35F);
        } else if (elapsed == WitchCast.CANDELORO_KNIFE_DELAY) {
            CandeloroCutleryEntity.fire(level, witch, cast, 0, true);
            witch.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3F, 1.4F);
        }
    }

    private void startCutlery(ServerLevel level, ServerPlayer target, long now) {
        int direction = yawTo(witch.position(), target.position(), witch.getYRot());
        long strike = now + MadokaConfig.CANDELORO_WARNING.get();
        updateCast(new WitchCast(WitchCast.Kind.CANDELORO_CUTLERY, witch.blockPosition(),
                MadokaConfig.CANDELORO_CAST_RANGE.get(), MadokaConfig.CANDELORO_TEA_RADIUS.get(),
                now, strike, strike + WitchCast.CANDELORO_KNIFE_DELAY + 12, List.of(), direction, -1, 0,
                witch.position()));
        sub = 1;
        witch.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.1F, 1.2F);
    }

    // ------------------------------------------------------------ 救济：箭雨

    private void startArrows(ServerLevel level, long now) {
        BlockPos center = arenaCenter(level);
        long end = now + MadokaConfig.SALVATION_ARROW_TICKS.get();
        updateCast(new WitchCast(WitchCast.Kind.ARROW_RAIN, center, MadokaConfig.SALVATION_ARROW_RADIUS.get(),
                0.0D, now, now, end, List.of()));
        rainWave(level);
        witch.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1.35F);
    }

    private void tickArrows(ServerLevel level, long now) {
        if (now >= cast.end()) {
            finish(now);
            return;
        }
        if (now > cast.start() && (now - cast.start()) % ARROW_WAVE_INTERVAL == 0) {
            rainWave(level);
        }
    }

    private void rainWave(ServerLevel level) {
        BlockPos center = cast.center();
        double radius = cast.radius();
        for (int i = 0; i < MadokaConfig.SALVATION_ARROWS_PER_WAVE.get(); i++) {
            BlockPos column = randomColumn(center, radius);
            spawnArrow(level, center, radius, column.getX() + 0.5D, column.getZ() + 0.5D);
        }
        var players = level.getPlayers(player -> witch.canFight(player)
                && inside(center, player.getX(), player.getZ(), radius));
        if (!players.isEmpty()) {
            ServerPlayer player = players.get(witch.getRandom().nextInt(players.size()));
            double x = player.getX() + (witch.getRandom().nextDouble() - 0.5D) * 3.5D;
            double z = player.getZ() + (witch.getRandom().nextDouble() - 0.5D) * 3.5D;
            if (inside(center, x, z, radius)) {
                spawnArrow(level, center, radius, x, z);
            }
        }
    }

    private void spawnArrow(ServerLevel level, BlockPos center, double radius, double x, double z) {
        BlockPos ground = floorAt(level, arenaAnchor(level), x, z, center.getY());
        if (ground == null || !inside(center, x, z, radius)) {
            return;
        }
        int y = Math.min(ground.getY() + ARROW_FALL_HEIGHT, level.getMaxBuildHeight() - 1);
        if (y > ground.getY()) {
            LightArrowEntity.fall(level, witch, new Vec3(x, y, z), MadokaConfig.SALVATION_ARROW_DAMAGE.get());
        }
    }

    private BlockPos randomColumn(BlockPos center, double radius) {
        double angle = witch.getRandom().nextDouble() * Math.PI * 2.0D;
        double distance = Math.sqrt(witch.getRandom().nextDouble()) * radius;
        return BlockPos.containing(center.getX() + 0.5D + Math.cos(angle) * distance, center.getY(),
                center.getZ() + 0.5D + Math.sin(angle) * distance);
    }

    // ------------------------------------------------------------ 胡桃夹子：玩偶冲锋

    private void startProcession(ServerLevel level, long now) {
        sub = 0;
        startProcessionRow(level, arenaCenter(level), MadokaConfig.NUTCRACKER_PROCESSION_RADIUS.get(),
                witch.getRandom().nextInt(4), witch.getRandom().nextInt(WitchCast.LANES), now);
    }

    private void startProcessionRow(ServerLevel level, BlockPos center, double radius, int direction, int gap, long now) {
        hit.clear();
        long strike = now + MadokaConfig.NUTCRACKER_PROCESSION_WARNING.get();
        long end = strike + (long) Math.ceil(radius * 2.0D / PROCESSION_SPEED);
        updateCast(new WitchCast(WitchCast.Kind.PROCESSION, center, radius, 0.0D, now, strike, end,
                List.of(), direction, gap));
        witch.playSound(SoundEvents.CHAIN_PLACE, 1.25F, 0.6F);
    }

    private void tickProcession(ServerLevel level, long now) {
        if (now >= cast.strike() && now <= cast.end()) {
            float damage = MadokaConfig.NUTCRACKER_PROCESSION_DAMAGE.get().floatValue();
            for (ServerPlayer player : level.getPlayers(witch::canFight)) {
                if (cast.hitsRow(player.position(), now) && hit.add(player.getUUID())) {
                    player.hurt(witch.damageSources().indirectMagic(witch, witch), damage);
                }
            }
        }
        if (now >= cast.end()) {
            if (sub + 1 >= PROCESSION_ROWS) {
                finish(now);
            } else {
                sub++;
                int side = witch.getRandom().nextBoolean() ? 1 : -1;
                int gap = cast.gap() + side;
                if (gap < 0 || gap >= WitchCast.LANES) {
                    gap = cast.gap() - side;
                }
                startProcessionRow(level, cast.center(), cast.radius(), cast.direction(), gap, now);
            }
        }
    }

    // ------------------------------------------------------------ 武旦：分身冲锋

    private void startClones(ServerLevel level, ServerPlayer target, long now) {
        Vec3 origin = witch.position();
        int yaw = yawTo(origin, target.position(), witch.getYRot());
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        double range = MadokaConfig.OPHELIA_DASH_RANGE.get();
        double length = clearDashLength(level, forward, range, origin);
        if (length < 3.0D) {
            skip(now);
            return;
        }
        int decoys = 0;
        Vec3 side = Vec3.directionFromRotation(0, yaw + 90.0F);
        if (clearDashLength(level, forward, length, origin.add(side.scale(WitchCast.OPHELIA_DECOY_OFFSET)))
                >= length - 0.01D) {
            decoys |= 1;
        }
        if (clearDashLength(level, forward, length, origin.add(side.reverse().scale(WitchCast.OPHELIA_DECOY_OFFSET)))
                >= length - 0.01D) {
            decoys |= 2;
        }
        long strike = now + MadokaConfig.OPHELIA_DASH_WARNING.get();
        long end = strike + (long) Math.ceil(length / MadokaConfig.OPHELIA_DASH_SPEED.get());
        hit.clear();
        updateCast(new WitchCast(WitchCast.Kind.OPHELIA_DASH, witch.blockPosition(), length, DASH_HALF_WIDTH,
                now, strike, end, List.of(), yaw, -1, decoys, origin));
        witch.playSound(SoundEvents.HORSE_ANGRY, 1.2F, decoys == 0 ? 0.85F : 0.65F);
    }

    private double clearDashLength(ServerLevel level, Vec3 forward, double range, Vec3 bias) {
        AABB box = witch.getBoundingBox().move(bias.subtract(witch.position()));
        for (double distance = 0.0D; ; distance = Math.min(range, distance + DASH_STEP)) {
            AABB next = box.move(forward.scale(distance));
            if (!level.hasChunkAt(BlockPos.containing(next.getCenter())) || !level.getWorldBorder().isWithinBounds(next)
                    || level.getBlockCollisions(witch, next.deflate(0.01D)).iterator().hasNext()
                    || !level.getBlockCollisions(witch, floorProbe(next)).iterator().hasNext()) {
                return Math.max(0.0D, distance - DASH_STEP);
            }
            if (distance >= range) {
                return range;
            }
        }
    }

    private static AABB floorProbe(AABB box) {
        return new AABB(box.minX, box.minY - 0.25D, box.minZ, box.maxX, box.minY, box.maxZ).deflate(0.01D);
    }

    private void tickClones(ServerLevel level, long now) {
        if (now >= cast.end()) {
            finish(now);
            return;
        }
        if (now < cast.strike()) {
            return;
        }
        double previous = cast.dashDistance(now - 1);
        double distance = cast.dashDistance(now);
        Vec3 forward = cast.castPoint(0, 0, 1);
        Vec3 across = cast.castPoint(1, 0, 0);
        Vec3 origin = cast.origin();
        float damage = MadokaConfig.OPHELIA_DASH_DAMAGE.get().floatValue();
        for (ServerPlayer player : level.getPlayers(witch::canFight)) {
            Vec3 offset = player.position().subtract(origin);
            double along = offset.x * forward.x + offset.z * forward.z;
            double padding = 1.0D;
            if (along + padding < previous || along - padding > distance) {
                continue;
            }
            if (Math.abs(offset.x * across.x + offset.z * across.z) > DASH_HALF_WIDTH + player.getBbWidth() * 0.5D) {
                continue;
            }
            if (player.getBoundingBox().maxY < origin.y || player.getBoundingBox().minY > origin.y + 2.2D) {
                continue;
            }
            if (!hit.add(player.getUUID())) {
                continue;
            }
            if (player.hurt(witch.damageSources().mobAttack(witch), damage)) {
                player.knockback(0.72D, -forward.x, -forward.z);
            }
        }
    }

    // ------------------------------------------------------------ 人鱼：车轮

    private void startWheels(ServerLevel level, long now) {
        startWheelBeat(level, arenaCenter(level), MadokaConfig.MERMAID_WHEEL_RANGE.get(),
                witch.getRandom().nextInt(4), 0, now);
    }

    private void startWheelBeat(ServerLevel level, BlockPos center, double radius, int direction, int beat, long now) {
        hit.clear();
        sub = beat;
        long strike = now + MadokaConfig.MERMAID_WHEEL_WARNING.get();
        long end = strike + (long) Math.ceil(radius * 2.0D / MadokaConfig.MERMAID_WHEEL_SPEED.get());
        updateCast(new WitchCast(WitchCast.Kind.WHEEL_WAVE, center, radius, 0.0D, now, strike, end,
                List.of(), direction, -1, WHEEL_BEATS[beat]));
        witch.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.9F, 0.55F + 0.15F * beat);
    }

    private void tickWheels(ServerLevel level, long now) {
        if (now >= cast.strike() && now <= cast.end()) {
            if (now == cast.strike()) {
                witch.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.4F, 0.85F + 0.18F * sub);
            }
            float damage = MadokaConfig.MERMAID_WHEEL_DAMAGE.get().floatValue();
            for (ServerPlayer player : level.getPlayers(witch::canFight)) {
                if (cast.hitsWheel(player.getBoundingBox(), now) && hit.add(player.getUUID())) {
                    player.hurt(witch.damageSources().mobAttack(witch), damage);
                }
            }
        }
        if (now >= cast.end()) {
            if (sub + 1 >= WHEEL_BEATS.length) {
                finish(now);
            } else {
                startWheelBeat(level, cast.center(), cast.radius(), cast.direction(), sub + 1, now);
            }
        }
    }

    // ------------------------------------------------------------ 工具

    private static int yawTo(Vec3 from, Vec3 toward, float fallback) {
        Vec3 offset = toward.subtract(from);
        return offset.horizontalDistanceSqr() < 0.01D ? Math.round(fallback)
                : (int) Math.round(-Mth.atan2(offset.x, offset.z) * Mth.RAD_TO_DEG);
    }

    private static boolean inside(BlockPos center, double x, double z, double radius) {
        double dx = x - center.getX() - 0.5D;
        double dz = z - center.getZ() - 0.5D;
        return dx * dx + dz * dz <= radius * radius;
    }

    private BlockPos floorAt(ServerLevel level, BlockPos anchor, double x, double z, double referenceY) {
        BlockPos column = BlockPos.containing(x, referenceY, z);
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) {
            return null;
        }
        var pos = new BlockPos.MutableBlockPos();
        int start = Mth.floor(referenceY);
        for (int y = start; y >= Math.max(start - 10, level.getMinBuildHeight() + 1); y--) {
            pos.set(column.getX(), y - 1, column.getZ());
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                BlockPos floor = new BlockPos(column.getX(), y, column.getZ());
                if (anchor != null && GluttonyBarrierScene.isBuilt(level, anchor)
                        && !GluttonyBarrierScene.inside(anchor, Vec3.atBottomCenterOf(floor))) {
                    return null;
                }
                return floor;
            }
        }
        return null;
    }
}
