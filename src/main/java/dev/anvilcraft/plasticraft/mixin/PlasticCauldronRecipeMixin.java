package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.dubhe.anvilcraft.event.anvil.AnvilEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilEventListener.class)
abstract class PlasticCauldronRecipeMixin {
    @Inject(method = "onLand", at = @At("HEAD"))
    private static void plasticraft$processLandingFootprint(AnvilEvent.OnLand event, CallbackInfo ci) {
        var anvil = event.getEntity();
        if (anvil instanceof AbstractPlasticEntity || !CauldronImpactRecipeProcessor.hasPhysicalEventPosition(event)
            || CauldronImpactRecipeProcessor.activeHammerTarget() != null) {
            return;
        }
        boolean giant = anvil instanceof FallingGiantAnvilEntity;
        BlockPos center = giant ? anvil.blockPosition().below() : event.getPos();
        if (!center.equals(event.getPos())) {
            return;
        }
        if (!giant && CauldronImpactRecipeProcessor.processFallingImpact(event.getLevel(), anvil)) {
            event.setAnvilDamage(true);
        }
        // 普通砧只发布中心格事件，巨砧发布中心周围九格，偏格时只补实际覆盖的其余方块锅。
        for (BlockPos pos : PlasticEntityPhysics.landingPositions(anvil, Direction.DOWN)) {
            if (pos.distChessboard(center) <= (giant ? 1 : 0) || !event.getLevel().getBlockState(pos.below()).is(BlockTags.CAULDRONS)) {
                continue;
            }
            AnvilEvent.OnLand adjacent = new AnvilEvent.OnLand(event.getLevel(), pos, anvil, event.getFallDistance());
            AnvilEventListener.handleNeoAnvilRecipe(adjacent);
            if (adjacent.isAnvilDamage()) {
                event.setAnvilDamage(true);
            }
        }
    }

    @WrapMethod(method = "handleNeoAnvilRecipe")
    private static void plasticraft$processCauldron(AnvilEvent.OnLand event, Operation<Void> original) {
        CauldronImpactRecipeProcessor.beginEventRecipeProcessing(event.getLevel(), event);
        try {
            original.call(event);
        } finally {
            CauldronImpactRecipeProcessor.finishEventRecipeProcessing();
        }
    }
}
