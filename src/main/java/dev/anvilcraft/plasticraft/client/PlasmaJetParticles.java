package dev.anvilcraft.plasticraft.client;

import dev.anvilcraft.plasticraft.init.PlasticraftParticles;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJetBehavior;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJets;
import dev.dubhe.anvilcraft.api.plasma.PlasmaJetBehavior;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.init.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 客户端独立注册粒子回调，服务端加载喷流热源时无需解析 ClientLevel。 */
final class PlasmaJetParticles implements PlasmaJetBehavior {
    private static final int TOP_CELL_PARTICLES_PER_TICK = 3;
    private static final double TOP_CELL_VERTICAL_SPEED = 0.2D;

    @Override
    public ParticleOptions particle(PlasmaJetsBlockEntity jet, ParticleOptions ordinary) {
        return EnhancedPlasmaJets.isEnhanced(jet)
            ? PlasticraftParticles.ENHANCED_PLASMA_JETS.get()
            : ordinary;
    }

    @Override
    public void extraParticles(PlasmaJetsBlockEntity jet, ClientLevel level) {
        BlockPos jetPos = jet.getBlockPos();
        if (!EnhancedPlasmaJetBehavior.isLargeCauldronBottom(level.getBlockState(jetPos.above()))) {
            return;
        }
        Vec3 start = jetPos.getBottomCenter().add(0d, 0.05D, 0d);
        RandomSource random = level.getRandom();
        ParticleOptions particle = particle(jet, ModParticles.PLASMA_JETS.get());
        for (int i = 0; i < TOP_CELL_PARTICLES_PER_TICK; i++) {
            level.addParticle(
                particle,
                true,
                start.x,
                start.y,
                start.z,
                (random.nextIntBetweenInclusive(0, 20) - 10) / 100d,
                TOP_CELL_VERTICAL_SPEED,
                (random.nextIntBetweenInclusive(0, 20) - 10) / 100d
            );
        }
    }
}
