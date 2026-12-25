package io.madoka.magic.entity;

import io.madoka.magic.data.MadokaSavedData;
import io.madoka.magic.dimension.IdolBarrierScene;
import io.madoka.magic.dimension.MadokaDimensions;
import io.madoka.magic.faction.FamiliarVisibility;
import io.madoka.magic.faction.WitchFamiliars;
import io.madoka.magic.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.madoka.magic.entity.OvationPattern.*;

/** One authoritative concert per boss. No attack is scheduled outside this state machine. */
final class IdolOvationCombat {
    private final MadokaWitchEntity witch;
    private final OvationCallerEntity[] callers = new OvationCallerEntity[4];
    private final long[] divertedUntil = new long[4];
    private final Map<UUID,Vec3> previous = new HashMap<>();
    private final Set<UUID> hits = new HashSet<>();
    private Vec3 center, focus, tether;
    private Beat beat;
    private long since, until;
    private boolean second, reflected, scored, targetLost;
    private int round, cheer, opened, diverted, spent, wave = -1;
    private UUID target, lastTarget;
    private String name = "";
    private int resumeChange;

    IdolOvationCombat(MadokaWitchEntity witch) {
        this.witch = witch;
    }

    private void locateStage(ServerLevel level) {
        if (center != null) return;
        var tag = witch.getPersistentData();
        if (tag.hasUUID(WitchFamiliars.ENCOUNTER_TAG)) {
            var run = MadokaSavedData.get(level).getEncounter(tag.getUUID(WitchFamiliars.ENCOUNTER_TAG));
            if (run != null) {
                IdolBarrierScene.repairPassage(level, run.arena());
                center = Vec3.atBottomCenterOf(IdolBarrierScene.center(run.arena()));
            }
        }
        if (center == null) center = Vec3.atBottomCenterOf(witch.blockPosition());
    }

    private boolean participant(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && WitchFamiliars.isEncounterVisitor(witch,player)
                && FamiliarVisibility.canWitchTarget(player) && distanceSq(center,player.position()) <= EDGE * EDGE
                && player.getY() >= center.y - 0.75 && player.getY() < center.y + 12;
    }

