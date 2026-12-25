package io.madoka.magic.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.joml.Vector3f;

/** 偶像魔女的首轮灰盒战斗：渐强扩散波、注视喝彩与谢幕合影。 */
final class IdolOvationCombat {
    private static final int WAVE_PERIOD = 150;
    private static final int CHEER_MAX = 24;
    private final MadokaWitchEntity witch;
    private long nextWave;
    private long nextFinale;
    private int cheer;
    private int waveIndex;
    private long finaleStrike;

    IdolOvationCombat(MadokaWitchEntity witch) { this.witch = witch; }

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (nextWave == 0) {
            nextWave = now + 50;
            nextFinale = now + 360;
        }
        if (activeWave > 0 && now >= activeWave) {
            tickWave(level, now);
        }
        if (now >= nextWave) {
            waveIndex++;
            startWave(level, now);
            nextWave = now + WAVE_PERIOD;
        }
        if (finaleStrike == 0 && now >= nextFinale) {
            finaleStrike = now + 32;
            nextFinale = now + 360;
            witch.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.1F, 0.72F);
            level.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.82F, 0.42F), 1.0F),
                    witch.getX(), witch.getY() + 0.1D, witch.getZ(), 24, 2.8D, 0.05D, 2.8D, 0);
        } else if (finaleStrike > 0 && now >= finaleStrike) {
            finale(level);
            finaleStrike = 0;
        }
    }

    private void startWave(ServerLevel level, long now) {
        witch.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2F, 0.75F + (waveIndex % 4) * 0.12F);
        activeWave = now + 45;
        activeWaveIndex = waveIndex;
        waveCenter = witch.position();
        waveInward = waveIndex % 6 == 0;
        waveHits.clear();
    }

    private long activeWave;
    private int activeWaveIndex;
    private Vec3 waveCenter = Vec3.ZERO;
    private boolean waveInward;
    private final Set<UUID> waveHits = new HashSet<>();

    private void tickWave(ServerLevel level, long now) {
        int age = (int) (now - activeWave);
        if (age >= 44) {
            activeWave = 0;
            return;
        }
        double travel = Math.min(18.0D, age * 0.42D);
        double radius = waveInward ? 18.0D - travel : travel;
        if (age % 2 == 0) {
            for (int i = 0; i < 48; i++) {
                double angle = i * (Math.PI * 2.0 / 48.0);
                level.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.28F, 0.64F), 0.85F),
                        waveCenter.x + Math.cos(angle) * radius, waveCenter.y + 0.08D,
                        waveCenter.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
            }
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || waveHits.contains(player.getUUID())) continue;
            if (Math.abs(player.position().distanceTo(waveCenter) - radius) <= 0.8D
                    && Math.abs(player.getY() - waveCenter.y) < 2.2D) {
                if (player.hurt(witch.damageSources().indirectMagic(witch, witch), activeWaveIndex % 3 == 0 ? 6.0F : 4.0F)) {
                    waveHits.add(player.getUUID());
                    cheer = Math.min(CHEER_MAX, cheer + 1);
                }
            }
        }
    }

    private void finale(ServerLevel level) {
        int frozen = cheer;
        cheer = 0;
        float damage = 6.0F + 2.0F * (frozen / 5);
        int rays = Math.max(1, Math.min(3, frozen / 5));
        witch.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F);
        for (int i = 0; i < 96; i++) {
            double angle = i * (Math.PI * 2.0 / 96.0);
            double r = 3.0 + (i % 3) * 5.0;
            level.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.34F, 0.72F), 1.15F),
                    witch.getX() + Math.cos(angle) * r, witch.getY() + 0.08D,
                    witch.getZ() + Math.sin(angle) * r, 1, 0, 0, 0, 0);
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Vec3 offset = player.position().subtract(witch.position());
            double radius = offset.horizontalDistance();
            if (radius > 18 || radius < 2.5) continue;
            double angle = Math.atan2(offset.z, offset.x);
            int lane = Math.floorMod((int) Math.round(angle / (Math.PI / 2)), 4);
            if (lane < rays || radius <= 3.0) player.hurt(witch.damageSources().indirectMagic(witch, witch), damage);
        }
    }
}
