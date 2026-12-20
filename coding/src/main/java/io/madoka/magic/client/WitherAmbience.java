package io.madoka.magic.client;

import io.madoka.magic.dimension.MadokaDimensions;
import io.madoka.magic.entity.WitchTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** 悼亡结界里的灰烬飘落（纯客户端，不参与伤害或同步）。 */
public final class WitherAmbience {
    private static final ResourceKey<Level> DIMENSION = MadokaDimensions.witchLevel(WitchTypes.WITHER);

    private WitherAmbience() {}

    public static void tick(Minecraft client) {
        if (client.level == null || client.player == null
                || !DIMENSION.equals(client.level.dimension())
                || client.level.random.nextInt(3) != 0) {
            return;
        }
        var player = client.player;
        for (int i = 0; i < 2; i++) {
            double x = player.getX() + (client.level.random.nextDouble() - 0.5D) * 20.0D;
            double y = player.getY() + 2.0D + client.level.random.nextDouble() * 6.0D;
            double z = player.getZ() + (client.level.random.nextDouble() - 0.5D) * 20.0D;
            client.level.addParticle(client.level.random.nextBoolean()
                            ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH,
                    x, y, z, 0.01D, -0.02D, 0.01D);
        }
    }
}