    boolean allowsHit(DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player) || !(witch.level() instanceof ServerLevel level)
                || !witch.getPersistentData().hasUUID(WitchFamiliars.ENCOUNTER_TAG)) return true;
        locateStage(level);
        return participant(player);
    }

    private List<ServerPlayer> cast(ServerLevel level) {
        return level.players().stream().filter(this::participant)
                .filter(p -> !FamiliarVisibility.isWitchForm(p)).sorted(Comparator.comparing(ServerPlayer::getUUID)).toList();
    }

    private Vec3 handle(int i) {
        return center.add(axis(i).scale(CALLER_RADIUS));
    }

    private Vec3 position() {
        return second ? center.add(axis(0).scale(ANCHOR)) : center;
    }

    private void anchor() {
        Vec3 p = position();
        if (witch.position().distanceToSqr(p) > 0.0001) witch.teleportTo(p.x,p.y,p.z);
        witch.setYRot(0);
        witch.setYBodyRot(0);
        witch.setYHeadRot(0);
    }

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        locateStage(level);
        List<ServerPlayer> players = cast(level);
        if (!second && witch.getHealth() <= witch.getMaxHealth() * .5F) {
            change(level, CHANGE);
        } else if (beat == null) {
            if (resumeChange > 0) {
                change(level, resumeChange);
                resumeChange = 0;
            } else beginRound(now,players);
        }
        anchor();
        if (now >= until) {
            switch (beat) {
                case CHANGE -> beginRound(now,players);
                case BOW -> {
                    round++;
                    beginRound(now,players);
                }
                case CALL -> start(Beat.WAVES, now, WAVES);
                case WAVES -> {
                    previous.clear();
                    opened = diverted = 0;
                    start(second ? Beat.FOLLOW : Beat.PHOTO, now, second ? FOLLOW : PHOTO);
                    witch.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1, .8F);
                }
                case FOLLOW -> {
                    track(players);
                    reflected = distanceSq(position(), focus) <= SPOT * SPOT;
                    start(Beat.LOCK, now, LOCK);
                    witch.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1.5F);
                }
                case PHOTO, LOCK -> shutter(players, now);
            }
        }
        if (beat == Beat.CALL || beat == Beat.WAVES) {
            if (beat == Beat.CALL && (now-since) % (CALL/4) == 0) {
                opened |= 1 << (int)((now-since)/(CALL/4));
                witch.playSound(SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON, .8F, 1.25F);
            }
            if (second) track(players);
            checkTethers(players, now);
            if (beat == Beat.WAVES) sweep(players,(int)(now-since));
        } else if (beat == Beat.FOLLOW) {
            track(players);
        }
        if (!witch.isAlive() || witch.isRemoved()) return;
        updateCallers(level);
        publish();
    }

    private void start(Beat next, long now, int duration) {
        beat = next;
        since = now;
        until = now + duration;
    }

    private void reset() {
        previous.clear();
        hits.clear();
        Arrays.fill(divertedUntil, 0);
        cheer = opened = diverted = spent = 0;
        wave = -1;
        reflected = targetLost = scored = false;
        target = null;
        name = "";
        focus = position();
        tether = center;
    }

    private void beginRound(long now, List<ServerPlayer> players) {
        reset();
        start(Beat.CALL,now,CALL);
        if (!second || players.isEmpty()) return;
        var chosen = players.stream().filter(p -> lastTarget == null || p.getUUID().compareTo(lastTarget) > 0)
                .findFirst().orElse(players.get(0));
        target = lastTarget = chosen.getUUID();
        name = chosen.getGameProfile().getName();
        track(players);
        tether = focus;
    }

    private void track(List<ServerPlayer> players) {
        if (targetLost || target == null) return;
        for (var p : players) {
            if (target.equals(p.getUUID())) {
                focus = new Vec3(p.getX(),center.y,p.getZ());
                return;
            }
        }
        // A missing target never hands the shutter to a different player mid-round.
        targetLost = true;
    }

    private void checkTethers(List<ServerPlayer> players, long now) {
        for (int i=0; i<4; i++) {
            if (divertedUntil[i] <= now) diverted &= ~(1 << i);
        }
        for (ServerPlayer player : players) {
            Vec3 from = previous.put(player.getUUID(),player.position());
            if (from == null || Math.abs(from.y-player.getY()) > 2) continue;
            for (int i=0; i<4; i++) {
                int bit = 1 << i;
                if ((opened & ~spent & bit) != 0 && crosses(from, player.position(), handle(i), tether)) {
                    spent |= bit;
                    diverted |= bit;
                    divertedUntil[i] = now + STEAL;
                    witch.playSound(SoundEvents.TRIPWIRE_CLICK_ON, 1, 1.4F);
                }
            }
        }
        previous.keySet().removeIf(id -> players.stream().noneMatch(p -> p.getUUID().equals(id)));
        // Pin the visible line for a quarter second. Even its moving endpoint can double back across it.
        // Test against the previous sample first: the line sweeping across a stationary player never scores.
        if (second && (now-since)%5 == 0) tether = focus;
    }

    boolean fold(int i, ServerPlayer player) {
        int bit = 1 << i;
        if ((beat != Beat.CALL && beat != Beat.WAVES) || (opened & bit) == 0 || !participant(player)) return false;
        opened &= ~bit;
        diverted &= ~bit;
        callers[i].face(OvationCallerEntity.CLOSED,center);
        callers[i].playSound(SoundEvents.BOOK_PAGE_TURN,1,.85F);
        publish();
        return true;
    }

    private void updateCallers(ServerLevel level) {
        if (!level.dimension().equals(MadokaDimensions.witchLevel(IdolBarrierScene.THEME))) return;
        for (int i=0; i<4; i++) {
            if (callers[i] == null || callers[i].isRemoved()) {
                var caller = ModEntities.OVATION_CALLER.get().create(level);
                if (caller == null) continue;
                caller.bind(witch,i,handle(i));
                if (!level.addFreshEntity(caller)) continue;
                callers[i] = caller;
            }
            int bit = 1 << i;
            int state = (opened & bit) == 0 ? OvationCallerEntity.CLOSED
                    : (diverted & bit) != 0 ? OvationCallerEntity.STOLEN : OvationCallerEntity.OPEN;
            callers[i].face(state,tether);
        }
    }

    private void sweep(List<ServerPlayer> players, int age) {
        int index = waveAt(age);
        if (index < 0) return;
        if (wave != index) {
            wave = index;
            hits.clear();
            scored = false;
            witch.playSound(wave == LAST ? SoundEvents.TRIDENT_RETURN : SoundEvents.AMETHYST_BLOCK_HIT, 1, .9F);
        }
        double radius = radius(wave,age);
        for (var player : players) {
            if (beat != Beat.WAVES || !witch.isAlive()) return;
            Vec3 delta = player.position().subtract(center);
            if (delta.y > 2.2 || Math.abs(delta.horizontalDistance()-radius) > BAND
                    || inGap(delta.x,delta.z,round) || !hits.add(player.getUUID())) continue;
            float before = player.getHealth() + player.getAbsorptionAmount();
            WitchCombat.hurtWithoutKnockback(player,witch.damageSources().indirectMagic(witch,witch),
                    wave == LAST ? 9 : wave < 2 ? 4 : 6);
            if (beat == Beat.WAVES && !scored && player.getHealth() + player.getAbsorptionAmount() < before) {
                scored = true;
                cheer = Math.min(24,cheer+Integer.bitCount(opened & ~diverted));
            }
        }
    }

    private void shutter(List<ServerPlayer> players, long now) {
        int lamps = lights(cheer);
        witch.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,1.25F,.82F);
        for (ServerPlayer player : players) {
            Vec3 offset = player.position().subtract(center);
            boolean hit = second ? distanceSq(focus, player.position()) <= SPOT*SPOT
                    : inPhoto(offset.x,offset.z,round,lamps);
            if (hit) WitchCombat.hurtWithoutKnockback(player,witch.damageSources().indirectMagic(witch,witch),
                    (second ? 4 : 6) + 2 * lamps);
            if (beat == Beat.CHANGE || !witch.isAlive()) return;
        }
        cheer = opened = diverted = 0;
        start(Beat.BOW,now, second ? (reflected ? 100 : 44) : 64);
    }

    boolean changing() {
        return beat == Beat.CHANGE;
    }

    float multiplier(DamageSource source) {
        if (beat == Beat.BOW) return reflected ? 1.25F : 1F;
        if (!second || beat == null) return .70F;
        // The entire body remains vulnerable. A deliberate strike through the exposed star skips the reduction.
        Vec3 star = position().add(CHEST);
        AABB weak = new AABB(star,star).inflate(.65);
        if (source.getDirectEntity() instanceof Projectile arrow) {
            Vec3 end = arrow.position();
            if (weak.contains(end) || weak.clip(end.subtract(arrow.getDeltaMovement()),end.add(arrow.getDeltaMovement())).isPresent()) return 1F;
        } else if (source.getDirectEntity() instanceof ServerPlayer attacker) {
            Vec3 eye = attacker.getEyePosition();
            if (weak.clip(eye,eye.add(attacker.getLookAngle().scale(8))).isPresent()) return 1F;
        }
        return .70F;
    }

    float limitHit(float health) {
        if (second || !(witch.level() instanceof ServerLevel level)) return health;
        float half = witch.getMaxHealth() * .5F;
        if (health > half || witch.getHealth() <= half) return health;
        locateStage(level);
        change(level,CHANGE);
        return half;
    }

    private void change(ServerLevel level, int duration) {
        second = true;
        reset();
        start(Beat.CHANGE,level.getGameTime(),duration);
        anchor();
        updateCallers(level);
        publish();
        witch.playSound(SoundEvents.BOOK_PAGE_TURN,1.4F,.65F);
    }

    private void publish() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Center",BlockPos.containing(center).asLong());
        tag.putUUID("Bar",witch.bossBarId());
        tag.putString("Beat",beat.name());
        tag.putLong("Since",since);
        tag.putLong("Until",until);
        tag.putInt("Round",round);
        tag.putBoolean("Second",second);
        tag.putBoolean("Reflected",reflected);
        tag.putInt("Fans",opened);
        tag.putInt("Diverted",diverted);
        tag.putInt("Cheer",cheer);
        tag.putString("Name",name);
        if (target != null) tag.putUUID("Ticket",target);
        Vec3 point = beat == Beat.FOLLOW || beat == Beat.LOCK ? focus : tether;
        tag.putDouble("X",point.x-center.x);
        tag.putDouble("Z",point.z-center.z);
        tag.putString("Ovation",switch (beat) {
            case PHOTO, FOLLOW, LOCK -> "frame";
            case WAVES -> returning(witch.level().getGameTime()-since) ? "fold" : "open";
            case BOW, CHANGE -> reflected || changing() ? "fold" : "idle";
            default -> "idle";
        });
        if (!tag.equals(witch.getArenaVisual())) witch.setArenaVisual(tag);
    }

    void save(CompoundTag tag) {
        tag.putBoolean("Second",second);
        tag.putInt("Round",round);
        if (lastTarget != null) tag.putUUID("Last",lastTarget);
        if (changing()) tag.putInt("ChangeLeft", (int)Math.max(0,until-witch.level().getGameTime()));
        if (center != null) tag.putLong("Center",BlockPos.containing(center).asLong());
    }

    // Re-enter the current act on a fresh call. Never resume a stale pending hit after unloading.
    void load(CompoundTag tag) {
        second = tag.getBoolean("Second");
        round = tag.getInt("Round");
        lastTarget = tag.hasUUID("Last") ? tag.getUUID("Last") : null;
        resumeChange = Math.min(CHANGE,tag.getInt("ChangeLeft"));
        if (tag.contains("Center") && !witch.getPersistentData().hasUUID(WitchFamiliars.ENCOUNTER_TAG)) {
            center = Vec3.atBottomCenterOf(BlockPos.of(tag.getLong("Center")));
        }
        beat = null;
    }

    void stop() {
        for (var caller : callers) if (caller != null) caller.discard();
        witch.setArenaVisual(new CompoundTag());
    }
}
